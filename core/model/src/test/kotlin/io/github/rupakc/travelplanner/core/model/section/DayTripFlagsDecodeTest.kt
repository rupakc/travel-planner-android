package io.github.rupakc.travelplanner.core.model.section

import io.github.rupakc.travelplanner.core.model.json.TravelJson
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The `day_trip` / `cross_border` flags on activities and places decode, default to null and tolerate junk (web↔Android day-trip pills). */
class DayTripFlagsDecodeTest {
    @Test
    fun `day_trip and cross_border decode to true on activities and places`() {
        val activity =
            TravelJson.decodeFromString(
                ActivitiesData.serializer(),
                """{"results":[{"name":"Sintra","day_trip":true,"cross_border":true}]}""",
            ).results.single()
        val place =
            TravelJson.decodeFromString(
                PlacesData.serializer(),
                """{"results":[{"name":"Bratislava","day_trip":true,"cross_border":true}]}""",
            ).results.single()
        assertTrue(activity.dayTrip == true && activity.crossBorder == true)
        assertTrue(place.dayTrip == true && place.crossBorder == true)
    }

    @Test
    fun `absent day-trip flags default to null on older backends`() {
        val activity = TravelJson.decodeFromString(ActivitiesData.serializer(), """{"results":[{"name":"A"}]}""").results.single()
        val place = TravelJson.decodeFromString(PlacesData.serializer(), """{"results":[{"name":"P"}]}""").results.single()
        assertNull(activity.dayTrip)
        assertNull(activity.crossBorder)
        assertNull(place.dayTrip)
        assertNull(place.crossBorder)
    }

    @Test
    fun `unparseable day-trip flags become null, never dropping the item`() {
        val activity =
            TravelJson.decodeFromString(
                ActivitiesData.serializer(),
                """{"results":[{"name":"A","day_trip":"nope","cross_border":[1,2]}]}""",
            ).results.single()
        val place =
            TravelJson.decodeFromString(
                PlacesData.serializer(),
                """{"results":[{"name":"P","day_trip":"maybe","cross_border":{}}]}""",
            ).results.single()
        assertNull(activity.dayTrip)
        assertNull(activity.crossBorder)
        assertNull(place.dayTrip)
        assertNull(place.crossBorder)
    }
}
