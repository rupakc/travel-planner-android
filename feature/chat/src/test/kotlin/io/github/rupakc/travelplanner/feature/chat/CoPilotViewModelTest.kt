package io.github.rupakc.travelplanner.feature.chat

import app.cash.turbine.ReceiveTurbine
import app.cash.turbine.test
import io.github.rupakc.travelplanner.core.common.AppError
import io.github.rupakc.travelplanner.core.data.repository.ChatRepository
import io.github.rupakc.travelplanner.core.model.chat.ChatMessage
import io.github.rupakc.travelplanner.core.model.chat.ChatRequest
import io.github.rupakc.travelplanner.core.model.chat.CopilotAction
import io.github.rupakc.travelplanner.core.model.chat.PageContext
import io.github.rupakc.travelplanner.core.model.plan.PlanItem
import io.github.rupakc.travelplanner.core.model.search.TravelSearchRequest
import io.github.rupakc.travelplanner.core.model.section.Activity
import io.github.rupakc.travelplanner.core.model.stream.ChatEvent
import io.github.rupakc.travelplanner.core.model.stream.PlanActionType
import io.github.rupakc.travelplanner.core.testing.MainDispatcherRule
import io.github.rupakc.travelplanner.core.testing.TestAppDispatchers
import io.github.rupakc.travelplanner.core.testing.fake.FakeChatRepository
import io.github.rupakc.travelplanner.core.testing.fake.FakeCurrentPlanStore
import io.github.rupakc.travelplanner.core.testing.fake.FakePlansRepository
import io.github.rupakc.travelplanner.core.testing.fake.FakeSearchRepository
import io.github.rupakc.travelplanner.core.testing.fake.FakeTelemetry
import io.github.rupakc.travelplanner.feature.chat.model.TurnError
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class CoPilotViewModelTest {
    @get:Rule val main = MainDispatcherRule(UnconfinedTestDispatcher())

    private val repo = FakeChatRepository(replies = listOf(ChatEvent.Delta("Try the "), ChatEvent.Delta("museums."), ChatEvent.Done))
    private val search = FakeSearchRepository()
    private val store = FakeCurrentPlanStore(FakePlansRepository())
    private val request =
        TravelSearchRequest(
            origin = "NYC",
            destination = "Tokyo",
            departureDate = "2026-12-01",
            returnDate = "2026-12-08",
            nationality = "American",
            destinations = listOf("Tokyo", "Kyoto"),
        )
    private val prompts =
        object : CoPilotPrompts {
            override fun forKey(key: String): String? = if (key in CoPilotQuickActions.ALL) "prompt:$key" else null
        }

    private fun viewModel(chat: ChatRepository = repo) =
        CoPilotViewModel(chat, search, store, prompts, TestAppDispatchers(main.testDispatcher), FakeTelemetry())

    @Test
    fun `the request carries the current sections, My Plan selections and the trip context`() =
        runTest {
            search.start(request)
            store.toggle(PlanItem.ActivityItem(Activity(name = "Tea ceremony")))
            val vm = viewModel()
            vm.uiState.test {
                vm.onEvent(CoPilotEvent.Send("  What should I do if it rains?  "))
                expectMostRecentItemMatching { it.messages.size == 2 && !it.isStreaming }
                cancelAndIgnoreRemainingEvents()
            }
            val sent = repo.sent.single()
            assertTrue(search.current.value.sectionsJson().isNotEmpty())
            assertEquals(search.current.value.sectionsJson(), sent.searchResults)
            assertEquals(store.draft.value.selections, sent.selections)
            assertEquals(listOf(ChatMessage("user", "What should I do if it rains?")), sent.messages)
            assertEquals("Tokyo", (sent.sessionContext["destination"] as JsonPrimitive).content)
            assertEquals(JsonArray(listOf(JsonPrimitive("Tokyo"), JsonPrimitive("Kyoto"))), sent.sessionContext["destinations"])
            assertEquals("2026-12-01", (sent.sessionContext["departure_date"] as JsonPrimitive).content)
            assertEquals("2026-12-08", (sent.sessionContext["return_date"] as JsonPrimitive).content)
        }

    @Test
    fun `the request advertises v2 capabilities and the drawer page context (Co-pilot v2)`() =
        runTest {
            search.start(request)
            val vm = viewModel()
            vm.onEvent(CoPilotEvent.Send("hi"))
            val sent = repo.sent.single()
            val caps = sent.clientCapabilities
            assertTrue(caps != null && caps.tools && caps.confirm && caps.chipsV2)
            val page = sent.pageContext
            assertEquals(PageContext.ROUTE_RESULTS, page?.route)
            assertEquals(PageContext.SURFACE_DRAWER, page?.surface)
            assertEquals("Tokyo", page?.searchCriteria?.destination)
            assertEquals(listOf("Tokyo", "Kyoto"), page?.searchCriteria?.destinations)
            // The server digest names the trip the traveller is looking at (web parity).
            assertEquals("Tokyo", page?.trip?.title)
            assertNull(sent.action)
        }

    @Test
    fun `running an action chip re-posts with the action and no new user message (Co-pilot v2)`() =
        runTest {
            val action = CopilotAction("add_to_plan", buildJsonObject { put("ref", JsonPrimitive("F1")) }, confirmToken = "tok-1")
            val vm = viewModel()
            vm.uiState.test {
                vm.onEvent(CoPilotEvent.RunAction(action))
                expectMostRecentItemMatching { !it.isStreaming && it.messages.isNotEmpty() }
                cancelAndIgnoreRemainingEvents()
            }
            val sent = repo.sent.single()
            assertEquals(action, sent.action)
            assertTrue(sent.messages.isEmpty())
        }

    @Test
    fun `a confirmed action applies its plan mutation to the shared draft (Co-pilot v2)`() =
        runTest {
            repo.replies =
                listOf(
                    ChatEvent.PlanAction(PlanActionType.ADD, "activities", buildJsonObject { put("name", JsonPrimitive("Sumo")) }),
                    ChatEvent.ToolResult("t1", "add_to_plan", ok = true, data = null, summary = "Added Sumo"),
                    ChatEvent.Delta("Added it."),
                    ChatEvent.Done,
                )
            val action = CopilotAction("add_to_plan", buildJsonObject { put("name", JsonPrimitive("Sumo")) }, confirmToken = "tok")
            val vm = viewModel()
            vm.uiState.test {
                vm.onEvent(CoPilotEvent.RunAction(action))
                expectMostRecentItemMatching { !it.isStreaming && it.messages.isNotEmpty() }
                cancelAndIgnoreRemainingEvents()
            }
            assertTrue(store.draft.value.selections.count >= 1)
        }

    @Test
    fun `a seed prompt is sent once as the first question`() =
        runTest {
            val vm = viewModel()
            vm.seed("  Why is \"Tower\" scheduled where it is?  ")
            vm.seed("Why is \"Tower\" scheduled where it is?")
            vm.seed("another question")
            val sent = repo.sent.single()
            assertEquals(listOf(ChatMessage("user", "Why is \"Tower\" scheduled where it is?")), sent.messages)
        }

    @Test
    fun `a blank or missing seed sends nothing`() =
        runTest {
            val vm = viewModel()
            vm.seed(null)
            vm.seed("   ")
            assertTrue(repo.sent.isEmpty())
            // A later real seed still goes (the guard only closes on a sent prompt).
            vm.seed("Swap it")
            assertEquals(1, repo.sent.size)
        }

    @Test
    fun `without a search the sections and the context are empty`() =
        runTest {
            val vm = viewModel()
            vm.onEvent(CoPilotEvent.Send("hi"))
            val sent = repo.sent.single()
            assertTrue(sent.searchResults.isEmpty())
            assertTrue(sent.sessionContext.isEmpty())
        }

    @Test
    fun `an inline action carries its intent, a typed message does not (batch-5 #4)`() =
        runTest {
            val vm = viewModel()
            // Swap / Why-here pills seed with intent = "itinerary_qa".
            vm.ask("Why is \"Tower\" scheduled where it is in my itinerary?", "itinerary_qa")
            assertEquals("itinerary_qa", repo.sent.single().intent)
            // A plain typed message carries no intent.
            vm.onEvent(CoPilotEvent.Send("what about food?"))
            assertEquals(null, repo.sent.last().intent)
        }

    @Test
    fun `a quick action sends its localized prompt and an unknown key sends nothing`() =
        runTest {
            val vm = viewModel()
            vm.uiState.test {
                vm.onEvent(CoPilotEvent.QuickAction(CoPilotQuickActions.RAIN))
                val done = expectMostRecentItemMatching { it.messages.size == 2 && !it.isStreaming }
                assertEquals("prompt:rain", done.messages.first().content)
                vm.onEvent(CoPilotEvent.QuickAction("nope"))
                cancelAndIgnoreRemainingEvents()
            }
            assertEquals("prompt:rain", repo.sent.single().messages.single().content)
        }

    @Test
    fun `deltas accumulate into one reply and the next question carries the transcript`() =
        runTest {
            val vm = viewModel()
            vm.uiState.test {
                vm.onEvent(CoPilotEvent.Send("first"))
                val done = expectMostRecentItemMatching { it.messages.size == 2 && !it.isStreaming }
                assertEquals("Try the museums.", done.messages[1].content)
                assertTrue(done.announcement is ReplyAnnouncement.Text)
                vm.onEvent(CoPilotEvent.Send("second"))
                expectMostRecentItemMatching { it.messages.size == 4 && !it.isStreaming }
                cancelAndIgnoreRemainingEvents()
            }
            assertEquals(
                listOf(ChatMessage("user", "first"), ChatMessage("assistant", "Try the museums."), ChatMessage("user", "second")),
                repo.sent.last().messages,
            )
        }

    @Test
    fun `a failed request becomes an error turn that shows the backend detail and is not sent again`() =
        runTest {
            repo.failure = AppError.RateLimited("Too many requests, try again in 5 minutes.", retryAfterSeconds = 300)
            val vm = viewModel()
            vm.uiState.test {
                vm.onEvent(CoPilotEvent.Send("hello"))
                val done = expectMostRecentItemMatching { it.messages.size == 2 && !it.isStreaming }
                val reply = done.messages[1]
                assertEquals(TurnError.REQUEST, reply.error)
                assertEquals("Too many requests, try again in 5 minutes.", reply.errorDetail)
                assertTrue(done.announcement is ReplyAnnouncement.Failed)
                repo.failure = null
                vm.onEvent(CoPilotEvent.Send("again"))
                expectMostRecentItemMatching { it.messages.size == 4 && !it.isStreaming }
                cancelAndIgnoreRemainingEvents()
            }
            assertEquals(listOf(ChatMessage("user", "hello"), ChatMessage("user", "again")), repo.sent.last().messages)
        }

    @Test
    fun `stop cancels the stream and keeps the partial reply`() =
        runTest {
            val gate = CompletableDeferred<Unit>()
            val slow =
                object : ChatRepository by repo {
                    override fun send(request: ChatRequest): Flow<ChatEvent> =
                        flow {
                            emit(ChatEvent.Delta("Half an answer"))
                            gate.await()
                            emit(ChatEvent.Done)
                        }
                }
            val vm = viewModel(slow)
            vm.uiState.test {
                vm.onEvent(CoPilotEvent.Send("tell me more"))
                expectMostRecentItemMatching { it.isStreaming && it.messages.last().content == "Half an answer" }
                // One stream at a time: a second question while streaming is ignored.
                vm.onEvent(CoPilotEvent.Send("ignored"))
                vm.onEvent(CoPilotEvent.Stop)
                val stopped = expectMostRecentItemMatching { !it.isStreaming && it.messages.size == 2 }
                assertTrue(stopped.messages[1].stopped)
                assertEquals("Half an answer", stopped.messages[1].content)
                cancelAndIgnoreRemainingEvents()
            }
        }

    @Test
    fun `stop before any text drops the empty reply`() =
        runTest {
            val gate = CompletableDeferred<Unit>()
            val silent =
                object : ChatRepository by repo {
                    override fun send(request: ChatRequest): Flow<ChatEvent> = flow { gate.await() }
                }
            val vm = viewModel(silent)
            vm.uiState.test {
                vm.onEvent(CoPilotEvent.Send("hello"))
                expectMostRecentItemMatching { it.isStreaming }
                vm.onEvent(CoPilotEvent.Stop)
                val stopped = expectMostRecentItemMatching { !it.isStreaming }
                assertEquals(listOf("hello"), stopped.messages.map { it.content })
                cancelAndIgnoreRemainingEvents()
            }
        }

    @Test
    fun `no thread is created or stored`() =
        runTest {
            val vm = viewModel()
            vm.onEvent(CoPilotEvent.Send("hello"))
            assertTrue(repo.threads.first().isEmpty())
        }

    @Test
    fun `a plan action never changes My Plan`() =
        runTest {
            store.toggle(PlanItem.ActivityItem(Activity(name = "Tea ceremony")))
            val before = store.draft.value
            repo.replies =
                listOf(
                    ChatEvent.PlanAction(PlanActionType.ADD, "activities", buildJsonObject { put("name", JsonPrimitive("Sumo")) }),
                    ChatEvent.PlanAction(PlanActionType.CLEAR, "activities", null),
                    ChatEvent.Delta("Done."),
                    ChatEvent.Done,
                )
            val vm = viewModel()
            vm.uiState.test {
                vm.onEvent(CoPilotEvent.Send("clear my plan"))
                expectMostRecentItemMatching { it.messages.size == 2 && !it.isStreaming }
                cancelAndIgnoreRemainingEvents()
            }
            assertEquals(before, store.draft.value)
        }

    @Test
    fun `open full chat is a one-shot effect and the announcement is cleared once shown`() =
        runTest {
            val vm = viewModel()
            vm.effectFlow.test {
                vm.onEvent(CoPilotEvent.OpenFullChat)
                assertEquals(CoPilotEffect.OpenFullChat, awaitItem())
            }
            vm.uiState.test {
                vm.onEvent(CoPilotEvent.Send("hello"))
                val seq = expectMostRecentItemMatching { it.announcement != null }.announcement!!.seq
                vm.onEvent(CoPilotEvent.AnnouncementShown(seq))
                assertNull(expectMostRecentItemMatching { it.announcement == null }.announcement)
                cancelAndIgnoreRemainingEvents()
            }
        }
}

/** Awaits items until one matches (the state flow may emit intermediate states). */
private suspend fun ReceiveTurbine<CoPilotUiState>.expectMostRecentItemMatching(predicate: (CoPilotUiState) -> Boolean): CoPilotUiState {
    while (true) {
        val item = awaitItem()
        if (predicate(item)) return item
    }
}
