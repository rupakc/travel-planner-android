package io.github.rupakc.travelplanner.core.domain.itinerary

import io.github.rupakc.travelplanner.core.model.section.ItineraryDay
import io.github.rupakc.travelplanner.core.model.section.ItinerarySlot
import kotlin.math.abs

/** One pin on the trip map: a slot with valid coordinates plus what the marker and its a11y text need. */
data class MapStop(
    val lat: Double,
    val lng: Double,
    val activity: String?,
    val location: String?,
    val timeOfDay: String?,
    val dayNumber: Int?,
    val city: String?,
    val fromLink: Boolean,
)

/** Builds the ordered stops of the trip map (web `TripMap.jsx`): valid coordinates only, nearest-neighbour order within each day. */
object ItineraryMapRoute {
    private const val MAX_LAT = 90.0
    private const val MAX_LNG = 180.0
    private const val SHORT_ROUTE = 2

    /** Stops of every day in day order; each day's stops are re-ordered nearest-neighbour from its first valid stop. */
    fun stops(days: List<ItineraryDay>): List<MapStop> = days.flatMap { day -> nearestNeighbour(day.slots.mapNotNull { toStop(day, it) }) }

    internal fun nearestNeighbour(stops: List<MapStop>): List<MapStop> {
        if (stops.size <= SHORT_ROUTE) return stops
        val visited = BooleanArray(stops.size)
        val result = mutableListOf(stops[0])
        visited[0] = true
        var current = 0
        repeat(stops.size - 1) {
            var best = -1
            var min = Double.POSITIVE_INFINITY
            for (j in stops.indices) {
                if (visited[j]) continue
                val d = haversineKm(stops[current].lat, stops[current].lng, stops[j].lat, stops[j].lng)
                if (d < min) {
                    min = d
                    best = j
                }
            }
            if (best == -1) return result
            visited[best] = true
            result.add(stops[best])
            current = best
        }
        return result
    }

    private fun toStop(day: ItineraryDay, slot: ItinerarySlot): MapStop? {
        val lat = slot.lat?.takeIf { it.isFinite() } ?: return null
        val lng = slot.lng?.takeIf { it.isFinite() } ?: return null
        if (abs(lat) > MAX_LAT || abs(lng) > MAX_LNG) return null
        return MapStop(
            lat = lat,
            lng = lng,
            activity = slot.activity,
            location = slot.location,
            timeOfDay = slot.timeOfDay,
            dayNumber = slot.dayNumber ?: day.dayNumber,
            city = slot.city ?: day.city,
            fromLink = slot.fromLink == true,
        )
    }
}
