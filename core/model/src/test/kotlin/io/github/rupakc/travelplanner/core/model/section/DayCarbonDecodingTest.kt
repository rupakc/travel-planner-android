package io.github.rupakc.travelplanner.core.model.section

import io.github.rupakc.travelplanner.core.model.json.TravelJson
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test

/** An itinerary day's additive `carbon` (and the itinerary's `carbon_total_kg`) decode; odd values never fail the day. */
class DayCarbonDecodingTest {
    @Test
    fun `day carbon decodes`() {
        val data =
            TravelJson.decodeFromString(
                ItineraryData.serializer(),
                """{"carbon_total_kg":24.6,"days":[{"day_number":1,"daily_estimated_cost_usd":45,
                "carbon":{"kg":12.3,"breakdown":{"transport":2.1,"activities":0.4,"stay":9.8,"flights":0},"method":"estimate","basis":"DESNZ 2026"}}]}""",
            )
        val carbon = data.days.single().carbon!!
        assertEquals(12.3, carbon.kg!!, 0.0)
        assertEquals(9.8, carbon.breakdown.getValue("stay")!!, 0.0)
        assertEquals("estimate", carbon.method)
        assertEquals(24.6, data.carbonTotalKg!!, 0.0)
    }

    @Test
    fun `absent or odd carbon leaves the day intact and is not encoded`() {
        val data =
            TravelJson.decodeFromString(
                ItineraryData.serializer(),
                """{"days":[{"day_number":1,"carbon":"n/a"},{"day_number":2,"carbon":null},{"day_number":3}]}""",
            )
        assertEquals(listOf(1, 2, 3), data.days.map { it.dayNumber })
        data.days.forEach { assertNull(it.carbon) }
        val encoded = TravelJson.encodeToString(ItineraryDay.serializer(), data.days.last())
        assertFalse("carbon" in encoded)
    }
}
