package io.github.rupakc.travelplanner.core.model.section

import io.github.rupakc.travelplanner.core.model.json.TravelJson
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** New weather `advice` and packing `baggage` contract fields decode, and old payloads still work. */
class WeatherPackingAdviceTest {
    private fun weather(json: String): WeatherData =
        SectionDecoder.decode(SectionId.WEATHER, TravelJson.parseToJsonElement(json).jsonObject) as WeatherData

    private fun packing(json: String): PackingListData =
        SectionDecoder.decode(SectionId.PACKING_LIST, TravelJson.parseToJsonElement(json).jsonObject) as PackingListData

    @Test
    fun `single-destination weather advice decodes`() {
        val data =
            weather(
                """{"days":[{"date":"2027-05-01","city":"Lisbon","temp_high_c":24}],
                   "advice":{"seasonal":"May is mild.","adjacent":"April cooler, June warmer.","best_time":"Apr-Jun, Sep-Oct."}}""",
            )
        assertEquals("May is mild.", data.advice?.seasonal)
        assertEquals("April cooler, June warmer.", data.advice?.adjacent)
        assertEquals("Apr-Jun, Sep-Oct.", data.advice?.bestTime)
        assertTrue(data.advice!!.hasContent)
        assertTrue(data.adviceByCity.isEmpty())
    }

    @Test
    fun `multi-destination weather advice decodes as a map keyed by destination`() {
        val data =
            weather(
                """{"days":[],"advice_by_city":{
                   "Lisbon, Portugal":{"seasonal":"Mild.","adjacent":"...","best_time":"Spring"},
                   "Porto, Portugal":{"seasonal":"Wetter.","adjacent":"...","best_time":"Summer"}}}""",
            )
        assertEquals(2, data.adviceByCity.size)
        assertEquals("Mild.", data.adviceByCity["Lisbon, Portugal"]?.seasonal)
        assertEquals("Summer", data.adviceByCity["Porto, Portugal"]?.bestTime)
    }

    @Test
    fun `weather without advice stays null and empty`() {
        val data = weather("""{"days":[{"date":"2027-05-01","city":"Lisbon"}],"poor_weather_day_count":0}""")
        assertNull(data.advice)
        assertTrue(data.adviceByCity.isEmpty())
    }

    @Test
    fun `blank advice has no content`() {
        val data = weather("""{"days":[],"advice":{"seasonal":"","adjacent":null,"best_time":""}}""")
        assertFalse(data.advice!!.hasContent)
    }

    @Test
    fun `packing baggage decodes with notes and airlines`() {
        val data =
            packing(
                """{"categories":[],"baggage":{"carry_on":"1 cabin bag 8 kg","checked":"1 bag 23 kg",
                   "notes":["Liquids 100 ml"],"airlines":["TAP","Ryanair"]}}""",
            )
        assertEquals("1 cabin bag 8 kg", data.baggage?.carryOn)
        assertEquals("1 bag 23 kg", data.baggage?.checked)
        assertEquals(listOf("Liquids 100 ml"), data.baggage?.notes)
        assertEquals(listOf("TAP", "Ryanair"), data.baggage?.airlines)
        assertTrue(data.baggage!!.hasContent)
    }

    @Test
    fun `packing without baggage stays null`() {
        val data = packing("""{"categories":[],"luggage_note":"A carry-on is enough."}""")
        assertNull(data.baggage)
    }

    @Test
    fun `empty baggage has no content`() {
        val data = packing("""{"categories":[],"baggage":{"carry_on":"","checked":null,"notes":[],"airlines":[]}}""")
        assertFalse(data.baggage!!.hasContent)
    }
}
