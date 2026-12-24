package io.github.rupakc.travelplanner.core.model.section

import io.github.rupakc.travelplanner.core.model.json.TravelJson
import io.github.rupakc.travelplanner.core.model.stream.EventDecoder
import io.github.rupakc.travelplanner.core.model.stream.SearchEvent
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

    private val reviewed =
        """{"overall":"amber","score":52,
           "findings":[
             {"id":"timing-museum-closed","severity":"high","category":"timing","title":"Closed on Monday","unresolved":true,
              "actionable_in_itinerary":true},
             {"id":"visa-too-slow","severity":"high","category":"visa","title":"Visa takes 30 days","suggestion":"Apply today.",
              "unresolved":true,"advisory":true,"actionable_in_itinerary":false}
           ],
           "mitigated":[{"id":"pacing-day-2","title":"Day 2 overloaded","severity":"high","resolution":"Moved “Louvre” from Day 2 to Day 3.",
                         "fix":{"code":"moved","activity":"Louvre","from_day":2,"to_day":"3"}}],
           "iterations":4,"revisions":2,"rounds":5,"max_rounds":5,"resolved":false,"stop_reason":"cap","fallback":true}"""

    @Test
    fun `the review loop's fields decode`() {
        val data = SectionDecoder.decode(SectionId.STRESS_TEST, Json.parseToJsonElement(reviewed).jsonObject) as StressTestData
        assertEquals(5, data.rounds)
        assertEquals(5, data.maxRounds)
        assertEquals(false, data.resolved)
        val (openIssue, advisory) = data.findings
        assertNull(openIssue.advisory)
        assertEquals(true, openIssue.unresolved)
        assertEquals(true, advisory.advisory)
        assertEquals(MitigatedFix(code = "moved", activity = "Louvre", fromDay = 2, toDay = 3), data.mitigated!!.single().fix)
    }

    @Test
    fun `a payload from before the review loop says nothing about how it ended`() {
        val data = TravelJson.decodeFromString(StressTestData.serializer(), loop)
        assertNull(data.rounds)
        assertNull(data.maxRounds)
        assertNull(data.resolved)
        assertNull(data.findings.last().advisory)
        assertNull(data.mitigated!!.single().fix)
    }

    @Test
    fun `the review's progress decodes from agent_status, and an older event has none`() {
        val event =
            EventDecoder.decodeSearch(
                """{"type":"agent_status","agent":"stress_test","status":"searching","phase":"revising","round":3,"max_rounds":5,"high":2}""",
            )
        assertEquals(SearchEvent.AgentStatus("stress_test", "searching", phase = "revising", round = 3, maxRounds = 5, high = 2), event)
        assertEquals(
            SearchEvent.AgentStatus("stress_test", "searching"),
            EventDecoder.decodeSearch("""{"type":"agent_status","agent":"stress_test","status":"searching"}"""),
        )
        // numbers that are not whole numbers are left out, never guessed
        assertEquals(
            SearchEvent.AgentStatus("stress_test", "searching", phase = "checking"),
            EventDecoder.decodeSearch(
                """{"type":"agent_status","agent":"stress_test","status":"searching","phase":"checking","round":"two","max_rounds":null,"high":1.5}""",
            ),
        )
    }
}
