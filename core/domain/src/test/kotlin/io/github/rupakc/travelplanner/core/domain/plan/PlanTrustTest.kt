package io.github.rupakc.travelplanner.core.domain.plan

import io.github.rupakc.travelplanner.core.domain.results.obj
import io.github.rupakc.travelplanner.core.domain.results.selectionsOf
import io.github.rupakc.travelplanner.core.model.plan.PlanSelections
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Port of the web's `frontend/src/utils/planTrust.test.js` (same cases, names "describe - it"), plus Android cases
 * for the single-`flight` selection slot the web keeps in its `flights` array.
 */
class PlanTrustTest {
    private fun passes(vararg ids: String) = ids.map { mapOf("id" to it, "status" to "pass") }

    private fun verified(vararg extra: Pair<String, Any?>) = mapOf("verification" to mapOf("status" to "verified", "verifiers" to passes("link", "web_search")), *extra)

    private fun unverified(vararg extra: Pair<String, Any?>) = mapOf("verification" to mapOf("status" to "unverified"), *extra)

    // --- empty / absent -------------------------------------------------------------------------

    @Test
    fun `empty - returns all zeros and no official facts`() {
        assertEquals(PlanTrust(), computePlanTrust(PlanSelections()))
    }

    @Test
    fun `empty - tolerates null selections`() {
        assertEquals(0, computePlanTrust(null).total)
        assertEquals(OfficialFacts(), computePlanTrust(null).officialFacts)
    }

    // --- activities -----------------------------------------------------------------------------

    @Test
    fun `activities - counts a verified activity and an unverified activity`() {
        val t = computePlanTrust(selectionsOf(obj("activities" to listOf(verified(), unverified()))))
        assertEquals(2, t.total)
        assertEquals(1, t.verified)
        assertEquals(1, t.confirmed)
        assertEquals(0, t.foundOnline)
        assertEquals(2, t.estimatedPrices)
    }

    // --- flights --------------------------------------------------------------------------------

    @Test
    fun `flights - distinguishes a live fare from an estimated one`() {
        val t = computePlanTrust(selectionsOf(obj("flights" to listOf(mapOf("live_fare" to true), mapOf("price_usd" to 500)))))
        assertEquals(2, t.total)
        assertEquals(1, t.live)
        assertEquals(0, t.confirmed)
        assertEquals(0, t.verified)
        assertEquals(1, t.estimatedPrices)
    }

    @Test
    fun `flights - does not treat a hotel or activity live_fare flag as a live fare`() {
        val t = computePlanTrust(selectionsOf(obj("activities" to listOf(mapOf("live_fare" to true)))))
        assertEquals(0, t.live)
        assertEquals(0, t.confirmed)
        assertEquals(1, t.estimatedPrices)
    }

    @Test
    fun `flights - the single flight slot counts like a flight (Android adaptation)`() {
        val live = computePlanTrust(selectionsOf(obj("flight" to mapOf("live_fare" to true))))
        assertEquals(1, live.total)
        assertEquals(1, live.live)
        assertEquals(0, live.confirmed)
        assertEquals(0, live.estimatedPrices)

        val both = computePlanTrust(selectionsOf(obj("flight" to mapOf("price_usd" to 500), "flights" to listOf(mapOf("live_fare" to true)))))
        assertEquals(2, both.total)
        assertEquals(1, both.live)
        assertEquals(0, both.confirmed)
        assertEquals(1, both.estimatedPrices)
    }

    // --- hotel ----------------------------------------------------------------------------------

    @Test
    fun `hotel - counts a present hotel toward total and estimatedPrices`() {
        val t = computePlanTrust(selectionsOf(obj("hotel" to mapOf("name" to "Grand"))))
        assertEquals(1, t.total)
        assertEquals(1, t.estimatedPrices)
        assertEquals(0, t.confirmed)
    }

    @Test
    fun `hotel - counts a link_verified hotel as foundOnline, never as confirmed`() {
        val t = computePlanTrust(selectionsOf(obj("hotel" to mapOf("link_verified" to true))))
        assertEquals(1, t.total)
        assertEquals(0, t.confirmed)
        assertEquals(1, t.foundOnline)
        assertEquals(0, t.verified)
        assertEquals(1, t.estimatedPrices)
    }

    // --- link_verified places -------------------------------------------------------------------

    @Test
    fun `places - link_verified counts as foundOnline but not confirmed and no price`() {
        val t = computePlanTrust(selectionsOf(obj("places_to_see" to listOf(mapOf("link_verified" to true)))))
        assertEquals(1, t.total)
        assertEquals(0, t.confirmed)
        assertEquals(1, t.foundOnline)
        assertEquals(0, t.verified)
        assertEquals(0, t.estimatedPrices)
    }

    @Test
    fun `places - does not double-count a verified item that is also link_verified`() {
        val t = computePlanTrust(selectionsOf(obj("activities" to listOf(verified("link_verified" to true)))))
        assertEquals(1, t.verified)
        assertEquals(1, t.confirmed)
        assertEquals(0, t.foundOnline)
    }

    // --- trips saved under the old rules --------------------------------------------------------

    @Test
    fun `saved trips - a stored verified is re-judged from its evidence`() {
        val old = mapOf("verification" to mapOf("status" to "verified", "authority" to "official", "verifiers" to passes("web_search", "ai_crosscheck")))
        val t = computePlanTrust(selectionsOf(obj("activities" to listOf(old))))
        assertEquals(0, t.confirmed)
        assertEquals(0, t.official)
    }

    @Test
    fun `saved trips - a contradicted item is not found online`() {
        val t = computePlanTrust(selectionsOf(obj("events" to listOf(mapOf("link_verified" to true, "verification" to mapOf("status" to "conflict"))))))
        assertEquals(0, t.foundOnline)
    }

    // --- officialFacts from sections ------------------------------------------------------------

    @Test
    fun `officialFacts - reads visa, emergency_card and forex authority`() {
        val official = mapOf("verification" to mapOf("authority" to "official", "rules" to 2))
        val sections =
            obj(
                "visa" to official,
                "emergency_card" to mapOf("verification" to mapOf("authority" to null)),
                "forex" to official,
            )
        val t = computePlanTrust(PlanSelections(), sections)
        assertEquals(OfficialFacts(visa = true, emergency = false, forex = true), t.officialFacts)
        assertTrue(t.officialFacts.any)
        assertFalse(t.officialFacts.visaAndEmergency)
        assertTrue(OfficialFacts(visa = true, emergency = true).visaAndEmergency)
        val old = obj("visa" to mapOf("verification" to mapOf("authority" to "official")))
        assertFalse(computePlanTrust(PlanSelections(), old).officialFacts.visa)
    }

    @Test
    fun `officialFacts - treats missing or malformed sections as no official facts`() {
        assertEquals(OfficialFacts(), computePlanTrust(PlanSelections(), null).officialFacts)
        assertFalse(computePlanTrust(PlanSelections(), obj("visa" to emptyMap<String, Any?>())).officialFacts.visa)
    }
}
