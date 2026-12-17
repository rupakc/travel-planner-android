package io.github.rupakc.travelplanner.feature.chat.ui

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.rupakc.travelplanner.core.designsystem.theme.TravelTheme
import io.github.rupakc.travelplanner.core.model.settings.ThemeMode
import io.github.rupakc.travelplanner.core.model.stream.ChatEvent
import io.github.rupakc.travelplanner.core.testing.MainDispatcherRule
import io.github.rupakc.travelplanner.core.testing.TestAppDispatchers
import io.github.rupakc.travelplanner.core.testing.fake.FakeChatRepository
import io.github.rupakc.travelplanner.core.testing.fake.FakeCurrentPlanStore
import io.github.rupakc.travelplanner.core.testing.fake.FakePlansRepository
import io.github.rupakc.travelplanner.core.testing.fake.FakeSearchRepository
import io.github.rupakc.travelplanner.core.testing.fake.FakeTelemetry
import io.github.rupakc.travelplanner.feature.chat.CoPilotPrompts
import io.github.rupakc.travelplanner.feature.chat.CoPilotViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(AndroidJUnit4::class)
@Config(application = Application::class)
class CoPilotPanelTest {
    @get:Rule(order = 0)
    val main = MainDispatcherRule(UnconfinedTestDispatcher())

    @get:Rule(order = 1)
    val compose = createComposeRule()

    private val repo = FakeChatRepository(replies = listOf(ChatEvent.Delta("Try the museums."), ChatEvent.Done))
    private val telemetry = FakeTelemetry()
    private val prompts =
        object : CoPilotPrompts {
            override fun forKey(key: String): String? = null
        }
    private val viewModel =
        CoPilotViewModel(repo, FakeSearchRepository(), FakeCurrentPlanStore(FakePlansRepository()), prompts, TestAppDispatchers(main.testDispatcher), telemetry)

    private var nonce by mutableIntStateOf(0)
    private var closed = 0
    private var fullChat = 0

    private fun show(seed: String?) {
        compose.setContent {
            TravelTheme(themeMode = ThemeMode.LIGHT) {
                CoPilotPanel(
                    seed = seed,
                    seedNonce = nonce,
                    onOpenFullChat = { fullChat++ },
                    onClose = { closed++ },
                    viewModel = viewModel,
                )
            }
        }
    }

    @Test
    fun `shows the title, a 48 dp Close and the full chat link, and records the screen view`() {
        show(seed = null)
        compose.onNodeWithText("Trip co-pilot").assertExists()
        compose.onNodeWithContentDescription("Close co-pilot").assertWidthIsAtLeast(48.dp).assertHeightIsAtLeast(48.dp).performClick()
        assertEquals(1, closed)
        compose.onNodeWithText("Open in full chat").performClick()
        assertEquals(1, fullChat)
        assertEquals(listOf("/results/copilot"), telemetry.screens)
        assertEquals(0, repo.sent.size)
    }

    @Test
    fun `a new seed nonce sends the seed once`() {
        show(seed = "Swap the museum")
        assertEquals(1, repo.sent.size)
        nonce++
        compose.waitForIdle()
        assertEquals(2, repo.sent.size)
        compose.waitForIdle()
        assertEquals(2, repo.sent.size)
        assertEquals("Swap the museum", repo.sent.last().messages.last().content)
    }
}
