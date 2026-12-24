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
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.rupakc.travelplanner.core.designsystem.theme.TravelTheme
import io.github.rupakc.travelplanner.core.model.search.ReviewProgress
import io.github.rupakc.travelplanner.core.model.search.SelectedOptimization
import io.github.rupakc.travelplanner.core.model.section.MitigatedFinding
import io.github.rupakc.travelplanner.core.model.section.MitigatedFix
import io.github.rupakc.travelplanner.core.model.section.SectionId
import io.github.rupakc.travelplanner.core.model.section.StressFinding
import io.github.rupakc.travelplanner.core.model.section.StressTestData
import io.github.rupakc.travelplanner.core.model.settings.ThemeMode
import io.github.rupakc.travelplanner.feature.results.ReplanPatch
import io.github.rupakc.travelplanner.feature.results.sections.SectionActions
import io.github.rupakc.travelplanner.feature.results.sections.StressTestSectionContent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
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

    // ── The review loop's three end states (web TripOptimization.test.jsx) ──────────────────────────────────

    private val visaAdvisory = visa.copy(detail = "Standard processing is 30 days.", advisory = true)
    private val closed =
        StressFinding(
            severity = "high",
            category = "timing",
            dayNumber = 2,
            id = "timing-museum-closed",
            title = "The museum is closed on Monday",
            suggestion = "Move the museum to Day 3.",
            unresolved = true,
        )

    private fun reviewed(findings: List<StressFinding>, resolved: Boolean = true, mitigated: List<MitigatedFinding> = emptyList()) =
        StressTestData(
            overall = "amber",
            score = 80,
            findings = findings,
            mitigated = mitigated,
            iterations = 1,
            rounds = 0,
            maxRounds = 5,
            resolved = resolved,
        )

    @Test
    fun `clean - fixed risks are listed as fixed and no high risk is on screen`() {
        show { StressTestSectionContent(reviewed(listOf(museums), mitigated = loop.mitigated.orEmpty()), ReplanActions()) }
        compose.onNodeWithText("Resolved automatically (1)").assertExists()
        compose.onNodeWithText("Still needs your attention").assertDoesNotExist()
        compose.onNodeWithText("Only you can act on these").assertDoesNotExist()
        compose.onNodeWithText("High").assertDoesNotExist()
        compose.onNodeWithTag("review_open").assertDoesNotExist()
    }

    @Test
    fun `advisory only - a calm sentence with what to do, never a high-risk card, never selectable`() {
        show { StressTestSectionContent(reviewed(listOf(visaAdvisory)), ReplanActions()) }
        compose.onNodeWithText("Only you can act on these").assertExists()
        compose.onNodeWithText("Visa may not arrive in time").assertExists()
        compose.onNodeWithText("Standard processing is 30 days.").assertExists()
        compose.onNodeWithText("What to do: Apply today.").assertExists()
        // Nothing is dropped, and nothing is dressed up as a risk in the plan.
        compose.onNodeWithText("High").assertDoesNotExist()
        compose.onNodeWithText("Couldn't fix automatically").assertDoesNotExist()
        compose.onNodeWithText("Still needs your attention").assertDoesNotExist()
        compose.onNode(hasText("Visa may not arrive in time") and isToggleable()).assertDoesNotExist()
        compose.onNodeWithText("Re-plan with 0 selected").assertDoesNotExist()
        compose.onNodeWithTag("review_open").assertDoesNotExist()
        // "No issues found" would not be true with an advisory on screen.
        compose.onNodeWithText("Nothing left to fix in the plan itself.").assertExists()
        compose.onNodeWithText("No issues found — this plan held up under scrutiny.").assertDoesNotExist()
    }

    @Test
    fun `open issue - said plainly, listed first, selectable for a re-plan, without a High pill`() {
        val actions = ReplanActions()
        show { StressTestSectionContent(reviewed(listOf(museums, closed, visaAdvisory), resolved = false), actions) }
        compose.onNodeWithText("1 issue is still open: our review could not fix it in the plan. It is listed first below.").assertExists()
        compose.onNodeWithText("Still needs your attention").assertExists()
        compose
            .onNodeWithText("Our review could not fix this one. Select it and re-plan, or change this part of the plan yourself and re-check.")
            .assertExists()
        compose.onNodeWithText("High").assertDoesNotExist()
        compose.onNodeWithText("Couldn't fix automatically").assertDoesNotExist()
        compose.onNodeWithText("Medium").assertExists()
        // The advisory sits beside it, not among the selectable findings.
        compose.onNodeWithText("Only you can act on these").assertExists()
        compose.onNode(hasText("Visa may not arrive in time") and isToggleable()).assertDoesNotExist()
        row("The museum is closed on Monday").performScrollTo().performClick().assertIsOn()
        compose.onNodeWithText("Re-plan with 1 selected").performScrollTo().performClick()
        assertEquals(
            listOf(SelectedOptimization("timing-museum-closed", "The museum is closed on Monday", "Move the museum to Day 3.", "timing")),
            actions.patches.single().optimizations,
        )
    }

    @Test
    fun `an advisory is never among the selectable items and never lost`() {
        val findings = listOf(fado, visaAdvisory, closed, museums)
        assertEquals(listOf("timing-museum-closed", "pacing-museums-day-2", "budget-fado"), optimizationItems(findings).map { it.key })
        assertEquals(listOf("visa-deadline"), advisoryItems(findings).map { it.key })
        // `advisory` on anything but a high finding means nothing: it stays a normal suggestion.
        assertTrue(advisoryItems(listOf(museums.copy(advisory = true))).isEmpty())
        assertEquals(1, optimizationItems(listOf(museums.copy(advisory = true))).size)
    }

    @Test
    fun `a rule-based fix is said in the reader's language, the server's sentence otherwise`() {
        val moved = MitigatedFinding("x", "Closed on Monday", "high", "SERVER", MitigatedFix("moved", "Louvre", fromDay = 1, toDay = 2))
        assertEquals("moved", fixKind(moved))
        assertEquals("swapped", fixKind(moved.copy(fix = MitigatedFix("swapped", "Louvre", "Orsay", 1, 2))))
        assertEquals("removed", fixKind(moved.copy(fix = MitigatedFix("removed", "Louvre", fromDay = 1))))
        // Anything a sentence would have a hole in falls back to what the server wrote.
        assertNull(fixKind(moved.copy(fix = MitigatedFix("moved", "Louvre", fromDay = 1))))
        assertNull(fixKind(moved.copy(fix = MitigatedFix("swapped", "Louvre", fromDay = 1, toDay = 2))))
        assertNull(fixKind(moved.copy(fix = MitigatedFix("removed", " ", fromDay = 1))))
        assertNull(fixKind(moved.copy(fix = MitigatedFix("teleported", "Louvre", fromDay = 1, toDay = 2))))
        assertNull(fixKind(moved.copy(fix = null)))

        show { StressTestSectionContent(reviewed(emptyList(), mitigated = listOf(moved)), ReplanActions()) }
        compose.onNodeWithText("Resolved automatically (1)").performScrollTo().performClick()
        compose.onNodeWithText("Moved “Louvre” from Day 1 to Day 2.").assertExists()
        compose.onNodeWithText("SERVER").assertDoesNotExist()
    }

    @Test
    fun `the review says which round it is in and what it is fixing`() {
        assertEquals(ReviewStep.START, reviewStep(null))
        assertEquals(ReviewStep.REVISING, reviewStep(ReviewProgress("revising", 3, 5, 2)))
        assertEquals(ReviewStep.CHECKING, reviewStep(ReviewProgress("checking", 3, 5, 2)))
        assertEquals(ReviewStep.FALLBACK, reviewStep(ReviewProgress("fallback", 5, 5, 1)))
        // A malformed event never prints "round 0 of up to 0".
        assertEquals(ReviewStep.START, reviewStep(ReviewProgress("revising", null, 5, 2)))
        assertEquals(ReviewStep.START, reviewStep(ReviewProgress("revising", 2, 5, 0)))
        assertEquals(ReviewStep.START, reviewStep(ReviewProgress("checking", 2, null, 1)))
        assertEquals(ReviewStep.START, reviewStep(ReviewProgress("dreaming", 2, 5, 1)))

        show {
            ReviewProgressLine(ReviewProgress("revising", round = 3, maxRounds = 5, high = 2))
            ReviewProgressLine(ReviewProgress("revising", round = 1, maxRounds = 5, high = 1))
            ReviewProgressLine(ReviewProgress("checking", round = 3, maxRounds = 5, high = 2))
            ReviewProgressLine(ReviewProgress("fallback", round = 5, maxRounds = 5, high = 1))
            ReviewProgressLine(null)
        }
        compose.onNodeWithText("Review round 3 of up to 5: fixing 2 high risks").assertExists()
        compose.onNodeWithText("Review round 1 of up to 5: fixing 1 high risk").assertExists()
        compose.onNodeWithText("Review round 3 of up to 5: checking the revised plan").assertExists()
        compose.onNodeWithText("Last step of the review: making a direct fix and checking the plan once more").assertExists()
        compose.onNodeWithText("Reviewing your itinerary for risks…").assertExists()
    }
}
