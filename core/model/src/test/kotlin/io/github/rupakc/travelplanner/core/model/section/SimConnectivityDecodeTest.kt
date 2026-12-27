package io.github.rupakc.travelplanner.core.model.section

import io.github.rupakc.travelplanner.core.model.json.TravelJson
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * SIM v2 — the additive `portable_wifi` + `starlink` keys decode leniently, the existing `plans`
 * are untouched, an older payload without them stays valid, and the honest `starlink.available:null`
 * (coverage uncertain) path decodes as null rather than a guessed boolean.
 */
class SimConnectivityDecodeTest {
    private fun sim(json: String): SimData =
        SectionDecoder.decode(SectionId.SIM, TravelJson.parseToJsonElement(json).jsonObject) as SimData

    @Test
    fun `portable_wifi and starlink decode alongside the existing plans`() {
        val data =
            sim(
                """
                {"plans":[{"provider":"Airalo","plan_name":"Japan eSIM","data_gb":"10","price_usd":9.5}],
                 "portable_wifi":{"available":true,
                   "items":[{"name":"NINJA WiFi","type":"rental",
                     "provider_location":"Narita & Haneda airport counters; online pre-order",
                     "price_info":"≈¥900/day","coverage":"nationwide 4G/5G",
                     "device":"pocket router, up to 10 devices, ~8h battery",
                     "booking_url":"https://ninjawifi.example/book","tips":"reserve online",
                     "locations":["Japan"],
                     "sources":[{"title":"NINJA WiFi rentals","url":"https://ninjawifi.example",
                       "publisher":"NINJA WiFi","as_of":"2026"}]}],
                   "notes":"Pocket WiFi suits groups."},
                 "starlink":{"available":true,"service":"Roam","locations":["Japan"],
                   "notes":"Needs a dish + active subscription.","as_of":"2026",
                   "sources":[{"title":"Starlink availability map","url":"https://www.starlink.com/map",
                     "publisher":"Starlink","as_of":"2026"}]}}
                """.trimIndent(),
            )
        // Existing plans still decode.
        assertEquals(1, data.plans.size)
        assertEquals("Airalo", data.plans.first().provider)

        val wifi = data.portableWifi!!
        assertEquals(true, wifi.available)
        assertTrue(wifi.hasContent)
        assertEquals(1, wifi.items.size)
        val item = wifi.items.first()
        assertEquals("NINJA WiFi", item.name)
        assertEquals("rental", item.type)
        assertEquals("≈¥900/day", item.priceInfo)
        assertEquals("nationwide 4G/5G", item.coverage)
        assertEquals("https://ninjawifi.example/book", item.bookingUrl)
        assertEquals(listOf("Japan"), item.locations)
        assertTrue(item.hasContent)
        assertEquals("Pocket WiFi suits groups.", wifi.notes)
        // SIM v2 (sources): grounded provenance decodes on a portable-wifi item.
        assertEquals(1, item.sources.size)
        assertEquals("https://ninjawifi.example", item.sources.first().url)
        assertEquals("NINJA WiFi", item.sources.first().publisher)
        assertEquals("2026", item.sources.first().asOf)

        val sl = data.starlink!!
        assertEquals(true, sl.available)
        assertEquals("Roam", sl.service)
        assertEquals(listOf("Japan"), sl.locations)
        assertEquals("2026", sl.asOf)
        assertTrue(sl.hasContent)
        // SIM v2 (sources): grounded provenance decodes on the starlink block.
        assertEquals(1, sl.sources.size)
        assertEquals("https://www.starlink.com/map", sl.sources.first().url)
        assertEquals("Starlink", sl.sources.first().publisher)
    }

    @Test
    fun `sources are absent-safe and a non-array value is tolerated as empty`() {
        // Absent `sources` decodes to an empty list (older payloads), never null.
        val absent = sim("""{"plans":[],"portable_wifi":{"items":[{"name":"Router"}]},"starlink":{"available":true}}""")
        assertTrue(absent.portableWifi!!.items.first().sources.isEmpty())
        assertTrue(absent.starlink!!.sources.isEmpty())

        // A list decodes as-is; a stray non-array value is tolerated (empty list) rather than dropping the item
        // (TolerantListSerializer: a non-array value → emptyList, a malformed element inside an array is skipped).
        val lenient =
            sim(
                """{"plans":[],"portable_wifi":{"items":[
                   {"name":"Router A","sources":{"url":"https://a.example","publisher":"A"}},
                   {"name":"Router B","sources":[{"url":"https://b.example"},{"url":"https://c.example"}]}]}}""",
            )
        val items = lenient.portableWifi!!.items
        assertEquals("Router A", items[0].name)
        assertTrue(items[0].sources.isEmpty())
        assertEquals(2, items[1].sources.size)
        assertEquals(listOf("https://b.example", "https://c.example"), items[1].sources.map { it.url })
    }

    @Test
    fun `starlink available null is honest uncertainty, not a guessed boolean`() {
        val data =
            sim(
                """{"plans":[],"starlink":{"available":null,"service":"Roam",
                   "locations":["Bhutan"],"notes":"Coverage could not be confirmed.","as_of":"2026"}}""",
            )
        val sl = data.starlink!!
        assertNull(sl.available)
        assertTrue(sl.hasContent)
        assertEquals("2026", sl.asOf)
        assertEquals(listOf("Bhutan"), sl.locations)
    }

    @Test
    fun `starlink false decodes as not available`() {
        val data = sim("""{"plans":[],"starlink":{"available":false,"locations":[],"as_of":"2026"}}""")
        assertEquals(false, data.starlink!!.available)
        assertTrue(data.starlink!!.hasContent)
    }

    @Test
    fun `an older payload without the new keys still decodes`() {
        val data = sim("""{"plans":[{"provider":"Vodafone PT","price_usd":20}]}""")
        assertEquals(1, data.plans.size)
        assertNull(data.portableWifi)
        assertNull(data.starlink)
    }

    @Test
    fun `empty connectivity objects report no content so the UI can hide them`() {
        val data = sim("""{"plans":[],"portable_wifi":{"items":[]},"starlink":{}}""")
        assertFalse(data.portableWifi!!.hasContent)
        assertFalse(data.starlink!!.hasContent)
    }

    @Test
    fun `location tags tolerate a single string or a list`() {
        val data =
            sim(
                """{"plans":[],"portable_wifi":{"items":[
                   {"name":"Router A","locations":"Japan"},
                   {"name":"Router B","locations":["France","Germany"]}]}}""",
            )
        val items = data.portableWifi!!.items
        assertEquals(listOf("Japan"), items[0].locations)
        assertEquals(listOf("France", "Germany"), items[1].locations)
    }
}
