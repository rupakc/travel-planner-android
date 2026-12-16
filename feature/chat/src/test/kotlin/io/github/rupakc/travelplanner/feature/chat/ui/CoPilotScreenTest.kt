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
    fun `open in full chat and close are reachable`() {
        show(CoPilotUiState(), theme = ThemeMode.DARK)
        compose.onNodeWithText("Open in full chat").performClick()
        assertEquals(CoPilotEvent.OpenFullChat, events.single())
        compose.onNodeWithContentDescription("Close co-pilot").performClick()
        assertTrue(closed)
    }
}
