package io.github.rupakc.travelplanner.core.model.section

import io.github.rupakc.travelplanner.core.model.json.TravelJson
import io.github.rupakc.travelplanner.core.model.stream.EventDecoder
import io.github.rupakc.travelplanner.core.model.stream.SearchEvent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The additive `confidence` event fields and `baggage.sources` parse through [TravelJson] and feature-detect cleanly. */
class ConfidenceBaggageModelTest {
    @Test
    fun `confidence parses the explainable, multi-destination contract`() {
        val payload =
            """{"type":"confidence","source":"static","data":{
              "total":68,"grade":"amber","destination":"2 destinations",
              "sub_scores":{"safety":{"score":14,"max":20,"label":"Safety","note":"Combined.","weight":0.3,
                "why":"Safety dominates.","tip":null}},
              "destinations":[
                {"destination":"Tokyo, Japan","known":true,"total":84,"grade":"green",
                  "sub_scores":{"safety":{"score":19,"max":20,"label":"Safety","weight":0.3,"why":"x"}}},
                {"destination":"Cairo, Egypt","known":true,"total":52,"grade":"amber","sub_scores":{}}],
              "overall":{"total":68,"grade":"amber"},
              "methodology":{"summary":"0 to 100.","formula":"total = round(...)",
                "weights":{"safety":0.3},"grades":{"green":"total >= 71","amber":"41 to 70","red":"total < 41"}},
              "unknown_destinations":["Shangri-La"]}}"""
        val event = EventDecoder.decodeSearch(payload) as SearchEvent.Confidence
        val data = event.data
        assertEquals(68, data.total)
        assertEquals("amber", data.grade)
        assertEquals(2, data.destinations.size)
        assertEquals(84, data.destinations[0].total)
        assertEquals("Tokyo, Japan", data.destinations[0].destination)
        assertEquals(68, data.overall?.total)
        assertEquals(0.3, data.subScores.getValue("safety").weight!!, 1e-9)
        assertEquals("Safety dominates.", data.subScores.getValue("safety").why)
        assertNull(data.subScores.getValue("safety").tip)
        assertEquals("total >= 71", data.methodology?.grades?.get("green"))
        assertEquals(listOf("Shangri-La"), data.unknownDestinations)
    }

    @Test
    fun `confidence from an old backend keeps the single view with new fields defaulted`() {
        val payload =
            """{"type":"confidence","source":"static","data":{
              "total":75,"grade":"green","destination":"Rome, Italy",
              "sub_scores":{"safety":{"score":15,"max":20,"label":"Safety","note":"Generally safe."}}}}"""
        val data = (EventDecoder.decodeSearch(payload) as SearchEvent.Confidence).data
        assertEquals(75, data.total)
        assertTrue(data.destinations.isEmpty())
        assertNull(data.overall)
        assertNull(data.methodology)
        assertTrue(data.unknownDestinations.isEmpty())
        val safety = data.subScores.getValue("safety")
        assertNull(safety.weight)
        assertNull(safety.why)
        assertEquals("Generally safe.", safety.note)
    }

    @Test
    fun `baggage sources parse and only real http links are linkable`() {
        val json =
            """{"carry_on":"1 cabin bag.","sources":[
              {"label":"TAP baggage policy","url":"https://www.flytap.com","kind":"airline"},
              {"label":"IATA guidance","url":"https://www.iata.org","kind":"authority"},
              {"label":"Bad","url":"javascript:alert(1)","kind":"airline"},
              {"label":"No url","url":null,"kind":"authority"}]}"""
        val baggage = TravelJson.decodeFromString(PackingBaggage.serializer(), json)
        assertEquals(4, baggage.sources.size)
        assertEquals(2, baggage.validSources.size)
        assertEquals(listOf("TAP baggage policy", "IATA guidance"), baggage.validSources.map { it.label })
        assertTrue(baggage.hasContent)
        assertFalse(baggage.sources.first { it.label == "Bad" }.isLinkable)
    }

    @Test
    fun `baggage without sources has none and old payloads still parse`() {
        val baggage = TravelJson.decodeFromString(PackingBaggage.serializer(), """{"carry_on":"1 bag.","checked":"1 bag."}""")
        assertTrue(baggage.sources.isEmpty())
        assertTrue(baggage.validSources.isEmpty())
        assertTrue(baggage.hasContent)
    }
}
