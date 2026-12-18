package io.github.rupakc.travelplanner.smoke

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import io.github.rupakc.travelplanner.core.designsystem.theme.TravelTheme
import io.github.rupakc.travelplanner.core.model.settings.ThemeMode
import io.github.rupakc.travelplanner.core.testing.TestAppDispatchers
import io.github.rupakc.travelplanner.core.testing.fake.FakeChatRepository
import io.github.rupakc.travelplanner.core.testing.fake.FakeCurrentPlanStore
import io.github.rupakc.travelplanner.core.testing.fake.FakeSearchRepository
import io.github.rupakc.travelplanner.core.testing.fake.FakeTelemetry
import io.github.rupakc.travelplanner.e2e.Screenshots
import io.github.rupakc.travelplanner.feature.chat.CoPilotPrompts
import io.github.rupakc.travelplanner.feature.chat.CoPilotViewModel
import io.github.rupakc.travelplanner.feature.chat.R as ChatR
import io.github.rupakc.travelplanner.feature.chat.ui.CoPilotPanel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * On-device smoke test for the docked Trip co-pilot (Phase 3). Renders the real [CoPilotPanel] — the compact
 * header (title + Close) over the shared chat content — bound to a [CoPilotViewModel] built from fakes, so it needs
 * no backend and no Hilt and runs under a plain `connectedLocalDebugAndroidTest` (not an `@E2eTest`). The seed is
 * null, so nothing streams; this verifies the panel chrome composes and lays out on a device, with a screenshot.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(AndroidJUnit4::class)
class CoPilotPanelSmokeTest {
    @get:Rule
    val compose = createComposeRule()

    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    private fun viewModel() =
        CoPilotViewModel(
            FakeChatRepository(),
            FakeSearchRepository(),
            FakeCurrentPlanStore(),
            object : CoPilotPrompts {
                override fun forKey(key: String): String = "prompt:$key"
            },
            TestAppDispatchers(UnconfinedTestDispatcher()),
            FakeTelemetry(),
        )

    @Test
    fun panelChrome_rendersOnDevice() {
        compose.setContent {
            TravelTheme(themeMode = ThemeMode.LIGHT) {
                CoPilotPanel(
                    seed = null,
                    seedNonce = 0,
                    onOpenFullChat = {},
                    onClose = {},
                    viewModel = viewModel(),
                )
            }
        }
        compose.waitForIdle()
        compose.onNodeWithText(context.getString(ChatR.string.copilot_title)).assertIsDisplayed()
        compose.onNodeWithContentDescription(context.getString(ChatR.string.copilot_close)).assertIsDisplayed()
        Screenshots.capture("copilot_panel")
    }
}
