package io.github.rupakc.travelplanner.core.model.section

import io.github.rupakc.travelplanner.core.model.json.TravelJson
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Getting Around v2 additive keys (`rental_cars`, `airport_transfers`) decode leniently; old and
 * malformed payloads stay safe and the existing `options` keep working alongside them.
 */
class GettingAroundV2DecodeTest {
    private fun ga(json: String): GettingAroundData =
        SectionDecoder.decode(SectionId.GETTING_AROUND, TravelJson.parseToJsonElement(json).jsonObject) as GettingAroundData

    @Test
    fun `rental cars and airport transfers decode alongside options`() {
        val data =
            ga(
                """
                {"options":[{"name":"Metro","type":"metro","scope":"intra_city"}],
                 "rental_cars":{
                   "available":true,
                   "items":[{"name":"Hertz","location":"Arrivals, T1","price_info":"from ≈$45/day",
                             "requirements":"IDP + home licence; min age 21","booking_url":"https://www.hertz.com","tips":"Book ahead"}],
                   "notes":"Drives on the right; motorway tolls common"},
                 "airport_transfers":[
                   {"airport":"CDG","airport_name":"Paris Charles de Gaulle",
                    "options":[{"mode":"train","name":"RER B","duration":"≈35 min","price_info":"≈€11.80",
                                "frequency":"every 10–15 min","hours":"05:00–23:50","how_to":"Follow 'Paris by train' signs","booking_url":null}],
                    "notes":"The same options run city→airport in reverse."},
                   {"airport":"ORY","airport_name":"Paris Orly",
                    "options":[{"mode":"bus","name":"Orlybus","price_info":"≈€11.50"}],"notes":"Reverse direction too."}]}
                """.trimIndent(),
            )
        // Existing options untouched.
        assertEquals(listOf("Metro"), data.options.map { it.name })
        // Rental cars.
        assertEquals(true, data.rentalCars?.available)
        val car = data.rentalCars?.items?.single()
        assertEquals("Hertz", car?.name)
        assertEquals("Arrivals, T1", car?.location)
        assertEquals("from ≈$45/day", car?.priceInfo)
        assertEquals("https://www.hertz.com", car?.bookingUrl)
        assertTrue(car!!.hasContent)
        assertTrue(data.rentalCars?.notes?.contains("right") == true)
        // Airport transfers: one entry per airport.
        assertEquals(listOf("CDG", "ORY"), data.airportTransfers.map { it.airport })
        val cdg = data.airportTransfers.first()
        assertEquals("Paris Charles de Gaulle (CDG)", cdg.title)
        val rer = cdg.options.single()
        assertEquals("train", rer.mode)
        assertEquals("≈35 min", rer.duration)
        assertEquals("every 10–15 min", rer.frequency)
        assertNull(rer.bookingUrl)
        assertTrue(cdg.notes?.contains("reverse") == true)
    }

    @Test
    fun `an older backend without the new keys still decodes`() {
        val data = ga("""{"options":[{"name":"Bus","type":"bus","scope":"intra_city"}]}""")
        assertEquals(listOf("Bus"), data.options.map { it.name })
        assertNull(data.rentalCars)
        assertTrue(data.airportTransfers.isEmpty())
    }

    @Test
    fun `available false with a reason decodes and reports not practical`() {
        val data = ga("""{"rental_cars":{"available":false,"items":[],"notes":"City is walkable; parking is scarce."}}""")
        assertEquals(false, data.rentalCars?.available)
        assertTrue(data.rentalCars?.items.isNullOrEmpty())
        assertTrue(data.rentalCars?.notes?.contains("walkable") == true)
    }

    @Test
    fun `malformed list elements are skipped without dropping the section`() {
        val data =
            ga(
                """
                {"rental_cars":{"items":["oops",null,{"name":"Avis"},{"tips":[1,2]}]},
                 "airport_transfers":["bad",null,{"airport":"LHR","options":["x",{"mode":"metro","name":"Elizabeth line"}]},{"notes":123}]}
                """.trimIndent(),
            )
        // "oops"/null skipped; {name:Avis} kept; {tips:[...]} coerces the bad field to null and stays.
        assertEquals(listOf("Avis", null), data.rentalCars?.items?.map { it.name })
        // Non-object transfer entries dropped; the LHR entry survives with only its valid option.
        assertEquals(listOf("LHR", null), data.airportTransfers.map { it.airport })
        assertEquals(listOf("Elizabeth line"), data.airportTransfers.first().options.map { it.name })
    }

    @Test
    fun `non-array or wrong-typed new keys never throw`() {
        val data = ga("""{"options":[],"rental_cars":{"items":"not-a-list"},"airport_transfers":"not-a-list"}""")
        assertTrue(data.rentalCars?.items.isNullOrEmpty())
        assertTrue(data.airportTransfers.isEmpty())
    }
}
