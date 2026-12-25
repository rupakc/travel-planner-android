package io.github.rupakc.travelplanner.feature.results.sections

import android.app.Application
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.rupakc.travelplanner.core.designsystem.theme.TravelTheme
import io.github.rupakc.travelplanner.core.model.json.TravelJson
import io.github.rupakc.travelplanner.core.model.search.LayoverDetails
import io.github.rupakc.travelplanner.core.model.search.LayoverDetailsPlan
import io.github.rupakc.travelplanner.core.model.search.LayoverSection
import io.github.rupakc.travelplanner.core.model.search.LayoverSource
import io.github.rupakc.travelplanner.core.model.section.FlightsData
import io.github.rupakc.travelplanner.core.model.settings.ThemeMode
import io.github.rupakc.travelplanner.feature.results.LayoverDetailsUi
import io.github.rupakc.travelplanner.feature.results.LayoverRef
import io.github.rupakc.travelplanner.feature.results.LoadStatus
import io.github.rupakc.travelplanner.feature.results.sections.commerce.CommerceContext
import io.github.rupakc.travelplanner.feature.results.sections.commerce.LocalCommerceContext
import io.github.rupakc.travelplanner.feature.results.sections.info.FakeSectionActions
import io.github.rupakc.travelplanner.feature.results.ui.LayoverDetailsSheet
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** The "Layover Details" info icon shows only on a layover when the feature is on, and the modal shows Close + Add to Plan. */
@RunWith(AndroidJUnit4::class)
@Config(application = Application::class, qualifiers = "w411dp-h1700dp")
class LayoverDetailsTest {
    @get:Rule val compose = createComposeRule()

    private val withLayover =
        """{"results":[{"price_usd":812,
          "outbound":{"airline":"ANA","flight_number":"NH9","origin":"JFK","destination":"HND",
            "layovers":[{"city":"Seoul","airport":"ICN","duration_hours":3}]}}]}"""

    private val noLayover =
        """{"results":[{"price_usd":300,"outbound":{"airline":"KLM","flight_number":"KL642","origin":"JFK","destination":"AMS"}}]}"""

    private fun renderFlights(json: String, enabled: Boolean) {
        val data = TravelJson.decodeFromString(FlightsData.serializer(), json)
        compose.setContent {
            TravelTheme(themeMode = ThemeMode.LIGHT) {
                CompositionLocalProvider(LocalCommerceContext provides CommerceContext(layoverDetailsEnabled = enabled)) {
                    Column(Modifier.verticalScroll(rememberScrollState())) { FlightsSectionContent(data, FakeSectionActions()) }
                }
            }
        }
        compose.waitForIdle()
    }

    @Test
    fun `the icon shows for a layover when the feature is on`() {
        renderFlights(withLayover, enabled = true)
        compose.onNodeWithContentDescription("Layover details for Seoul", useUnmergedTree = true).assertExists()
    }

    @Test
    fun `no icon when the feature is off`() {
        renderFlights(withLayover, enabled = false)
        compose.onAllNodesWithContentDescription("Layover details for Seoul", useUnmergedTree = true).assertCountEquals(0)
    }

    @Test
    fun `no icon on a flight without a layover`() {
        renderFlights(noLayover, enabled = true)
        compose.onAllNodesWithContentDescription("Layover details for Seoul", useUnmergedTree = true).assertCountEquals(0)
    }

    @Test
    fun `the modal shows the details with Close and Add to Plan`() {
        val ui =
            LayoverDetailsUi(
                ref = LayoverRef(airportCode = "ICN", city = "Seoul", durationHours = 3.0, legKey = "out|JFK-ICN"),
                status = LoadStatus.DONE,
                details =
                    LayoverDetails(
                        overview = "You can relax airside.",
                        sections =
                            listOf(
                                LayoverSection(key = "transit_terminals", title = "Switching terminals", body = "Take the shuttle.", grounded = true),
                            ),
                        sources = listOf(LayoverSource(title = "Incheon — Transit", url = "https://airport.kr", publisher = "ICN")),
                        plan = LayoverDetailsPlan(title = "Layover at ICN (3h)", summary = "Relax airside.", bullets = listOf("T1 to T2 by shuttle")),
                        disclaimer = "General guidance — confirm with the airport.",
                    ),
            )
        compose.setContent {
            TravelTheme(themeMode = ThemeMode.LIGHT) {
                LayoverDetailsSheet(ui = ui, actions = FakeSectionActions(), onRetry = {}, onDismiss = {})
            }
        }
        compose.waitForIdle()
        compose.onNodeWithText("Switching terminals", useUnmergedTree = true).assertExists()
        compose.onNodeWithText("Sources", useUnmergedTree = true).assertExists()
        compose.onNodeWithText("Close", useUnmergedTree = true).assertExists()
        compose.onNodeWithContentDescription("Add Layover at ICN (3h) to My Plan", useUnmergedTree = true).assertExists()
    }
}
