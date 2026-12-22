package io.github.rupakc.travelplanner.navigation

import android.app.Application
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.rupakc.travelplanner.core.designsystem.component.TpButton
import io.github.rupakc.travelplanner.core.designsystem.theme.TravelTheme
import io.github.rupakc.travelplanner.core.model.settings.ThemeMode
import io.github.rupakc.travelplanner.core.ui.itinerary.CoPilotPanel
import io.github.rupakc.travelplanner.core.ui.itinerary.LocalCoPilotAsker
import io.github.rupakc.travelplanner.core.ui.itinerary.LocalCoPilotOpen
import io.github.rupakc.travelplanner.core.ui.itinerary.LocalCoPilotPanel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** The app-wide docked co-pilot: opened by the global launcher or an itinerary asker, dismissed by the panel; no feature:chat involved. */
@RunWith(AndroidJUnit4::class)
@Config(application = Application::class, qualifiers = "w411dp-h891dp")
class CoPilotHostTest {
    @get:Rule val compose = createComposeRule()

    private val seeds = mutableListOf<Pair<String?, Int>>()
    private var fullChat = 0

    private val fakePanel: CoPilotPanel = { seed, nonce, _, onFull, onClose, _ ->
        seeds += seed to nonce
        Column {
            Text("PANEL-MARKER")
            TpButton(text = "FULL", onClick = onFull, tid = "test.full")
            TpButton(text = "CLOSE", onClick = onClose, tid = "test.close")
        }
    }

    private fun show(available: Boolean = true) {
        compose.setContent {
            TravelTheme(themeMode = ThemeMode.LIGHT) {
                CompositionLocalProvider(LocalCoPilotPanel provides fakePanel) {
                    CoPilotHost(available = available, onOpenFullChat = { fullChat++ }) {
                        val open = LocalCoPilotOpen.current
                        val asker = LocalCoPilotAsker.current
                        Column {
                            TpButton(text = "OPEN", onClick = { open?.invoke() }, tid = "test.open")
                            TpButton(text = "ASK", onClick = { asker?.ask("Swap the museum", "itinerary_qa") }, tid = "test.ask")
                        }
                    }
                }
            }
        }
    }

    @Test
    fun `the open action shows the panel with no seed`() {
        show()
        compose.onNodeWithText("PANEL-MARKER").assertDoesNotExist()
        compose.onNodeWithText("OPEN").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("PANEL-MARKER").assertExists()
        assertNull(seeds.last().first)
    }

    @Test
    fun `an itinerary ask opens it with the prompt and a fresh nonce`() {
        show()
        compose.onNodeWithText("OPEN").performClick()
        compose.waitForIdle()
        val first = seeds.last().second
        compose.onNodeWithText("CLOSE").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("PANEL-MARKER").assertDoesNotExist()
        compose.onNodeWithText("ASK").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("PANEL-MARKER").assertExists()
        assertEquals("Swap the museum", seeds.last().first)
        assertEquals(first + 1, seeds.last().second)
    }

    @Test
    fun `open in full chat closes the sheet and leaves`() {
        show()
        compose.onNodeWithText("OPEN").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("FULL").performClick()
        compose.waitForIdle()
        assertEquals(1, fullChat)
        compose.onNodeWithText("PANEL-MARKER").assertDoesNotExist()
    }

    @Test
    fun `without the flag there is no opener, no asker and nothing opens`() {
        show(available = false)
        compose.onNodeWithText("OPEN").performClick()
        compose.onNodeWithText("PANEL-MARKER").assertDoesNotExist()
    }
}
