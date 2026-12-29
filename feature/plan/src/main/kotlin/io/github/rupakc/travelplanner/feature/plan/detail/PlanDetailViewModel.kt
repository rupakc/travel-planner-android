package io.github.rupakc.travelplanner.feature.plan.detail

import androidx.compose.runtime.Immutable
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.rupakc.travelplanner.core.common.AppBuildInfo
import io.github.rupakc.travelplanner.core.common.AppClock
import io.github.rupakc.travelplanner.core.common.AppDispatchers
import io.github.rupakc.travelplanner.core.common.AppError
import io.github.rupakc.travelplanner.core.common.AppResult
import io.github.rupakc.travelplanner.core.data.place.PlaceNameLookup
import io.github.rupakc.travelplanner.core.data.plan.CurrentPlanStore
import io.github.rupakc.travelplanner.core.data.repository.PlansRepository
import io.github.rupakc.travelplanner.core.domain.export.PlanCalendarEvent
import io.github.rupakc.travelplanner.core.domain.export.PlanExportInput
import io.github.rupakc.travelplanner.core.domain.export.PlanIcs
import io.github.rupakc.travelplanner.core.domain.plan.BudgetStatus
import io.github.rupakc.travelplanner.core.domain.plan.CostPart
import io.github.rupakc.travelplanner.core.domain.plan.PlanCostDetail
import io.github.rupakc.travelplanner.core.domain.plan.PlanTrust
import io.github.rupakc.travelplanner.core.domain.plan.computePlanTrust
import io.github.rupakc.travelplanner.core.domain.plan.planBudgetStatus
import io.github.rupakc.travelplanner.core.domain.plan.planCostDetail
import io.github.rupakc.travelplanner.core.domain.plan.tripFactsOf
import io.github.rupakc.travelplanner.core.domain.plan.withCityNames
import io.github.rupakc.travelplanner.core.model.navigation.DeepLinks
import io.github.rupakc.travelplanner.core.model.plan.Plan
import io.github.rupakc.travelplanner.core.model.plan.PlanLiveEvent
import io.github.rupakc.travelplanner.core.model.plan.PlanSelectionsSerializer
import io.github.rupakc.travelplanner.core.model.plan.PlanVotes
import io.github.rupakc.travelplanner.core.model.plan.PresenceViewer
import io.github.rupakc.travelplanner.core.model.plan.VoteTally
import io.github.rupakc.travelplanner.core.model.plan.voteKey
import io.github.rupakc.travelplanner.feature.plan.export.ExportRequest
import io.github.rupakc.travelplanner.feature.plan.export.ShareTextInput
import io.github.rupakc.travelplanner.feature.plan.model.PlanItineraryUi
import io.github.rupakc.travelplanner.feature.plan.model.SelectionGroup
import io.github.rupakc.travelplanner.feature.plan.model.SelectionGroups
import io.github.rupakc.travelplanner.feature.plan.model.TripSummary
import javax.inject.Inject
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonObject

/** A saved plan prepared for display (built off the main thread from the cached [Plan]). */
@Immutable
internal data class PlanDetailContent(
    val summary: TripSummary,
    val groups: List<SelectionGroup>,
    val itinerary: PlanItineraryUi,
    val costParts: List<CostPart>,
    val budgetStatus: BudgetStatus?,
    /** Verified-badges trip trust rollup (web `computePlanTrust`); empty when nothing verifiable is selected. */
    val trust: PlanTrust,
    val hasTransport: Boolean,
    /** The plan's cost for the whole party with what is unknown and assumed (null in previews). */
    val cost: PlanCostDetail? = null,
    /** Someone else's plan has no public link, stop-sharing or delete here: only its owner can do that. */
    val isOwner: Boolean = true,
    /** Who made the last edit (change attribution); null on an older backend or a never-edited plan. */
    val lastEditedBy: String? = null,
)

/** Live-collaboration state for a shared plan (presence, a remote save to pull, group votes). */
@Immutable
internal data class PlanCollabUiState(
    /** Everyone viewing the plan now, the caller included (the bar shows only when more than one). */
    val viewers: List<PresenceViewer> = emptyList(),
    /** Set when someone else saved the plan and this device hasn't pulled it yet. */
    val updatedBy: String? = null,
    val votes: PlanVotes = PlanVotes(),
    /** True once the backend answered a votes request (collaboration + voting are on). */
    val votingAvailable: Boolean = false,
) {
    val othersPresent: Boolean get() = viewers.size > 1
}

/** Confirmation dialogs of the detail screen. */
internal enum class DetailConfirm { DELETE, REVOKE_SHARE, DISCARD_DRAFT }

internal sealed interface DetailMessage {
    data object LinkRevoked : DetailMessage

    /** Offline: a server action (share, stop sharing, delete) was not attempted. */
    data object NeedsConnection : DetailMessage

    data object NothingToExport : DetailMessage

    data class Failed(val error: AppError) : DetailMessage
}

@Immutable
internal data class PlanDetailUiState(
    val isLoading: Boolean = true,
    val content: PlanDetailContent? = null,
    /**
     * Set when [content] is the cached copy because the last refresh failed ([AppError.Network] = offline).
     * Server actions (share link, stop sharing, delete) are disabled while offline.
     */
    val staleError: AppError? = null,
    /** Load failed and nothing is cached. */
    val error: AppError? = null,
    val shareBusy: Boolean = false,
    val busy: Boolean = false,
    val confirm: DetailConfirm? = null,
    /** Non-null while the "Add to calendar" sheet is open. */
    val calendarEvents: List<PlanCalendarEvent>? = null,
    val message: DetailMessage? = null,
) {
    val offline: Boolean get() = staleError is AppError.Network
}

internal sealed interface PlanDetailEvent {
    data object Retry : PlanDetailEvent

    data object OpenInResults : PlanDetailEvent

    data object ShareLink : PlanDetailEvent

    data object RevokeShare : PlanDetailEvent

    data object ExportCalendar : PlanDetailEvent

    data object ShowCalendarEvents : PlanDetailEvent

    data class AddEventToCalendar(val event: PlanCalendarEvent) : PlanDetailEvent

    data object HideCalendarEvents : PlanDetailEvent

    data object ShareAsText : PlanDetailEvent

    data object Delete : PlanDetailEvent

    data object Confirm : PlanDetailEvent

    data object DismissConfirm : PlanDetailEvent

    data object MessageShown : PlanDetailEvent
}

/** Navigation the detail screen asks for. */
internal sealed interface DetailNavigation {
    data object OpenResults : DetailNavigation

    data object Deleted : DetailNavigation
}

/**
 * One saved plan: read from the offline cache, refreshed from the server; share link,
 * calendar export, share as text, open in Results and delete.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
internal class PlanDetailViewModel
    @Inject
    constructor(
        savedStateHandle: SavedStateHandle,
        private val plans: PlansRepository,
        private val store: CurrentPlanStore,
        private val buildInfo: AppBuildInfo,
        private val clock: AppClock,
        private val dispatchers: AppDispatchers,
        private val placeNames: PlaceNameLookup,
    ) : ViewModel() {
        private val planId = MutableStateFlow(savedStateHandle.get<Long>(PLAN_ID_ARG))
        private val status = MutableStateFlow(Status())
        private val exports = Channel<ExportRequest>(Channel.BUFFERED)
        private val navigation = Channel<DetailNavigation>(Channel.BUFFERED)

        private val collabState = MutableStateFlow(PlanCollabUiState())

        /** Live-collaboration state (presence, a remote save to pull, group votes); quietly empty on an older backend. */
        val collab: StateFlow<PlanCollabUiState> = collabState.asStateFlow()

        /** Platform actions to run once (share sheet, calendar, file). */
        val exportRequests: Flow<ExportRequest> = exports.receiveAsFlow()

        val navigationRequests: Flow<DetailNavigation> = navigation.receiveAsFlow()

        private data class Status(
            val fetching: Boolean = false,
            val fetchError: AppError? = null,
            val shareBusy: Boolean = false,
            val busy: Boolean = false,
            val confirm: DetailConfirm? = null,
            val calendarEvents: List<PlanCalendarEvent>? = null,
            val message: DetailMessage? = null,
        )

        /** The signed-in user's cached copy; [CacheState.Pending] until the cache has answered. */
        private sealed interface CacheState {
            data object Pending : CacheState

            data class Loaded(val plan: Plan?) : CacheState
        }

        private val cache: StateFlow<CacheState> =
            planId.flatMapLatest { id ->
                if (id ==
                    null
                ) {
                    flowOf(CacheState.Loaded(null))
                } else {
                    plans.plan(id).map<Plan?, CacheState> { CacheState.Loaded(it) }.onStart { emit(CacheState.Pending) }
                }
            }.stateIn(viewModelScope, SharingStarted.Eagerly, CacheState.Pending)

        private val cachedPlan: Plan? get() = (cache.value as? CacheState.Loaded)?.plan

        /** The cached plan on screen (for "Watch whole trip"). */
        val currentPlan: Plan? get() = cachedPlan

        private val content: Flow<Pair<Boolean, PlanDetailContent?>> =
            cache.flatMapLatest { c ->
                val plan = (c as? CacheState.Loaded)?.plan
                if (plan == null) {
                    flowOf((c is CacheState.Loaded) to null)
                } else {
                    placeNames.namesFor(TripSummary.places(listOf(plan))).map { names -> true to contentOf(plan, names) }
                }
            }.flowOn(dispatchers.default)

        val state: StateFlow<PlanDetailUiState> =
            combine(content, status) { (loaded, cached), s ->
                // 404: the plan is gone (deleted elsewhere / not this account) even if a copy was cached.
                val gone = s.fetchError is AppError.NotFound
                val c = cached.takeUnless { gone }
                PlanDetailUiState(
                    isLoading = c == null && !gone && (s.fetching || !loaded),
                    content = c,
                    staleError = if (c != null) s.fetchError else null,
                    error =
                        when {
                            gone -> s.fetchError
                            c == null && loaded && !s.fetching -> s.fetchError ?: AppError.NotFound()
                            else -> null
                        },
                    shareBusy = s.shareBusy,
                    busy = s.busy,
                    confirm = s.confirm,
                    calendarEvents = s.calendarEvents,
                    message = s.message,
                )
            }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), PlanDetailUiState())

        init {
            fetch()
            observeCollabLifecycle()
        }

        /** Shows [id] (list-detail on wide screens re-uses one ViewModel). */
        fun select(id: Long) {
            if (planId.value == id) return
            planId.value = id
            status.value = Status()
            collabState.value = PlanCollabUiState()
            fetch()
        }

        fun onEvent(event: PlanDetailEvent) {
            when (event) {
                PlanDetailEvent.Retry -> fetch()
                PlanDetailEvent.OpenInResults -> openInResults(confirmed = false)
                PlanDetailEvent.ShareLink -> shareLink()
                PlanDetailEvent.RevokeShare -> status.update { it.copy(confirm = DetailConfirm.REVOKE_SHARE) }
                PlanDetailEvent.ExportCalendar -> exportIcs()
                PlanDetailEvent.ShowCalendarEvents -> showCalendarEvents()
                is PlanDetailEvent.AddEventToCalendar -> exports.trySend(ExportRequest.CalendarInsert(event.event))
                PlanDetailEvent.HideCalendarEvents -> status.update { it.copy(calendarEvents = null) }
                PlanDetailEvent.ShareAsText -> shareText()
                PlanDetailEvent.Delete -> status.update { it.copy(confirm = DetailConfirm.DELETE) }
                PlanDetailEvent.Confirm -> confirm()
                PlanDetailEvent.DismissConfirm -> status.update { it.copy(confirm = null) }
                PlanDetailEvent.MessageShown -> status.update { it.copy(message = null) }
            }
        }

        private fun fetch() {
            val id = planId.value ?: return
            status.update { it.copy(fetching = true, fetchError = null) }
            viewModelScope.launch {
                val result = plans.get(id)
                status.update { it.copy(fetching = false, fetchError = (result as? AppResult.Failure)?.error) }
            }
        }

        private fun contentOf(plan: Plan, names: Map<String, String> = placeNames.names.value): PlanDetailContent {
            val summary = TripSummary.from(plan, clock.today(), names)
            val sd = plan.searchData
            // For the whole party: the saved search says how many travel (unknown = one, said as an assumption)
            // A multi-city plan names the city whose stay has no price: codes become cities here
            val cost = planCostDetail(plan.selections, tripFactsOf(sd, names)).withCityNames(names)
            val parts = cost.parts
            return PlanDetailContent(
                summary = summary,
                groups = SelectionGroups.of(plan.selections),
                itinerary = PlanItineraryUi.of(plan.selections),
                costParts = parts,
                budgetStatus = planBudgetStatus(cost),
                cost = cost,
                // Saved plans nest the section snapshot under `search_data.results` (web planPrint `searchData.results`);
                // absent on slim saves, so official facts simply fall away then.
                trust = computePlanTrust(plan.selections, sd["results"] as? JsonObject),
                hasTransport = plan.selections.gettingAround.isNotEmpty(),
                isOwner = plan.isOwner,
                lastEditedBy = plan.lastEditedBy,
            )
        }

        private fun confirm() {
            val which = status.value.confirm ?: return
            status.update { it.copy(confirm = null) }
            when (which) {
                DetailConfirm.DELETE -> delete()
                DetailConfirm.REVOKE_SHARE -> revoke()
                DetailConfirm.DISCARD_DRAFT -> openInResults(confirmed = true)
            }
        }

        /**
         * Loads the saved plan into the shared draft from the cached copy (works offline, no
         * re-stream) with its itinerary snapshot as the itinerary section, then opens Results.
         */
        private fun openInResults(confirmed: Boolean) {
            val plan = cachedPlan ?: return
            val draft = store.draft.value
            // Unsaved edits are lost both for another plan and for unsaved edits of this same plan.
            val wouldLoseChanges = draft.dirty && (draft.planId == plan.id || !draft.selections.isEmpty)
            if (!confirmed && wouldLoseChanges) {
                status.update { it.copy(confirm = DetailConfirm.DISCARD_DRAFT) }
                return
            }
            // One step (new draft generation, loadedPlan = true): a save still in flight for the previous draft can't
            // stamp its id on this trip, and Results locks itinerary editing like the web's loaded plan.
            store.load(plan)
            navigation.trySend(DetailNavigation.OpenResults)
        }

        /**
         * Always asks the server (idempotent) so a link revoked on the web is never re-shared from
         * the cache; the cached token is used only when the phone is offline.
         */
        private fun shareLink() {
            val plan = cachedPlan ?: return
            val cachedToken = plan.shareToken
            status.update { it.copy(shareBusy = true) }
            viewModelScope.launch {
                val result = plans.share(plan.id)
                status.update { it.copy(shareBusy = false) }
                when {
                    result is AppResult.Success -> launchLink(plan.name, result.value)
                    (result as AppResult.Failure).error is AppError.Network && cachedToken != null -> launchLink(plan.name, cachedToken)
                    result.error is AppError.Network -> status.update { it.copy(message = DetailMessage.NeedsConnection) }
                    else -> status.update { it.copy(message = DetailMessage.Failed(result.error)) }
                }
            }
        }

        private suspend fun launchLink(name: String, token: String) {
            val link = shareLink(buildInfo.webBaseUrl, token)
            exports.send(ExportRequest.Link(name, link.url, appOnly = link.appOnly))
        }

        private fun revoke() {
            val plan = cachedPlan ?: return
            if (state.value.offline) return status.update { it.copy(message = DetailMessage.NeedsConnection) }
            status.update { it.copy(shareBusy = true) }
            viewModelScope.launch {
                val result = plans.unshare(plan.id)
                status.update {
                    it.copy(
                        shareBusy = false,
                        message = if (result is AppResult.Failure) DetailMessage.Failed(result.error) else DetailMessage.LinkRevoked,
                    )
                }
            }
        }

        private fun exportInput(plan: Plan) = PlanExportInput.of(plan, clock.now())

        private fun exportIcs() {
            val plan = cachedPlan ?: return
            val input = exportInput(plan)
            if (PlanIcs.events(input).isEmpty()) {
                status.update { it.copy(message = DetailMessage.NothingToExport) }
                return
            }
            exports.trySend(ExportRequest.Ics(PlanIcs.fileName(plan.name, "ics"), PlanIcs.build(input)))
        }

        private fun showCalendarEvents() {
            val plan = cachedPlan ?: return
            val events = PlanIcs.events(exportInput(plan))
            status.update {
                if (events.isEmpty()) it.copy(message = DetailMessage.NothingToExport) else it.copy(calendarEvents = events)
            }
        }

        private fun shareText() {
            val plan = cachedPlan ?: return
            val c = state.value.content ?: contentOf(plan)
            exports.trySend(
                ExportRequest.Text(
                    ShareTextInput(
                        planName = plan.name,
                        origin = c.summary.origin,
                        destination = c.summary.destination,
                        startDate = c.summary.startDate,
                        endDate = c.summary.endDate,
                        travellers = c.summary.travellers,
                        selections = plan.selections,
                        itineraryDays = PlanIcs.planItineraryDays(PlanSelectionsSerializer.toJson(plan.selections), null),
                        totalCostUsd = c.summary.totalCostUsd,
                    ),
                ),
            )
        }

        private fun delete() {
            val plan = cachedPlan ?: return
            if (state.value.offline) return status.update { it.copy(message = DetailMessage.NeedsConnection) }
            status.update { it.copy(busy = true) }
            viewModelScope.launch {
                when (val result = plans.delete(plan.id)) {
                    is AppResult.Success -> {
                        status.update { it.copy(busy = false) }
                        navigation.send(DetailNavigation.Deleted)
                    }

                    is AppResult.Failure -> {
                        status.update { it.copy(busy = false, message = DetailMessage.Failed(result.error)) }
                    }
                }
            }
        }

        /**
         * Runs live collaboration only while the UI actually observes [collab], and only for the plan currently
         * shown: a presence heartbeat, the SSE event stream (a remote save surfaces a "refresh" prompt, never an
         * overwrite) and an initial vote fetch. It starts when the screen begins observing, restarts when the shown
         * plan changes, and is cancelled when observation stops — so nothing polls in the background, and a unit
         * test that never collects [collab] never starts it. All degrade quietly on an older backend (a 404 stops
         * presence; no votes → no pills).
         */
        private fun observeCollabLifecycle() {
            viewModelScope.launch {
                combine(
                    collabState.subscriptionCount.map { it > 0 }.distinctUntilChanged(),
                    planId,
                ) { observed, id -> if (observed) id else null }
                    .distinctUntilChanged()
                    .collectLatest { id -> if (id != null) runCollab(id) }
            }
        }

        private suspend fun runCollab(id: Long) =
            coroutineScope {
                launch { heartbeat(id) }
                launch { collectEvents(id) }
                launch { loadVotes(id) }
            }

        private suspend fun heartbeat(id: Long) {
            while (currentCoroutineContext().isActive) {
                when (val r = plans.presence(id, editing = false)) {
                    is AppResult.Success -> collabState.update { it.copy(viewers = r.value) }
                    is AppResult.Failure -> if (r.error is AppError.NotFound) return // older backend: stop pinging
                }
                delay(PRESENCE_INTERVAL_MS)
            }
        }

        private suspend fun collectEvents(id: Long) {
            plans.planEvents(id).collect { event ->
                when (event) {
                    is PlanLiveEvent.Hello -> collabState.update { it.copy(viewers = event.viewers) }
                    is PlanLiveEvent.Presence -> collabState.update { it.copy(viewers = event.viewers) }
                    is PlanLiveEvent.PlanUpdated -> collabState.update { it.copy(updatedBy = event.by ?: it.updatedBy) }
                    is PlanLiveEvent.VotesUpdated -> loadVotes(id)
                    PlanLiveEvent.Unknown -> Unit
                }
            }
        }

        private suspend fun loadVotes(id: Long) {
            val r = plans.votes(id)
            if (r is AppResult.Success) collabState.update { it.copy(votes = r.value, votingAvailable = true) }
        }

        /** Pull the server's latest after a remote save (re-fetch clears the banner). */
        fun pullRemoteUpdate() {
            collabState.update { it.copy(updatedBy = null) }
            fetch()
        }

        /**
         * Cast (+1 up / -1 down) or clear a vote on an item. Optimistic: the tally updates at once and reverts if
         * the server rejects it. Clicking the side you already chose clears your vote.
         */
        fun castVote(itemKind: String, itemKey: String, label: String, desired: Int) {
            if (!collabState.value.votingAvailable) return
            val before = collabState.value.votes
            val mine = before.mine[voteKey(itemKind, itemKey)] ?: 0
            val next = if (mine == desired) 0 else desired
            collabState.update { it.copy(votes = applyVote(before, itemKind, itemKey, label, mine, next)) }
            val id = planId.value ?: return
            viewModelScope.launch {
                when (val r = plans.setVote(id, itemKind, itemKey, next, label)) {
                    is AppResult.Success -> collabState.update { it.copy(votes = r.value) }
                    is AppResult.Failure -> collabState.update { it.copy(votes = before) } // revert
                }
            }
        }

        companion object {
            /** Type-safe navigation stores `PlanDetailRoute.planId` under its property name. */
            const val PLAN_ID_ARG = "planId"
            private const val STOP_TIMEOUT_MS = 5_000L
            private const val PRESENCE_INTERVAL_MS = 20_000L

            /** Optimistically move an item's tally from the caller's [from] vote to [to] (both in -1,0,1). */
            internal fun applyVote(votes: PlanVotes, kind: String, key: String, label: String, from: Int, to: Int): PlanVotes {
                val k = voteKey(kind, key)
                val current = votes.talliesByKey[k] ?: VoteTally(itemKind = kind, itemKey = key, label = label)
                val up = current.up - (if (from > 0) 1 else 0) + (if (to > 0) 1 else 0)
                val down = current.down - (if (from < 0) 1 else 0) + (if (to < 0) 1 else 0)
                val updated = current.copy(label = current.label.ifBlank { label }, up = up, down = down, score = up - down)
                val tallies = votes.tallies.filterNot { it.key == k } + updated
                val mine = votes.mine.toMutableMap().apply { if (to == 0) remove(k) else put(k, to) }
                return votes.copy(tallies = tallies, mine = mine)
            }

            /**
             * Public link of a shared plan: the web app's `/share/{token}` page (`AppBuildInfo.webBaseUrl`),
             * never the API server. Without a known web address the app link is shared instead.
             */
            fun shareLink(webBaseUrl: String, token: String): ShareLink =
                webBaseUrl.trim().trimEnd('/').takeIf { it.startsWith("https://") || it.startsWith("http://") }
                    ?.let { ShareLink("$it/share/$token", appOnly = false) }
                    ?: ShareLink(DeepLinks.SHARE_PATTERN.replace("{token}", token), appOnly = true)
        }
    }

/** A share URL; [appOnly] = `travelplanner://` link that opens only in the app. */
internal data class ShareLink(val url: String, val appOnly: Boolean)
