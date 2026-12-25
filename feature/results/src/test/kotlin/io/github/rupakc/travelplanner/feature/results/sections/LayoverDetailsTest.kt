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
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.rupakc.travelplanner.core.designsystem.theme.TravelTheme
import io.github.rupakc.travelplanner.core.model.json.TravelJson
import io.github.rupakc.travelplanner.core.model.search.LayoverDetails
import io.github.rupakc.travelplanner.core.model.search.LayoverDetailsPlan
import io.github.rupakc.travelplanner.core.model.search.LayoverPlanStep
import io.github.rupakc.travelplanner.core.model.search.LayoverSection
import io.github.rupakc.travelplanner.core.model.search.LayoverSource
import io.github.rupakc.travelplanner.core.model.section.FlightsData
import io.github.rupakc.travelplanner.core.model.settings.ThemeMode
import io.github.rupakc.travelplanner.feature.results.LayoverDetailsUi
import io.github.rupakc.travelplanner.feature.results.LayoverRef
import io.github.rupakc.travelplanner.feature.results.LoadStatus
import io.github.rupakc.travelplanner.feature.results.ResultsEvent
import io.github.rupakc.travelplanner.feature.results.sections.commerce.CommerceContext
import io.github.rupakc.travelplanner.feature.results.sections.commerce.LocalCommerceContext
import io.github.rupakc.travelplanner.feature.results.sections.info.FakeSectionActions
import io.github.rupakc.travelplanner.feature.results.ui.LayoverDetailsSheet
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/**
 * Layover Details v2: the info icon AND the "View Layover Details" label show on a layover when the feature is on and
 * both open the SAME sheet; the modal renders the personalized mini-itinerary + sections with Close + Add to Plan.
 */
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

    private fun renderFlights(json: String, enabled: Boolean, onEvent: (ResultsEvent) -> Unit = {}) {
        val data = TravelJson.decodeFromString(FlightsData.serializer(), json)
        compose.setContent {
            TravelTheme(themeMode = ThemeMode.LIGHT) {
                CompositionLocalProvider(LocalCommerceContext provides CommerceContext(layoverDetailsEnabled = enabled, onEvent = onEvent)) {
                    Column(Modifier.verticalScroll(rememberScrollState())) { FlightsSectionContent(data, FakeSectionActions()) }
                }
            }
        }
        compose.waitForIdle()
    }

    @Test
    fun `the icon and the label show for a layover when the feature is on`() {
        renderFlights(withLayover, enabled = true)
        compose.onNodeWithContentDescription("Layover details for Seoul", useUnmergedTree = true).assertExists()
        compose.onNodeWithText("View Layover Details", useUnmergedTree = true).assertExists()
    }

    @Test
    fun `no icon or label when the feature is off`() {
        renderFlights(withLayover, enabled = false)
        compose.onAllNodesWithContentDescription("Layover details for Seoul", useUnmergedTree = true).assertCountEquals(0)
        compose.onAllNodesWithText("View Layover Details", useUnmergedTree = true).assertCountEquals(0)
    }

    @Test
    fun `no icon on a flight without a layover`() {
        renderFlights(noLayover, enabled = true)
        compose.onAllNodesWithContentDescription("Layover details for Seoul", useUnmergedTree = true).assertCountEquals(0)
    }

    @Test
    fun `the label opens the same layover as the icon`() {
        val events = mutableListOf<ResultsEvent>()
        renderFlights(withLayover, enabled = true, onEvent = { events += it })
        compose.onNodeWithContentDescription("Layover details for Seoul", useUnmergedTree = true).performClick()
        compose.onNodeWithText("View Layover Details", useUnmergedTree = true).performClick()
        val opens = events.filterIsInstance<ResultsEvent.OpenLayoverDetails>()
        assertEquals(2, opens.size)
        // Both the icon and the label open the identical layover (same airport + leg ref).
        assertEquals(opens[0].ref, opens[1].ref)
        assertEquals("ICN", opens[0].ref.airportCode)
        assertEquals("out|JFK-HND", opens[0].ref.legKey)
    }

    @Test
    fun `the modal shows the mini-itinerary and sections with Close and Add to Plan`() {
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
                        plan =
                            LayoverDetailsPlan(
                                headline = "Layover at ICN (3h)",
                                durationBucket = "medium",
                                canLeaveAirport = false,
                                leaveAirportNote = "Too tight to exit — stay airside.",
                                steps = listOf(LayoverPlanStep(title = "Relax in a lounge", detail = "T1 has a spa", tie = "lounges")),
                                personalizedFor = listOf("food"),
                                grounded = true,
                                // v1 superset fields the backend always populates; these are what Add to Plan stores.
                                title = "Layover at ICN (3h)",
                                summary = "Relax airside.",
                                bullets = listOf("T1 to T2 by shuttle"),
                            ),
                        disclaimer = "General guidance — confirm with the airport.",
                    ),
            )
        compose.setContent {
            TravelTheme(themeMode = ThemeMode.LIGHT) {
                LayoverDetailsSheet(ui = ui, actions = FakeSectionActions(), onRetry = {}, onDismiss = {})
            }
        }
        compose.waitForIdle()
        compose.onNodeWithText("Layover at ICN (3h)", useUnmergedTree = true).assertExists()
        compose.onNodeWithText("Too tight to exit — stay airside.", useUnmergedTree = true).assertExists()
        compose.onNodeWithText("Your mini-plan", useUnmergedTree = true).assertExists()
        compose.onNodeWithText("1. Relax in a lounge", useUnmergedTree = true).assertExists()
        compose.onNodeWithText("Switching terminals", useUnmergedTree = true).assertExists()
        compose.onNodeWithText("Sources", useUnmergedTree = true).assertExists()
        compose.onNodeWithText("Close", useUnmergedTree = true).assertExists()
        // Add to Plan uses the plan's v1 title as the item name (stored title = plan.title, not the v2 headline).
        compose.onNodeWithContentDescription("Add Layover at ICN (3h) to My Plan", useUnmergedTree = true).assertExists()
    }

    @Test
    fun `pickOf stores the v1 plan fields verbatim, byte-identical to v1 and the web`() {
        val details =
            LayoverDetails(
                airport = io.github.rupakc.travelplanner.core.model.search.LayoverAirport(code = "ICN"),
                overview = "Relax airside at Incheon.",
                sources = listOf(LayoverSource(title = "ICN", url = "https://airport.kr")),
                plan =
                    LayoverDetailsPlan(
                        // v2 display fields are IGNORED by the stored entry…
                        headline = "Your 4-hour layover at Incheon",
                        steps = listOf(LayoverPlanStep(title = "Freshen up in a lounge", detail = "T1 spa")),
                        // …the stored entry is the v1 superset fields, verbatim.
                        title = "Layover at ICN (4h)",
                        summary = "Relax airside.",
                        bullets = listOf("T1 to T2 by shuttle", "Lounges available"),
                    ),
            )
        val pick =
            io.github.rupakc.travelplanner.feature.results.ui.pickOf(
                details,
                LayoverRef(airportCode = "ICN", city = "Seoul", durationHours = 4.0, legKey = "out|JFK-ICN"),
            )
        assertEquals("ICN", pick.airportCode)
        assertEquals("out|JFK-ICN", pick.legKey)
        assertEquals("Layover at ICN (4h)", pick.title) // plan.title, NOT plan.headline
        assertEquals("Relax airside.", pick.summary) // plan.summary, NOT overview
        assertEquals(listOf("T1 to T2 by shuttle", "Lounges available"), pick.bullets) // plan.bullets verbatim
        assertEquals("ICN|out|JFK-ICN", pick.dedupeKey)
        assertTrue(pick.sources.size == 1)
    }
}
