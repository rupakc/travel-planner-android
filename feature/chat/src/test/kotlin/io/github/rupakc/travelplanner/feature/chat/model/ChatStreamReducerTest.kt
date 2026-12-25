package io.github.rupakc.travelplanner.feature.chat.model

import io.github.rupakc.travelplanner.core.common.AppError
import io.github.rupakc.travelplanner.core.model.chat.ChipKind
import io.github.rupakc.travelplanner.core.model.chat.CopilotChip
import io.github.rupakc.travelplanner.core.model.json.TravelJson
import io.github.rupakc.travelplanner.core.model.section.DataSource
import io.github.rupakc.travelplanner.core.model.section.HotelsData
import io.github.rupakc.travelplanner.core.model.section.SectionDecoder
import io.github.rupakc.travelplanner.core.model.section.SectionId
import io.github.rupakc.travelplanner.core.model.stream.ChatEvent
import io.github.rupakc.travelplanner.core.testing.Fixtures
import kotlinx.serialization.json.JsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ChatStreamReducerTest {
    private fun fold(events: List<ChatEvent>): StreamState = events.fold(ChatStreamReducer.start(), ChatStreamReducer::reduce)

    @Test
    fun `qa stream appends deltas, keeps chips and ends on done`() {
        val state = fold(Fixtures.chatEvents(Fixtures.CHAT_QA))
        val turn = state.turn
        assertEquals("US citizens can visit **Thailand** visa-free for up to 60 days.", turn.content)
        assertEquals(listOf("Plan a week in Bangkok", "Best time to visit?"), turn.suggestions)
        assertFalse(turn.streaming)
        assertNull(turn.error)
        assertEquals("Thailand", (turn.sessionContext?.get("destination") as? kotlinx.serialization.json.JsonPrimitive)?.content)
    }

    @Test
    fun `planning stream ends on planning_done with trip map and itinerary`() {
        val state = fold(Fixtures.chatEvents(Fixtures.CHAT_PLANNING))
        val turn = state.turn
        assertFalse(turn.streaming)
        assertTrue(turn.planningDone)
        assertEquals("Tokyo", turn.tripMap?.cities?.single()?.city)
        assertEquals(1, turn.itinerary?.days?.size)
        assertFalse(turn.itineraryGenerating)
        assertEquals(listOf("Add a day trip to Nikko"), turn.suggestions)
        assertTrue(turn.content.startsWith("Heads up"))
        assertNull(turn.error)
    }

    @Test
    fun `fallback stream keeps sections, import link and error flag`() {
        val state = fold(Fixtures.chatEvents(Fixtures.CHAT_FALLBACK))
        val turn = state.turn
        assertTrue(state.planActionsReceived)
        assertEquals(listOf("hotels", "mystery"), turn.sectionOrder)
        assertTrue(turn.sections["hotels"]?.data is HotelsData)
        assertEquals(ChatSectionStatus.DONE, turn.sections["hotels"]?.status)
        assertTrue(turn.pendingAgents.isEmpty())
        assertEquals("https://example.com/trip", turn.importLink)
        assertEquals("Legacy text", turn.content)
        assertEquals(TurnError.STREAM, turn.error)
        assertFalse(turn.streaming)
    }

    @Test
    fun `an AI error does not replace good section data`() {
        val good = section("""{"results":[{"name":"Park Hyatt Tokyo"}]}""", DataSource.STATIC)
        val bad = section("""{"error":"timed out"}""", DataSource.AI)
        val turn = fold(listOf(good, bad)).turn
        assertEquals("Park Hyatt Tokyo", (turn.sections["hotels"]?.data as HotelsData).results.single().name)
        assertEquals(ChatSectionStatus.DONE, turn.sections["hotels"]?.status)
        val staticOnly = fold(listOf(good)).turn
        assertEquals(ChatSectionStatus.ENHANCING, staticOnly.sections["hotels"]?.status)
    }

    @Test
    fun `agent status adds a pending agent until its section arrives`() {
        val loading = fold(listOf(ChatEvent.AgentStatus("hotels", "loading"))).turn
        assertEquals(listOf("hotels"), loading.pendingAgents)
        assertTrue(loading.planning)
    }

    @Test
    fun `done turns trailing dash questions into chips`() {
        val turn = fold(listOf(ChatEvent.Delta("Lisbon is great.\n— Want a plan?\n— Which month?"), ChatEvent.Done)).turn
        assertEquals("Lisbon is great.", turn.content)
        assertEquals(listOf("Want a plan?", "Which month?"), turn.suggestions)
    }

    @Test
    fun `empty done is an EMPTY error, a plan action alone is not`() {
        assertEquals(TurnError.EMPTY, fold(listOf(ChatEvent.Done)).turn.error)
        val action = ChatEvent.PlanAction(null, "all", null)
        assertNull(fold(listOf(action, ChatEvent.Done)).turn.error)
    }

    @Test
    fun `stream end without terminal event still finishes`() {
        val state = ChatStreamReducer.finish(fold(listOf(ChatEvent.Delta("partial"))))
        assertFalse(state.turn.streaming)
        assertNull(state.turn.error)
    }

    @Test
    fun `request failure keeps the backend detail`() {
        val state = ChatStreamReducer.fail(ChatStreamReducer.start(), AppError.RateLimited("Too many requests — please wait 30 seconds and try again.", 30))
        assertEquals(TurnError.REQUEST, state.turn.error)
        assertEquals("Too many requests — please wait 30 seconds and try again.", state.turn.errorDetail)
    }

    @Test
    fun `stop keeps content and marks stopped`() {
        val state = ChatStreamReducer.stop(fold(listOf(ChatEvent.Delta("Half an ans"))))
        assertTrue(state.turn.stopped)
        assertFalse(state.turn.streaming)
        assertEquals("Half an ans", state.turn.content)
    }

    @Test
    fun `non-http import links are ignored`() {
        assertNull(fold(listOf(ChatEvent.ImportLink("javascript:alert(1)", null))).turn.importLink)
    }

    @Test
    fun `a read-only tool runs then clears, keeping its ok summary`() {
        val args = TravelJson.parseToJsonElement("""{"section":"hotels"}""") as JsonObject
        val mid = fold(listOf(ChatEvent.ToolProposed("t1", "explain_section", args, sideEffect = false)))
        assertTrue(mid.turn.toolRunning)
        val done =
            fold(
                listOf(
                    ChatEvent.ToolProposed("t1", "explain_section", args, sideEffect = false),
                    ChatEvent.ToolResult("t1", "explain_section", ok = true, data = null, summary = "6 hotels loaded"),
                    ChatEvent.Delta("Here are the hotels."),
                    ChatEvent.Done,
                ),
            ).turn
        assertFalse(done.toolRunning)
        assertEquals(listOf("6 hotels loaded"), done.toolSummaries)
        assertNull(done.error)
    }

    @Test
    fun `a failed tool result keeps no summary`() {
        val turn =
            fold(
                listOf(
                    ChatEvent.ToolProposed("t1", "save_plan", JsonObject(emptyMap()), sideEffect = true),
                    ChatEvent.ToolResult("t1", "save_plan", ok = false, data = null, summary = "couldn't save"),
                    ChatEvent.Done,
                ),
            ).turn
        assertTrue(turn.toolSummaries.isEmpty())
        assertFalse(turn.toolRunning)
    }

    @Test
    fun `a side-effect propose pairs the chip with its confirm token`() {
        val args = TravelJson.parseToJsonElement("""{"ref":"F1"}""") as JsonObject
        val chip = CopilotChip(id = "c1", kind = ChipKind.ACTION, label = "Add cheapest flight", tool = "add_to_plan", args = args, confirm = true)
        val turn =
            fold(
                listOf(
                    ChatEvent.ToolProposed("t1", "add_to_plan", args, sideEffect = true),
                    ChatEvent.ConfirmRequired("t1", "add_to_plan", args, "Add flight", "Add **ANA** to your plan?", "tok-123", 600),
                    ChatEvent.Delta("Want me to add it? Tap confirm."),
                    ChatEvent.Chips(listOf(chip)),
                    ChatEvent.Done,
                ),
            ).turn
        assertFalse(turn.toolRunning)
        assertEquals(1, turn.confirms.size)
        val out = turn.chips.single()
        assertEquals("tok-123", out.confirmToken)
        assertEquals("Add **ANA** to your plan?", out.confirmText)
        assertEquals("add_to_plan", out.toAction()?.tool)
    }

    @Test
    fun `typed chips are kept and a question chip's action is null`() {
        val q = CopilotChip(id = "q1", kind = ChipKind.QUESTION, label = "Best time to visit?", prompt = "When is the best time to visit Tokyo?")
        val turn = fold(listOf(ChatEvent.Delta("Tokyo is lovely."), ChatEvent.Chips(listOf(q)), ChatEvent.Done)).turn
        assertEquals(listOf("q1"), turn.chips.map { it.id })
        assertNull(turn.chips.single().toAction())
        assertEquals("When is the best time to visit Tokyo?", turn.chips.single().questionPrompt)
    }

    @Test
    fun `an inline confirm token on a chip survives a turn with no confirm_required (action_chips path)`() {
        // add_best_value_package executed: tool_result (+plan_action) → delta → chips → done, where the "Undo" chip
        // carries its own confirm_token (no confirm_required is emitted). The reducer must not drop or null it.
        val args = TravelJson.parseToJsonElement("""{"field":"all"}""") as JsonObject
        val undo =
            CopilotChip(
                id = "undo",
                kind = ChipKind.ACTION,
                label = "Undo",
                tool = "remove_from_plan",
                args = args,
                confirm = true,
                confirmText = "Undo the best-value package?",
                confirmToken = "tok-inline",
            )
        val turn =
            fold(
                listOf(
                    ChatEvent.ToolResult("t1", "add_best_value_package", ok = true, data = null, summary = "Added 5 items"),
                    ChatEvent.PlanAction(null, "all", null),
                    ChatEvent.Delta("Added the best-value package."),
                    ChatEvent.Chips(listOf(undo)),
                    ChatEvent.Done,
                ),
            ).turn
        val chip = turn.chips.single()
        assertEquals("tok-inline", chip.confirmToken)
        assertEquals("tok-inline", chip.toAction()?.confirmToken)
        assertTrue(turn.confirms.isEmpty())
    }

    @Test
    fun `a confirm_required with no chips still yields a confirm chip at finish`() {
        val args = TravelJson.parseToJsonElement("""{"name":"My Trip"}""") as JsonObject
        val turn =
            fold(
                listOf(
                    ChatEvent.ToolProposed("t1", "save_plan", args, sideEffect = true),
                    ChatEvent.ConfirmRequired("t1", "save_plan", args, "Save plan", "Save this plan?", "tok-9", 600),
                    ChatEvent.Delta("Want me to save it?"),
                    ChatEvent.Done,
                ),
            ).turn
        val chip = turn.chips.single()
        assertEquals(ChipKind.ACTION, chip.kind)
        assertEquals("save_plan", chip.tool)
        assertEquals("tok-9", chip.confirmToken)
    }

    private fun section(json: String, source: DataSource): ChatEvent.SectionResult {
        val raw = TravelJson.parseToJsonElement(json) as JsonObject
        return ChatEvent.SectionResult("hotels", SectionId.HOTELS, source, SectionDecoder.decode(SectionId.HOTELS, raw), raw)
    }
}
