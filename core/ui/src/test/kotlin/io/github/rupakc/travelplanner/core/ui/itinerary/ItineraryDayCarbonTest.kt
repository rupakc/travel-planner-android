package io.github.rupakc.travelplanner.core.ui.itinerary

import android.app.Application
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.rupakc.travelplanner.core.designsystem.theme.TravelTheme
import io.github.rupakc.travelplanner.core.domain.itinerary.ItineraryLayouts
import io.github.rupakc.travelplanner.core.domain.itinerary.ItinerarySchedule
import io.github.rupakc.travelplanner.core.model.section.DayCarbon
import io.github.rupakc.travelplanner.core.model.section.ItineraryData
import io.github.rupakc.travelplanner.core.model.section.ItineraryDay
import io.github.rupakc.travelplanner.core.model.section.ItinerarySlot
import io.github.rupakc.travelplanner.core.model.settings.ThemeMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** The estimated daily carbon footprint chip sits beside the daily spend, only when the day carries one. */
@RunWith(AndroidJUnit4::class)
@Config(application = Application::class)
class ItineraryDayCarbonTest {
    @get:Rule val compose = createComposeRule()

    private fun show(carbon: DayCarbon?) {
        val data =
            ItineraryData(
                days =
                    listOf(
                        ItineraryDay(
                            dayNumber = 1,
                            dailyEstimatedCostUsd = 45.0,
                            carbon = carbon,
                            slots = listOf(ItinerarySlot(timeOfDay = "morning", activity = "Old town walk")),
                        ),
                    ),
            )
        val day = ItinerarySchedule.scheduleDays(ItineraryLayouts.arrange(data, null, emptyMap()).days, emptyMap()).single()
        compose.setContent { TravelTheme(themeMode = ThemeMode.LIGHT) { ItineraryDayCard(day) } }
    }

    @Test
    fun `daily carbon shows like the daily spend`() {
        show(DayCarbon(kg = 12.3, breakdown = mapOf("stay" to 9.8), method = "estimate"))
        compose.onNodeWithTag(DAY_CARBON_TAG).assertIsDisplayed()
        compose.onNodeWithContentDescription("Estimated daily carbon footprint ~12 kg CO₂e").assertIsDisplayed()
    }

    @Test
    fun `no carbon, no chip`() {
        show(null)
        compose.onNodeWithTag(DAY_CARBON_TAG).assertDoesNotExist()
    }

    @Test
    fun `only a usable positive figure is shown`() {
        assertNull(dayCarbonKg(ItineraryDay(carbon = DayCarbon(kg = 0.0))))
        assertNull(dayCarbonKg(ItineraryDay(carbon = DayCarbon(kg = Double.NaN))))
        assertNull(dayCarbonKg(ItineraryDay(carbon = DayCarbon())))
        assertEquals(3.4, dayCarbonKg(ItineraryDay(carbon = DayCarbon(kg = 3.4)))!!, 0.0)
    }
}
