package io.github.rupakc.travelplanner.core.model.search

import io.github.rupakc.travelplanner.core.model.search.TravelSearchRequest.Companion.wantsFlights
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The flight/ground split that drives flight suppression and the transport section (mirrors web transportModes.js). */
class TransportModesTest {
    @Test
    fun `no modes chosen means flights, today's default`() {
        assertTrue(wantsFlights(null))
        assertTrue(wantsFlights(emptyList()))
    }

    @Test
    fun `flight anywhere in the set means flights`() {
        assertTrue(wantsFlights(listOf("flight")))
        assertTrue(wantsFlights(listOf("train", "flight")))
    }

    @Test
    fun `only ground modes means no flights`() {
        assertFalse(wantsFlights(listOf("train")))
        assertFalse(wantsFlights(listOf("train", "bus", "car")))
    }

    @Test
    fun `the pickable modes are flight, train, bus, car in web order`() {
        assertEquals(listOf("flight", "train", "bus", "car"), TravelSearchRequest.TRANSPORT_MODES)
    }
}
