package io.github.rupakc.travelplanner.core.domain.itinerary

import io.github.rupakc.travelplanner.core.model.section.ItineraryData
import kotlinx.serialization.json.JsonObject

private const val SLOT_COST = "estimated_cost_usd"

/**
 * The itinerary with a template's filler costs taken out (slot, day and total), so no screen, share page or
 * export can show them as costs (web `withoutPlaceholderCosts`). An itinerary with real estimates is returned
 * as it is. A cost the traveller typed lives in the edits and is not touched.
 */
fun ItineraryData.withoutPlaceholderCosts(): ItineraryData {
    if (!hasPlaceholderCosts) return this
    return copy(
        totalEstimatedCostUsd = null,
        days =
            days.map { day ->
                day.copy(
                    dailyEstimatedCostUsd = null,
                    slots = day.slots.map { slot -> slot.copy(estimatedCostUsd = null, raw = JsonObject(slot.raw - SLOT_COST)) },
                )
            },
    )
}
