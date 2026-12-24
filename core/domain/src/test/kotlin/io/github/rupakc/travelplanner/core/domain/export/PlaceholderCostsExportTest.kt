package io.github.rupakc.travelplanner.core.domain.export

import io.github.rupakc.travelplanner.core.domain.itinerary.PlanItinerary
import io.github.rupakc.travelplanner.core.model.json.TravelJson
import io.github.rupakc.travelplanner.core.model.plan.PlanSelections
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * A template itinerary's slot costs are fixed fillers. Its marker (`source` / `price_basis`) travels with the saved
 * snapshot, and no reader of the snapshot (plan, share, .ics) shows or exports the fillers as costs.
 */
class PlaceholderCostsExportTest {
    private fun snapshot(marker: String) =
        TravelJson
            .parseToJsonElement(
                """{"days":[{"day_number":1,"date":"2027-04-01","daily_estimated_cost_usd":90,
                "slots":[{"time_of_day":"morning","activity":"Arrive","estimated_cost_usd":30},
                         {"time_of_day":"evening","activity":"Dinner","estimated_cost_usd":40}]}],
                "total_estimated_cost_usd":90$marker}""",
            ).jsonObject

    private fun slotsOf(day: JsonObject) = (day["slots"] as JsonArray).map { it.jsonObject }

    @Test
    fun `the export drops a template's filler costs and keeps real estimates`() {
        for (marker in listOf(""","source":"template"""", ""","price_basis":"placeholder"""")) {
            val day = PlanIcs.planItineraryDays(null, snapshot(marker)).single()
            assertFalse("daily_estimated_cost_usd" in day)
            assertTrue(slotsOf(day).none { "estimated_cost_usd" in it })
            assertEquals(listOf("Arrive", "Dinner"), slotsOf(day).map { it["activity"].toString().trim('"') })
        }
        val real = PlanIcs.planItineraryDays(null, snapshot("")).single()
        assertTrue("daily_estimated_cost_usd" in real)
        assertTrue(slotsOf(real).all { "estimated_cost_usd" in it })
    }

    @Test
    fun `plan and share screens read the marker from the saved snapshot`() {
        val template = PlanItinerary.days(PlanSelections(itinerarySnapshot = snapshot(""","source":"template"""")))
        assertTrue(template.single().slots.all { it.slot.estimatedCostUsd == null })
        assertNull(template.single().day.dailyEstimatedCostUsd)
        val real = PlanItinerary.days(PlanSelections(itinerarySnapshot = snapshot("")))
        assertEquals(listOf(30.0, 40.0), real.single().slots.map { it.slot.estimatedCostUsd })
    }
}
