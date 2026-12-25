package io.github.rupakc.travelplanner.feature.chat

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.rupakc.travelplanner.core.common.AppDispatchers
import io.github.rupakc.travelplanner.core.common.AppException
import io.github.rupakc.travelplanner.core.data.plan.CurrentPlanStore
import io.github.rupakc.travelplanner.core.data.repository.ChatRepository
import io.github.rupakc.travelplanner.core.data.repository.SearchRepository
import io.github.rupakc.travelplanner.core.data.telemetry.Telemetry
import io.github.rupakc.travelplanner.core.domain.chat.CopilotRequestContext
import io.github.rupakc.travelplanner.core.domain.chat.applyPlanAction
import io.github.rupakc.travelplanner.core.domain.telemetry.TelemetryRoutes
import io.github.rupakc.travelplanner.core.model.chat.ChatMessage
import io.github.rupakc.travelplanner.core.model.chat.ChatRequest
import io.github.rupakc.travelplanner.core.model.chat.CopilotAction
import io.github.rupakc.travelplanner.core.model.chat.PageContext
import io.github.rupakc.travelplanner.core.model.json.EmptyJsonObject
import io.github.rupakc.travelplanner.core.model.search.TravelSearchRequest
import io.github.rupakc.travelplanner.core.model.stream.ChatEvent
import io.github.rupakc.travelplanner.feature.chat.model.ChatStreamReducer
import io.github.rupakc.travelplanner.feature.chat.model.ChatTurn
import io.github.rupakc.travelplanner.feature.chat.model.StreamState
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject

/**
 * The trip co-pilot (web `CoPilotDrawer`): a short chat about the search on screen, held in memory only.
 *
 * Every question sends the transcript plus the shared My Plan selections, the current search's sections and a
 * session context built from its request (the server is stateless). It is read-only: no thread is stored, and
 * `plan_action` / planning events never touch [CurrentPlanStore]. One reply streams at a time; Stop cancels it.
 */
@HiltViewModel
class CoPilotViewModel
    @Inject
    constructor(
        private val chat: ChatRepository,
        private val search: SearchRepository,
        private val planStore: CurrentPlanStore,
        private val prompts: CoPilotPrompts,
        private val dispatchers: AppDispatchers,
        private val telemetry: Telemetry,
    ) : ViewModel() {
        private val transcript = MutableStateFlow<List<ChatTurn>>(emptyList())
        private val announcement = MutableStateFlow<ReplyAnnouncement?>(null)
        private val effects = Channel<CoPilotEffect>(Channel.BUFFERED)
        private var streamJob: Job? = null
        private var nextId = 1L
        private var announcementSeq = 0
        private var seeded = false

        /** Navigation effects, consumed once by the route. */
        val effectFlow: Flow<CoPilotEffect> = effects.receiveAsFlow()

        val uiState: StateFlow<CoPilotUiState> =
            combine(transcript, announcement) { turns, announced ->
                CoPilotUiState(messages = turns, streaming = turns.lastOrNull()?.streaming == true, announcement = announced)
            }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), CoPilotUiState())

        /**
         * Itinerary "Swap" / "Why here?" open the co-pilot with a prompt: sent once, as the first question, when
         * the screen appears. A blank prompt is ignored; the route may call this again after recomposition.
         */
        fun seed(prompt: String?, intent: String? = null) {
            val question = prompt?.trim().orEmpty()
            if (seeded || question.isEmpty()) return
            seeded = true
            send(question, intent)
        }

        /**
         * The docked sheet asks [prompt] (a swap / "why here?" question) each time it is opened with one; blank is
         * ignored and [send] ignores it while a reply streams. Unlike [seed] there is no once-only guard. [intent]
         * (e.g. "itinerary_qa") routes the backend to answer about the existing itinerary (batch-5 #4).
         */
        fun ask(prompt: String?, intent: String? = null) {
            val question = prompt?.trim().orEmpty()
            if (question.isNotEmpty()) send(question, intent)
        }

        /** The docked sheet appeared: record the co-pilot screen view. */
        fun onPanelShown() = telemetry.screenView(TelemetryRoutes.COPILOT)

        fun onEvent(event: CoPilotEvent) {
            when (event) {
                is CoPilotEvent.Send -> send(event.text)
                is CoPilotEvent.QuickAction -> prompts.forKey(event.key)?.let(::send)
                is CoPilotEvent.AskChip -> send(event.prompt)
                is CoPilotEvent.RunAction -> runAction(event.action)
                CoPilotEvent.Stop -> streamJob?.cancel()
                CoPilotEvent.OpenFullChat -> effects.trySend(CoPilotEffect.OpenFullChat)
                is CoPilotEvent.AnnouncementShown -> announcement.update { if (it?.seq == event.seq) null else it }
            }
        }

        private fun send(text: String, intent: String? = null) {
            val question = text.trim()
            if (question.isEmpty() || transcript.value.lastOrNull()?.streaming == true) return
            val user = ChatTurn(id = nextId++, role = ChatMessage.ROLE_USER, content = question)
            val placeholder = ChatStreamReducer.start().turn.copy(id = nextId++)
            val history = transcript.value + user
            transcript.value = history + placeholder
            streamJob = viewModelScope.launch { stream(request(history, intent = intent), placeholder.id) }
        }

        /**
         * A tool chip was invoked (Co-pilot v2): no new user message, just a streamed reply carrying `action{}`. A
         * side-effect action already holds a valid [CopilotAction.confirmToken] from the inline confirm; a read-only
         * one has none. The server re-checks the token, so a stale/forged action safely gets a refusal, not a mutation.
         */
        private fun runAction(action: CopilotAction) {
            if (transcript.value.lastOrNull()?.streaming == true) return
            val placeholder = ChatStreamReducer.start().turn.copy(id = nextId++)
            val history = transcript.value
            transcript.value = history + placeholder
            // A confirmed action is the user executing it, so (unlike an ordinary message) its plan mutations are applied
            // to the shared My Plan draft — the same effect as doing it in the UI. A read-only tool emits no plan_action.
            streamJob = viewModelScope.launch { stream(request(history, action = action), placeholder.id, applyMutations = true) }
        }

        /** The chat request: plain transcript (web sends role/content only), My Plan, the current sections and v2 context. */
        private fun request(history: List<ChatTurn>, intent: String? = null, action: CopilotAction? = null): ChatRequest {
            val current = search.current.value
            return ChatRequest(
                messages =
                    history
                        .filter { it.error == null && !it.streaming && it.content.isNotBlank() }
                        .map { ChatMessage(it.role, it.content) },
                selections = planStore.draft.value.selections,
                searchResults = current.sectionsJson(),
                sessionContext = sessionContext(current.request),
                intent = intent,
                pageContext = CopilotRequestContext.pageContext(PageContext.ROUTE_RESULTS, PageContext.SURFACE_DRAWER, current.request),
                clientCapabilities = CopilotRequestContext.CAPABILITIES,
                action = action,
            )
        }

        private suspend fun stream(request: ChatRequest, turnId: Long, applyMutations: Boolean = false) {
            var state = ChatStreamReducer.start().let { it.copy(turn = it.turn.copy(id = turnId)) }
            try {
                // Failures arrive as exceptions from the repository; the reducer folds the events. For a confirmed
                // action only, a `plan_action` is applied to the shared draft (otherwise the drawer is read-only).
                chat.send(request).flowOn(dispatchers.io).collect { event ->
                    if (applyMutations && event is ChatEvent.PlanAction) {
                        planStore.setSelections(applyPlanAction(planStore.draft.value.selections, event))
                    }
                    state = ChatStreamReducer.reduce(state, event)
                    replace(state.turn)
                }
                state = ChatStreamReducer.finish(state)
            } catch (e: CancellationException) {
                // Stop: keep what arrived; nothing arrived = drop the placeholder.
                state = ChatStreamReducer.stop(state)
                if (state.turn.content.isBlank()) remove(turnId) else replace(state.turn)
                throw e
            } catch (e: AppException) {
                state = ChatStreamReducer.fail(state, e.error)
            }
            replace(state.turn.copy(streaming = false))
            announce(state)
        }

        private fun replace(turn: ChatTurn) = transcript.update { turns -> turns.map { if (it.id == turn.id) turn else it } }

        private fun remove(turnId: Long) = transcript.update { turns -> turns.filterNot { it.id == turnId } }

        private fun announce(state: StreamState) {
            val turn = state.turn
            val seq = ++announcementSeq
            announcement.value =
                when {
                    turn.error != null && turn.content.isBlank() -> ReplyAnnouncement.Failed(seq)
                    turn.content.isNotBlank() -> ReplyAnnouncement.Text(seq, turn.content.take(MAX_ANNOUNCE))
                    else -> null
                }
        }

        companion object {
            private const val STOP_TIMEOUT_MILLIS = 5_000L
            private const val MAX_ANNOUNCE = 280

            /** Web `sessionContext`: the destination(s) and dates of the search on screen; blank parts are left out. */
            internal fun sessionContext(request: TravelSearchRequest?): JsonObject =
                if (request == null) {
                    EmptyJsonObject
                } else {
                    buildJsonObject {
                        put("destination", JsonPrimitive(request.destination))
                        request.destinations?.takeIf { it.isNotEmpty() }?.let { put("destinations", JsonArray(it.map(::JsonPrimitive))) }
                        put("departure_date", JsonPrimitive(request.departureDate))
                        request.returnDate?.takeIf(String::isNotBlank)?.let { put("return_date", JsonPrimitive(it)) }
                    }
                }
        }
    }
