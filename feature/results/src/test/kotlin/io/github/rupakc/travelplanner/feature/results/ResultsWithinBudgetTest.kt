@file:Suppress("MaxLineLength", "ktlint:standard:max-line-length") // inline JSON fixtures

package io.github.rupakc.travelplanner.feature.results

import io.github.rupakc.travelplanner.core.model.json.TravelJson
import io.github.rupakc.travelplanner.core.model.plan.PlanDraft
import io.github.rupakc.travelplanner.core.model.plan.PlanItem
import io.github.rupakc.travelplanner.core.model.plan.PlanSelectionRules
import io.github.rupakc.travelplanner.core.model.plan.PlanSelections
import io.github.rupakc.travelplanner.core.model.search.TravelSearchRequest
import io.github.rupakc.travelplanner.core.model.section.ActivitiesData
import io.github.rupakc.travelplanner.core.model.section.EventsData
import io.github.rupakc.travelplanner.core.model.section.HotelsData
import io.github.rupakc.travelplanner.core.model.section.PlacesData
import io.github.rupakc.travelplanner.core.model.section.SectionId
import io.github.rupakc.travelplanner.feature.results.sections.HotelRow
import io.github.rupakc.travelplanner.feature.results.sections.commerceRows
import java.time.LocalDate
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * Results within the budget, as the screen state shows them: what alone costs more than the whole trip budget is
 * left out of a section by default, one note says how many, and the helpers that pick for the traveller never
 * pick from it. 2 travellers, 7 nights, one room, $1,500: a $600 room is $4,200; a $100 room is $700.
 */
class ResultsWithinBudgetTest {
    private val request =
        TravelSearchRequest(
            origin = "JFK",
            destination = "Tokyo",
            departureDate = "2027-04-01",
            returnDate = "2027-04-08",
            nationality = "American",
            budgetUsd = 1500.0,
            numTravelers = 2,
        )

    private val stored =
        """
        {"hotels":{"results":[{"name":"Grand","price_per_night_usd":600,"star_rating":3,"review_score":9.9},{"name":"Inn","price_per_night_usd":100,"star_rating":3,"review_score":8},{"name":"Mystery"}]},
         "activities":{"results":[{"name":"Helicopter","price_usd":800},{"name":"Tea","price_usd":45}]},
         "places_to_see":{"results":[{"name":"Island","admission_fee_usd":760},{"name":"Shrine","admission_fee_usd":0}]},
         "events":{"results":[{"name":"Gala","price":"${'$'}800"},{"name":"Fest","price":"Varies"}]}}
        """.trimIndent()

    private fun state(
        local: LocalState = LocalState(),
        search: TravelSearchRequest = request,
        selections: PlanSelections = PlanSelections(),
        data: String = stored,
    ): ResultsUiState {
        val draft = PlanDraft(searchRequest = search, searchData = TravelJson.parseToJsonElement(data).jsonObject, selections = selections)
        val results = checkNotNull(ResultsStateBuilder.snapshot(draft))
        return ResultsStateBuilder().build(
            SourcedResults(results, ResultsSource.SNAPSHOT),
            draft,
            local,
            health = null,
            visible = null,
            today = LocalDate.parse("2027-01-01"),
        )
    }

    private fun ResultsUiState.section(id: SectionId) = sections.first { it.id == id }

    private fun ResultsUiState.hotels() = (section(SectionId.HOTELS).data as HotelsData).results.map { it.name }

    @Test
    fun `a hotel that costs more than the whole budget is left out, with a note`() {
        val s = state()
        assertEquals(listOf("Inn", "Mystery"), s.hotels())
        assertEquals(OverBudgetNote(hidden = 1, over = 1, allOver = false, revealed = false, budgetUsd = 1500.0), s.section(SectionId.HOTELS).overBudget)
        // the card rows are built from the same list
        val rows = commerceRows(SectionId.HOTELS, s.section(SectionId.HOTELS).data, s.budget, s.selections)
        assertEquals(listOf("Inn", "Mystery"), rows.filterIsInstance<HotelRow>().map { it.hotel.name })
    }

    @Test
    fun `every priced list follows the same rule`() {
        val s = state()
        assertEquals(listOf("Tea"), (s.section(SectionId.ACTIVITIES).data as ActivitiesData).results.map { it.name })
        assertEquals(listOf("Shrine"), (s.section(SectionId.PLACES_TO_SEE).data as PlacesData).results.map { it.name })
        assertEquals(listOf("Fest"), (s.section(SectionId.EVENTS).data as EventsData).results.map { it.name })
        for (id in listOf(SectionId.ACTIVITIES, SectionId.PLACES_TO_SEE, SectionId.EVENTS)) {
            assertEquals(id.name, 1, s.section(id).overBudget?.hidden)
        }
    }

    @Test
    fun `asking to see them shows the whole list and the note says how many are over`() {
        val s = state(LocalState(overBudgetShown = setOf(SectionId.HOTELS)))
        assertEquals(listOf("Grand", "Inn", "Mystery"), s.hotels())
        assertEquals(OverBudgetNote(hidden = 0, over = 1, allOver = false, revealed = true, budgetUsd = 1500.0), s.section(SectionId.HOTELS).overBudget)
        // only the section that was asked for
        assertEquals(1, s.section(SectionId.ACTIVITIES).overBudget?.hidden)
    }

    @Test
    fun `a hotel in My Plan is never left out`() {
        val grand = (state(LocalState(overBudgetShown = setOf(SectionId.HOTELS))).section(SectionId.HOTELS).data as HotelsData).results.first()
        val s = state(selections = PlanSelectionRules.toggle(PlanSelections(), PlanItem.HotelItem(grand)))
        assertEquals(listOf("Grand", "Inn", "Mystery"), s.hotels())
        assertEquals(OverBudgetNote(hidden = 0, over = 1, allOver = false, revealed = false, budgetUsd = 1500.0), s.section(SectionId.HOTELS).overBudget)
    }

    @Test
    fun `when not one hotel fits the cheapest three stay and the note says so`() {
        val dear =
            """{"hotels":{"results":[{"name":"Palace","price_per_night_usd":900},{"name":"Grand","price_per_night_usd":600},{"name":"Ritz","price_per_night_usd":700},{"name":"Tower","price_per_night_usd":650}]}}"""
        val s = state(data = dear)
        assertEquals(listOf("Grand", "Ritz", "Tower"), s.hotels())
        assertEquals(OverBudgetNote(hidden = 1, over = 4, allOver = true, revealed = false, budgetUsd = 1500.0), s.section(SectionId.HOTELS).overBudget)
    }

    @Test
    fun `without a budget nothing is left out and there is no note`() {
        val s = state(search = request.copy(budgetUsd = null))
        assertEquals(listOf("Grand", "Inn", "Mystery"), s.hotels())
        for (section in s.sections) assertNull(section.id.name, section.overBudget)
    }

    @Test
    fun `the server's own verdict is acted on`() {
        // The server judged this cheap-looking hotel over (it knows the nights of this city)
        val judged = """{"hotels":{"results":[{"name":"Inn","price_per_night_usd":100,"budget_fit":"over","budget_fit_cost":9000},{"name":"Hut","price_per_night_usd":50,"budget_fit":"within","budget_fit_cost":350}]}}"""
        assertEquals(listOf("Hut"), state(data = judged).hotels())
    }

    @Test
    fun `the best-value package never picks a hotel that is left out`() {
        // Grand is the same class of hotel and better reviewed: without a budget it is the pick
        assertEquals("Grand", state(search = request.copy(budgetUsd = null)).bestValue?.pkg?.selections?.hotel?.name)
        assertEquals("Inn", state().bestValue?.pkg?.selections?.hotel?.name)
    }

    @Test
    fun `the Budget planner counts the hotels on screen`() {
        val fit = checkNotNull(state().budget).fit.hotels
        // Grand is not on screen; Mystery has no price and is never counted
        assertEquals(1 to 1, fit.count to fit.total)
    }
}
