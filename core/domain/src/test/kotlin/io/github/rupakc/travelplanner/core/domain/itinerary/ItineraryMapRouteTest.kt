package io.github.rupakc.travelplanner.core.domain.itinerary

import io.github.rupakc.travelplanner.core.model.section.ItineraryDay
import io.github.rupakc.travelplanner.core.model.section.ItinerarySlot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ItineraryMapRouteTest {
    private fun slot(name: String, lat: Double?, lng: Double?, fromLink: Boolean? = null, city: String? = null, day: Int? = null) =
        ItinerarySlot(activity = name, lat = lat, lng = lng, fromLink = fromLink, city = city, dayNumber = day)

    private fun day(n: Int, vararg slots: ItinerarySlot, city: String? = null) = ItineraryDay(dayNumber = n, city = city, slots = slots.toList())

    @Test
    fun `slots without coordinates are skipped`() {
        val stops = ItineraryMapRoute.stops(listOf(day(1, slot("a", 1.0, 1.0), slot("b", null, 2.0), slot("c", 3.0, null))))
        assertEquals(listOf("a"), stops.map { it.activity })
    }

    @Test
    fun `out of range and non finite coordinates are rejected`() {
        val stops =
            ItineraryMapRoute.stops(
                listOf(
                    day(
                        1,
                        slot("lat", 91.0, 0.0),
                        slot("lng", 0.0, -181.0),
                        slot("nan", Double.NaN, 0.0),
                        slot("inf", 0.0, Double.POSITIVE_INFINITY),
                        slot("edge", 90.0, 180.0),
                    ),
                ),
            )
        assertEquals(listOf("edge"), stops.map { it.activity })
    }

    @Test
    fun `empty days give no stops`() {
        assertTrue(ItineraryMapRoute.stops(emptyList()).isEmpty())
        assertTrue(ItineraryMapRoute.stops(listOf(day(1))).isEmpty())
    }

    @Test
    fun `a day is ordered nearest neighbour from its first stop`() {
        val stops = ItineraryMapRoute.stops(listOf(day(1, slot("a", 0.0, 0.0), slot("far", 0.0, 10.0), slot("near", 0.0, 1.0))))
        assertEquals(listOf("a", "near", "far"), stops.map { it.activity })
    }

    @Test
    fun `two or fewer stops keep their order`() {
        val stops = ItineraryMapRoute.stops(listOf(day(1, slot("x", 0.0, 10.0), slot("y", 0.0, 0.0))))
        assertEquals(listOf("x", "y"), stops.map { it.activity })
    }

    @Test
    fun `days are concatenated in order and ordered independently`() {
        val stops =
            ItineraryMapRoute.stops(
                listOf(
                    day(1, slot("d1a", 0.0, 0.0), slot("d1b", 0.0, 1.0)),
                    day(2, slot("d2a", 50.0, 50.0), slot("d2far", 50.0, 60.0), slot("d2near", 50.0, 51.0)),
                ),
            )
        assertEquals(listOf("d1a", "d1b", "d2a", "d2near", "d2far"), stops.map { it.activity })
    }

    @Test
    fun `fields propagate with day and city fallbacks`() {
        val stops =
            ItineraryMapRoute.stops(
                listOf(day(3, slot("link", 1.0, 2.0, fromLink = true), slot("own", 3.0, 4.0, city = "Porto", day = 7), city = "Lisbon")),
            )
        assertEquals(true, stops[0].fromLink)
        assertEquals(3, stops[0].dayNumber)
        assertEquals("Lisbon", stops[0].city)
        assertEquals(false, stops[1].fromLink)
        assertEquals(7, stops[1].dayNumber)
        assertEquals("Porto", stops[1].city)
        assertEquals(3.0, stops[1].lat, 0.0)
        assertEquals(4.0, stops[1].lng, 0.0)
    }
}
