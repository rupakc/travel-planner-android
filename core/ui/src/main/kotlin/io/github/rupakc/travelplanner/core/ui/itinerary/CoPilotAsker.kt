package io.github.rupakc.travelplanner.core.ui.itinerary

import androidx.compose.runtime.staticCompositionLocalOf

/**
 * Opens the trip co-pilot with [ask]'s prompt (implemented by the app shell as a navigation to `CoPilotRoute(seed)`).
 * Features never depend on each other, so the itinerary renderer reads [LocalCoPilotAsker] (web `CoPilotContext`).
 */
fun interface CoPilotAsker {
    /**
     * Opens the co-pilot and sends [prompt] as its first question. [intent] (e.g. "itinerary_qa" for the
     * timeline Swap / Why-here pills) routes the backend to answer about the existing itinerary instead of
     * re-running a full plan (batch-5 #4); null for a plain prompt.
     */
    fun ask(prompt: String, intent: String? = null)
}

/** The asker of the current screen, or null: itinerary slots then show no "Swap" / "Why here?" actions. */
val LocalCoPilotAsker = staticCompositionLocalOf<CoPilotAsker?> { null }

/**
 * Opens the trip co-pilot with no seeded question (the app shell's global launcher and any screen's "open co-pilot"
 * button), or null when the co-pilot is unavailable so launchers can hide themselves. Web `CoPilotContext.ask('')`.
 */
val LocalCoPilotOpen = staticCompositionLocalOf<(() -> Unit)?> { null }
