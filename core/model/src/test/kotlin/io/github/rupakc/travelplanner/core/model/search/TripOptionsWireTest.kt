package io.github.rupakc.travelplanner.core.model.search

import io.github.rupakc.travelplanner.core.model.config.ClientConfigDto
import io.github.rupakc.travelplanner.core.model.json.TravelJson
import io.github.rupakc.travelplanner.core.model.preferences.Preferences
import io.github.rupakc.travelplanner.core.model.preferences.RecentSearchIn
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.double
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Wire shape of the trip options (contract C1): snake_case names, defaults, nulls omitted, old payloads decode. */
class TripOptionsWireTest {
    private val base = TravelSearchRequest(origin = "NYC", destination = "Tokyo", departureDate = "2027-04-01", nationality = "American")

    private fun encode(request: TravelSearchRequest): JsonObject = TravelJson.encodeToJsonElement(TravelSearchRequest.serializer(), request).jsonObject

    @Test
    fun `defaults are sent like serendipity and the re-plan fields are omitted`() {
        val json = encode(base)
        assertEquals("round_trip", json.getValue("trip_type").jsonPrimitive.content)
        assertEquals(0.5, json.getValue("carbon_appetite").jsonPrimitive.double, 0.0)
        assertEquals(0.5, json.getValue("serendipity").jsonPrimitive.double, 0.0)
        assertFalse("carbon_target_kg" in json)
        assertFalse("carbon_targets" in json)
        assertFalse("optimizations" in json)
        assertFalse("transport_modes" in json)
    }

    @Test
    fun `transport_modes is sent as a snake_case array only when set`() {
        assertFalse("transport_modes" in encode(base.copy(transportModes = null)))
        val json = encode(base.copy(transportModes = listOf("train", "bus")))
        assertEquals(listOf("train", "bus"), json.getValue("transport_modes").jsonArray.map { it.jsonPrimitive.content })
    }

    @Test
    fun `every trip option uses its snake_case name`() {
        val json =
            encode(
                base.copy(
                    tripType = TravelSearchRequest.TRIP_ONE_WAY,
                    carbonAppetite = 0.2,
                    carbonTargetKg = 850.0,
                    carbonTargets = mapOf("flights" to 600.0, "stays" to 120.0),
                    optimizations = listOf(SelectedOptimization(id = "pace-day-2", title = "Lighter day 2", detail = "Move the museum", category = "pacing")),
                ),
            )
        assertEquals("one_way", json.getValue("trip_type").jsonPrimitive.content)
        assertEquals(0.2, json.getValue("carbon_appetite").jsonPrimitive.double, 0.0)
        assertEquals(850.0, json.getValue("carbon_target_kg").jsonPrimitive.double, 0.0)
        assertEquals(600.0, json.getValue("carbon_targets").jsonObject.getValue("flights").jsonPrimitive.double, 0.0)
        val opt = json.getValue("optimizations").jsonArray.single().jsonObject
        assertEquals(setOf("id", "title", "detail", "category"), opt.keys)
        assertEquals("pace-day-2", opt.getValue("id").jsonPrimitive.content)
    }

    @Test
    fun `an optimization without detail or category omits them`() {
        val opt = encode(base.copy(optimizations = listOf(SelectedOptimization("a", "Title")))).getValue("optimizations").jsonArray.single().jsonObject
        assertEquals(setOf("id", "title"), opt.keys)
    }

    @Test
    fun `a request without the new fields decodes to today's defaults`() {
        val legacyJson = """{"origin":"NYC","destination":"Tokyo","departure_date":"2027-04-01","nationality":"American"}"""
        val old = TravelJson.decodeFromString(TravelSearchRequest.serializer(), legacyJson)
        assertEquals(TravelSearchRequest.TRIP_ROUND, old.tripType)
        assertEquals(TravelSearchRequest.CARBON_APPETITE_DEFAULT, old.carbonAppetite, 0.0)
        assertNull(old.carbonTargetKg)
        assertNull(old.carbonTargets)
        assertNull(old.optimizations)
        // And it round-trips with the new fields set.
        val full = base.copy(tripType = "one_way", carbonAppetite = 0.9, carbonTargets = mapOf("food" to 30.0))
        assertEquals(full, TravelJson.decodeFromString(TravelSearchRequest.serializer(), TravelJson.encodeToString(TravelSearchRequest.serializer(), full)))
    }

    @Test
    fun `preferences send trip options only when known`() {
        val unknown = TravelJson.encodeToJsonElement(Preferences.serializer(), Preferences(username = "a")).jsonObject
        assertFalse("trip_type" in unknown)
        assertFalse("carbon_appetite" in unknown)
        val known = TravelJson.decodeFromString(Preferences.serializer(), """{"trip_type":"one_way","carbon_appetite":0.25}""")
        assertEquals("one_way", known.tripType)
        assertEquals(0.25, known.carbonAppetite!!, 0.0)
        val sent = TravelJson.encodeToJsonElement(Preferences.serializer(), known).jsonObject
        assertEquals("one_way", sent.getValue("trip_type").jsonPrimitive.content)
        assertEquals(0.25, sent.getValue("carbon_appetite").jsonPrimitive.double, 0.0)
    }

    @Test
    fun `recent searches carry trip options and older ones decode to null`() {
        val legacy = TravelJson.decodeFromString(RecentSearchIn.serializer(), """{"origin":"A","destination":"B","departure_date":"2027-01-01"}""")
        assertNull(legacy.tripType)
        assertNull(legacy.carbonAppetite)
        val json = TravelJson.encodeToJsonElement(RecentSearchIn.serializer(), legacy.copy(tripType = "one_way", carbonAppetite = 0.1)).jsonObject
        assertEquals("one_way", json.getValue("trip_type").jsonPrimitive.content)
        assertEquals(0.1, json.getValue("carbon_appetite").jsonPrimitive.double, 0.0)
    }

    @Test
    fun `client config trip-option flags default to off and read the backend's booleans`() {
        val old = TravelJson.decodeFromString(ClientConfigDto.serializer(), """{"features":{"accounts":true}}""").features!!
        assertFalse(old.tripType == true)
        assertFalse(old.carbonAppetite == true)
        assertFalse(old.carbonReplan == true)
        assertFalse(old.optimizationReplan == true)
        assertNull(old.itemImages) // absent on older backends
        val now =
            TravelJson
                .decodeFromString(
                    ClientConfigDto.serializer(),
                    """{"features":{"trip_type":true,"carbon_appetite":1,"carbon_replan":"true","optimization_replan":true,"item_images":0}}""",
                ).features!!
        assertTrue(now.tripType == true)
        assertTrue(now.carbonAppetite == true)
        assertTrue(now.carbonReplan == true)
        assertTrue(now.optimizationReplan == true)
        assertEquals(0, now.itemImages) // hero images off by default on the free infra
    }
}
