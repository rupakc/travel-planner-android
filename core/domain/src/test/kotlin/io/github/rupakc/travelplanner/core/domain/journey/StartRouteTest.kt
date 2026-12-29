package io.github.rupakc.travelplanner.core.domain.journey

import io.github.rupakc.travelplanner.core.domain.server.JourneyFlags
import org.junit.Assert.assertEquals
import org.junit.Test

class StartRouteTest {
    private val on = JourneyFlags(trips = true, journey = true)

    private data class Case(val name: String, val flags: JourneyFlags, val expected: StartRoute)

    @Test
    fun startRouteTable() {
        // The landing screen depends on the flags alone: sign-in and the trip count no longer move it off Explore,
        // so a signed-in user with many trips lands on Explore just like a signed-out user with none.
        val cases =
            listOf(
                Case("journey on", on, StartRoute.Explore),
                Case("trips api without journey ui", JourneyFlags(trips = true), StartRoute.Classic),
                Case("journey flag without trips api", JourneyFlags(journey = true), StartRoute.Classic),
                Case("old backend", JourneyFlags.OFF, StartRoute.Classic),
            )
        cases.forEach { assertEquals(it.name, it.expected, resolveStartRoute(it.flags)) }
    }

    @Test
    fun splashHoldsOnlyWhileTheConfigIsUnknownAndWithinTwoSeconds() {
        assertEquals(true, StartGate.hold(configKnown = false, waitedMs = 100))
        assertEquals(false, StartGate.hold(configKnown = false, waitedMs = 2_000))
        assertEquals(false, StartGate.hold(configKnown = true, waitedMs = 0))
        assertEquals(false, StartGate.hold(configKnown = true, waitedMs = 500))
    }
}
