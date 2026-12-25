package io.github.rupakc.travelplanner.feature.chat.ui

import android.app.Application
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.rupakc.travelplanner.core.designsystem.theme.TravelTheme
import io.github.rupakc.travelplanner.core.model.chat.ChipKind
import io.github.rupakc.travelplanner.core.model.chat.CopilotChip
import io.github.rupakc.travelplanner.core.model.settings.ThemeMode
import io.github.rupakc.travelplanner.feature.chat.CoPilotEvent
import io.github.rupakc.travelplanner.feature.chat.CoPilotQuickActions
import io.github.rupakc.travelplanner.feature.chat.CoPilotUiState
import io.github.rupakc.travelplanner.feature.chat.ReplyAnnouncement
import io.github.rupakc.travelplanner.feature.chat.model.ChatTurn
import io.github.rupakc.travelplanner.feature.chat.model.TurnError
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(application = Application::class)
class CoPilotScreenTest {
    @get:Rule val compose = createComposeRule()

    private val events = mutableListOf<CoPilotEvent>()
    private var closed = false

    private fun show(state: CoPilotUiState, theme: ThemeMode = ThemeMode.LIGHT) {
        compose.setContent {
            TravelTheme(themeMode = theme) {
                CoPilotScreen(state = state, onEvent = { events += it }, onOpenLink = {}, onClose = { closed = true })
            }
        }
    }

    private val quick =
        listOf(
            "Make my itinerary less packed" to CoPilotQuickActions.LIGHTER,
            "What should I do if it rains?" to CoPilotQuickActions.RAIN,
            "What local food should I try?" to CoPilotQuickActions.FOOD,
            "Any hidden gems locals love?" to CoPilotQuickActions.HIDDEN,
        )

    @Test
    fun `empty shows the intro and the four quick actions that send their key`() {
        show(CoPilotUiState())
        compose.onNodeWithText("Trip co-pilot").assertExists()
        compose.onNodeWithText("Ask anything about this trip, or start with one of these:").assertExists()
        quick.forEach { (label, key) ->
            compose.onNodeWithText(label).assertIsEnabled().performClick()
            assertEquals(CoPilotEvent.QuickAction(key), events.last())
        }
        assertEquals(4, events.size)
    }

    @Test
    fun `the send button is at least 48 dp, starts disabled and sends the typed text`() {
        show(CoPilotUiState())
        compose.onNodeWithContentDescription("Send").assertIsNotEnabled().assertWidthIsAtLeast(48.dp).assertHeightIsAtLeast(48.dp)
        compose.onNodeWithTag(CoPilotTags.INPUT).performTextInput("Is it rainy in April?")
        compose.onNodeWithContentDescription("Send").assertIsEnabled().performClick()
        assertEquals(CoPilotEvent.Send("Is it rainy in April?"), events.single())
    }

    @Test
    fun `while streaming the stop button replaces send`() {
        show(
            CoPilotUiState(
                messages = listOf(ChatTurn(1, "user", "hi"), ChatTurn(2, "assistant", "Try the", streaming = true)),
                streaming = true,
            ),
        )
        compose.onNodeWithContentDescription("Send").assertDoesNotExist()
        compose.onNodeWithContentDescription("Stop").performClick()
        assertEquals(CoPilotEvent.Stop, events.single())
    }

    @Test
    fun `the transcript shows both sides and an error bubble shows the backend text as sent`() {
        show(
            CoPilotUiState(
                messages =
                    listOf(
                        ChatTurn(1, "user", "Any hidden gems?"),
                        ChatTurn(2, "assistant", error = TurnError.REQUEST, errorDetail = "Too many requests, try again in 5 minutes."),
                    ),
            ),
        )
        compose.onNodeWithText("Any hidden gems?").assertExists()
        compose.onNodeWithText("Too many requests, try again in 5 minutes.").assertExists()
        compose.onNodeWithText("Ask anything about this trip, or start with one of these:").assertDoesNotExist()
    }

    @Test
    fun `a client-side failure shows our own copy`() {
        show(CoPilotUiState(messages = listOf(ChatTurn(1, "user", "hi"), ChatTurn(2, "assistant", error = TurnError.REQUEST))))
        compose.onNodeWithText("Sorry, something went wrong. Please try again.").assertExists()
    }

    @Test
    fun `a finished reply is announced in a polite live region`() {
        show(
            CoPilotUiState(
                messages = listOf(ChatTurn(1, "user", "Rain?"), ChatTurn(2, "assistant", "Visit a museum.")),
                announcement = ReplyAnnouncement.Text(1, "Visit a museum."),
            ),
        )
        compose.onNodeWithTag(ChatTags.ANNOUNCER)
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.LiveRegion, LiveRegionMode.Polite))
            .assert(hasContentDescription("Assistant: Visit a museum."))
    }

    @Test
    fun `a question chip sends its prompt and a read-only action chip runs at once (Co-pilot v2)`() {
        val question = CopilotChip("q1", ChipKind.QUESTION, "Best time?", prompt = "When is the best time to visit?")
        val readOnly =
            CopilotChip(
                "a1",
                ChipKind.ACTION,
                "Explain hotels",
                tool = "explain_section",
                args = kotlinx.serialization.json.buildJsonObject { put("section", kotlinx.serialization.json.JsonPrimitive("hotels")) },
            )
        show(
            CoPilotUiState(
                messages = listOf(ChatTurn(1, "user", "hi"), ChatTurn(2, "assistant", "Tokyo is lovely.", chips = listOf(question, readOnly))),
            ),
        )
        compose.onNodeWithText("Best time?").performClick()
        assertEquals(CoPilotEvent.AskChip("When is the best time to visit?"), events.last())
        compose.onNodeWithText("Explain hotels").performClick()
        val run = events.last() as CoPilotEvent.RunAction
        assertEquals("explain_section", run.action.tool)
        assertEquals(null, run.action.confirmToken)
    }

    @Test
    fun `a confirm action chip is a two-step; Confirm sends the action with its token (Co-pilot v2)`() {
        val action =
            CopilotChip(
                "a2",
                ChipKind.ACTION,
                "Add flight",
                tool = "add_to_plan",
                args = kotlinx.serialization.json.buildJsonObject { put("ref", kotlinx.serialization.json.JsonPrimitive("F1")) },
                confirm = true,
                confirmText = "Add ANA 7h non-stop to your plan?",
                confirmToken = "tok-123",
            )
        show(CoPilotUiState(messages = listOf(ChatTurn(1, "user", "cheapest?"), ChatTurn(2, "assistant", "ANA is cheapest.", chips = listOf(action)))))
        // Step one: nothing runs yet, the confirm copy is not shown.
        compose.onNodeWithText("Add ANA 7h non-stop to your plan?").assertDoesNotExist()
        compose.onNodeWithText("Add flight").performClick()
        assertTrue(events.none { it is CoPilotEvent.RunAction })
        // Step two: the server's confirm copy and the Confirm / Cancel pair.
        compose.onNodeWithText("Add ANA 7h non-stop to your plan?").assertExists()
        compose.onNodeWithText("Confirm").performClick()
        val run = events.last() as CoPilotEvent.RunAction
        assertEquals("add_to_plan", run.action.tool)
        assertEquals("tok-123", run.action.confirmToken)
    }

    @Test
    fun `Cancel backs out of a confirm without running the action (Co-pilot v2)`() {
        val action =
            CopilotChip(
                "a2",
                ChipKind.ACTION,
                "Add flight",
                tool = "add_to_plan",
                args = kotlinx.serialization.json.buildJsonObject { put("ref", kotlinx.serialization.json.JsonPrimitive("F1")) },
                confirm = true,
                confirmText = "Add the flight to your plan?",
                confirmToken = "tok-123",
            )
        show(CoPilotUiState(messages = listOf(ChatTurn(1, "user", "x"), ChatTurn(2, "assistant", "ok", chips = listOf(action)))))
        compose.onNodeWithText("Add flight").performClick()
        compose.onNodeWithText("Cancel").performClick()
        assertTrue(events.none { it is CoPilotEvent.RunAction })
        compose.onNodeWithText("Add flight").assertExists()
    }

    @Test
    fun `open in full chat and close are reachable`() {
        show(CoPilotUiState(), theme = ThemeMode.DARK)
        compose.onNodeWithText("Open in full chat").performClick()
        assertEquals(CoPilotEvent.OpenFullChat, events.single())
        compose.onNodeWithContentDescription("Close co-pilot").performClick()
        assertTrue(closed)
    }
}
