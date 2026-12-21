package io.github.rupakc.travelplanner.core.domain.server

import io.github.rupakc.travelplanner.core.model.config.ClientConfigDto
import io.github.rupakc.travelplanner.core.model.json.TravelJson
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** The `/api/config` `map` block reaches the shell (and so the Itinerary Studio map) through [JourneyFlags]. */
class JourneyFlagsMapTilesTest {
    @Test
    fun `map block is carried through`() {
        val config =
            TravelJson.decodeFromString(
                ClientConfigDto.serializer(),
                """{"features":{"trips":true},"map":{"provider":"p","tile_url":"https://t.example.com/{z}/{x}/{y}.png","attribution":"© P","labels":"en"}}""",
            )
        val flags = JourneyFlags(config)
        assertEquals("https://t.example.com/{z}/{x}/{y}.png", flags.mapTiles?.tileUrl)
        assertEquals("en", flags.mapTiles?.labels)
    }

    @Test
    fun `older backend has no map block`() {
        assertNull(JourneyFlags(TravelJson.decodeFromString(ClientConfigDto.serializer(), """{"features":{"trips":true}}""")).mapTiles)
        assertNull(JourneyFlags.OFF.mapTiles)
    }
}
