package io.github.rupakc.travelplanner.core.model.carbon

import io.github.rupakc.travelplanner.core.model.json.TravelJson
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** The Carbon planner's additive `targets_hint` / `suggested_appetite` decode as the backend sends them, and are optional. */
class CarbonTargetsDecodingTest {
    @Test
    fun `targets hint and suggested appetite decode`() {
        val f =
            TravelJson.decodeFromString(
                CarbonFootprint.serializer(),
                """{"total_kg":300,"suggested_appetite":0.56,
                "targets_hint":{"current_kg":300,"floor_kg":180.5,"method":"estimate","categories":[
                  {"key":"flights","target_key":"flights","current_kg":200,"floor_kg":120,
                   "levers":[{"code":"economy_cabin","label":"Fly economy","kg_after":150,"saving_kg":50,"params":{}},"junk"]},
                  {"key":"ground","target_key":"transport","current_kg":40,"floor_kg":"12.5","levers":[]},
                  {"key":"stays","target_key":"stays","current_kg":60,"floor_kg":60,"levers":[],"note_code":"hotel_country_average"},
                  7]}}""",
            )
        val hint = f.targetsHint!!
        assertEquals(180.5, hint.floorKg!!, 0.0)
        assertEquals(listOf("flights", "ground", "stays"), hint.categories.map { it.key })
        assertEquals("transport", hint.categories[1].targetKey)
        assertEquals(12.5, hint.categories[1].floorKg!!, 0.0)
        assertEquals("economy_cabin", hint.categories[0].levers.single().code)
        assertEquals("hotel_country_average", hint.categories[2].noteCode)
        assertEquals(0.56, f.suggestedAppetite!!, 0.0)
    }

    @Test
    fun `older answers and odd hints decode without the planner fields`() {
        val old = TravelJson.decodeFromString(CarbonFootprint.serializer(), """{"total_kg":1}""")
        assertNull(old.targetsHint)
        assertNull(old.suggestedAppetite)
        val odd = TravelJson.decodeFromString(CarbonFootprint.serializer(), """{"total_kg":1,"targets_hint":"soon","suggested_appetite":"n/a"}""")
        assertNull(odd.targetsHint)
        assertNull(odd.suggestedAppetite)
        assertEquals(1.0, odd.totalKg!!, 0.0)
    }
}
