package io.github.rupakc.travelplanner.feature.results.sections

import io.github.rupakc.travelplanner.core.model.section.TransportJourneyOption
import io.github.rupakc.travelplanner.core.model.section.TransportLeg
import io.github.rupakc.travelplanner.feature.results.sections.info.transportRouteUrl
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The source link for a transport option: a real http(s) booking_url, else a labelled web search of the route. */
class TransportRouteUrlTest {
    @Test
    fun `a real http(s) booking url is used verbatim as the route source`() {
        val option = TransportJourneyOption(mode = "train", bookingUrl = "https://www.sncf-connect.com/route/123")
        val leg = TransportLeg(from = "Paris", to = "Lyon")
        assertEquals("https://www.sncf-connect.com/route/123", transportRouteUrl(option, leg))
    }

    @Test
    fun `a non-http booking url falls back to a web search naming the mode and both endpoints`() {
        val option = TransportJourneyOption(mode = "train", bookingUrl = "geo:48.85,2.35")
        val url = transportRouteUrl(option, TransportLeg(from = "Paris", to = "Lyon"))
        assertTrue("expected a google search url, got $url", url.startsWith("https://www.google.com/search?q="))
        assertTrue(url.contains("train"))
        assertTrue(url.contains("Paris"))
        assertTrue(url.contains("Lyon"))
    }

    @Test
    fun `with no booking url and no fields the fallback is still an http(s) url`() {
        val url = transportRouteUrl(TransportJourneyOption(), TransportLeg())
        assertTrue(url.startsWith("https://"))
    }
}
