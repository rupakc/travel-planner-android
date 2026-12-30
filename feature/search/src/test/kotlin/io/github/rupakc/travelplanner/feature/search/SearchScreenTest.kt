package io.github.rupakc.travelplanner.feature.search

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.rupakc.travelplanner.core.designsystem.theme.TravelTheme
import io.github.rupakc.travelplanner.core.domain.search.CompareErrorReason
import io.github.rupakc.travelplanner.core.domain.search.SearchForm
import io.github.rupakc.travelplanner.core.domain.search.SearchFormIssue
import io.github.rupakc.travelplanner.core.domain.search.describeRecentSearch
import io.github.rupakc.travelplanner.core.model.preferences.Preferences
import io.github.rupakc.travelplanner.core.model.preferences.RecentSearch
import io.github.rupakc.travelplanner.core.model.preferences.RecentSearchIn
import io.github.rupakc.travelplanner.core.model.reference.Airport
import io.github.rupakc.travelplanner.core.model.reference.Nationality
import io.github.rupakc.travelplanner.core.model.search.CompareSummary
import io.github.rupakc.travelplanner.core.model.search.TravelSearchRequest
import io.github.rupakc.travelplanner.feature.search.compare.CompareColumn
import io.github.rupakc.travelplanner.feature.search.compare.CompareEvent
import io.github.rupakc.travelplanner.feature.search.compare.CompareIssue
import io.github.rupakc.travelplanner.feature.search.compare.CompareUiState
import io.github.rupakc.travelplanner.feature.search.components.SearchLookups
import io.github.rupakc.travelplanner.feature.search.discover.DiscoverUiState
import io.github.rupakc.travelplanner.feature.search.importlink.ImportUiState
import kotlinx.coroutines.awaitCancellation
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(application = Application::class)
class SearchScreenTest {
    @get:Rule val compose = createComposeRule()

    private val events = mutableListOf<Any>()

    private fun show(
        state: SearchUiState,
        compare: CompareUiState = CompareUiState(TestToday),
        lookups: SearchLookups = SearchLookups.None,
        onEvent: (SearchFormEvent) -> Unit = { events += it },
    ) {
        compose.setContent {
            TravelTheme {
                SearchScreen(
                    state = state,
                    discover = DiscoverUiState(TestToday),
                    compare = compare,
                    import = ImportUiState(TestToday),
                    lookups = lookups,
                    onEvent = onEvent,
                    onDiscoverEvent = { events += it },
                    onCompareEvent = { events += it },
                    onImportEvent = { events += it },
                    onPlanDiscovered = {},
                    onPlanCompared = { events += "plan:$it" },
                    onPickImages = {},
                    wide = false,
                )
            }
        }
    }

    @Test
    fun `validation messages show after submit`() {
        show(SearchUiState(today = TestToday, issues = listOf(SearchFormIssue.ORIGIN_REQUIRED, SearchFormIssue.NATIONALITY_REQUIRED)))
        compose.onNodeWithTag("search_list").performScrollToNode(hasTestTag("search_issues"))
        compose.onNodeWithTag("search_issues").assertIsDisplayed()
        // On the field and in the summary above the button.
        compose.onAllNodesWithText("Add your nationality — it decides visa info", useUnmergedTree = true).assertCountEquals(2)
        compose.onNodeWithTag("search_list").performScrollToNode(hasTestTag("search_submit"))
        compose.onNodeWithTag("search_submit").performClick()
        assertEquals(SearchFormEvent.Submit, events.last())
    }

    @Test
    fun `picking an airport suggestion stores its IATA code`() {
        val lookups =
            object : SearchLookups {
                override suspend fun airports(query: String) = listOf(Airport("JFK", "John F. Kennedy Intl", "New York", "United States", "US"))

                override suspend fun nationalities(query: String) = emptyList<Nationality>()
            }
        var state by mutableStateOf(SearchUiState(today = TestToday))
        show(state, lookups = lookups, onEvent = { e -> if (e is SearchFormEvent.UpdateForm) state = state.copy(form = e.form) })
        compose.onNodeWithText("From").performTextInput("new y")
        compose.mainClock.advanceTimeBy(400)
        compose.waitForIdle()
        compose.onNodeWithTag("suggestion:JFK", useUnmergedTree = true).performClick()
        compose.waitForIdle()
        assertEquals("JFK", state.form.origin)
        compose.onNodeWithText("JFK — New York, United States").assertExists()
    }

    @Test
    fun `the spinner never outlives a search cancelled by backspacing below two characters`() {
        val lookups =
            object : SearchLookups {
                override suspend fun airports(query: String): List<Airport> = awaitCancellation()

                override suspend fun nationalities(query: String) = emptyList<Nationality>()
            }
        var state by mutableStateOf(SearchUiState(today = TestToday))
        show(state, lookups = lookups, onEvent = { e -> if (e is SearchFormEvent.UpdateForm) state = state.copy(form = e.form) })
        compose.onNodeWithText("From").performTextInput("lon")
        compose.mainClock.advanceTimeBy(400)
        compose.waitForIdle()
        // Searching: the spinner replaces Clear.
        compose.onNodeWithContentDescription("Clear From").assertDoesNotExist()
        compose.onNodeWithText("From").performTextReplacement("l")
        compose.mainClock.advanceTimeBy(400)
        compose.waitForIdle()
        compose.onNodeWithContentDescription("Clear From").assertExists()
    }

    @Test
    fun `hidden features drop their mode chips`() {
        show(SearchUiState(today = TestToday, visibleModes = listOf(SearchMode.KNOWN, SearchMode.IMPORT)))
        compose.onNodeWithTag("mode_known").assertExists()
        compose.onNodeWithTag("mode_import").assertExists()
        compose.onNodeWithTag("mode_compare").assertDoesNotExist()
        compose.onNodeWithTag("mode_surprise").assertDoesNotExist()
        compose.onNodeWithTag("mode_import").performClick()
        assertEquals(SearchFormEvent.SelectMode(SearchMode.IMPORT), events.last())
    }

    @Test
    fun `recent searches load, and remove has an accessible label`() {
        val entry = RecentSearch("r1", RecentSearchIn("New York", "Lisbon, Portugal", "2026-12-01"))
        show(SearchUiState(today = TestToday, recentExpanded = true, recent = listOf(RecentSearchCard(entry, describeRecentSearch(entry.search), false))))
        compose.onNodeWithContentDescription("Remove recent search New York → Lisbon").performClick()
        assertEquals(SearchFormEvent.RemoveRecent("r1"), events.last())
        compose.onNodeWithText("Search again").performClick()
        assertEquals(SearchFormEvent.RerunRecent("r1"), events.last())
    }

    @Test
    fun `a recent search saved with airport codes shows the cities and its traveller count on one line`() {
        val entry = RecentSearch("r2", RecentSearchIn("JFK", "LIS", "2026-12-01", interests = listOf("food", "history", "culture"), adults = 2))
        val names = mapOf("JFK" to "New York", "LIS" to "Lisbon")
        show(
            SearchUiState(
                today = TestToday,
                recentExpanded = true,
                recent = listOf(RecentSearchCard(entry, describeRecentSearch(entry.search, names = names), false)),
            ),
        )
        compose.onNodeWithText("New York → Lisbon").assertIsDisplayed()
        compose.onNodeWithText("2 travelers").assertIsDisplayed()
        val travellers = compose.onNodeWithText("2 travelers").fetchSemanticsNode().boundsInRoot
        val route = compose.onNodeWithText("New York → Lisbon").fetchSemanticsNode().boundsInRoot
        // One line of text, not a letter-wide column (the old row squeezed it next to the interest chips).
        assertTrue(travellers.height < route.height * 2)
    }

    @Test
    fun `compare columns show retry for a failed destination and plan for a loaded one`() {
        val form = SearchForm.initial(TestToday).copy(origin = "JFK", nationality = "American")
        show(
            SearchUiState(today = TestToday, mode = SearchMode.COMPARE),
            compare =
                CompareUiState(
                    TestToday,
                    form = form,
                    destinations = listOf("Lisbon", "Porto"),
                    columns =
                        listOf(
                            CompareColumn("Lisbon", CompareColumn.Status.DONE, CompareSummary(label = "Lisbon, Portugal")),
                            CompareColumn("Porto", CompareColumn.Status.ERROR, error = CompareErrorReason.CheckDetails),
                        ),
                ),
        )
        compose.onNodeWithTag("search_list").performScrollToNode(hasTestTag("compare_retry_1"))
        compose.onNodeWithText("Please check the trip details").assertExists()
        compose.onNodeWithTag("compare_retry_1").performClick()
        assertEquals(CompareEvent.Retry(1), events.last())
        compose.onNodeWithTag("search_list").performScrollToNode(hasTestTag("compare_plan_0"))
        compose.onNodeWithTag("compare_plan_0").performClick()
        assertEquals("plan:0", events.last())
    }

    @Test
    fun `compare needs two destinations message`() {
        val form = SearchForm.initial(TestToday)
        show(
            SearchUiState(today = TestToday, mode = SearchMode.COMPARE),
            compare = CompareUiState(TestToday, form = form, issue = CompareIssue.NEED_TWO_DESTINATIONS),
        )
        compose.onNodeWithTag("search_list").performScrollToNode(hasTestTag("compare_issue"))
        compose.onNodeWithText("Add at least two different destinations to compare.").assertExists()
    }

    @Test
    fun `import submit is disabled until there is something to read`() {
        show(SearchUiState(today = TestToday, mode = SearchMode.IMPORT))
        compose.onNodeWithTag("search_list").performScrollToNode(hasTestTag("import_submit"))
        compose.onNodeWithTag("import_submit").assertIsNotEnabled()
    }

    @Test
    fun `one way relabels the second date as the trip end and the radios emit the trip type`() {
        val form = SearchForm.initial(TestToday).copy(tripType = TravelSearchRequest.TRIP_ONE_WAY)
        show(SearchUiState(today = TestToday, form = form, tripTypeEnabled = true, carbonDialEnabled = true))
        compose.onNodeWithTag("search_list").performScrollToNode(hasTestTag("search_trip_ends_help"))
        compose.onNodeWithTag("search_trip_ends_help").assertIsDisplayed()
        compose.onNodeWithContentDescription("Trip ends", substring = true).assertExists()
        compose.onNodeWithTag("search_list").performScrollToNode(hasTestTag("search_trip_type_round_trip"))
        compose.onNodeWithTag("search_trip_type_one_way").assertIsSelected()
        compose.onNodeWithTag("search_trip_type_round_trip").performClick()
        val update = events.last() as SearchFormEvent.UpdateForm
        assertEquals(TravelSearchRequest.TRIP_ROUND, update.form.tripType)
        // The stay end is kept when switching trip type.
        assertEquals(form.returnDate, update.form.returnDate)
    }

    @Test
    fun `round trip shows no trip-end help and the carbon dial reads its band`() {
        show(
            SearchUiState(
                today = TestToday,
                form = SearchForm.initial(TestToday).copy(carbonAppetite = 0.1),
                tripTypeEnabled = true,
                carbonDialEnabled = true,
            ),
        )
        compose.onNodeWithTag("search_trip_ends_help").assertDoesNotExist()
        compose.onNodeWithTag("search_list").performScrollToNode(hasTestTag("search_carbon_slider"))
        compose.onNodeWithTag("search_carbon_slider").assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "Low-carbon"))
        // The explainer sits below the slider, so bring it on-screen before asserting it shows.
        compose.onNodeWithTag("search_list").performScrollToNode(hasTestTag("search_carbon_explainer"))
        compose.onNodeWithTag("search_carbon_explainer").assertIsDisplayed()
    }

    @Test
    fun `the transport picker shows when enabled and a chip emits the picked mode`() {
        show(SearchUiState(today = TestToday, transportModesEnabled = true))
        compose.onNodeWithTag("search_list").performScrollToNode(hasTestTag("search_transport_picker"))
        compose.onNodeWithText("Ways to get there").assertIsDisplayed()
        compose.onNodeWithText("Trains").performClick()
        val update = events.last() as SearchFormEvent.UpdateForm
        assertEquals(listOf("train"), update.form.transportModes)
    }

    @Test
    fun `the transport picker is hidden when the feature is off`() {
        show(SearchUiState(today = TestToday, transportModesEnabled = false))
        compose.onNodeWithTag("search_transport_picker").assertDoesNotExist()
    }

    @Test
    fun `the budget field says what the budget covers`() {
        show(SearchUiState(today = TestToday))
        compose.onNodeWithTag("search_list").performScrollToNode(hasTestTag("search_budget_help"))
        compose.onNodeWithTag("search_budget_help").assertTextEquals("For the whole trip and everyone travelling.")
    }

    @Test
    fun `a chosen spending style is named as a hint while the budget is empty, never as an amount`() {
        val saved = Preferences(budgetCategory = "high")
        show(SearchUiState(today = TestToday, preferences = saved, spendingStyleEnabled = true))
        compose.onNodeWithTag("search_list").performScrollToNode(hasTestTag("search_budget_help"))
        compose
            .onNodeWithTag("search_budget_help")
            .assertTextEquals(
                "For the whole trip and everyone travelling. No budget set. Your saved spending style (Luxury) is used as a hint, not as a limit.",
            )
    }

    @Test
    fun `no spending style hint beside a typed budget, for the default style, or on an older backend`() {
        val covers = "For the whole trip and everyone travelling."
        var state by mutableStateOf(
            SearchUiState(
                today = TestToday,
                form = SearchForm.initial(TestToday).copy(budgetUsd = "2500"),
                preferences = Preferences(budgetCategory = "high"),
                spendingStyleEnabled = true,
            ),
        )
        compose.setContent {
            TravelTheme {
                SearchScreen(
                    state = state,
                    discover = DiscoverUiState(TestToday),
                    compare = CompareUiState(TestToday),
                    import = ImportUiState(TestToday),
                    lookups = SearchLookups.None,
                    onEvent = {},
                    onDiscoverEvent = {},
                    onCompareEvent = {},
                    onImportEvent = {},
                    onPlanDiscovered = {},
                    onPlanCompared = {},
                    onPickImages = {},
                    wide = false,
                )
            }
        }
        compose.onNodeWithTag("search_list").performScrollToNode(hasTestTag("search_budget_help"))
        compose.onNodeWithTag("search_budget_help").assertTextEquals(covers)
        state = SearchUiState(today = TestToday, preferences = Preferences(budgetCategory = "medium"), spendingStyleEnabled = true)
        compose.onNodeWithTag("search_budget_help").assertTextEquals(covers)
        state = SearchUiState(today = TestToday, preferences = Preferences(budgetCategory = "low"), spendingStyleEnabled = false)
        compose.onNodeWithTag("search_budget_help").assertTextEquals(covers)
    }

    @Test
    fun `the budget field takes any integer, filters out a decimal point, and stays optional when blank`() {
        show(SearchUiState(today = TestToday))
        compose.onNodeWithTag("search_list").performScrollToNode(hasTestTag("search_budget_help"))
        // Any integer is accepted in full — no upper cap, no step snapping.
        compose.onNodeWithText("Budget (USD)").performTextInput("1234567")
        compose.waitForIdle()
        assertEquals("1234567", (events.last() as SearchFormEvent.UpdateForm).form.budgetUsd)
        // A decimal point is filtered out — integer only.
        compose.onNodeWithText("Budget (USD)").performTextReplacement("12.34")
        compose.waitForIdle()
        assertEquals("1234", (events.last() as SearchFormEvent.UpdateForm).form.budgetUsd)
        // Clearing it is allowed — the budget is optional.
        compose.onNodeWithText("Budget (USD)").performTextReplacement("")
        compose.waitForIdle()
        assertEquals("", (events.last() as SearchFormEvent.UpdateForm).form.budgetUsd)
    }

    @Test
    fun `trip pace sits below the carbon footprint dial`() {
        show(SearchUiState(today = TestToday, carbonDialEnabled = true))
        // Scroll to the pace selector (the lower of the two) so it is laid out with real bounds inside the
        // clipped LazyColumn viewport; the carbon dial sits just above it in the same form item, so its bounds
        // are available for the comparison too. (Scrolling only to the carbon slider leaves pace off-screen.)
        compose.onNodeWithTag("search_list").performScrollToNode(hasText("Trip Pace"))
        val carbon = compose.onNodeWithTag("search_carbon_slider").fetchSemanticsNode().boundsInRoot
        val pace = compose.onNodeWithText("Trip Pace").fetchSemanticsNode().boundsInRoot
        assertTrue(pace.top > carbon.bottom)
    }
}
