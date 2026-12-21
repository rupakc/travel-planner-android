package io.github.rupakc.travelplanner.core.model.section

import io.github.rupakc.travelplanner.core.model.json.TravelJson
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** C7: the adversarial itinerary loop's additive stress-test fields decode; an older payload stays as before. */
class StressTestOptimizationDecodeTest {
    private val loop =
        """{"overall":"amber","summary":"Two frictions left.","score":74,
           "findings":[
             {"id":"pacing-museums-day-2","severity":"medium","category":"pacing","day_number":2,
              "title":"Three museums back to back","issue":"Day 2 stacks three museums.","detail":"Day 2 stacks three museums.",
              "suggestion":"Move one to Day 3."},
             {"id":"visa-deadline","severity":"high","category":"visa","title":"Visa may not arrive in time",
              "detail":"Processing takes 15 days.","suggestion":"Apply today.","unresolved":true}
           ],
           "mitigated":[{"id":"timing-late-arrival-day-1","title":"Late arrival clashes with a 09:00 tour","severity":"high",
                         "resolution":"Tour moved to Day 2 morning."}],
           "iterations":2,"revisions":1}"""

    @Test
    fun `loop fields decode through the section decoder`() {
        val data = SectionDecoder.decode(SectionId.STRESS_TEST, Json.parseToJsonElement(loop).jsonObject) as StressTestData
        assertEquals(2, data.iterations)
        assertEquals(1, data.revisions)
        assertEquals(
            listOf(MitigatedFinding("timing-late-arrival-day-1", "Late arrival clashes with a 09:00 tour", "high", "Tour moved to Day 2 morning.")),
            data.mitigated,
        )
        val (medium, high) = data.findings
        assertEquals("pacing-museums-day-2", medium.id)
        assertEquals("Three museums back to back", medium.title)
        assertEquals("Day 2 stacks three museums.", medium.detail)
        assertEquals("Move one to Day 3.", medium.suggestion)
        assertNull(medium.unresolved)
        assertEquals(true, high.unresolved)
    }

    @Test
    fun `an older payload has no mitigated list and keeps its findings`() {
        val old =
            TravelJson.decodeFromString(
                StressTestData.serializer(),
                """{"overall":"amber","score":72,"findings":[{"severity":"high","category":"pacing","issue":"Jet lag","suggestion":"Start later"}]}""",
            )
        assertNull(old.mitigated)
        assertNull(old.iterations)
        val f = old.findings.single()
        assertEquals("Jet lag", f.issue)
        assertNull(f.id)
        assertNull(f.title)
        assertNull(f.unresolved)
    }

    @Test
    fun `an empty mitigated list is kept distinct from absent`() {
        val data = TravelJson.decodeFromString(StressTestData.serializer(), """{"findings":[],"mitigated":[],"iterations":"1"}""")
        assertTrue(data.mitigated!!.isEmpty())
        assertEquals(1, data.iterations)
    }

    @Test
    fun `the loop fields round-trip`() {
        val data = TravelJson.decodeFromString(StressTestData.serializer(), loop)
        assertEquals(data, TravelJson.decodeFromString(StressTestData.serializer(), TravelJson.encodeToString(StressTestData.serializer(), data)))
    }
}
