package io.github.rupakc.travelplanner.core.ui.money

import android.app.Application
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Text
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.rupakc.travelplanner.core.designsystem.theme.TravelTheme
import io.github.rupakc.travelplanner.core.domain.plan.CostCategory
import io.github.rupakc.travelplanner.core.domain.plan.PlanCostDetail
import io.github.rupakc.travelplanner.core.domain.plan.TripFacts
import io.github.rupakc.travelplanner.core.domain.plan.planCostDetail
import io.github.rupakc.travelplanner.core.domain.plan.withCityNames
import io.github.rupakc.travelplanner.core.model.plan.PlanSelections
import io.github.rupakc.travelplanner.core.model.section.Hotel
import io.github.rupakc.travelplanner.core.model.settings.ThemeMode
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** A multi-city trip's stay in the money sentences: the hotel's own city and nights, and the city without a hotel. */
@RunWith(AndroidJUnit4::class)
@Config(application = Application::class)
class MoneyStaysTest {
    @get:Rule val compose = createComposeRule()

    // 7 nights, 3 asked for Paris, so the second stop gets 4
    private val twoCities =
        TripFacts(
            departureDate = "2027-04-01",
            returnDate = "2027-04-08",
            travellers = 2,
            stops = listOf("Paris, France", "FCO"),
            stopNights = listOf(3, null),
        )

    private fun show(detail: PlanCostDetail) {
        compose.setContent {
            TravelTheme(themeMode = ThemeMode.LIGHT) {
                Column {
                    costHowLabel(CostCategory.HOTEL, detail)?.let { Text(it) }
                    CostNotes(detail, flightsLabel = "Flights")
                }
            }
        }
    }

    @Test
    fun `the hotel says which city's nights it is for and the city without a hotel is named`() {
        val selections = PlanSelections(hotel = Hotel(name = "Lumen", city = "Paris", pricePerNightUsd = 150.0))
        show(planCostDetail(selections, twoCities).withCityNames(mapOf("FCO" to "Rome")))
        compose.onNodeWithText("nightly rate × nights in Paris (3) × rooms (1)").assertIsDisplayed()
        compose.onNodeWithTag("cost_unknown").assertTextEquals("1 item has no price and is not counted: stay in Rome (no hotel picked).")
    }

    @Test
    fun `a hotel in no city of the trip is not priced and we say why`() {
        val selections = PlanSelections(hotel = Hotel(name = "Namba", city = "Osaka", pricePerNightUsd = 100.0))
        show(planCostDetail(selections, twoCities))
        compose.onNodeWithTag("cost_unknown").assertTextEquals("1 item has no price and is not counted: Namba.")
        compose
            .onNodeWithText("We cannot tell which city of this trip Namba is in, so we do not know how many nights to count.")
            .assertIsDisplayed()
    }

    @Test
    fun `two stays in one city are told apart by their stop`() {
        val twice = twoCities.copy(stops = listOf("Rome, Italy", "Florence", "Rome, Italy"), stopNights = listOf(1, null, null))
        val selections = PlanSelections(hotel = Hotel(name = "Sole", city = "Rome", pricePerNightUsd = 100.0))
        show(planCostDetail(selections, twice).withCityNames(emptyMap()))
        compose.onNodeWithText("nightly rate × nights in Rome, stop 1 of the trip (1) × rooms (1)").assertIsDisplayed()
        compose
            .onNodeWithTag("cost_unknown")
            .assertTextEquals(
                "2 items have no price and are not counted: stay in Florence (no hotel picked), stay in Rome, stop 3 of the trip (no hotel picked).",
            )
    }
}
