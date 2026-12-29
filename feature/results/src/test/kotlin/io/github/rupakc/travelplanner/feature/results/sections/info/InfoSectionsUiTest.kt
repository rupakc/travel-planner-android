package io.github.rupakc.travelplanner.feature.results.sections.info

import android.app.Application
import android.content.Intent
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.rupakc.travelplanner.core.designsystem.theme.TravelTheme
import io.github.rupakc.travelplanner.core.model.section.ActivitiesData
import io.github.rupakc.travelplanner.core.model.section.Activity
import io.github.rupakc.travelplanner.core.model.section.AirportTransfer
import io.github.rupakc.travelplanner.core.model.section.BaggageSource
import io.github.rupakc.travelplanner.core.model.section.EmergencyCardData
import io.github.rupakc.travelplanner.core.model.section.EventsData
import io.github.rupakc.travelplanner.core.model.section.ForexData
import io.github.rupakc.travelplanner.core.model.section.GettingAroundData
import io.github.rupakc.travelplanner.core.model.section.InsuranceContact
import io.github.rupakc.travelplanner.core.model.section.InsuranceData
import io.github.rupakc.travelplanner.core.model.section.InsurancePlan
import io.github.rupakc.travelplanner.core.model.section.InsuranceSource
import io.github.rupakc.travelplanner.core.model.section.PackingBaggage
import io.github.rupakc.travelplanner.core.model.section.PackingCategory
import io.github.rupakc.travelplanner.core.model.section.PackingItem
import io.github.rupakc.travelplanner.core.model.section.PackingListData
import io.github.rupakc.travelplanner.core.model.section.PlaceToSee
import io.github.rupakc.travelplanner.core.model.section.PlacesData
import io.github.rupakc.travelplanner.core.model.section.PortableWifi
import io.github.rupakc.travelplanner.core.model.section.PortableWifiItem
import io.github.rupakc.travelplanner.core.model.section.RentalCarItem
import io.github.rupakc.travelplanner.core.model.section.RentalCars
import io.github.rupakc.travelplanner.core.model.section.SectionId
import io.github.rupakc.travelplanner.core.model.section.SimData
import io.github.rupakc.travelplanner.core.model.section.SimSource
import io.github.rupakc.travelplanner.core.model.section.Starlink
import io.github.rupakc.travelplanner.core.model.section.Tip
import io.github.rupakc.travelplanner.core.model.section.TipsData
import io.github.rupakc.travelplanner.core.model.section.TransferContact
import io.github.rupakc.travelplanner.core.model.section.TransferOption
import io.github.rupakc.travelplanner.core.model.section.TransferSource
import io.github.rupakc.travelplanner.core.model.section.TravelEvent
import io.github.rupakc.travelplanner.core.model.section.VisaData
import io.github.rupakc.travelplanner.core.model.section.WalkingToursData
import io.github.rupakc.travelplanner.core.model.section.WeatherAdvice
import io.github.rupakc.travelplanner.core.model.section.WeatherData
import io.github.rupakc.travelplanner.core.model.section.WeatherDay
import io.github.rupakc.travelplanner.core.model.settings.ThemeMode
import io.github.rupakc.travelplanner.feature.results.sections.ActivitiesSectionContent
import io.github.rupakc.travelplanner.feature.results.sections.EmergencyCardSectionContent
import io.github.rupakc.travelplanner.feature.results.sections.EventsSectionContent
import io.github.rupakc.travelplanner.feature.results.sections.ForexSectionContent
import io.github.rupakc.travelplanner.feature.results.sections.GettingAroundSectionContent
import io.github.rupakc.travelplanner.feature.results.sections.InsuranceSectionContent
import io.github.rupakc.travelplanner.feature.results.sections.PlacesToSeeSectionContent
import io.github.rupakc.travelplanner.feature.results.sections.SimSectionContent
import io.github.rupakc.travelplanner.feature.results.sections.TipsSectionContent
import io.github.rupakc.travelplanner.feature.results.sections.VisaSectionContent
import io.github.rupakc.travelplanner.feature.results.sections.WalkingToursSectionContent
import io.github.rupakc.travelplanner.feature.results.sections.WeatherSectionContent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** Read-only and add-to-plan info sections rendered from the recorded contract fixture. */
@RunWith(AndroidJUnit4::class)
@Config(application = Application::class)
class InfoSectionsUiTest {
    @get:Rule val compose = createComposeRule()

    private var screen by mutableStateOf<(@Composable () -> Unit)?>(null)
    private var darkTheme by mutableStateOf(false)

    /** Sets (or swaps) the content under test inside a scrollable, themed frame; setContent runs once per test. */
    private fun show(dark: Boolean = false, content: @Composable () -> Unit) {
        val first = screen == null
        darkTheme = dark
        screen = content
        if (first) {
            compose.setContent {
                TravelTheme(themeMode = if (darkTheme) ThemeMode.DARK else ThemeMode.LIGHT) {
                    Column(Modifier.verticalScroll(rememberScrollState())) { screen?.invoke() }
                }
            }
        }
        compose.waitForIdle()
    }

    @Test
    fun `weather renders the fixture day, the estimate note and the poor-weather alert`() {
        show { WeatherSectionContent(fixture(SectionId.WEATHER), FakeSectionActions()) }
        compose.onNodeWithContentDescription("Sunny", substring = true).assertExists()
        compose.onNodeWithText("Historical climate estimate", substring = true).assertDoesNotExist()

        val estimate =
            WeatherData(
                days = listOf(WeatherDay("2027-05-02", null, "Showers", 80, 19.0, 13.0, 6.2, isPoor = true)),
                poorWeatherDayCount = 1,
                source = "llm-estimate",
            )
        show(dark = true) { WeatherSectionContent(estimate, FakeSectionActions()) }
        compose.onNodeWithText("Historical climate estimate — actual conditions may vary").assertExists()
        compose.onNodeWithText("1 day with poor weather — outdoor activities may be affected").assertExists()
        compose.onNodeWithContentDescription("Poor weather", substring = true).assertExists()
    }

    @Test
    fun `weather shows seasonal advice per destination from advice_by_city`() {
        val data =
            WeatherData(
                days =
                    listOf(
                        WeatherDay("2027-05-01", "Lisbon, Portugal", "Sunny", 0, 24.0, 15.0, 0.0),
                        WeatherDay("2027-05-03", "Porto, Portugal", "Cloudy", 3, 18.0, 12.0, 0.0),
                    ),
                adviceByCity =
                    mapOf(
                        "Lisbon, Portugal" to WeatherAdvice("May is mild and dry.", "April is cooler.", "April to June."),
                        "Porto, Portugal" to WeatherAdvice("Showers linger.", "March is wetter.", "Late spring onward."),
                    ),
            )
        show { WeatherSectionContent(data, FakeSectionActions()) }
        compose.onNodeWithText("May is mild and dry.").performScrollTo().assertExists()
        compose.onNodeWithText("Late spring onward.").performScrollTo().assertExists()
    }

    @Test
    fun `weather shows single-destination advice with a heading`() {
        val data =
            WeatherData(
                days = listOf(WeatherDay("2027-05-01", "Lisbon", "Sunny", 0, 24.0, 15.0, 0.0)),
                advice = WeatherAdvice("May is mild and dry.", "April is cooler.", "April to June."),
            )
        show { WeatherSectionContent(data, FakeSectionActions()) }
        compose.onNodeWithText("Seasonal advice").performScrollTo().assertExists()
        compose.onNodeWithText("May is mild and dry.").performScrollTo().assertExists()
    }

    @Test
    fun `packing shows baggage guidance above the list with the airline reminder`() {
        val data =
            PackingListData(
                categories = listOf(PackingCategory("Documents", "📄", items = listOf(PackingItem("Passport", true)))),
                baggage =
                    PackingBaggage(
                        carryOn = "1 cabin bag up to 8 kg.",
                        checked = "1 checked bag up to 23 kg.",
                        notes = listOf("Liquids limited to 100 ml."),
                        airlines = listOf("TAP Air Portugal"),
                    ),
            )
        show { PackingBody(data, null, {}) }
        compose.onNodeWithText("1 cabin bag up to 8 kg.", substring = true).performScrollTo().assertExists()
        compose.onNodeWithText("1 checked bag up to 23 kg.", substring = true).performScrollTo().assertExists()
        compose.onNodeWithText("confirm the exact allowance", substring = true).performScrollTo().assertExists()
        // No `sources` on this fixture → the Sources list is omitted entirely (old-backend feature-detection).
        compose.onNodeWithText("Sources").assertDoesNotExist()
    }

    @Test
    fun `packing renders verified baggage source links and distinguishes airline from authority by label`() {
        val data =
            PackingListData(
                categories = listOf(PackingCategory("Documents", "📄", items = listOf(PackingItem("Passport", true)))),
                baggage =
                    PackingBaggage(
                        carryOn = "1 cabin bag up to 8 kg.",
                        sources =
                            listOf(
                                BaggageSource("TAP Air Portugal baggage policy", "https://www.flytap.com", "airline"),
                                BaggageSource("IATA baggage guidance", "https://www.iata.org", "authority"),
                            ),
                    ),
            )
        show { PackingBody(data, null, {}) }
        compose.onNodeWithText("Sources").performScrollTo().assertExists()
        // Airline vs authority is distinguished by a text label, not colour alone.
        compose.onNodeWithText("Airline").performScrollTo().assertExists()
        compose.onNodeWithText("Authority").performScrollTo().assertExists()
        compose.onNodeWithContentDescription("Open TAP Air Portugal baggage policy — Airline (opens in browser)").performScrollTo().assertExists()
        compose.onNodeWithContentDescription("Open IATA baggage guidance — Authority (opens in browser)").performScrollTo().assertExists()
    }

    @Test
    fun `packing drops baggage sources with a non-http link so no fabricated link is shown`() {
        val data =
            PackingListData(
                categories = listOf(PackingCategory("Documents", "📄", items = listOf(PackingItem("Passport", true)))),
                baggage =
                    PackingBaggage(
                        carryOn = "1 cabin bag up to 8 kg.",
                        sources = listOf(BaggageSource("Not a real link", "javascript:alert(1)", "airline")),
                    ),
            )
        show { PackingBody(data, null, {}) }
        compose.onNodeWithText("1 cabin bag up to 8 kg.", substring = true).performScrollTo().assertExists()
        compose.onNodeWithText("Sources").assertDoesNotExist()
    }

    @Test
    fun `places shows free entry and toggles add to plan`() {
        val actions = FakeSectionActions()
        show { PlacesToSeeSectionContent(fixture(SectionId.PLACES_TO_SEE), actions) }
        compose.onNodeWithText("Senso-ji").assertExists()
        compose.onNodeWithText("Free entry").assertExists()
        compose.onNodeWithContentDescription("Add Senso-ji to My Plan").performScrollTo().performClick()
        assertEquals(listOf("Senso-ji"), actions.value.placesToSee.map { it.name })
        compose.onNodeWithContentDescription("Remove Senso-ji from My Plan").assert(SemanticsMatcher.expectValue(SemanticsProperties.Selected, true))
    }

    @Test
    fun `places empty copy`() {
        show { PlacesToSeeSectionContent(PlacesData(), FakeSectionActions()) }
        compose.onNodeWithText("No places found").assertExists()
    }

    @Test
    fun `places show the domestic day-trip pill, the cross-border pill, or neither`() {
        val domestic = PlacesData(results = listOf(PlaceToSee(name = "Sintra", dayTrip = true)))
        show { PlacesToSeeSectionContent(domestic, FakeSectionActions()) }
        compose.onNodeWithText("Day trip").assertExists()
        compose.onNodeWithText("International day trip").assertDoesNotExist()

        val crossBorder = PlacesData(results = listOf(PlaceToSee(name = "Bratislava", dayTrip = true, crossBorder = true)))
        show { PlacesToSeeSectionContent(crossBorder, FakeSectionActions()) }
        compose.onNodeWithText("International day trip").assertExists()
        compose.onNodeWithText("Day trip").assertDoesNotExist()

        val neither = PlacesData(results = listOf(PlaceToSee(name = "Senso-ji")))
        show { PlacesToSeeSectionContent(neither, FakeSectionActions()) }
        compose.onNodeWithText("Day trip").assertDoesNotExist()
        compose.onNodeWithText("International day trip").assertDoesNotExist()
    }

    @Test
    fun `activities show the domestic day-trip pill, the cross-border pill, or neither`() {
        val actions = FakeSectionActions()
        val domestic = ActivitiesData(results = listOf(Activity(name = "Sintra tour", dayTrip = true)))
        show { ActivitiesSectionContent(domestic, actions) }
        compose.onNodeWithText("Day trip").assertExists()
        compose.onNodeWithText("International day trip").assertDoesNotExist()

        val crossBorder = ActivitiesData(results = listOf(Activity(name = "Bratislava tour", dayTrip = true, crossBorder = true)))
        show { ActivitiesSectionContent(crossBorder, actions) }
        compose.onNodeWithText("International day trip").assertExists()
        compose.onNodeWithText("Day trip").assertDoesNotExist()

        val neither = ActivitiesData(results = listOf(Activity(name = "City walk")))
        show { ActivitiesSectionContent(neither, actions) }
        compose.onNodeWithText("Day trip").assertDoesNotExist()
        compose.onNodeWithText("International day trip").assertDoesNotExist()
    }

    @Test
    fun `walking tours show top pick, open the provider page and add by url`() {
        val actions = FakeSectionActions()
        show { WalkingToursSectionContent(fixture(SectionId.WALKING_TOURS), actions) }
        compose.onNodeWithText("Asakusa free tour").assertExists()
        compose.onNodeWithText("Top pick").assertExists()
        compose.onNodeWithText("View on GuruWalk ↗").performScrollTo().performClick()
        assertEquals(listOf("https://www.guruwalk.com/tokyo/1"), actions.opened)
        compose.onNodeWithContentDescription("Add Asakusa free tour to My Plan").performScrollTo().performClick()
        assertEquals(listOf("https://www.guruwalk.com/tokyo/1"), actions.value.walkingTours.map { it.url })
    }

    @Test
    fun `walking tours empty and error copy`() {
        show { WalkingToursSectionContent(WalkingToursData(), FakeSectionActions()) }
        compose.onNodeWithText("No free walking tours", substring = true).assertExists()
        show { WalkingToursSectionContent(WalkingToursData(error = "timed out"), FakeSectionActions()) }
        compose.onNodeWithText("Couldn't reach the walking-tour sites this time — the rest of your plan is unaffected.").assertExists()
    }

    @Test
    fun `events explain the typical-season marker to TalkBack`() {
        show(dark = true) { EventsSectionContent(fixture(SectionId.EVENTS), FakeSectionActions()) }
        compose.onNodeWithText("Cherry blossom season").assertExists()
        compose.onNodeWithContentDescription("typical season — exact dates may vary", substring = true).assertExists()
        compose.onNodeWithText("🌿 Nature").assertExists()
    }

    @Test
    fun `events empty and error copy`() {
        show { EventsSectionContent(EventsData(), FakeSectionActions()) }
        compose.onNodeWithText("No notable events found during your dates.").assertExists()
        show { EventsSectionContent(EventsData(error = "x"), FakeSectionActions()) }
        compose.onNodeWithText("Couldn't check local events this time — the rest of your plan is unaffected.").assertExists()
    }

    @Test
    fun `events link to the real page, then source_url, else a labelled find-online search`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        // A model url wins: the card's source button opens it.
        val withUrl = TravelEvent(name = "Festa", category = "festival", url = "https://tickets.example/festa")
        show { EventsSectionContent(EventsData(results = listOf(withUrl)), FakeSectionActions()) }
        compose.onNodeWithContentDescription("View and book Festa").performScrollTo().performClick()
        assertEquals("https://tickets.example/festa", shadowOf(app).nextStartedActivity?.data?.toString())
        // No model url, but a verifier-found source_url: the card opens that real page.
        val withSource = TravelEvent(name = "Fair", category = "market", sourceUrl = "https://city.example/fair")
        show { EventsSectionContent(EventsData(results = listOf(withSource)), FakeSectionActions()) }
        compose.onNodeWithContentDescription("View and book Fair").performScrollTo().performClick()
        assertEquals("https://city.example/fair", shadowOf(app).nextStartedActivity?.data?.toString())
        // Neither url nor source_url: a labelled "Find online" web search, never an empty or fabricated link.
        show { EventsSectionContent(EventsData(results = listOf(TravelEvent(name = "Parade", category = "festival"))), FakeSectionActions()) }
        compose.onNodeWithText("Find online").performScrollTo().assertExists()
        compose.onNodeWithContentDescription("Find Parade online").performScrollTo().performClick()
        val opened = shadowOf(app).nextStartedActivity?.data?.toString().orEmpty()
        assertTrue(opened.startsWith("https://www.google.com/search?q="))
        assertTrue(opened.contains("Parade"))
    }

    @Test
    fun `a plan-around disruption also links a source`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        // Parity with web: a "Plan around these" disruption is a listed item, so it carries a linked source too.
        val strike = TravelEvent(name = "Transit Strike", category = "other", impact = "consider")
        show { EventsSectionContent(EventsData(results = listOf(strike)), FakeSectionActions()) }
        compose.onNodeWithContentDescription("Find Transit Strike online").performScrollTo().performClick()
        val opened = shadowOf(app).nextStartedActivity?.data?.toString().orEmpty()
        assertTrue(opened.startsWith("https://www.google.com/search?q="))
        assertTrue(opened.contains("Transit"))
    }

    @Test
    fun `visa shows type, tiles, health, customs and the fallback`() {
        val actions = FakeSectionActions()
        show { VisaSectionContent(fixture(SectionId.VISA), actions) }
        compose.onNodeWithText("VISA FREE").assertExists()
        compose.onNodeWithText("90 days").assertExists()
        compose.onNodeWithText("Free").assertExists()
        compose.onNodeWithText("Hepatitis A").assertExists()
        compose.onNodeWithText("Narcotics").assertExists()
        compose.onNodeWithText("Official Source").performScrollTo().performClick()
        assertEquals(listOf("https://www.mofa.go.jp"), actions.opened)
        show { VisaSectionContent(VisaData(), FakeSectionActions()) }
        compose.onNodeWithText("Visa info unavailable — check your government's official travel portal").assertExists()
    }

    @Test
    fun `sim is a single selection`() {
        val actions = FakeSectionActions()
        show { SimSectionContent(fixture(SectionId.SIM), actions) }
        compose.onNodeWithText("10GB data").assertExists()
        compose.onNodeWithText("30 days validity").assertExists()
        compose.onNodeWithContentDescription("Add Airalo Moshi Moshi to My Plan").performScrollTo().performClick()
        assertEquals("Airalo", actions.value.sim?.provider)
        show { SimSectionContent(SimData(), FakeSectionActions()) }
        compose.onNodeWithText("No SIM plans found — check local carriers on arrival").assertExists()
    }

    @Test
    fun `sim v2 renders portable wifi and starlink with location tags`() {
        val data =
            SimData(
                portableWifi =
                    PortableWifi(
                        available = true,
                        items =
                            listOf(
                                PortableWifiItem(
                                    name = "NINJA WiFi",
                                    type = "rental",
                                    providerLocation = "Narita & Haneda counters",
                                    priceInfo = "≈¥900/day",
                                    coverage = "nationwide 4G/5G",
                                    device = "pocket router, up to 10 devices",
                                    locations = listOf("Osaka"),
                                ),
                            ),
                        notes = "Pocket WiFi suits groups.",
                    ),
                starlink =
                    Starlink(
                        available = true,
                        service = "Roam",
                        locations = listOf("Japan"),
                        notes = "Needs a dish + active subscription.",
                        asOf = "2026",
                    ),
            )
        show { SimSectionContent(data, FakeSectionActions()) }
        // Portable WiFi block with its details.
        compose.onNodeWithText("Portable WiFi & Pocket Routers").performScrollTo().assertExists()
        compose.onNodeWithText("NINJA WiFi").performScrollTo().assertExists()
        compose.onNodeWithText("≈¥900/day").performScrollTo().assertExists()
        compose.onNodeWithText("Rental").performScrollTo().assertExists()
        // Starlink block: an availability line, the service, the as-of label and notes.
        compose.onNodeWithText("Starlink Satellite Internet").performScrollTo().assertExists()
        compose.onNodeWithText("Available").performScrollTo().assertExists()
        compose.onNodeWithText("Coverage as of 2026").performScrollTo().assertExists()
        compose.onNodeWithText("Needs a dish + active subscription.").performScrollTo().assertExists()
        // Informational location-tag chips render in each block (not trust badges).
        compose.onNodeWithText("Osaka").performScrollTo().assertExists()
        compose.onNodeWithText("Japan").performScrollTo().assertExists()
    }

    @Test
    fun `sim v2 shows starlink uncertain state honestly when available is null`() {
        val data =
            SimData(
                starlink =
                    Starlink(
                        available = null,
                        locations = listOf("Bhutan"),
                        notes = "Coverage could not be confirmed.",
                        asOf = "2026",
                    ),
            )
        show { SimSectionContent(data, FakeSectionActions()) }
        compose.onNodeWithText("Coverage unconfirmed").performScrollTo().assertExists()
        compose.onNodeWithText("Available").assertDoesNotExist()
        compose.onNodeWithText("Not available").assertDoesNotExist()
        compose.onNodeWithText("Coverage as of 2026").performScrollTo().assertExists()
    }

    @Test
    fun `sim v2 renders extras even when there are no plans and hides empty objects`() {
        val onlyExtras =
            SimData(starlink = Starlink(available = false, locations = listOf("Antarctica"), asOf = "2026"))
        show { SimSectionContent(onlyExtras, FakeSectionActions()) }
        // No plans, but the Starlink block still shows and the empty message does not.
        compose.onNodeWithText("No SIM plans found — check local carriers on arrival").assertDoesNotExist()
        compose.onNodeWithText("Not available").performScrollTo().assertExists()
        // Empty connectivity objects collapse back to the empty state.
        show { SimSectionContent(SimData(portableWifi = PortableWifi(), starlink = Starlink()), FakeSectionActions()) }
        compose.onNodeWithText("No SIM plans found — check local carriers on arrival").assertExists()
        compose.onNodeWithText("Portable WiFi & Pocket Routers").assertDoesNotExist()
        compose.onNodeWithText("Starlink Satellite Internet").assertDoesNotExist()
    }

    @Test
    fun `sim v2_1 portable-wifi and starlink cards add the mapped transport option to the plan`() {
        val actions = FakeSectionActions()
        val data =
            SimData(
                portableWifi =
                    PortableWifi(
                        available = true,
                        items =
                            listOf(
                                PortableWifiItem(
                                    name = "NINJA WiFi",
                                    type = "rental",
                                    priceInfo = "≈¥900/day",
                                    tips = "Reserve online",
                                    bookingUrl = "https://ninjawifi.example/book",
                                ),
                            ),
                    ),
                starlink = Starlink(available = true, service = "Roam", notes = "Needs a dish + active subscription.", asOf = "2026"),
            )
        show { SimSectionContent(data, actions) }
        compose.onNodeWithContentDescription("Add NINJA WiFi to My Plan").performScrollTo().performClick()
        compose.onNodeWithContentDescription("Add Starlink Satellite Internet (Roam) to My Plan").performScrollTo().performClick()
        val added = actions.value.gettingAround
        // Portable WiFi mapping: type=pocket_wifi, scope=portable_wifi, price/tips/booking carried through; sim selection untouched.
        val ninja = added.single { it.name == "NINJA WiFi" }
        assertEquals("pocket_wifi", ninja.type)
        assertEquals("portable_wifi", ninja.scope)
        assertEquals("≈¥900/day", ninja.priceInfo)
        assertEquals("Reserve online", ninja.tips)
        assertEquals("https://ninjawifi.example/book", ninja.bookingUrl)
        // Starlink mapping: English product name (+ service), type=satellite_internet, scope=starlink, notes→tips, no booking url.
        val starlink = added.single { it.scope == "starlink" }
        assertEquals("Starlink Satellite Internet (Roam)", starlink.name)
        assertEquals("satellite_internet", starlink.type)
        assertEquals("Needs a dish + active subscription.", starlink.tips)
        assertNull(starlink.bookingUrl)
        assertNull(actions.value.sim)
    }

    @Test
    fun `sim v2_1 starlink add is hidden unless coverage is genuinely available`() {
        // false: an unavailable service is never addable to a plan.
        show { SimSectionContent(SimData(starlink = Starlink(available = false, asOf = "2026")), FakeSectionActions()) }
        compose.onNodeWithContentDescription("Add Starlink Satellite Internet to My Plan").assertDoesNotExist()
        // null (coverage unconfirmed): still not addable (honest uncertainty, never a guessed selection).
        show { SimSectionContent(SimData(starlink = Starlink(available = null, asOf = "2026")), FakeSectionActions()) }
        compose.onNodeWithContentDescription("Add Starlink Satellite Internet to My Plan").assertDoesNotExist()
    }

    @Test
    fun `sim v2 connectivity cards render grounded sources and open them`() {
        val actions = FakeSectionActions()
        val data =
            SimData(
                portableWifi =
                    PortableWifi(
                        available = true,
                        items =
                            listOf(
                                PortableWifiItem(
                                    name = "NINJA WiFi",
                                    sources =
                                        listOf(
                                            SimSource(title = "NINJA WiFi rentals", url = "https://ninjawifi.example", publisher = "NINJA WiFi"),
                                            SimSource(title = "not a link", url = "ftp://bad.example", publisher = "Nope"),
                                        ),
                                ),
                            ),
                    ),
                starlink =
                    Starlink(
                        available = true,
                        asOf = "2026",
                        sources = listOf(SimSource(title = "Starlink map", url = "https://www.starlink.com/map", publisher = "Starlink")),
                    ),
            )
        show { SimSectionContent(data, actions) }
        // A "Sources" heading renders on each connectivity card that has at least one clean http(s) source.
        compose.onAllNodesWithText("Sources").fetchSemanticsNodes().let { assertEquals(2, it.size) }
        // The Starlink source (publisher label) is tappable and opens its clean https url.
        compose.onNodeWithText("Starlink").performScrollTo().performClick()
        // The non-http source is dropped (never shown, never opened); only the clean https sources are tappable.
        compose.onNodeWithText("ftp://bad.example").assertDoesNotExist()
        compose.onNodeWithText("Nope").assertDoesNotExist()
        assertEquals(listOf("https://www.starlink.com/map"), actions.opened)
    }

    @Test
    fun `tips carry a visible severity label`() {
        show { TipsSectionContent(fixture(SectionId.TIPS), FakeSectionActions()) }
        compose.onNodeWithText("Carry cash").assertExists()
        compose.onNodeWithText("Info").assertExists()
        show { TipsSectionContent(TipsData(), FakeSectionActions()) }
        compose.onNodeWithText("No travel tips available yet").assertExists()
    }

    @Test
    fun `tips category filter is multi-select and defaults to showing all`() {
        val data =
            TipsData(
                tips =
                    listOf(
                        Tip(title = "Carry cash", body = "Cash-only shops are common.", category = "money", severity = "info"),
                        Tip(title = "Mind your bag", body = "Pickpockets work crowds.", category = "safety", severity = "warning"),
                    ),
            )
        show { TipsSectionContent(data, FakeSectionActions()) }
        // One chip per category (count in the label) plus an "All" chip; nothing selected shows all tips.
        compose.onNodeWithText("All").assertExists()
        compose.onNodeWithText("money (1)").assertExists()
        compose.onNodeWithText("safety (1)").assertExists()
        compose.onNodeWithText("Carry cash").assertExists()
        compose.onNodeWithText("Mind your bag").assertExists()
        // Selecting one category narrows to just that category's tips.
        compose.onNodeWithText("safety (1)").performClick()
        compose.onNodeWithText("Mind your bag").assertExists()
        compose.onNodeWithText("Carry cash").assertDoesNotExist()
        // Adding a second category shows the union (multi-select).
        compose.onNodeWithText("money (1)").performClick()
        compose.onNodeWithText("Mind your bag").assertExists()
        compose.onNodeWithText("Carry cash").assertExists()
        // The "All" chip clears the selection back to showing everything.
        compose.onNodeWithText("All").performClick()
        compose.onNodeWithText("Carry cash").assertExists()
        compose.onNodeWithText("Mind your bag").assertExists()
    }

    @Test
    fun `emergency number tiles open the dialer`() {
        show { EmergencyCardSectionContent(fixture(SectionId.EMERGENCY_CARD), FakeSectionActions()) }
        compose.onNodeWithContentDescription("Call Police, 110").performClick()
        val intent = shadowOf(ApplicationProvider.getApplicationContext<Application>()).nextStartedActivity
        assertEquals(Intent.ACTION_DIAL, intent.action)
        assertEquals("tel:110", intent.data.toString())
        compose.onNodeWithContentDescription("Tourist Police, no number listed").assertExists()
    }

    @Test
    fun `emergency card fallback`() {
        show { EmergencyCardSectionContent(EmergencyCardData(), FakeSectionActions()) }
        compose.onNodeWithText("Emergency information unavailable").assertExists()
    }

    @Test
    fun `getting around groups and tags`() {
        val actions = FakeSectionActions()
        show { GettingAroundSectionContent(fixture(SectionId.GETTING_AROUND), actions) }
        compose.onNodeWithText("In the City").assertExists()
        compose.onNodeWithText("MRT").assertExists()
        compose.onNodeWithContentDescription("Add Tokyo Metro to My Plan").performScrollTo().performClick()
        assertEquals(listOf("Tokyo Metro"), actions.value.gettingAround.map { it.name })
        show { GettingAroundSectionContent(GettingAroundData(), FakeSectionActions()) }
        compose.onNodeWithText("No transport info available — check local transit apps on arrival").assertExists()
    }

    @Test
    fun `getting around v2 renders rental cars and airport transfers`() {
        val data =
            GettingAroundData(
                rentalCars =
                    RentalCars(
                        available = true,
                        items =
                            listOf(
                                RentalCarItem(
                                    name = "Hertz",
                                    location = "Airport, Arrivals",
                                    priceInfo = "from ≈€40/day",
                                    requirements = "Home licence; min age 21",
                                    bookingUrl = "https://www.hertz.com",
                                ),
                            ),
                        notes = "Drives on the right; motorway tolls common.",
                    ),
                airportTransfers =
                    listOf(
                        AirportTransfer(
                            airport = "CDG",
                            airportName = "Paris Charles de Gaulle",
                            options = listOf(TransferOption(mode = "train", name = "RER B", duration = "≈35 min", priceInfo = "≈€11.80")),
                            notes = "The same options run city→airport in reverse.",
                        ),
                    ),
            )
        show { GettingAroundSectionContent(data, FakeSectionActions()) }
        compose.onNodeWithText("Rental cars").assertExists()
        compose.onNodeWithText("Hertz").performScrollTo().assertExists()
        compose.onNodeWithText("Driving:", substring = true).performScrollTo().assertExists()
        compose.onNodeWithText("Airport ↔ city center").performScrollTo().assertExists()
        compose.onNodeWithText("Paris Charles de Gaulle (CDG)").performScrollTo().assertExists()
        compose.onNodeWithText("RER B").performScrollTo().assertExists()
        compose.onNodeWithText("Runs both ways:", substring = true).performScrollTo().assertExists()
    }

    @Test
    fun `getting around v2 shows not-practical when renting is unavailable and hides absent subsections`() {
        val data =
            GettingAroundData(
                rentalCars = RentalCars(available = false, notes = "The center is walkable and parking is scarce."),
            )
        show { GettingAroundSectionContent(data, FakeSectionActions()) }
        compose.onNodeWithText("Renting a car isn't really practical here", substring = true).performScrollTo().assertExists()
        // No transfers supplied, so that subsection's heading never appears.
        compose.onAllNodesWithText("Airport ↔ city center").fetchSemanticsNodes().let { assertTrue(it.isEmpty()) }
    }

    @Test
    fun `getting around v2_1 rental and transfer cards add the mapped transport option to the plan`() {
        val actions = FakeSectionActions()
        val car = RentalCarItem(name = "Hertz", priceInfo = "from ≈€40/day", tips = "Book ahead", bookingUrl = "https://www.hertz.com")
        val rer = TransferOption(mode = "train", name = "RER B", priceInfo = "≈€11.80", hours = "05:00–23:50", howTo = "Follow the signs")
        val data =
            GettingAroundData(
                rentalCars = RentalCars(available = true, items = listOf(car)),
                airportTransfers = listOf(AirportTransfer(airport = "CDG", airportName = "Paris Charles de Gaulle", options = listOf(rer))),
            )
        show { GettingAroundSectionContent(data, actions) }
        compose.onNodeWithContentDescription("Add Hertz to My Plan").performScrollTo().performClick()
        compose.onNodeWithContentDescription("Add RER B (CDG) to My Plan").performScrollTo().performClick()
        val added = actions.value.gettingAround
        // Rental mapping: type=car_rental, scope=rental, price/tips/booking carried through.
        val hertz = added.single { it.name == "Hertz" }
        assertEquals("car_rental", hertz.type)
        assertEquals("rental", hertz.scope)
        assertEquals("from ≈€40/day", hertz.priceInfo)
        assertEquals("Book ahead", hertz.tips)
        assertEquals("https://www.hertz.com", hertz.bookingUrl)
        // Transfer mapping: airport-qualified name, type=mode, scope=airport_transfer, hours→operating_hours, how_to→tips.
        val addedRer = added.single { it.name == "RER B (CDG)" }
        assertEquals("train", addedRer.type)
        assertEquals("airport_transfer", addedRer.scope)
        assertEquals("≈€11.80", addedRer.priceInfo)
        assertEquals("05:00–23:50", addedRer.operatingHours)
        assertEquals("Follow the signs", addedRer.tips)
    }

    @Test
    fun `getting around v2_1 transfer option renders grounded sources and contact and opens them`() {
        val actions = FakeSectionActions()
        val data =
            GettingAroundData(
                airportTransfers =
                    listOf(
                        AirportTransfer(
                            airport = "CDG",
                            options =
                                listOf(
                                    TransferOption(
                                        mode = "train",
                                        name = "RER B",
                                        sources =
                                            listOf(
                                                TransferSource(title = "RER B timetable", url = "https://www.ratp.fr/en/rer-b", publisher = "RATP"),
                                            ),
                                        contact = TransferContact(website = "https://www.ratp.fr", phone = "+33 1 23 45 67 89", email = "info@ratp.fr"),
                                    ),
                                ),
                        ),
                    ),
            )
        show { GettingAroundSectionContent(data, actions) }
        compose.onNodeWithText("Sources").performScrollTo().assertExists()
        compose.onNodeWithText("RATP").performScrollTo().performClick()
        compose.onNodeWithText("Contact").performScrollTo().assertExists()
        compose.onNodeWithText("+33 1 23 45 67 89", substring = true).performScrollTo().assertExists()
        compose.onNodeWithText("info@ratp.fr", substring = true).performScrollTo().assertExists()
        compose.onNodeWithText("Website").performScrollTo().performClick()
        assertEquals(listOf("https://www.ratp.fr/en/rer-b", "https://www.ratp.fr"), actions.opened)
    }

    @Test
    fun `getting around v2_1 transfer option without sources or contact shows neither row`() {
        val data =
            GettingAroundData(
                airportTransfers = listOf(AirportTransfer(airport = "CDG", options = listOf(TransferOption(mode = "train", name = "RER B")))),
            )
        show { GettingAroundSectionContent(data, FakeSectionActions()) }
        compose.onNodeWithText("RER B").performScrollTo().assertExists()
        compose.onNodeWithText("Sources").assertDoesNotExist()
        compose.onNodeWithText("Contact").assertDoesNotExist()
    }

    @Test
    fun `forex shows currency and rates, else the fallback`() {
        show(dark = true) { ForexSectionContent(fixture(SectionId.FOREX), FakeSectionActions()) }
        compose.onNodeWithText("Japanese yen (JPY) ¥").assertExists()
        compose.onNodeWithText("151.2").assertExists()
        show { ForexSectionContent(ForexData(), FakeSectionActions()) }
        compose.onNodeWithText("Currency info unavailable — check xe.com for live rates").assertExists()
    }

    @Test
    fun `insurance renders ranked cards with pills and adds to plan`() {
        val actions = FakeSectionActions()
        val data =
            InsuranceData(
                results =
                    listOf(
                        InsurancePlan(
                            name = "Nomad Explorer",
                            provider = "SafetyWing",
                            planType = "Comprehensive",
                            priceUsd = 48.0,
                            rating = 4.6,
                            reviewCount = 1243,
                            familyCoverage = true,
                            coverageHighlights = listOf("COVID cover"),
                            deductible = "$250",
                            bookingUrl = "https://example.org/sw",
                        ),
                        InsurancePlan(name = "TravelCare Plus", provider = "Allianz", seniorCoverage = true, infoUrl = "https://example.org/az"),
                    ),
            )
        show { InsuranceSectionContent(data, actions) }
        compose.onNodeWithText("Nomad Explorer").assertExists()
        compose.onNodeWithText("SafetyWing").assertExists()
        // The top-ranked card is badged as the best personalization match.
        compose.onNodeWithText("Best match").assertExists()
        compose.onNodeWithText("Comprehensive").assertExists()
        compose.onNodeWithText("Family coverage").performScrollTo().assertExists()
        compose.onNodeWithText("Senior coverage").performScrollTo().assertExists()
        compose.onNodeWithText("COVID cover").performScrollTo().assertExists()
        compose.onNodeWithContentDescription("Add Nomad Explorer to My Plan").performScrollTo().performClick()
        assertEquals(listOf("SafetyWing"), actions.value.insurance.map { it.provider })
    }

    @Test
    fun `insurance view details opens a thorough sheet`() {
        val data =
            InsuranceData(
                results =
                    listOf(
                        InsurancePlan(
                            name = "Nomad Explorer",
                            provider = "SafetyWing",
                            coverage = mapOf("medical" to "$250,000"),
                            inclusions = listOf("Emergency medical"),
                            exclusions = listOf("Pre-existing conditions"),
                            description = "Flexible cover for long trips.",
                        ),
                    ),
            )
        show { InsuranceSectionContent(data, FakeSectionActions()) }
        compose.onNodeWithContentDescription("View details for Nomad Explorer").performScrollTo().performClick()
        compose.waitForIdle()
        // Row titles are exact; coverage/exclusion entries are rendered as bullets ("• …"), so match by substring.
        compose.onNodeWithText("Coverage").assertExists()
        compose.onNodeWithText("Medical: $250,000", substring = true).assertExists()
        compose.onNodeWithText("Exclusions").assertExists()
        compose.onNodeWithText("Pre-existing conditions", substring = true).assertExists()
    }

    @Test
    fun `insurance opens a grounded source and drops a non-http one`() {
        val actions = FakeSectionActions()
        val data =
            InsuranceData(
                results =
                    listOf(
                        InsurancePlan(
                            name = "Nomad Explorer",
                            provider = "SafetyWing",
                            sources =
                                listOf(
                                    InsuranceSource(title = "Coverage details", url = "https://example.org/sw", publisher = "SafetyWing Docs"),
                                    InsuranceSource(title = "bad", url = "ftp://bad.example", publisher = "Nope"),
                                ),
                        ),
                    ),
            )
        show { InsuranceSectionContent(data, actions) }
        compose.onNodeWithText("Sources").performScrollTo().assertExists()
        compose.onNodeWithText("SafetyWing Docs").performScrollTo().performClick()
        compose.onNodeWithText("Nope").assertDoesNotExist()
        assertEquals(listOf("https://example.org/sw"), actions.opened)
    }

    @Test
    fun `insurance renders grounded provider contact and opens the website`() {
        val actions = FakeSectionActions()
        val data =
            InsuranceData(
                results =
                    listOf(
                        InsurancePlan(
                            name = "Nomad Explorer",
                            provider = "SafetyWing",
                            contact =
                                InsuranceContact(
                                    website = "https://example.org/sw",
                                    phone = "+1 555 0100",
                                    email = "help@example.org",
                                ),
                        ),
                    ),
            )
        show { InsuranceSectionContent(data, actions) }
        compose.onNodeWithText("Contact").performScrollTo().assertExists()
        // Phone/email are shown only because the backend grounded them (never fabricated).
        compose.onNodeWithText("+1 555 0100", substring = true).performScrollTo().assertExists()
        compose.onNodeWithText("help@example.org", substring = true).performScrollTo().assertExists()
        compose.onNodeWithText("Website").performScrollTo().performClick()
        assertEquals(listOf("https://example.org/sw"), actions.opened)
    }

    @Test
    fun `insurance empty copy`() {
        show { InsuranceSectionContent(InsuranceData(), FakeSectionActions()) }
        compose.onNodeWithText("No travel insurance options found", substring = true).assertExists()
    }

    @Test
    fun `no external link is opened for non-http urls`() {
        assertNull(safeHttpUrl("intent://evil"))
        assertTrue(FakeSectionActions().opened.isEmpty())
    }
}
