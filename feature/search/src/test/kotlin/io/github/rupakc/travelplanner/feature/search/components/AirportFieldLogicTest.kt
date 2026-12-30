package io.github.rupakc.travelplanner.feature.search.components

import io.github.rupakc.travelplanner.core.model.reference.Airport
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

/** The From/To/stop field maps a city pick to the typed town and an airport pick to its code (web parity). */
class AirportFieldLogicTest {
    private val city =
        Airport(kind = "city", id = 1580541, name = "Hoi An", country = "Vietnam", countryCode = "VN", admin1 = "Da Nang City", airports = listOf("DAD"))
    private val airport =
        Airport(iataCode = "DAD", name = "Da Nang International Airport", city = "Da Nang", country = "Vietnam", countryCode = "VN", kind = "airport")

    @Test
    fun `a city pick emits the typed city string, not a code`() {
        assertEquals("Hoi An, Vietnam", airportFieldValue(city))
        assertEquals("Hoi An, Vietnam", airportFieldDisplay(city))
    }

    @Test
    fun `an airport pick still emits its code and the familiar display`() {
        assertEquals("DAD", airportFieldValue(airport))
        assertEquals("DAD — Da Nang, Vietnam", airportFieldDisplay(airport))
    }

    @Test
    fun `row keys are stable and never collide for same-named towns`() {
        assertEquals("city:1580541", airportRowKey(city))
        assertEquals("DAD", airportRowKey(airport))
        assertNotEquals(airportRowKey(city), airportRowKey(city.copy(id = 9999999)))
    }

    @Test
    fun `a city with no country falls back to just the town`() {
        assertEquals("Hoi An", airportFieldValue(city.copy(country = null)))
    }
}
