package io.github.rupakc.travelplanner.core.model.stream

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** `EventDecoder.decodeImport` mirrors `decodeSearch`: total, forward-compatible, malformed → null. */
class ImportEventDecoderTest {
    @Test
    fun `stage frame keeps the raw stage, unknown stage tolerated`() {
        assertEquals(ImportStreamEvent.Stage("watching"), EventDecoder.decodeImport("""{"type":"stage","stage":"watching"}"""))
        assertEquals(ImportStreamEvent.Stage("brewing"), EventDecoder.decodeImport("""{"type":"stage","stage":"brewing"}"""))
    }

    @Test
    fun `preview frame decodes the preview with timestamp and video block`() {
        val payload =
            """
            {"type":"preview","data":{"title":"Lisbon in 48h",
            "source":{"kind":"url","url":"https://youtu.be/abc","video":{"platform":"youtube","kind":"video","content_read":"video","duration_seconds":720,"clipped":true,"clip_seconds":300}},
            "places":[{"id":"p1","name":"Time Out Market","timestamp":84,"confidence":0.2}]}}
            """.trimIndent()
        val event = EventDecoder.decodeImport(payload) as ImportStreamEvent.Preview
        assertEquals("Lisbon in 48h", event.data.title)
        assertEquals("youtube", event.data.source.video?.platform)
        assertEquals(true, event.data.source.video?.clipped)
        assertEquals(300, event.data.source.video?.clipSeconds)
        assertEquals(84, event.data.places.first().timestampSeconds)
    }

    @Test
    fun `error frame carries the message and stable code`() {
        val event = EventDecoder.decodeImport("""{"type":"error","error":"Private video","error_code":"video_private"}""") as ImportStreamEvent.Error
        assertEquals("video_private", event.errorCode)
        assertEquals("Private video", event.error)
    }

    @Test
    fun `done is terminal, unknown type is tolerated, malformed is null`() {
        assertEquals(ImportStreamEvent.Done, EventDecoder.decodeImport("""{"type":"done"}"""))
        assertTrue(EventDecoder.decodeImport("""{"type":"heartbeat"}""") is ImportStreamEvent.Unknown)
        assertNull(EventDecoder.decodeImport("not json"))
    }
}
