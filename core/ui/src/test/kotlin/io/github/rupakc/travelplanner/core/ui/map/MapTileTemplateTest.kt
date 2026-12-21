package io.github.rupakc.travelplanner.core.ui.map

import io.github.rupakc.travelplanner.core.model.config.MapTilesConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Pure rules of the backend tile provider (contract C9; mirrors web `utils/mapTiles.js`). */
class MapTileTemplateTest {
    private val osmAttribution = """&copy; <a href="https://www.openstreetmap.org/copyright">OpenStreetMap</a> contributors"""

    private fun config(
        url: String?,
        attribution: String? = osmAttribution,
        subdomains: List<String> = emptyList(),
        maxZoom: Int? = null,
        provider: String? = "test",
        labels: String? = "en",
    ) = MapTilesConfig(provider = provider, tileUrl = url, attribution = attribution, subdomains = subdomains, maxZoom = maxZoom, labels = labels)

    private fun template(url: String, subdomains: List<String> = emptyList()): MapTileTemplate =
        assertNotNullAndGet(MapTileTemplate.from(config(url, subdomains = subdomains)))

    private fun <T : Any> assertNotNullAndGet(value: T?): T {
        assertNotNull(value)
        return value!!
    }

    @Test
    fun `z x y order is substituted`() {
        assertEquals("https://t.example.com/5/10/12.png", template("https://t.example.com/{z}/{x}/{y}.png").url(5, 10, 12))
    }

    @Test
    fun `z y x order is substituted`() {
        assertEquals("https://t.example.com/tile/5/12/10", template("https://t.example.com/tile/{z}/{y}/{x}").url(5, 10, 12))
    }

    @Test
    fun `query-string placeholders in any order are substituted`() {
        val url = template("https://t.example.com/tiles?y={y}&zoom={z}&x={x}&lang=en").url(3, 4, 5)
        assertEquals("https://t.example.com/tiles?y=5&zoom=3&x=4&lang=en", url)
    }

    @Test
    fun `TMS minus-y flips the row and r is empty`() {
        // At zoom 3 there are 8 rows: row 2 from the top is row 5 from the bottom.
        assertEquals("https://t.example.com/3/1/5.png", template("https://t.example.com/{z}/{x}/{-y}{r}.png").url(3, 1, 2))
    }

    @Test
    fun `subdomains rotate by x plus y like Leaflet and stay stable per tile`() {
        val t = template("https://{s}.t.example.com/{z}/{x}/{y}.png", listOf("a", "b", "c"))
        assertEquals("https://a.t.example.com/1/0/0.png", t.url(1, 0, 0))
        assertEquals("https://b.t.example.com/1/1/0.png", t.url(1, 1, 0))
        assertEquals("https://c.t.example.com/1/1/1.png", t.url(1, 1, 1))
        assertEquals("https://a.t.example.com/2/2/1.png", t.url(2, 2, 1))
        assertEquals(t.url(7, 40, 50), t.url(7, 40, 50))
        val hosts = (0 until 9).map { t.url(4, it, 0).substringBefore(".t.") }.toSet()
        assertEquals(setOf("https://a", "https://b", "https://c"), hosts)
    }

    @Test
    fun `large tile indices never overflow the subdomain index`() {
        val t = template("https://{s}.t.example.com/{z}/{x}/{y}.png", listOf("a", "b", "c", "d"))
        val url = t.url(22, Int.MAX_VALUE, Int.MAX_VALUE)
        assertTrue(url, url.startsWith("https://") && url.contains(".t.example.com/22/"))
    }

    @Test
    fun `subdomains default to a b c only when the template uses s`() {
        assertEquals(listOf("a", "b", "c"), template("https://{s}.t.example.com/{z}/{x}/{y}.png").subdomains)
        assertEquals(emptyList<String>(), template("https://t.example.com/{z}/{x}/{y}.png", listOf("a", "b")).subdomains)
        // Unsafe labels are dropped; nothing left means the default.
        assertEquals(listOf("a", "b", "c"), template("https://{s}.t.example.com/{z}/{x}/{y}.png", listOf("evil.com/", " ")).subdomains)
        assertEquals(listOf("t1", "t2"), template("https://{s}.t.example.com/{z}/{x}/{y}.png", listOf("t1", "bad host", "t2")).subdomains)
    }

    @Test
    fun `https is enforced`() {
        assertNull(MapTileTemplate.from(config("http://t.example.com/{z}/{x}/{y}.png")))
        assertNull(MapTileTemplate.from(config("//t.example.com/{z}/{x}/{y}.png")))
        assertNull(MapTileTemplate.from(config("ftp://t.example.com/{z}/{x}/{y}.png")))
        assertNull(MapTileTemplate.from(config("data:image/png;base64,{z}{x}{y}")))
        assertNull(MapTileTemplate.from(config("https://user:pw@t.example.com/{z}/{x}/{y}.png")))
        assertNotNull(MapTileTemplate.from(config("HTTPS://t.example.com/{z}/{x}/{y}.png")))
    }

    @Test
    fun `broken or unfillable templates are rejected`() {
        assertFalse(MapTileTemplate.isSafeTemplate(""))
        assertFalse(MapTileTemplate.isSafeTemplate("https://t.example.com/{z}/{x}.png")) // no y
        assertFalse(MapTileTemplate.isSafeTemplate("https://t.example.com/{z}/{x}/{y}.png?key={apikey}")) // unknown placeholder
        assertFalse(MapTileTemplate.isSafeTemplate("https://t.example.com/{z}/{x}/{y.png")) // unbalanced
        assertFalse(MapTileTemplate.isSafeTemplate("https://t.example.com/{z}/{x}/{y}}.png")) // stray brace
        assertFalse(MapTileTemplate.isSafeTemplate("https://t.example.com/{z}/{x}/{y}.png\"onerror=x")) // quote
        assertFalse(MapTileTemplate.isSafeTemplate("https://t.example.com/{z} /{x}/{y}.png")) // whitespace
        assertFalse(MapTileTemplate.isSafeTemplate("https:///{z}/{x}/{y}.png")) // no host
        assertFalse(MapTileTemplate.isSafeTemplate("https://t.example.com/" + "a".repeat(2100) + "/{z}/{x}/{y}.png"))
        assertTrue(MapTileTemplate.isSafeTemplate("https://{s}.t.example.com/{z}/{x}/{-y}{r}.png"))
    }

    @Test
    fun `absent block or blank attribution falls back to OpenStreetMap`() {
        assertNull(MapTileTemplate.from(null))
        assertNull(MapTileTemplate.from(config(null)))
        assertNull(MapTileTemplate.from(config("https://t.example.com/{z}/{x}/{y}.png", attribution = null)))
        assertNull(MapTileTemplate.from(config("https://t.example.com/{z}/{x}/{y}.png", attribution = "  <a href=\"https://x.org\"> </a> ")))
    }

    @Test
    fun `attribution becomes plain text with its first https link`() {
        val t =
            assertNotNullAndGet(
                MapTileTemplate.from(
                    config(
                        "https://t.example.com/{z}/{x}/{y}.png",
                        attribution =
                            """<a href="javascript:alert(1)">Bad</a> &copy; <a href='https://www.openstreetmap.org/copyright'>OpenStreetMap</a>""" +
                                """ contributors &amp; <a href="https://carto.com/attributions">CARTO</a><script>x</script>""",
                    ),
                ),
            )
        assertEquals("Bad © OpenStreetMap contributors & CARTOx", t.attributionText)
        assertEquals("https://www.openstreetmap.org/copyright", t.attributionUrl)
        assertEquals("© OpenStreetMap", MapAttribution.parse("&#169; Open<b>Street</b>Map").first)
        assertNull(MapAttribution.parse("Plain text, no links").second)
        assertEquals("a b", MapAttribution.parse("a<br/>b").first)
    }

    @Test
    fun `max zoom provider and labels are normalised`() {
        val url = "https://t.example.com/{z}/{x}/{y}.png"
        assertEquals(20, MapTileTemplate.from(config(url, maxZoom = 20))!!.maxZoom)
        assertEquals(MapTileTemplate.DEFAULT_MAX_ZOOM, MapTileTemplate.from(config(url, maxZoom = 40))!!.maxZoom)
        assertEquals(MapTileTemplate.DEFAULT_MAX_ZOOM, MapTileTemplate.from(config(url, maxZoom = 0))!!.maxZoom)
        assertEquals(MapTileTemplate.DEFAULT_MAX_ZOOM, MapTileTemplate.from(config(url))!!.maxZoom)
        assertEquals("custom", MapTileTemplate.from(config(url, provider = "../etc"))!!.provider)
        assertEquals("carto-voyager", MapTileTemplate.from(config(url, provider = "Carto-Voyager"))!!.provider)
        assertTrue(MapTileTemplate.from(config(url))!!.englishLabels)
        assertFalse(MapTileTemplate.from(config(url, labels = null))!!.englishLabels)
    }

    @Test
    fun `source name is cache-safe and distinct per template`() {
        val a = template("https://a.example.com/{z}/{x}/{y}.png")
        val b = template("https://b.example.com/{z}/{x}/{y}.png")
        assertTrue(a.sourceName, a.sourceName.matches(Regex("^tp-[a-z0-9_.-]+-[0-9a-f]+$")))
        assertNotEquals(a.sourceName, b.sourceName)
        assertEquals(a, template("https://a.example.com/{z}/{x}/{y}.png"))
        assertEquals(a.hashCode(), template("https://a.example.com/{z}/{x}/{y}.png").hashCode())
    }
}
