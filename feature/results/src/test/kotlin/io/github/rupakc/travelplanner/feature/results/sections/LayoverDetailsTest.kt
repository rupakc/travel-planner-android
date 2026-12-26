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
import io.github.rupakc.travelplanner.core.model.plan.LayoverPick
import io.github.rupakc.travelplanner.core.model.search.LayoverDetails
import io.github.rupakc.travelplanner.core.model.search.LayoverDetailsPlan
import io.github.rupakc.travelplanner.core.model.search.LayoverItem
import io.github.rupakc.travelplanner.core.model.search.LayoverPlanStep
import io.github.rupakc.travelplanner.core.model.search.LayoverSection
import io.github.rupakc.travelplanner.core.model.search.LayoverSource
import io.github.rupakc.travelplanner.core.model.search.LayoverTransit
import io.github.rupakc.travelplanner.core.model.search.LayoverTransitRule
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
import io.github.rupakc.travelplanner.feature.results.ui.pickOf
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/**
 * Layover Details v3: the info icon AND the "View Layover Details" label show on a layover when the feature is on and
 * both open the SAME sheet; the modal renders the prominent transit/entry rules, the personalized mini-itinerary and
 * the airport-specific, sourced sections (expandable item lists); empty sections are hidden; the stored entry stays
 * byte-identical (official flag stripped); and no generic "general guidance" copy appears.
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

    private fun renderSheet(
        details: LayoverDetails,
        ref: LayoverRef =
            LayoverRef(
                airportCode = "CDG",
                city = "Paris",
                durationHours = 4.0,
                legKey = "out|JFK-HND",
            ),
    ) {
        compose.setContent {
            TravelTheme(themeMode = ThemeMode.LIGHT) {
                LayoverDetailsSheet(
                    ui = LayoverDetailsUi(ref = ref, status = LoadStatus.DONE, details = details),
                    actions = FakeSectionActions(),
                    onRetry = {},
                    onDismiss = {},
                )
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

    private fun cdgDetails(): LayoverDetails =
        LayoverDetails(
            airport = io.github.rupakc.travelplanner.core.model.search.LayoverAirport(code = "CDG", city = "Paris", country = "France"),
            sections =
                listOf(
                    LayoverSection(
                        key = "shopping_dining",
                        title = "Shopping & dining",
                        items =
                            listOf(
                                LayoverItem(
                                    name = "Ladurée",
                                    location = "Terminal 2E, Hall L",
                                    detail = "Macaron café",
                                    hours = "06:00–21:30",
                                    cost = "€€",
                                    source = 1,
                                ),
                            ),
                    ),
                    // An empty section must be hidden (never rendered).
                    LayoverSection(key = "amenities", title = "Amenities", items = emptyList()),
                ),
            transit =
                LayoverTransit(
                    canLeaveAirport = true,
                    nationality = "American",
                    rules = listOf(LayoverTransitRule(text = "Visa-free airside transit for up to 24 hours.", source = 0)),
                    sources =
                        listOf(
                            LayoverSource(title = "France — transit", url = "https://france-visas.gouv.fr", publisher = "France-Visas", official = true),
                        ),
                ),
            sources =
                listOf(
                    LayoverSource(title = "France — transit", url = "https://france-visas.gouv.fr", publisher = "France-Visas", official = true),
                    LayoverSource(title = "Paris Aéroport — dining", url = "https://parisaeroport.fr", publisher = "Paris Aéroport"),
                ),
            plan =
                LayoverDetailsPlan(
                    headline = "Your 4 hours at Paris–Charles de Gaulle",
                    durationBucket = "medium",
                    steps = listOf(LayoverPlanStep(title = "Macarons at Ladurée", detail = "Hall L", tie = "shopping_dining")),
                    personalizedFor = listOf("food"),
                    title = "Layover at CDG (4h)",
                    summary = "Relax airside at Paris CDG.",
                    bullets = listOf("Ladurée in Hall L"),
                ),
        )

    @Test
    fun `the modal shows the transit block, mini-itinerary, sourced items and Add to Plan`() {
        renderSheet(cdgDetails())
        // Transit block (prominent): feasibility, nationality scope, the rule text and the textual "Official" marker.
        compose.onNodeWithText("Transit & entry rules", useUnmergedTree = true).assertExists()
        compose.onNodeWithText("You can leave the airport during this layover.", useUnmergedTree = true).assertExists()
        compose.onNodeWithText("Rules for American travellers", useUnmergedTree = true).assertExists()
        compose.onNodeWithText("• Visa-free airside transit for up to 24 hours.", useUnmergedTree = true).assertExists()
        compose.onAllNodesWithText("Official", useUnmergedTree = true).assertCountEquals(1)
        // Mini-itinerary.
        compose.onNodeWithText("Your 4 hours at Paris–Charles de Gaulle", useUnmergedTree = true).assertExists()
        compose.onNodeWithText("1. Macarons at Ladurée", useUnmergedTree = true).assertExists()
        // Airport-specific sourced item (name, access, hours · cost).
        compose.onNodeWithText("Shopping & dining", useUnmergedTree = true).assertExists()
        compose.onNodeWithText("Ladurée", useUnmergedTree = true).assertExists()
        compose.onNodeWithText("Terminal 2E, Hall L", useUnmergedTree = true).assertExists()
        compose.onNodeWithText("06:00–21:30 · €€", useUnmergedTree = true).assertExists()
        // Add to Plan uses the plan's v1 title as the item name (stored title = plan.title, not the display headline).
        compose.onNodeWithContentDescription("Add Layover at CDG (4h) to My Plan", useUnmergedTree = true).assertExists()
        compose.onNodeWithText("Close", useUnmergedTree = true).assertExists()
    }

    @Test
    fun `the AI-generated disclaimer is shown once content is rendered`() {
        renderSheet(cdgDetails())
        compose.onNodeWithText("may contain mistakes", substring = true, useUnmergedTree = true).assertExists()
    }

    @Test
    fun `AI-knowledge items render without a source link or Official marker when source is absent`() {
        // v3.1: a section item from the agent's own knowledge carries no source. No "Official"/"Verified" marker and
        // no source catalogue should render; the item itself (name, hours · cost) still shows.
        val aiOnly =
            LayoverDetails(
                airport = io.github.rupakc.travelplanner.core.model.search.LayoverAirport(code = "ICN", city = "Seoul"),
                sections =
                    listOf(
                        LayoverSection(
                            key = "lounges",
                            title = "Lounges",
                            items =
                                listOf(
                                    // No `source` → AI-knowledge item.
                                    LayoverItem(name = "Matina Lounge", location = "Terminal 1, Gate 10", hours = "07:00–22:00", cost = "≈$40"),
                                ),
                        ),
                    ),
                plan = LayoverDetailsPlan(title = "Layover at ICN", summary = "Relax.", bullets = listOf("Matina Lounge")),
            )
        renderSheet(aiOnly)
        // The AI item renders.
        compose.onNodeWithText("Matina Lounge", useUnmergedTree = true).assertExists()
        compose.onNodeWithText("07:00–22:00 · ≈$40", useUnmergedTree = true).assertExists()
        // No "Official"/"Verified" marker and no "Sources" catalogue (nothing is sourced here).
        compose.onAllNodesWithText("Official", useUnmergedTree = true).assertCountEquals(0)
        compose.onAllNodesWithText("Verified", useUnmergedTree = true).assertCountEquals(0)
        compose.onAllNodesWithText("Sources", useUnmergedTree = true).assertCountEquals(0)
        // But the AI-generated disclaimer still covers it.
        compose.onNodeWithText("may contain mistakes", substring = true, useUnmergedTree = true).assertExists()
    }

    @Test
    fun `empty sections are hidden`() {
        renderSheet(cdgDetails())
        // The "Amenities" section has no items, so its title must not render.
        compose.onAllNodesWithText("Amenities", useUnmergedTree = true).assertCountEquals(0)
    }

    @Test
    fun `no general-guidance copy appears anywhere in the modal`() {
        renderSheet(cdgDetails())
        compose.onAllNodesWithText("General guidance — see sources", useUnmergedTree = true).assertCountEquals(0)
        compose.onAllNodesWithText("General guidance", useUnmergedTree = true, substring = true).assertCountEquals(0)
    }

    @Test
    fun `an airport with no sourced content shows the neutral empty state`() {
        renderSheet(LayoverDetails(airport = io.github.rupakc.travelplanner.core.model.search.LayoverAirport(code = "XXX")))
        compose.onNodeWithText("No extra layover details are available — check the airport’s official website.", useUnmergedTree = true).assertExists()
    }

    @Test
    fun `pickOf stores the v1 plan fields verbatim and strips the official flag, byte-identical to v1 and the web`() {
        val details = cdgDetails()
        val pick =
            pickOf(details, LayoverRef(airportCode = "CDG", city = "Paris", durationHours = 4.0, legKey = "out|JFK-CDG"))
        assertEquals("CDG", pick.airportCode)
        assertEquals("out|JFK-CDG", pick.legKey)
        assertEquals("Layover at CDG (4h)", pick.title) // plan.title, NOT plan.headline
        assertEquals("Relax airside at Paris CDG.", pick.summary) // plan.summary
        assertEquals(listOf("Ladurée in Hall L"), pick.bullets) // plan.bullets verbatim
        assertEquals("CDG|out|JFK-CDG", pick.dedupeKey)
        assertEquals(2, pick.sources.size)
        // The v3 `official` flag is stripped from the stored sources, so the stored entry stays byte-identical to v2/web.
        assertTrue(pick.sources.all { it.official == null })
        val encoded = TravelJson.encodeToString(LayoverPick.serializer(), pick)
        assertFalse(encoded.contains("official"))
    }
}
