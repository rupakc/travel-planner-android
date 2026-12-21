package io.github.rupakc.travelplanner.core.model.section

import io.github.rupakc.travelplanner.core.model.json.TravelJson
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Contract C2/C3 flight fields (`booking_links`, `airline_url`, `verification`) decode; old and malformed payloads stay safe. */
class FlightBookingLinksDecodeTest {
    private fun flights(json: String): FlightsData =
        SectionDecoder.decode(SectionId.FLIGHTS, TravelJson.parseToJsonElement(json).jsonObject) as FlightsData

    @Test
    fun `booking links, airline url and verification decode`() {
        val flight =
            flights(
                """{"results":[{"price_usd":812,"booking_url":"https://www.google.com/travel/flights?q=x",
                  "booking_links":[
                    {"provider":"google_flights","label":"Google Flights","url":"https://www.google.com/travel/flights?q=x"},
                    {"provider":"skyscanner","label":"Skyscanner","url":"https://www.skyscanner.com/transport/flights/jfk/hnd/270501/270508/?adultsv2=1"},
                    {"provider":"kayak","label":"Kayak","url":"https://www.kayak.com/flights/JFK-HND/2027-05-01/2027-05-08?sort=bestflight_a"}],
                  "airline_url":"https://www.ana.co.jp/",
                  "verification":{"status":"verified","passed":2,"total":3,"verifiers":[{"id":"web_search","label":"Web search","status":"pass"}]},
                  "outbound":{"airline":"ANA","flight_number":"NH9"}}]}""",
            ).results.single()
        assertEquals(listOf("google_flights", "skyscanner", "kayak"), flight.bookingLinks.map { it.provider })
        assertEquals("Skyscanner", flight.bookingLinks[1].label)
        assertTrue(flight.bookingLinks.all { it.isOpenable })
        assertEquals("https://www.ana.co.jp/", flight.airlineUrl)
        assertEquals("verified", flight.verification?.status)
        assertEquals(2, flight.verification?.passed)
        assertEquals("web_search", flight.verification?.verifiers?.single()?.id)
        // The raw object is kept, so My Plan round-trips the new keys losslessly.
        assertTrue(flight.raw.containsKey("booking_links"))
    }

    @Test
    fun `an older backend without the new fields still decodes`() {
        val flight = flights("""{"results":[{"price_usd":300,"booking_url":"https://www.google.com/travel/flights"}]}""").results.single()
        assertTrue(flight.bookingLinks.isEmpty())
        assertNull(flight.airlineUrl)
        assertNull(flight.verification)
    }

    @Test
    fun `malformed booking links are skipped without dropping the flight`() {
        val data =
            flights(
                """{"results":[
                  {"price_usd":1,"booking_links":["https://x.example",null,{"provider":"kayak","url":"https://www.kayak.com/flights/A-B/2027-01-01"},{"url":["bad"]}]},
                  {"price_usd":2,"booking_links":"https://not-a-list.example"},
                  {"price_usd":3,"booking_links":null,"verification":"yes"}]}""",
            )
        assertEquals(3, data.results.size)
        assertNull(data.results[2].verification)
        assertEquals(listOf("kayak"), data.results[0].bookingLinks.map { it.provider })
        assertTrue(data.results[1].bookingLinks.isEmpty())
        assertTrue(data.results[2].bookingLinks.isEmpty())
    }

    @Test
    fun `only http and https links are openable`() {
        assertTrue(BookingLink(url = " https://a.example ").isOpenable)
        assertTrue(BookingLink(url = "HTTP://a.example").isOpenable)
        assertFalse(BookingLink(url = "javascript:alert(1)").isOpenable)
        assertFalse(BookingLink(url = "intent://x").isOpenable)
        assertFalse(BookingLink(url = "  ").isOpenable)
        assertFalse(BookingLink().isOpenable)
    }
}
