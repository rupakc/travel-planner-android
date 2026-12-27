package io.github.rupakc.travelplanner.feature.results

import android.app.Application
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isHeading
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToKey
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.rupakc.travelplanner.core.designsystem.theme.TravelTheme
import io.github.rupakc.travelplanner.core.domain.carbon.CarbonCardState
import io.github.rupakc.travelplanner.core.domain.carbon.CarbonDiet
import io.github.rupakc.travelplanner.core.model.search.StreamPhase
import io.github.rupakc.travelplanner.core.model.section.ItineraryData
import io.github.rupakc.travelplanner.core.model.section.ItineraryDay
import io.github.rupakc.travelplanner.core.model.section.ItinerarySlot
import io.github.rupakc.travelplanner.core.model.section.SectionData
import io.github.rupakc.travelplanner.core.model.section.SectionId
import io.github.rupakc.travelplanner.core.model.section.SectionStatus
import io.github.rupakc.travelplanner.core.model.settings.ThemeMode
import io.github.rupakc.travelplanner.feature.results.sections.NoOpSectionActions
import io.github.rupakc.travelplanner.feature.results.sections.ResultsSection
import io.github.rupakc.travelplanner.feature.results.sections.info.TestRequest
import io.github.rupakc.travelplanner.feature.results.sections.info.fixture
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** Workspace v2 on Results: the three tabs show their own sections; with the flag off the classic list stays. */
@RunWith(AndroidJUnit4::class)
@Config(application = Application::class, qualifiers = "w411dp-h891dp")
class ResultsWorkspaceTest {
    @get:Rule val compose = createComposeRule()

    private fun section(id: SectionId): SectionUi =
        SectionUi(ResultsSection.of(id), SectionStatus.DONE, fixture<SectionData>(id), relevant = true, expanded = false)

    private val state =
        ResultsUiState(
            request = TestRequest,
            phase = StreamPhase.DONE,
            sections = listOf(SectionId.FLIGHTS, SectionId.WEATHER, SectionId.VISA, SectionId.ITINERARY).map(::section),
        )

    private fun show(workspaceV2: Boolean) {
        compose.setContent {
            TravelTheme(themeMode = ThemeMode.LIGHT) {
                ResultsScreen(state, onEvent = {}, actions = NoOpSectionActions, onBack = {}, onOpenMyPlan = {}, workspaceV2 = workspaceV2)
            }
        }
    }

    private fun heading(title: String) = compose.onNode(hasText(title).and(isHeading()))

    private fun tab(tab: WorkspaceTab) = compose.onNodeWithTag(tab.tid)

    @Test
    fun `every section belongs to exactly one tab`() {
        val all = WorkspaceTab.entries.flatMap { it.sections }
        assertEquals(SectionId.entries.toSet(), all.toSet())
        assertEquals(all.size, all.toSet().size)
    }

    @Test
    fun `itinerary studio carbon extra is a collapsible card closed by default`() {
        compose.setContent {
            TravelTheme(themeMode = ThemeMode.LIGHT) {
                ResultsScreen(
                    state.copy(carbon = CarbonCardState.Loading(CarbonDiet.MIXED)),
                    onEvent = {},
                    actions = NoOpSectionActions,
                    onBack = {},
                    onOpenMyPlan = {},
                    workspaceV2 = true,
                )
            }
        }
        tab(WorkspaceTab.ItineraryStudio).performClick()
        compose.onNodeWithTag("results_list").performScrollToKey("carbon")
        // The carbon extra renders as a collapsible card titled like the agent sections, closed by default:
        // the heading shows but the card body (the loading copy) stays hidden until expanded.
        heading("Trip Carbon Footprint").assertExists()
        compose.onNodeWithText("Working out the footprint…").assertDoesNotExist()
    }

    @Test
    fun `itinerary studio shows the extras and trip optimization while still streaming`() {
        // Incremental Studio: with the stream still running (STREAMING) the three extras are always on screen even
        // before their data is computed (best value / budget are still null here), and Trip Optimization streams as a
        // normal section card. Each extra is a collapsible header closed by default.
        val streaming =
            state.copy(
                request = TestRequest.copy(budgetUsd = 4000.0),
                phase = StreamPhase.STREAMING,
                sections = listOf(SectionId.ITINERARY, SectionId.STRESS_TEST).map(::section),
                carbon = CarbonCardState.Loading(CarbonDiet.MIXED),
            )
        compose.setContent {
            TravelTheme(themeMode = ThemeMode.LIGHT) {
                ResultsScreen(streaming, onEvent = {}, actions = NoOpSectionActions, onBack = {}, onOpenMyPlan = {}, workspaceV2 = true)
            }
        }
        tab(WorkspaceTab.ItineraryStudio).performClick()
        val list = compose.onNodeWithTag("results_list")
        list.performScrollToKey("STRESS_TEST")
        heading("Trip Optimization").assertExists()
        list.performScrollToKey("best_value")
        heading("Best Value Package").assertExists()
        list.performScrollToKey("budget")
        heading("Budget Planner").assertExists()
        list.performScrollToKey("carbon")
        heading("Trip Carbon Footprint").assertExists()
    }

    @Test
    fun `forTab keeps only the tab's sections in screen order`() {
        // Flights now lead Discover; forTab preserves the order sections arrive in (state.sections).
        assertEquals(listOf(SectionId.FLIGHTS, SectionId.WEATHER), state.sections.forTab(WorkspaceTab.Discover).map { it.id })
        assertEquals(listOf(SectionId.ITINERARY), state.sections.forTab(WorkspaceTab.ItineraryStudio).map { it.id })
        assertEquals(listOf(SectionId.VISA), state.sections.forTab(WorkspaceTab.Logistics).map { it.id })
    }

    @Test
    fun `flag off keeps the classic list and no tabs`() {
        show(workspaceV2 = false)
        compose.onNodeWithTag("results_workspace_tabs").assertDoesNotExist()
        compose.onNodeWithTag("results_section_nav").assertExists()
        heading("Flights").assertIsDisplayed()
    }

    @Test
    fun `flag on shows three tabs, starts on Discover and switches sections per tab`() {
        show(workspaceV2 = true)
        compose.onNodeWithTag("results_workspace_tabs").assertExists()
        compose.onNodeWithTag("results_section_nav").assertDoesNotExist()
        WorkspaceTab.entries.forEach { tab(it).assertHeightIsAtLeast(48.dp) }
        tab(WorkspaceTab.Discover).assert(SemanticsMatcher.expectValue(SemanticsProperties.Selected, true))
        // Flights now lead Discover, alongside weather.
        heading("Flights").assertIsDisplayed()
        heading("Weather").assertIsDisplayed()
        heading("Visa & Entry").assertDoesNotExist()

        tab(WorkspaceTab.Logistics).performClick()
        tab(WorkspaceTab.Logistics).assert(SemanticsMatcher.expectValue(SemanticsProperties.Selected, true))
        heading("Visa & Entry").assertIsDisplayed()
        heading("Flights").assertDoesNotExist()

        tab(WorkspaceTab.ItineraryStudio).performClick()
        heading("Itinerary").assertIsDisplayed()
        heading("Visa & Entry").assertDoesNotExist()
    }

    @Test
    fun `itinerary studio shows the timeline and the map placeholder when stops have coordinates`() {
        val itinerary =
            ItineraryData(
                days =
                    listOf(
                        ItineraryDay(
                            dayNumber = 1,
                            slots =
                                listOf(
                                    ItinerarySlot(timeOfDay = "morning", activity = "Temple", lat = 35.71, lng = 139.79),
                                    ItinerarySlot(timeOfDay = "afternoon", activity = "Market", lat = 35.66, lng = 139.70),
                                ),
                        ),
                    ),
            )
        val withMap = state.copy(sections = state.sections.map { if (it.id == SectionId.ITINERARY) it.copy(data = itinerary) else it })
        compose.setContent {
            TravelTheme(themeMode = ThemeMode.LIGHT) {
                ResultsScreen(withMap, onEvent = {}, actions = NoOpSectionActions, onBack = {}, onOpenMyPlan = {}, workspaceV2 = true)
            }
        }
        tab(WorkspaceTab.ItineraryStudio).performClick()
        heading("Itinerary").assertIsDisplayed()
        compose.onNodeWithTag("results_studio_map_placeholder", useUnmergedTree = true).assertExists()
        compose.onNodeWithTag("results_studio_map_native", useUnmergedTree = true).assertDoesNotExist()
    }

    @Test
    fun `itinerary studio has no map without coordinates and other tabs never show it`() {
        val noCoords = state.copy(sections = state.sections.map { if (it.id == SectionId.ITINERARY) it.copy(data = ItineraryData()) else it })
        compose.setContent {
            TravelTheme(themeMode = ThemeMode.LIGHT) {
                ResultsScreen(noCoords, onEvent = {}, actions = NoOpSectionActions, onBack = {}, onOpenMyPlan = {}, workspaceV2 = true)
            }
        }
        compose.onNodeWithTag("results_studio_map_placeholder", useUnmergedTree = true).assertDoesNotExist()
        tab(WorkspaceTab.ItineraryStudio).performClick()
        compose.onNodeWithTag("results_studio_map_placeholder", useUnmergedTree = true).assertDoesNotExist()
    }

    @Test
    fun `a tab without sections shows a hint`() {
        // Only a Logistics section is present, so the default Discover tab is empty and shows the hint.
        compose.setContent {
            TravelTheme(themeMode = ThemeMode.LIGHT) {
                ResultsScreen(
                    state.copy(sections = state.sections.filter { it.id == SectionId.VISA }),
                    onEvent = {},
                    actions = NoOpSectionActions,
                    onBack = {},
                    onOpenMyPlan = {},
                    workspaceV2 = true,
                )
            }
        }
        compose.onNodeWithTag("results_tab_empty").assertIsDisplayed()
        assertTrue(WorkspaceTab.entries.size == 3)
    }
}
