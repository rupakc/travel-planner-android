package io.github.rupakc.travelplanner.core.model.section

import io.github.rupakc.travelplanner.core.model.json.TravelJson
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** The optional `source_url` (a verifier-found page for a url-less event) decodes and defaults to null. */
class TravelEventDecodeTest {
    @Test
    fun `source_url decodes into sourceUrl`() {
        val event =
            TravelJson.decodeFromString(
                EventsData.serializer(),
                """{"results":[{"name":"E","source_url":"https://host/e"}]}""",
            ).results.single()
        assertEquals("https://host/e", event.sourceUrl)
    }

    @Test
    fun `sourceUrl is null when the key is absent`() {
        val event =
            TravelJson.decodeFromString(
                EventsData.serializer(),
                """{"results":[{"name":"E"}]}""",
            ).results.single()
        assertNull(event.sourceUrl)
    }
}
