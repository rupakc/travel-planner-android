package io.github.rupakc.travelplanner.core.model.section

import io.github.rupakc.travelplanner.core.model.json.TravelJson
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Insurance section decode: all fields decode, LLM-backed numbers sent as bare strings decode to real
 * values (never an invented 0), the backend's best-first ranking order is preserved, an older payload
 * without the key stays valid, and malformed entries are skipped rather than dropping the section.
 */
class InsuranceDecodeTest {
    private fun insurance(json: String): InsuranceData =
        SectionDecoder.decode(SectionId.INSURANCE, TravelJson.parseToJsonElement(json).jsonObject) as InsuranceData

    @Test
    fun `a full plan decodes with lenient numerics, coverage map and sources`() {
        val data =
            insurance(
                """
                {"results":[
                  {"name":"Nomad Explorer","provider":"SafetyWing","plan_type":"Comprehensive",
                   "description":"Flexible long-trip cover.",
                   "price_info":"≈$48 for the trip","price_usd":"48","currency":"USD",
                   "coverage":{"medical":"$250,000","trip_delay":500,"baggage":"$1,000"},
                   "coverage_highlights":["COVID cover","Adventure sports"],
                   "deductible":"$250","inclusions":["Emergency medical","Lost baggage"],"exclusions":["Pre-existing conditions"],
                   "family_coverage":"yes","senior_coverage":0,"ease_of_use":"App-based claims","reputation":"Well-established",
                   "rating":"4.6","review_count":"1,243","relevance_score":"0.97",
                   "booking_url":"https://example.org/sw","info_url":"https://example.org/sw/info",
                   "sources":[{"title":"SafetyWing coverage","url":"https://example.org/sw","publisher":"SafetyWing","as_of":"2026"}],
                   "contact":{"website":"https://example.org/sw","phone":"+1 555 0100","email":"help@example.org"}}],
                 "notes":"Buy before departure."}
                """.trimIndent(),
            )
        val plan = data.results.single()
        assertEquals("Nomad Explorer", plan.name)
        assertEquals("SafetyWing", plan.provider)
        assertEquals("Comprehensive", plan.planType)
        // Plain string fields decode under their snake_case @SerialName (guards against a typo passing silently).
        assertEquals("≈$48 for the trip", plan.priceInfo)
        assertEquals("USD", plan.currency)
        assertEquals("App-based claims", plan.easeOfUse)
        assertEquals("Well-established", plan.reputation)
        // Bare-string / numeric-string values decode to real numbers (not 0).
        assertEquals(48.0, plan.priceUsd!!, 0.0)
        assertEquals(4.6, plan.rating!!, 0.0)
        assertEquals(1243, plan.reviewCount)
        assertEquals(0.97, plan.relevanceScore!!, 0.0)
        // Lenient booleans: "yes" → true, 0 → false.
        assertEquals(true, plan.familyCoverage)
        assertEquals(false, plan.seniorCoverage)
        // Coverage map coerces a numeric value to its string form, keeps string values.
        assertEquals("$250,000", plan.coverage["medical"])
        assertEquals("500", plan.coverage["trip_delay"])
        assertEquals(listOf("COVID cover", "Adventure sports"), plan.coverageHighlights)
        assertEquals(listOf("Emergency medical", "Lost baggage"), plan.inclusions)
        assertEquals(listOf("Pre-existing conditions"), plan.exclusions)
        assertEquals("$250", plan.deductible)
        assertEquals("https://example.org/sw", plan.bookingUrl)
        assertEquals("https://example.org/sw/info", plan.infoUrl)
        assertEquals(1, plan.sources.size)
        assertEquals("SafetyWing", plan.sources.single().publisher)
        assertEquals("+1 555 0100", plan.contact?.phone)
        assertEquals("Buy before departure.", data.notes)
    }

    @Test
    fun `unparseable numbers decode to null, never an invented zero`() {
        val data =
            insurance(
                """{"results":[{"name":"Vague","provider":"X","price_usd":"varies","rating":"n/a","review_count":"many"}]}""",
            )
        val plan = data.results.single()
        assertNull(plan.priceUsd)
        assertNull(plan.rating)
        assertNull(plan.reviewCount)
    }

    @Test
    fun `best-first ranking order is preserved`() {
        val data =
            insurance(
                """{"results":[
                   {"name":"A","relevance_score":0.9},
                   {"name":"B","relevance_score":0.6},
                   {"name":"C","relevance_score":0.3}]}""",
            )
        assertEquals(listOf("A", "B", "C"), data.results.map { it.name })
    }

    @Test
    fun `an older payload without the key stays valid`() {
        val empty = insurance("""{}""")
        assertTrue(empty.results.isEmpty())
        assertNull(empty.notes)
        assertNull(empty.error)
    }

    @Test
    fun `a malformed plan is skipped and a non-array sources value is tolerated`() {
        val data =
            insurance(
                """{"results":[
                   "not an object",
                   {"name":"Real","sources":{"url":"https://a.example"}},
                   {"name":"AlsoReal","sources":[{"url":"https://b.example"},{"url":"ftp://bad.example"}]}]}""",
            )
        // The bare-string element is dropped; the two real plans survive, in order.
        assertEquals(listOf("Real", "AlsoReal"), data.results.map { it.name })
        // A non-array `sources` value is tolerated as empty rather than dropping the plan.
        assertTrue(data.results[0].sources.isEmpty())
        // Sources decode as sent (the UI, not the model, drops non-http links).
        assertEquals(listOf("https://b.example", "ftp://bad.example"), data.results[1].sources.map { it.url })
    }
}
