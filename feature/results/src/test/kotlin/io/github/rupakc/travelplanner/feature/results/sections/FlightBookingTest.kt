package io.github.rupakc.travelplanner.feature.results.sections

import android.app.Application
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.rupakc.travelplanner.core.designsystem.theme.TravelTheme
import io.github.rupakc.travelplanner.core.model.json.TravelJson
import io.github.rupakc.travelplanner.core.model.section.BookingLink
import io.github.rupakc.travelplanner.core.model.section.Flight
import io.github.rupakc.travelplanner.core.model.section.FlightLeg
import io.github.rupakc.travelplanner.core.model.section.FlightsData
import io.github.rupakc.travelplanner.core.model.settings.ThemeMode
import io.github.rupakc.travelplanner.feature.results.sections.commerce.flightBookingTargets
import io.github.rupakc.travelplanner.feature.results.sections.commerce.isOneWay
import io.github.rupakc.travelplanner.feature.results.sections.commerce.providerFromUrl
import io.github.rupakc.travelplanner.feature.results.sections.commerce.visibleReturnLeg
import io.github.rupakc.travelplanner.feature.results.sections.info.FakeSectionActions
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** Flight booking deep links (contract C2): Book → route + dates URL, provider caption, compare links, one-way cards. */
@RunWith(AndroidJUnit4::class)
@Config(application = Application::class, qualifiers = "w411dp-h1700dp")
class FlightBookingTest {
    @get:Rule val compose = createComposeRule()

    private fun render(json: String) {
        val data = TravelJson.decodeFromString(FlightsData.serializer(), json)
        compose.setContent {
            TravelTheme(themeMode = ThemeMode.LIGHT) {
                Column(Modifier.verticalScroll(rememberScrollState())) { FlightsSectionContent(data, FakeSectionActions()) }
            }
        }
        compose.waitForIdle()
    }

    private fun nextOpenedUrl(): String? =
        shadowOf(ApplicationProvider.getApplicationContext<Application>()).nextStartedActivity?.data?.toString()

    @Test
    fun `round trip shows Book via Google Flights and compare links that open their deep links`() {
        render(
            """{"trip_type":"round_trip","results":[{"price_usd":812,"trip_type":"round_trip",
              "booking_url":"$GOOGLE_RT",
              "booking_links":[
                {"provider":"google_flights","label":"Google Flights","url":"$GOOGLE_RT"},
                {"provider":"skyscanner","label":"Skyscanner","url":"$SKY_RT"},
                {"provider":"kayak","label":"Kayak","url":"$KAYAK_RT"}],
              "airline_url":"https://www.ana.co.jp/",
              "outbound":{"airline":"ANA","flight_number":"NH9","origin":"JFK","destination":"HND"},
              "return":{"airline":"ANA","flight_number":"NH10","origin":"HND","destination":"JFK"}}]}""",
        )
        compose.onNodeWithText("via Google Flights", useUnmergedTree = true).assertExists()
        compose.onNodeWithText("Compare on", useUnmergedTree = true).assertExists()
        compose.onAllNodesWithTag("flight_compare_link", useUnmergedTree = true).assertCountEquals(2)
        compose.onNodeWithText("Round-trip", useUnmergedTree = true).assertExists()
        compose.onNodeWithText("Return", useUnmergedTree = true).assertExists()

        compose.onNodeWithContentDescription("Compare ANA NH9 on Skyscanner").performScrollTo().performClick()
        assertEquals(SKY_RT, nextOpenedUrl())
        compose.onNodeWithContentDescription("Compare ANA NH9 on Kayak").performScrollTo().performClick()
        assertEquals(KAYAK_RT, nextOpenedUrl())
        compose.onNodeWithContentDescription("Open the airline website for ANA NH9").performScrollTo().performClick()
        assertEquals("https://www.ana.co.jp/", nextOpenedUrl())
    }

    @Test
    fun `Book opens the route and dates deep link`() {
        render(
            """{"results":[{"price_usd":812,"booking_url":"$GOOGLE_RT",
              "outbound":{"airline":"ANA","flight_number":"NH9"},"return":{"airline":"ANA","flight_number":"NH10"}}]}""",
        )
        compose.onNodeWithText("via Google Flights", useUnmergedTree = true).assertExists()
        compose.onAllNodesWithText("View & book", useUnmergedTree = true)[0].performScrollTo().performClick()
        assertEquals(GOOGLE_RT, nextOpenedUrl())
    }

    @Test
    fun `one-way flight shows the One-way chip and no return block`() {
        render(
            """{"trip_type":"one_way","results":[{"price_usd":420,"trip_type":"one_way",
              "booking_url":"$GOOGLE_OW","return":{},
              "booking_links":[{"provider":"skyscanner","label":"Skyscanner","url":"$SKY_OW"}],
              "outbound":{"airline":"TAP","flight_number":"TP202","origin":"EWR","destination":"LIS"}}]}""",
        )
        compose.onNodeWithText("One-way", useUnmergedTree = true).assertExists()
        compose.onNodeWithText("Return", useUnmergedTree = true).assertDoesNotExist()
        compose.onNodeWithText("Depart", useUnmergedTree = true).assertExists()
        compose.onAllNodesWithTag("flight_compare_link", useUnmergedTree = true).assertCountEquals(1)
    }

    @Test
    fun `a flight without booking links still renders, with no compare row`() {
        render("""{"results":[{"price_usd":300,"outbound":{"airline":"KLM","flight_number":"KL642"}}]}""")
        compose.onNodeWithText("Compare on", useUnmergedTree = true).assertDoesNotExist()
        compose.onAllNodesWithTag("flight_book_provider", useUnmergedTree = true).assertCountEquals(0)
        compose.onAllNodesWithTag("flight_airline_link", useUnmergedTree = true).assertCountEquals(0)
    }

    @Test
    fun `targets prefer booking_url, de-duplicate providers and drop non-http links`() {
        val flight =
            Flight(
                bookingUrl = " $GOOGLE_RT ",
                bookingLinks =
                    listOf(
                        BookingLink("google_flights", "Google Flights", GOOGLE_RT),
                        BookingLink("skyscanner", null, SKY_RT),
                        BookingLink("skyscanner", "Skyscanner", SKY_RT),
                        BookingLink("kayak", "Kayak", "javascript:alert(1)"),
                        BookingLink("other", null, "https://example.com/x"),
                    ),
                airlineUrl = "ftp://airline.example",
            )
        val t = flightBookingTargets(flight)
        assertEquals(GOOGLE_RT, t.primaryUrl)
        assertEquals("Google Flights", t.primaryProvider)
        assertEquals(listOf("Skyscanner"), t.compare.map { it.name })
        assertEquals(SKY_RT, t.compare.single().url)
        assertNull(t.airlineUrl)
    }

    @Test
    fun `without booking_url the first openable booking link becomes Book`() {
        val t = flightBookingTargets(Flight(bookingLinks = listOf(BookingLink("kayak", "Kayak", "mailto:x"), BookingLink("skyscanner", "Skyscanner", SKY_OW))))
        assertEquals(SKY_OW, t.primaryUrl)
        assertEquals("Skyscanner", t.primaryProvider)
        assertTrue(t.compare.isEmpty())
        assertNull(flightBookingTargets(Flight()).primaryUrl)
    }

    @Test
    fun `provider names come from the URL host only for known sites`() {
        assertEquals("Google Flights", providerFromUrl(GOOGLE_RT))
        assertEquals("Skyscanner", providerFromUrl("https://www.skyscanner.co.uk/transport/flights/lhr/cdg/270501/"))
        assertEquals("Kayak", providerFromUrl(KAYAK_RT))
        assertNull(providerFromUrl("https://www.google.com/search?q=flights"))
        assertNull(providerFromUrl("https://airline.example/book"))
        assertNull(providerFromUrl(null))
    }

    @Test
    fun `empty or one-way return legs are never shown`() {
        val ret = FlightLeg(airline = "ANA", flightNumber = "NH10")
        assertFalse(Flight(returnLeg = ret).isOneWay)
        assertEquals(ret, Flight(returnLeg = ret).visibleReturnLeg())
        assertTrue(Flight(returnLeg = FlightLeg()).isOneWay)
        assertNull(Flight(tripType = "one_way", returnLeg = ret).visibleReturnLeg())
        assertTrue(Flight().isOneWay)
    }

    private companion object {
        const val GOOGLE_RT =
            "https://www.google.com/travel/flights?q=Flights%20to%20HND%20from%20JFK%20on%202027-05-01%20through%202027-05-08&hl=en"
        const val GOOGLE_OW = "https://www.google.com/travel/flights?q=Flights%20to%20LIS%20from%20EWR%20on%202027-05-01%20oneway&hl=en"
        const val SKY_RT = "https://www.skyscanner.com/transport/flights/jfk/hnd/270501/270508/?adultsv2=2"
        const val SKY_OW = "https://www.skyscanner.com/transport/flights/ewr/lis/270501/?adultsv2=1"
        const val KAYAK_RT = "https://www.kayak.com/flights/JFK-HND/2027-05-01/2027-05-08?sort=bestflight_a"
    }
}
