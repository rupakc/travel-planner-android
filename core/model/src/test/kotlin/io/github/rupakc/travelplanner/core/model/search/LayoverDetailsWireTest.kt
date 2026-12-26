package io.github.rupakc.travelplanner.core.model.search

import io.github.rupakc.travelplanner.core.model.json.TravelJson
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * `POST /api/layover/details` + the `layover_details` search event decoding (Layover Details v3, frozen contract
 * 2026-12-26). Each section now carries sourced `items[]` (not `body`/`tips`), a new `transit` object carries the
 * visa-agent/crawler entry rules, response sources carry an `official` flag, and the `plan` keeps its v1 superset
 * fields. Every field is optional so a thin backend answer and a full one both decode, unknown keys are ignored, and
 * unparseable scalars become null (never a crash).
 */
class LayoverDetailsWireTest {
    @Test
    fun `a full v3 response decodes items, transit, official sources and the plan`() {
        val json =
            """
            {"airport":{"code":"CDG","name":"Paris–Charles de Gaulle","city":"Paris","country":"France"},
             "layover_minutes":240,
             "sections":[
               {"key":"shopping_dining","title":"Shopping & dining","items":[
                  {"name":"Ladurée","location":"Terminal 2E, Hall L (after security)","detail":"Macaron patisserie & café",
                   "hours":"06:00–21:30","cost":"€€","source":2},
                  {"name":"Relay","location":"Terminal 2E, Hall K (before security)","detail":"News & convenience"}]},
               {"key":"lounges","title":"Lounges","items":[
                  {"name":"Air France Lounge","location":"Terminal 2E, Hall M","detail":"Priority Pass accepted","source":1}]}],
             "transit":{"can_leave_airport":true,"nationality":"American",
                "rules":[{"text":"Visa-free airside transit; a short-stay Schengen visa is required to clear immigration.","source":0}],
                "sources":[{"title":"France — Schengen transit","url":"https://france-visas.gouv.fr","publisher":"France-Visas",
                            "as_of":"2026-12","official":true}]},
             "sources":[
               {"title":"France — Schengen transit","url":"https://france-visas.gouv.fr","publisher":"France-Visas","as_of":"2026-12","official":true},
               {"title":"CDG lounges","url":"https://parisaeroport.fr/lounges","publisher":"Paris Aéroport","as_of":"2026-12","official":false},
               {"title":"CDG dining","url":"https://parisaeroport.fr/dining","publisher":"Paris Aéroport","as_of":"2026-12"}],
             "plan":{"headline":"Your 4 hours at Paris–Charles de Gaulle","duration_bucket":"medium",
                     "steps":[{"title":"Freshen up in a lounge","detail":"Hall M","tie":"lounges"},
                              {"title":"Macarons at Ladurée","detail":"Hall L","tie":"shopping_dining"}],
                     "personalized_for":["food"],
                     "title":"Layover at CDG (4h)","summary":"Relax airside at Paris CDG.","bullets":["Air France Lounge in Hall M","Ladurée in Hall L"]},
             "future_key":"ignored"}
            """.trimIndent()
        val d = TravelJson.decodeFromString(LayoverDetails.serializer(), json)
        assertEquals("CDG", d.airport?.code)
        assertEquals(240, d.layoverMinutes)
        assertEquals(2, d.sections.size)
        // Section items decode with every field; the source index is a 0-based int into the response sources.
        val dining = d.sections.first { it.key == "shopping_dining" }
        assertEquals("Shopping & dining", dining.title)
        assertEquals(2, dining.items.size)
        assertEquals("Ladurée", dining.items[0].name)
        assertEquals("Terminal 2E, Hall L (after security)", dining.items[0].location)
        assertEquals("06:00–21:30", dining.items[0].hours)
        assertEquals("€€", dining.items[0].cost)
        assertEquals(2, dining.items[0].source)
        // An item without sourced hours/cost keeps them null (never invented).
        assertNull(dining.items[1].hours)
        assertNull(dining.items[1].cost)
        assertNull(dining.items[1].source)
        // The transit object: feasibility, nationality, rules (with source index) and official sources.
        assertEquals(true, d.transit?.canLeaveAirport)
        assertEquals("American", d.transit?.nationality)
        assertEquals(1, d.transit?.rules?.size)
        assertEquals(0, d.transit?.rules?.first()?.source)
        assertEquals(true, d.transit?.sources?.first()?.official)
        // Response-level sources carry the official flag (true, false, or absent → null).
        assertEquals(3, d.sources.size)
        assertEquals(true, d.sources[0].official)
        assertEquals(false, d.sources[1].official)
        assertNull(d.sources[2].official)
        // The plan keeps the display fields and the v1 superset fields (what Add to Plan stores).
        assertEquals("Your 4 hours at Paris–Charles de Gaulle", d.plan?.headline)
        assertEquals("medium", d.plan?.durationBucket)
        assertEquals(2, d.plan?.steps?.size)
        assertEquals("lounges", d.plan?.steps?.first()?.tie)
        assertEquals(listOf("food"), d.plan?.personalizedFor)
        assertEquals("Layover at CDG (4h)", d.plan?.title)
        assertEquals("Relax airside at Paris CDG.", d.plan?.summary)
        assertEquals(listOf("Air France Lounge in Hall M", "Ladurée in Hall L"), d.plan?.bullets)
        assertNull(d.error)
    }

    @Test
    fun `v3_1 AI-knowledge section items carry no source yet transit stays sourced`() {
        // v3.1: section items come from the agent's own knowledge (no web scrape), so `source` is ABSENT on them;
        // only transit rules + response sources remain sourced. The decode must tolerate the missing index cleanly.
        val json =
            """
            {"airport":{"code":"ICN","name":"Incheon","city":"Seoul","country":"South Korea"},
             "sections":[
               {"key":"lounges","title":"Lounges","items":[
                  {"name":"Matina Lounge","location":"Terminal 1, near Gate 10","detail":"Pay-per-use; Priority Pass accepted",
                   "hours":"07:00–22:00","cost":"≈$40"},
                  {"name":"SPA on Air","location":"Terminal 1, basement","detail":"Showers, sauna and nap rooms"}]},
               {"key":"good_to_know","title":"Good to know","items":[
                  {"name":"Free transit tours","detail":"Short guided city tours for transit passengers"}]}],
             "transit":{"can_leave_airport":true,"nationality":"American",
                "rules":[{"text":"US passport holders can enter visa-free for up to 90 days.","source":0}],
                "sources":[{"title":"Korea — visa","url":"https://www.visitkorea.or.kr","publisher":"Korea Tourism","official":true}]},
             "sources":[{"title":"Korea — visa","url":"https://www.visitkorea.or.kr","publisher":"Korea Tourism","official":true}],
             "plan":{"title":"Layover at ICN","summary":"Relax airside at Incheon.","bullets":["Matina Lounge near Gate 10"]}}
            """.trimIndent()
        val d = TravelJson.decodeFromString(LayoverDetails.serializer(), json)
        val lounges = d.sections.first { it.key == "lounges" }
        assertEquals(2, lounges.items.size)
        // AI-knowledge items keep their hours/cost but carry NO source index (so the UI renders no link/marker).
        assertEquals("07:00–22:00", lounges.items[0].hours)
        assertEquals("≈$40", lounges.items[0].cost)
        assertNull(lounges.items[0].source)
        assertNull(lounges.items[1].source)
        assertNull(d.sections.first { it.key == "good_to_know" }.items[0].source)
        // Transit stays genuinely sourced: its rule indexes an official source.
        assertEquals(0, d.transit?.rules?.single()?.source)
        assertEquals(true, d.transit?.sources?.single()?.official)
        // Response sources hold only the transit/visa source in v3.1.
        assertEquals(1, d.sources.size)
        assertEquals(true, d.sources[0].official)
    }

    @Test
    fun `a minimal response with missing optionals decodes to safe defaults`() {
        val d = TravelJson.decodeFromString(LayoverDetails.serializer(), """{"airport":{"code":"CDG"}}""")
        assertEquals("CDG", d.airport?.code)
        assertNull(d.layoverMinutes)
        assertTrue(d.sections.isEmpty())
        assertNull(d.transit)
        assertTrue(d.sources.isEmpty())
        assertNull(d.plan)
        // Unparseable scalars become null (lenient), never a crash.
        val t = TravelJson.decodeFromString(LayoverTransit.serializer(), """{"can_leave_airport":"maybe","rules":[{"text":"x","source":"two"}]}""")
        assertNull(t.canLeaveAirport)
        assertNull(t.rules.single().source)
        val item = TravelJson.decodeFromString(LayoverItem.serializer(), """{"name":"x","source":"two"}""")
        assertNull(item.source)
        val src = TravelJson.decodeFromString(LayoverSource.serializer(), """{"title":"x","official":"maybe"}""")
        assertNull(src.official)
        val s = TravelJson.decodeFromString(LayoverSection.serializer(), """{"key":"lounges"}""")
        assertTrue(s.items.isEmpty())
        assertTrue(s.sources.isEmpty())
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
                 "medium":{"plan":{"headline":"Your 4-hour layover","duration_bucket":"medium"}},
                 "long":{"plan":{"headline":"Your 8-hour layover","duration_bucket":"long"}}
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
                listOf(
                    LayoverAirportDetails(
                        airportCode = "ICN",
                        city = "Seoul",
                        buckets = mapOf("medium" to LayoverDetails(plan = LayoverDetailsPlan(headline = "old"))),
                    ),
                ),
            )
        val next =
            LayoverDetailsBatch(
                listOf(
                    LayoverAirportDetails(
                        airportCode = "ICN",
                        buckets =
                            mapOf(
                                "medium" to LayoverDetails(plan = LayoverDetailsPlan(headline = "new")),
                                "long" to LayoverDetails(plan = LayoverDetailsPlan(headline = "long")),
                            ),
                    ),
                    LayoverAirportDetails(airportCode = "HND", buckets = mapOf("short" to LayoverDetails(plan = LayoverDetailsPlan(headline = "hnd")))),
                ),
            )
        val merged = first.mergeWith(next)
        assertEquals(2, merged.airports.size)
        assertEquals("new", merged.lookup("ICN", "medium")?.plan?.headline)
        assertEquals("long", merged.lookup("ICN", "long")?.plan?.headline)
        assertEquals("Seoul", merged.airports.first { it.airportCode == "ICN" }.city) // kept from the old batch
        assertEquals("hnd", merged.lookup("HND", "short")?.plan?.headline)
    }
}
