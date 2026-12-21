package io.github.rupakc.travelplanner.feature.results.sections.info

import android.app.Application
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.rupakc.travelplanner.core.designsystem.theme.TravelTheme
import io.github.rupakc.travelplanner.core.model.search.SelectedOptimization
import io.github.rupakc.travelplanner.core.model.section.MitigatedFinding
import io.github.rupakc.travelplanner.core.model.section.SectionId
import io.github.rupakc.travelplanner.core.model.section.StressFinding
import io.github.rupakc.travelplanner.core.model.section.StressTestData
import io.github.rupakc.travelplanner.core.model.settings.ThemeMode
import io.github.rupakc.travelplanner.feature.results.ReplanPatch
import io.github.rupakc.travelplanner.feature.results.sections.SectionActions
import io.github.rupakc.travelplanner.feature.results.sections.StressTestSectionContent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** #10 Trip Optimization: medium/low findings only, multi-select, "Re-plan with N selected", resolved list. */
@RunWith(AndroidJUnit4::class)
@Config(application = Application::class)
class TripOptimizationUiTest {
    @get:Rule val compose = createComposeRule()

    /** [FakeSectionActions] plus the re-plan members; records every patch. */
    private class ReplanActions(
        override val optimizationReplanEnabled: Boolean = true,
        private val base: FakeSectionActions = FakeSectionActions(),
    ) : SectionActions by base {
        val patches = mutableListOf<ReplanPatch>()

        override fun onReplan(patch: ReplanPatch) {
            patches += patch
        }
    }

    private fun show(dark: Boolean = false, content: @Composable () -> Unit) {
        compose.setContent { themed(dark, content) }
    }

    @Composable
    private fun themed(dark: Boolean = false, content: @Composable () -> Unit) {
        TravelTheme(themeMode = if (dark) ThemeMode.DARK else ThemeMode.LIGHT) {
            Column(Modifier.verticalScroll(rememberScrollState())) { content() }
        }
    }

    private val museums =
        StressFinding(
            severity = "medium",
            category = "pacing",
            dayNumber = 2,
            issue = "Day 2 stacks three museums with no break.",
            suggestion = "Move the Gulbenkian to Day 3 morning.",
            id = "pacing-museums-day-2",
            title = "Three museums back to back",
            detail = "Day 2 stacks three museums with no break.",
        )
    private val fado =
        StressFinding(severity = "low", category = null, id = "budget-fado", title = "Fado dinner above the daily average", detail = "€80 a head.")
    private val visa =
        StressFinding(
            severity = "high",
            category = "visa",
            id = "visa-deadline",
            title = "Visa may not arrive in time",
            suggestion = "Apply today.",
            unresolved = true,
        )

    private val loop =
        StressTestData(
            overall = "amber",
            summary = "Two small frictions left.",
            score = 78,
            findings = listOf(fado, museums, visa),
            mitigated = listOf(MitigatedFinding("timing-late-arrival-day-1", "Late arrival clashes with a 09:00 tour", "high", "Tour moved to Day 2 morning.")),
            iterations = 2,
        )

    private fun row(title: String) = compose.onNode(hasText(title) and isToggleable())

    @Test
    fun `with mitigated only medium and low findings show, unresolved highs flagged, fixes collapsed`() {
        show { StressTestSectionContent(loop, ReplanActions()) }
        compose.onNodeWithText("Medium-risk suggestions").assertExists()
        compose.onNodeWithText("Low-risk suggestions").assertExists()
        compose.onNodeWithText("Three museums back to back").assertExists()
        compose.onNodeWithText("💡 Move the Gulbenkian to Day 3 morning.").assertExists()
        // The only high left is the one the loop could not fix, flagged as such.
        compose.onNodeWithText("Still needs your attention").assertExists()
        compose.onNodeWithText("Couldn't fix automatically").assertExists()
        compose.onNodeWithText("✨ Your itinerary was revised and audited 2 times").assertExists()
        // The fixed high is not a finding: it is in the collapsed "Resolved automatically" list.
        compose.onNodeWithText("✅ Late arrival clashes with a 09:00 tour").assertDoesNotExist()
        compose.onNodeWithText("Resolved automatically (1)").performScrollTo().performClick()
        compose.onNodeWithText("✅ Late arrival clashes with a 09:00 tour").assertExists()
        compose.onNodeWithText("Tour moved to Day 2 morning.").assertExists()
    }

    @Test
    fun `selecting suggestions emits a replan patch with their id, title, suggestion and category`() {
        val actions = ReplanActions()
        show { StressTestSectionContent(loop, actions) }
        compose.onNodeWithText("Re-plan with 0 selected").performScrollTo().assertIsNotEnabled()
        row("Three museums back to back").performScrollTo().assertIsOff().performClick().assertIsOn()
        row("Fado dinner above the daily average").performScrollTo().performClick().assertIsOn()
        compose.onNodeWithText("2 suggestions selected").assertExists()
        compose.onNodeWithText("Re-plan with 2 selected").performScrollTo().assertIsEnabled().performClick()
        val sent = actions.patches.single()
        assertEquals(
            ReplanPatch(
                optimizations =
                    listOf(
                        SelectedOptimization("pacing-museums-day-2", "Three museums back to back", "Move the Gulbenkian to Day 3 morning.", "pacing"),
                        // No suggestion → the detail; no category → the severity.
                        SelectedOptimization("budget-fado", "Fado dinner above the daily average", "€80 a head.", "low"),
                    ),
            ),
            sent,
        )
    }

    @Test
    fun `unselecting back to zero disables the button again`() {
        val actions = ReplanActions()
        show(dark = true) { StressTestSectionContent(loop, actions) }
        row("Three museums back to back").performScrollTo().performClick()
        compose.onNodeWithText("Re-plan with 1 selected").performScrollTo().assertIsEnabled()
        row("Three museums back to back").performScrollTo().performClick().assertIsOff()
        compose.onNodeWithText("Re-plan with 0 selected").performScrollTo().assertIsNotEnabled().performClick()
        assertTrue(actions.patches.isEmpty())
    }

    @Test
    fun `select all and clear selection`() {
        val actions = ReplanActions()
        show { StressTestSectionContent(loop, actions) }
        compose.onNodeWithText("Select all").performScrollTo().performClick()
        compose.onNodeWithText("3 suggestions selected").assertExists()
        row("Visa may not arrive in time").assertIsOn()
        compose.onNodeWithText("Re-plan with 3 selected").performScrollTo().performClick()
        // Screen order: unresolved high first, then medium, then low.
        assertEquals(listOf("visa-deadline", "pacing-museums-day-2", "budget-fado"), actions.patches.single().optimizations!!.map { it.id })
        compose.onNodeWithText("Clear selection").performScrollTo().performClick()
        compose.onNodeWithText("Re-plan with 0 selected").performScrollTo().assertIsNotEnabled()
    }

    @Test
    fun `the selection survives activity recreation`() {
        val restoration = StateRestorationTester(compose)
        restoration.setContent { themed { StressTestSectionContent(loop, ReplanActions()) } }
        row("Three museums back to back").performScrollTo().performClick()
        restoration.emulateSavedInstanceStateRestore()
        row("Three museums back to back").performScrollTo().assertIsOn()
        compose.onNodeWithText("Re-plan with 1 selected").assertExists()
    }

    @Test
    fun `flag off shows the new layout read-only`() {
        show { StressTestSectionContent(loop, ReplanActions(optimizationReplanEnabled = false)) }
        compose.onNodeWithText("Three museums back to back").assertExists()
        compose.onNode(hasText("Three museums back to back") and isToggleable()).assertDoesNotExist()
        compose.onNodeWithText("Re-plan with 0 selected").assertDoesNotExist()
        compose.onNodeWithText("Select all").assertDoesNotExist()
        compose.onNodeWithText("Resolved automatically (1)").assertExists()
    }

    @Test
    fun `an older backend (no mitigated) renders exactly as before`() {
        show { StressTestSectionContent(fixture(SectionId.STRESS_TEST), ReplanActions()) }
        compose.onNodeWithText("Jet lag").assertExists()
        compose.onNodeWithText("💡 Start later").assertExists()
        compose.onNode(hasText("Jet lag") and isToggleable()).assertDoesNotExist()
        compose.onNodeWithText("Re-plan with 0 selected").assertDoesNotExist()
        compose.onNodeWithText("Medium-risk suggestions").assertDoesNotExist()
        compose.onNodeWithText("Resolved automatically (1)").assertDoesNotExist()
    }

    @Test
    fun `everything fixed shows the no-issues line and the resolved list`() {
        show { StressTestSectionContent(loop.copy(findings = emptyList()), ReplanActions()) }
        compose.onNodeWithText("No issues found — this plan held up under scrutiny.").assertExists()
        compose.onNodeWithText("Re-plan with 0 selected").assertDoesNotExist()
        compose.onNodeWithText("Resolved automatically (1)").assertExists()
    }
}
