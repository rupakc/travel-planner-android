package io.github.rupakc.travelplanner.core.model.search

import io.github.rupakc.travelplanner.core.model.json.TravelJson
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * `POST /api/layover/details` + the `layover_details` search event decoding (Layover Details v2, frozen contract
 * 2026-12-25). Every field is optional so a thin backend answer and a full one both decode, unknown keys are ignored,
 * and the additive `plan` mini-itinerary and the pre-fetch batch decode too.
 */
class LayoverDetailsWireTest {
    @Test
    fun `a full response decodes every field including the v2 plan`() {
        val json =
            """
            {"airport":{"code":"ICN","name":"Incheon Intl","city":"Seoul","country":"South Korea"},
             "layover_minutes":240,"overview":"You have time to relax airside.",
             "sections":[
               {"key":"transit_terminals","title":"Switching terminals","body":"Take the shuttle.","tips":["Allow 20 min"],"grounded":true},
               {"key":"regulations","title":"Transit rules","body":"Rules vary — check official sources.","grounded":false}],
             "sources":[{"title":"Incheon — Transit","url":"https://airport.kr","publisher":"Incheon Intl Airport","as_of":"2026-12"}],
             "plan":{"headline":"Your 4-hour layover at Incheon","duration_bucket":"medium","can_leave_airport":true,
                     "leave_airport_note":"Transit visa-free up to 24h — confirm officially",
                     "steps":[{"title":"Freshen up in a lounge","detail":"T1 has a spa","tie":"lounges"},
                              {"title":"Try Korean food","detail":"Food court landside","tie":"shopping_dining"}],
                     "personalized_for":["food","architecture"],"grounded":true,
                     "title":"Layover at ICN (4h)","summary":"Relax airside.","bullets":["T1 to T2 by shuttle","Lounges available"]},
             "disclaimer":"General guidance — confirm with the airport.","future_key":"ignored"}
            """.trimIndent()
        val d = TravelJson.decodeFromString(LayoverDetails.serializer(), json)
        assertEquals("ICN", d.airport?.code)
        assertEquals(240, d.layoverMinutes)
        assertEquals(2, d.sections.size)
        assertEquals(true, d.sections[0].grounded)
        assertEquals(false, d.sections[1].grounded)
        assertEquals(listOf("Allow 20 min"), d.sections[0].tips)
        assertEquals("https://airport.kr", d.sources.single().url)
        assertEquals("Your 4-hour layover at Incheon", d.plan?.headline)
        assertEquals("medium", d.plan?.durationBucket)
        assertEquals(true, d.plan?.canLeaveAirport)
        assertEquals(2, d.plan?.steps?.size)
        assertEquals("Freshen up in a lounge", d.plan?.steps?.first()?.title)
        assertEquals("lounges", d.plan?.steps?.first()?.tie)
        assertEquals(listOf("food", "architecture"), d.plan?.personalizedFor)
        assertEquals(true, d.plan?.grounded)
        // v1 superset fields (what Add to Plan stores) decode alongside the v2 fields.
        assertEquals("Layover at ICN (4h)", d.plan?.title)
        assertEquals("Relax airside.", d.plan?.summary)
        assertEquals(listOf("T1 to T2 by shuttle", "Lounges available"), d.plan?.bullets)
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
        // A plan with an unparseable `can_leave_airport`/`grounded` becomes null (lenient), never a crash.
        val p = TravelJson.decodeFromString(LayoverDetailsPlan.serializer(), """{"headline":"x","can_leave_airport":"maybe","grounded":"maybe"}""")
        assertNull(p.canLeaveAirport)
        assertNull(p.grounded)
        assertTrue(p.steps.isEmpty())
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

    @Test
    fun `the pre-fetch batch decodes and looks up by airport and bucket`() {
        val json =
            """
            {"airports":[
              {"airport_code":"ICN","city":"Seoul","country":"South Korea",
               "buckets":{
                 "medium":{"overview":"4h airside","plan":{"headline":"Your 4-hour layover","duration_bucket":"medium"}},
                 "long":{"overview":"8h — you may exit","plan":{"headline":"Your 8-hour layover","duration_bucket":"long"}}
               }}
            ]}
            """.trimIndent()
        val batch = TravelJson.decodeFromString(LayoverDetailsBatch.serializer(), json)
        assertEquals(1, batch.airports.size)
        assertEquals(setOf("medium", "long"), batch.airports.single().buckets.keys)
        // Lookup is case-insensitive on the airport code and keyed by bucket.
        assertEquals("Your 4-hour layover", batch.lookup("icn", LayoverBuckets.MEDIUM)?.plan?.headline)
        assertEquals("Your 8-hour layover", batch.lookup("ICN", LayoverBuckets.LONG)?.plan?.headline)
        assertNull(batch.lookup("ICN", LayoverBuckets.SHORT))
        assertNull(batch.lookup("HND", LayoverBuckets.MEDIUM))
    }

    @Test
    fun `buckets follow the half-open hour boundaries`() {
        assertEquals(LayoverBuckets.SHORT, LayoverBuckets.of(null))
        assertEquals(LayoverBuckets.SHORT, LayoverBuckets.of(0.0))
        assertEquals(LayoverBuckets.SHORT, LayoverBuckets.of(2.99))
        assertEquals(LayoverBuckets.MEDIUM, LayoverBuckets.of(3.0))
        assertEquals(LayoverBuckets.MEDIUM, LayoverBuckets.of(5.99))
        assertEquals(LayoverBuckets.LONG, LayoverBuckets.of(6.0))
        assertEquals(LayoverBuckets.LONG, LayoverBuckets.of(11.99))
        assertEquals(LayoverBuckets.EXTENDED, LayoverBuckets.of(12.0))
        assertEquals(LayoverBuckets.EXTENDED, LayoverBuckets.of(26.0))
    }

    @Test
    fun `a re-streamed batch merges buckets by airport, new winning`() {
        val first =
            LayoverDetailsBatch(
                listOf(LayoverAirportDetails(airportCode = "ICN", city = "Seoul", buckets = mapOf("medium" to LayoverDetails(overview = "old")))),
            )
        val next =
            LayoverDetailsBatch(
                listOf(
                    LayoverAirportDetails(
                        airportCode = "ICN",
                        buckets =
                            mapOf(
                                "medium" to LayoverDetails(overview = "new"),
                                "long" to LayoverDetails(overview = "long"),
                            ),
                    ),
                    LayoverAirportDetails(airportCode = "HND", buckets = mapOf("short" to LayoverDetails(overview = "hnd"))),
                ),
            )
        val merged = first.mergeWith(next)
        assertEquals(2, merged.airports.size)
        assertEquals("new", merged.lookup("ICN", "medium")?.overview)
        assertEquals("long", merged.lookup("ICN", "long")?.overview)
        assertEquals("Seoul", merged.airports.first { it.airportCode == "ICN" }.city) // kept from the old batch
        assertEquals("hnd", merged.lookup("HND", "short")?.overview)
    }
}
