package io.github.rupakc.travelplanner.core.model.search

import io.github.rupakc.travelplanner.core.model.chat.TripSummary
import io.github.rupakc.travelplanner.core.model.json.TravelJson
import io.github.rupakc.travelplanner.core.model.section.ItineraryData
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The additive fields that let the app say what a money figure covers (web: open decision 12 of
 * docs/Verification-Architecture.md). An older backend sends none of them, and then nothing is claimed.
 */
class MoneyWordingWireTest {
    @Test
    fun `a discovered destination says what its cost range covers, when the backend does`() {
        val d =
            TravelJson.decodeFromString(
                DiscoveredDestination.serializer(),
                """{"city":"Lisbon","estimated_cost_usd_low":2800,"estimated_cost_usd_high":4400,
                "cost_basis":"agent","cost_covers":"party","cost_travelers":4}""",
            )
        assertEquals("party", d.costCovers)
        assertEquals(4, d.costTravelers)
        assertEquals(2800.0, d.estimatedCostUsdLow)
        val old = TravelJson.decodeFromString(DiscoveredDestination.serializer(), """{"city":"Lisbon","estimated_cost_usd_low":1400}""")
        assertNull(old.costCovers)
        assertNull(old.costTravelers)
        // the sentence is for the party the request was sent for, and no other
        assertEquals(4, d.partyCovered(askedFor = 4))
        assertNull(d.partyCovered(askedFor = 3))
        assertNull(d.partyCovered(askedFor = null))
        assertNull(old.partyCovered(askedFor = 1))
        assertNull(d.copy(costCovers = "person").partyCovered(askedFor = 4))
    }

    @Test
    fun `a compare estimate carries the party total the budget was compared with`() {
        val e =
            TravelJson.decodeFromString(
                CompareEstimate.serializer(),
                """{"total_usd":2200,"partial":false,"budget_status":"over","travelers":2,"party_total_usd":4400}""",
            )
        assertEquals(2, e.travelers)
        assertEquals(4400.0, e.partyTotalUsd)
        assertEquals("over", e.budgetStatus)
        val old = TravelJson.decodeFromString(CompareEstimate.serializer(), """{"total_usd":2200,"budget_status":"under"}""")
        assertNull(old.travelers)
        assertNull(old.partyTotalUsd)
    }

    @Test
    fun `a template itinerary has placeholder costs, from the app or the server`() {
        fun itinerary(json: String) = TravelJson.decodeFromString(ItineraryData.serializer(), json)
        assertTrue(itinerary("""{"days":[],"source":"template"}""").hasPlaceholderCosts)
        assertTrue(itinerary("""{"days":[],"price_basis":"placeholder"}""").hasPlaceholderCosts)
        assertFalse(itinerary("""{"days":[],"total_estimated_cost_usd":560}""").hasPlaceholderCosts)
        assertFalse(ItineraryData().hasPlaceholderCosts)
    }

    @Test
    fun `a chat plan says what its total covers only with the server's stamp`() {
        fun summary(json: String) = TravelJson.decodeFromString(TripSummary.serializer(), json)
        assertTrue(summary("""{"total_cost_usd":900,"cost_covers":"person_activities_meals"}""").costsArePerPersonActivitiesMeals)
        // restored from the device, saved in a plan, or from an older server: nobody knows what it covers
        assertFalse(summary("""{"total_cost_usd":900}""").costsArePerPersonActivitiesMeals)
        assertFalse(summary("""{"total_cost_usd":900,"cost_covers":"party"}""").costsArePerPersonActivitiesMeals)
    }
}
