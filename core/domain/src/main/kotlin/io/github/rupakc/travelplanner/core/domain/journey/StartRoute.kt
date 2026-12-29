package io.github.rupakc.travelplanner.core.domain.journey

import io.github.rupakc.travelplanner.core.domain.server.JourneyFlags

/** Where the app starts. */
enum class StartRoute {
    /** Journey UI on: everyone lands on Search (Explore) with its Chat / Near me entries. Trips stays a bottom-bar tab. */
    Explore,

    /** Journey UI off (previous backend or flag off): the five existing tabs and their own start. */
    Classic,
}

/**
 * The home rule. With the journey shell on everyone lands on [StartRoute.Explore]; Trips is still reachable from the
 * bottom tab bar but is no longer an auto-start, so the landing screen no longer depends on sign-in or the trip count.
 * With the journey UI off (or the trips API off) the classic shell starts instead.
 */
fun resolveStartRoute(flags: JourneyFlags): StartRoute =
    if (!flags.journey || !flags.trips) StartRoute.Classic else StartRoute.Explore

/** Splash gate: no flash of the wrong start screen. */
object StartGate {
    const val MAX_WAIT_MS = 2_000L

    /**
     * True while the splash should stay: the start screen depends only on the config, so this holds only while the
     * config is still unknown, for at most [MAX_WAIT_MS].
     */
    fun hold(configKnown: Boolean, waitedMs: Long): Boolean = waitedMs < MAX_WAIT_MS && !configKnown
}
