package io.github.rupakc.travelplanner.core.model.reference

import io.github.rupakc.travelplanner.core.model.json.TravelJson
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Wire shape of `GET /api/airports/search` rows: legacy airport rows, and the
 * `include=places` city rows (so an airport-less town like Hoi An is pickable).
 */
class AirportDecodeTest {
    @Test
    fun `an airport row decodes as before with no city fields`() {
        val a =
            TravelJson.decodeFromString(
                Airport.serializer(),
                """{"iata_code":"DAD","name":"Da Nang International Airport","city":"Da Nang","country":"Vietnam","country_code":"VN","kind":"airport"}""",
            )
        assertEquals("DAD", a.iataCode)
        assertEquals("airport", a.kind)
        assertNull(a.id)
        assertNull(a.admin1)
        assertTrue(a.airports.isEmpty())
    }

    @Test
    fun `a city row decodes with its region name, geonames id and mapped airports`() {
        val a =
            TravelJson.decodeFromString(
                Airport.serializer(),
                """{"kind":"city","id":1580541,"name":"Hoi An","country":"Vietnam","country_code":"VN","admin1":"Da Nang City","airports":["DAD"]}""",
            )
        assertEquals("city", a.kind)
        assertEquals(1580541, a.id)
        assertEquals("Hoi An", a.name)
        assertEquals("Da Nang City", a.admin1)
        assertEquals(listOf("DAD"), a.airports)
        assertNull(a.iataCode)
    }

    @Test
    fun `a legacy row without a kind still decodes (older backend)`() {
        val a =
            TravelJson.decodeFromString(
                Airport.serializer(),
                """{"iata_code":"JFK","name":"John F. Kennedy Intl","city":"New York","country":"United States","country_code":"US"}""",
            )
        assertEquals("JFK", a.iataCode)
        assertNull(a.kind)
        assertTrue(a.airports.isEmpty())
    }
}
