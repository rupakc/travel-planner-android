package io.github.rupakc.travelplanner.feature.results.sections

import android.app.Application
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.rupakc.travelplanner.core.designsystem.theme.TravelTheme
import io.github.rupakc.travelplanner.core.model.json.TravelJson
import io.github.rupakc.travelplanner.core.model.section.FlightsData
import io.github.rupakc.travelplanner.core.model.settings.ThemeMode
import io.github.rupakc.travelplanner.feature.results.sections.commerce.CommerceContext
import io.github.rupakc.travelplanner.feature.results.sections.commerce.LocalCommerceContext
import io.github.rupakc.travelplanner.feature.results.sections.info.FakeSectionActions
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/**
 * "Make the most of it" (the Layover Optimizer) is for LONG layovers only: it shows when the
 * layover is >= 5h (LONG_LAYOVER_HOURS) and is hidden below that, so short layovers lean on
 * "View Layover Details" alone. This locks the threshold on Android and mirrors the web's
 * ResultsPage.layoverDetails.test.jsx gating block, keeping the two clients in parity.
 */
@RunWith(AndroidJUnit4::class)
@Config(application = Application::class, qualifiers = "w411dp-h1700dp")
class LayoverMakeMostTest {
    @get:Rule val compose = createComposeRule()

    // The label text is substring-matched (the resource prefixes a ✨), so the emoji never
    // breaks the assertion.
    private val makeMost = "Make the most of it"

    private fun flightJson(durationHours: Double?): String {
        val dur = durationHours?.let { ",\"duration_hours\":$it" } ?: ""
        return """{"results":[{"price_usd":812,
            "outbound":{"airline":"ANA","flight_number":"NH9","origin":"JFK","destination":"HND",
              "layovers":[{"city":"Seoul","airport":"ICN"$dur}]}}]}"""
    }

    private val noLayover =
        """{"results":[{"price_usd":300,"outbound":{"airline":"KLM","flight_number":"KL642","origin":"JFK","destination":"AMS"}}]}"""

    private fun renderFlights(json: String) {
        val data = TravelJson.decodeFromString(FlightsData.serializer(), json)
        compose.setContent {
            TravelTheme(themeMode = ThemeMode.LIGHT) {
                CompositionLocalProvider(LocalCommerceContext provides CommerceContext(layoverDetailsEnabled = true)) {
                    Column(Modifier.verticalScroll(rememberScrollState())) { FlightsSectionContent(data, FakeSectionActions()) }
                }
            }
        }
        compose.waitForIdle()
    }

    @Test
    fun `hidden for a short layover under 5h`() {
        renderFlights(flightJson(3.0))
        compose.onAllNodesWithText(makeMost, substring = true, useUnmergedTree = true).assertCountEquals(0)
    }

    @Test
    fun `hidden just below the 5h threshold`() {
        renderFlights(flightJson(4.9))
        compose.onAllNodesWithText(makeMost, substring = true, useUnmergedTree = true).assertCountEquals(0)
    }

    @Test
    fun `hidden when the layover duration is unknown`() {
        renderFlights(flightJson(null))
        compose.onAllNodesWithText(makeMost, substring = true, useUnmergedTree = true).assertCountEquals(0)
    }

    @Test
    fun `shows at exactly the 5h threshold`() {
        renderFlights(flightJson(5.0))
        compose.onNodeWithText(makeMost, substring = true, useUnmergedTree = true).assertExists()
    }

    @Test
    fun `shows for a long layover over 5h`() {
        renderFlights(flightJson(6.0))
        compose.onNodeWithText(makeMost, substring = true, useUnmergedTree = true).assertExists()
    }

    @Test
    fun `hidden on a direct flight with no layover`() {
        renderFlights(noLayover)
        compose.onAllNodesWithText(makeMost, substring = true, useUnmergedTree = true).assertCountEquals(0)
    }
}
