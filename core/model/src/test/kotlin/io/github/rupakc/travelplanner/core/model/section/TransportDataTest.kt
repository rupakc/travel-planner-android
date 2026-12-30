package io.github.rupakc.travelplanner.core.model.section

import io.github.rupakc.travelplanner.core.model.json.TravelJson
import kotlinx.serialization.json.JsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The `transport` section ("How to get there", web TransportSection) decoding and the money-ledger price fields. */
class TransportDataTest {
    private fun decode(json: String): TransportData =
        SectionDecoder.decode(SectionId.TRANSPORT, TravelJson.parseToJsonElement(json) as JsonObject) as TransportData

    @Test
    fun `a leg with journey options decodes with its price basis and nearest stations`() {
        val data =
            decode(
                """
                {"modes":["train"],"source":"ai","notes":"Book ahead for cheaper fares.",
                 "legs":[{"from":"Paris","to":"Lyon",
                   "access_points":{"train":{"from":[{"name":"Gare de Lyon"}],"to":[{"name":"Lyon Part-Dieu"}]}},
                   "options":[{"mode":"train","summary":"TGV direct","duration":"1h 57m","transfers":0,
                     "operators":["SNCF"],"price":{"amount":45,"currency":"EUR","per":"person","basis":"live"},
                     "carbon_kg":2.4,"carbon_basis":"estimate"}]}]}
                """.trimIndent(),
            )
        assertTrue(data.hasJourneys)
        val leg = data.legs.single()
        assertEquals("Paris", leg.from)
        assertEquals("Lyon", leg.to)
        assertEquals("Gare de Lyon", leg.accessPoints.getValue("train").from.single().name)
        val opt = leg.options.single()
        assertEquals("train", opt.mode)
        assertEquals(0, opt.transfers)
        assertEquals("live", opt.price?.basis)
        assertEquals(45.0, opt.price?.amount!!, 0.0)
        assertEquals(2.4, opt.carbonKg!!, 0.0)
    }

    @Test
    fun `an AI option without a price decodes with a null price (never a fabricated amount)`() {
        val data =
            decode(
                """{"legs":[{"from":"A","to":"B","options":[{"mode":"bus","summary":"Overnight coach","duration":"8h"}]}]}""",
            )
        assertTrue(data.hasJourneys)
        assertNull(data.legs.single().options.single().price)
    }

    @Test
    fun `an error payload is not a journey`() {
        val data = decode("""{"error":"AI limit reached for this month — try again on the 1st."}""")
        assertFalse(data.hasJourneys)
        assertEquals("AI limit reached for this month — try again on the 1st.", data.error)
    }

    @Test
    fun `empty legs are not a journey`() {
        assertFalse(decode("""{"modes":["car"],"legs":[]}""").hasJourneys)
    }

    @Test
    fun `an estimate price keeps its basis so the UI can label it`() {
        val priceJson = """{"amount":80,"currency":"USD","per":"party","basis":"estimate"}"""
        val data = decode("""{"legs":[{"from":"A","to":"B","options":[{"mode":"car","summary":"Rental","price":$priceJson}]}]}""")
        val price = data.legs.single().options.single().price!!
        assertEquals("estimate", price.basis)
        assertEquals("party", price.per)
    }
}
