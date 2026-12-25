package io.github.rupakc.travelplanner.core.model.search

import io.github.rupakc.travelplanner.core.model.json.TravelJson
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * `POST /api/layover/details` decoding (frozen contract 2026-12-25). Every field is optional so a thin backend answer
 * and a full one both decode, and unknown keys are ignored.
 */
class LayoverDetailsWireTest {
    @Test
    fun `a full response decodes every field`() {
        val json =
            """
            {"airport":{"code":"ICN","name":"Incheon Intl","city":"Seoul","country":"South Korea"},
             "layover_minutes":180,"overview":"You have time to relax airside.",
             "sections":[
               {"key":"transit_terminals","title":"Switching terminals","body":"Take the shuttle.","tips":["Allow 20 min"],"grounded":true},
               {"key":"regulations","title":"Transit rules","body":"Rules vary — check official sources.","grounded":false}],
             "sources":[{"title":"Incheon — Transit","url":"https://airport.kr","publisher":"Incheon Intl Airport","as_of":"2026-12"}],
             "plan":{"title":"Layover at ICN (3h)","summary":"Relax airside.","bullets":["T1 to T2 by shuttle","Lounges available"]},
             "disclaimer":"General guidance — confirm with the airport.","future_key":"ignored"}
            """.trimIndent()
        val d = TravelJson.decodeFromString(LayoverDetails.serializer(), json)
        assertEquals("ICN", d.airport?.code)
        assertEquals(180, d.layoverMinutes)
        assertEquals(2, d.sections.size)
        assertEquals(true, d.sections[0].grounded)
        assertEquals(false, d.sections[1].grounded)
        assertEquals(listOf("Allow 20 min"), d.sections[0].tips)
        assertEquals("https://airport.kr", d.sources.single().url)
        assertEquals("Layover at ICN (3h)", d.plan?.title)
        assertEquals(2, d.plan?.bullets?.size)
        assertNull(d.error)
    }

    @Test
    fun `a minimal response with missing optionals decodes to safe defaults`() {
        val d = TravelJson.decodeFromString(LayoverDetails.serializer(), """{"overview":"General guidance only."}""")
        assertEquals("General guidance only.", d.overview)
        assertNull(d.airport)
        assertNull(d.layoverMinutes)
        assertTrue(d.sections.isEmpty())
        assertTrue(d.sources.isEmpty())
        assertNull(d.plan)
        assertNull(d.disclaimer)
        // A section with an unparseable `grounded` becomes null (lenient), never a crash.
        // ("yes"/"y"/"1"/"true" would mean true per LenientBoolean; use a token it cannot parse.)
        val s = TravelJson.decodeFromString(LayoverSection.serializer(), """{"key":"other","grounded":"maybe"}""")
        assertNull(s.grounded)
        assertTrue(s.tips.isEmpty())
    }

    @Test
    fun `an error response carries the code`() {
        val d = TravelJson.decodeFromString(LayoverDetails.serializer(), """{"error":"AI limit reached","error_code":"ai_limit"}""")
        assertEquals("ai_limit", d.errorCode)
        assertEquals("AI limit reached", d.error)
    }

    @Test
    fun `the request serializes only the fields it has`() {
        val body = LayoverDetailsRequest(airportCode = "ICN", city = "Seoul", layoverMinutes = 180)
        val obj = TravelJson.encodeToString(LayoverDetailsRequest.serializer(), body)
        assertTrue(obj.contains(""""airport_code":"ICN""""))
        assertTrue(obj.contains(""""layover_minutes":180"""))
    }
}
