package io.github.rupakc.travelplanner.feature.results.ui

import android.app.Application
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.rupakc.travelplanner.core.designsystem.theme.TravelTheme
import io.github.rupakc.travelplanner.core.model.search.TravelSearchRequest
import io.github.rupakc.travelplanner.core.model.settings.ThemeMode
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** The Search Criteria recap card comprehensively lists the submitted fields, grouped and chipped like the form. */
@RunWith(AndroidJUnit4::class)
@Config(application = Application::class, qualifiers = "w411dp-h891dp")
class SearchCriteriaCardTest {
    @get:Rule val compose = createComposeRule()

    private val request =
        TravelSearchRequest(
            origin = "NYC",
            destination = "Tokyo",
            departureDate = "2026-04-01",
            returnDate = "2026-04-08",
            interests = listOf("food", "art"),
            nationality = "American",
            residencePermits = listOf("Schengen"),
            existingVisas = listOf("US"),
            budgetUsd = 5000.0,
            numTravelers = 3,
            adults = 2,
            children = 1,
            accessibilityNeeds = listOf("wheelchair"),
            destinations = listOf("Osaka", "Tokyo"),
            destinationNights = listOf(3, null),
            pace = TravelSearchRequest.PACE_PACKED,
            serendipity = 0.9,
            tripType = TravelSearchRequest.TRIP_ONE_WAY,
            carbonAppetite = 0.1,
        )

    private fun show() {
        compose.setContent {
            TravelTheme(themeMode = ThemeMode.LIGHT) {
                SearchCriteriaCard(request, placeNames = emptyMap(), modifier = Modifier.fillMaxWidth())
            }
        }
    }

    @Test
    fun `closed by default then expands to every submitted field`() {
        show()
        // Closed: the title shows, the body (e.g. the nationality value) does not.
        compose.onNodeWithText("Search Criteria").assertIsDisplayed()
        compose.onNodeWithText("American").assertDoesNotExist()

        compose.onNodeWithText("Search Criteria").performClick()

        // Every submitted field is laid out: labels, free-text values, chips and the per-stop nights.
        compose.onNodeWithText("Nationality").assertExists()
        compose.onNodeWithText("American").assertExists()
        compose.onNodeWithText("Trip Pace").assertExists()
        compose.onNodeWithText("Packed").assertExists()
        compose.onNodeWithText("One way").assertExists()
        compose.onNodeWithText("Schengen").assertExists()
        compose.onNodeWithText("US").assertExists()
        compose.onNodeWithText("Osaka · 3 nights").assertExists()
        compose.onNodeWithText("Adults · 2").assertExists()
    }
}
