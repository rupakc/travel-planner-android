package io.github.rupakc.travelplanner.core.model.config

import io.github.rupakc.travelplanner.core.model.json.TravelJson
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** `GET /api/config` `map` (contract C9): decodes the live shape, and a missing or malformed block never breaks the config. */
class MapTilesConfigTest {
    @Test
    fun `map block decodes the live shape`() {
        val cfg =
            TravelJson.decodeFromString<ClientConfigDto>(
                """
                {"features":{"trips":true},
                 "map":{"provider":"carto-voyager","tile_url":"https://{s}.basemaps.example.com/rastertiles/voyager/{z}/{x}/{y}{r}.png",
                        "attribution":"&copy; <a href=\"https://www.openstreetmap.org/copyright\">OpenStreetMap</a> contributors",
                        "subdomains":["a","b","c","d"],"max_zoom":20,"labels":"en"}}
                """.trimIndent(),
            )
        val map = cfg.map!!
        assertEquals("carto-voyager", map.provider)
        assertEquals("https://{s}.basemaps.example.com/rastertiles/voyager/{z}/{x}/{y}{r}.png", map.tileUrl)
        assertTrue(map.attribution!!.contains("OpenStreetMap"))
        assertEquals(listOf("a", "b", "c", "d"), map.subdomains)
        assertEquals(20, map.maxZoom)
        assertEquals("en", map.labels)
        assertEquals(true, cfg.features?.trips)
    }

    @Test
    fun `older backend without the block decodes to null`() {
        val cfg = TravelJson.decodeFromString<ClientConfigDto>("""{"features":{"trips":true}}""")
        assertNull(cfg.map)
    }

    @Test
    fun `null subdomains and a numeric-string zoom are lenient`() {
        val cfg =
            TravelJson.decodeFromString<ClientConfigDto>(
                """{"map":{"tile_url":"https://t.example.com/{z}/{x}/{y}.png","attribution":"x","subdomains":null,"max_zoom":"18"}}""",
            )
        assertEquals(emptyList<String>(), cfg.map?.subdomains)
        assertEquals(18, cfg.map?.maxZoom)
        assertNull(cfg.map?.provider)
    }

    @Test
    fun `a malformed map block is null and the rest of the config still decodes`() {
        for (bad in listOf("\"oops\"", "[1,2]", "null", "42", """{"tile_url":{"nested":true},"subdomains":{"a":1}}""")) {
            val cfg = TravelJson.decodeFromString<ClientConfigDto>("""{"features":{"trips":true},"map":$bad}""")
            assertEquals(bad, true, cfg.features?.trips)
            val map = cfg.map
            // An object with wrongly typed fields keeps only what decodes (lenient strings are null), never throws.
            if (bad.startsWith("{")) assertNull(bad, map?.tileUrl) else assertNull(bad, map)
        }
    }
}
