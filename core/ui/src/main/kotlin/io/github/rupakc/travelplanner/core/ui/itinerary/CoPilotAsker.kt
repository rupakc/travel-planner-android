package io.github.rupakc.travelplanner.core.ui.itinerary

import androidx.compose.runtime.staticCompositionLocalOf

/**
 * Opens the trip co-pilot with [ask]'s prompt (implemented by the app shell as a navigation to `CoPilotRoute(seed)`).
 * Features never depend on each other, so the itinerary renderer reads [LocalCoPilotAsker] (web `CoPilotContext`).
 */
fun interface CoPilotAsker {
    /** Opens the co-pilot and sends [prompt] as its first question. */
    fun ask(prompt: String)
}

/** The asker of the current screen, or null: itinerary slots then show no "Swap" / "Why here?" actions. */
val LocalCoPilotAsker = staticCompositionLocalOf<CoPilotAsker?> { null }
