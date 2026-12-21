package io.github.rupakc.travelplanner.feature.results

import io.github.rupakc.travelplanner.core.model.search.SelectedOptimization
import io.github.rupakc.travelplanner.core.model.search.TravelSearchRequest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** [Replans.apply]: which patch fields reach the request, cleaned, and when nothing re-runs. */
class ReplanPatchTest {
    private val request =
        TravelSearchRequest(origin = "LHR", destination = "Lisbon", departureDate = "2026-12-01", returnDate = "2026-12-08", nationality = "British")

    @Test
    fun `carbon fields are applied rounded and clamped`() {
        val next =
            Replans.apply(
                request,
                ReplanPatch(
                    carbonTargetKg = 412.345,
                    carbonTargets = mapOf("flights" to 300.04, "transport" to 12.0, "spaceships" to 1.0),
                    carbonAppetite = 1.7,
                ),
            )!!
        assertEquals(412.3, next.carbonTargetKg!!, 0.0)
        assertEquals(mapOf("flights" to 300.0, "transport" to 12.0), next.carbonTargets)
        assertEquals(1.0, next.carbonAppetite, 0.0)
        assertEquals(request.destination, next.destination)
        assertNull(next.optimizations)
    }

    @Test
    fun `optimizations are de-duplicated, cleaned and capped`() {
        val picks =
            (1..20).map { SelectedOptimization(id = "f$it", title = "Fix $it") } + SelectedOptimization("f1", "dup") + SelectedOptimization(" ", "blank")
        val next = Replans.apply(request, ReplanPatch(optimizations = picks))!!
        assertEquals(Replans.MAX_OPTIMIZATIONS, next.optimizations!!.size)
        assertEquals("Fix 1", next.optimizations!!.first().title)
    }

    @Test
    fun `a re-plan keeps the other kind and replaces its own`() {
        val withCarbon = Replans.apply(request, ReplanPatch(carbonTargetKg = 300.0, carbonAppetite = 0.3))!!
        val both = Replans.apply(withCarbon, ReplanPatch(optimizations = listOf(SelectedOptimization("a", "Earlier start"))))!!
        assertEquals(300.0, both.carbonTargetKg!!, 0.0)
        assertEquals(0.3, both.carbonAppetite, 0.0)
        val again = Replans.apply(both, ReplanPatch(optimizations = listOf(SelectedOptimization("b", "Swap days"))))!!
        assertEquals(listOf("b"), again.optimizations!!.map { it.id })
    }

    @Test
    fun `nothing usable or a gated kind means no re-run`() {
        assertNull(Replans.apply(request, ReplanPatch()))
        assertNull(Replans.apply(request, ReplanPatch(carbonTargetKg = Double.NaN, carbonTargets = mapOf("flights" to -1.0))))
        assertNull(Replans.apply(request, ReplanPatch(carbonTargetKg = 100.0), carbonAllowed = false))
        assertNull(Replans.apply(request, ReplanPatch(optimizations = listOf(SelectedOptimization("a", "x"))), optimizationsAllowed = false))
        assertNull(Replans.apply(request, ReplanPatch(optimizations = emptyList())))
    }

    // ── batch-4 #4: a Re-plan sends the union of every pending Studio edit ──────────────────────

    @Test
    fun `budget is applied and a non-positive budget never re-runs`() {
        assertEquals(2400.0, Replans.apply(request, ReplanPatch(budgetUsd = 2400.0))!!.budgetUsd!!, 0.0)
        assertNull(Replans.apply(request, ReplanPatch(budgetUsd = 0.0)))
        assertNull(Replans.apply(request, ReplanPatch(budgetUsd = Double.NaN)))
    }

    @Test
    fun `merge layers every section's edit with the fresher one winning`() {
        val staged = ReplanPatch(carbonAppetite = 0.3, budgetUsd = 2000.0, optimizations = listOf(SelectedOptimization("a", "A")))
        val trigger = ReplanPatch(carbonTargetKg = 300.0, budgetUsd = 2500.0)
        val union = staged.merge(trigger)
        assertEquals(0.3, union.carbonAppetite!!, 0.0) // kept from staged
        assertEquals(300.0, union.carbonTargetKg!!, 0.0) // added by trigger
        assertEquals(2500.0, union.budgetUsd!!, 0.0) // trigger wins the overlap
        assertEquals(listOf("a"), union.optimizations!!.map { it.id }) // kept from staged
    }

    @Test
    fun `a union patch reaches the request as one re-plan`() {
        val union = ReplanPatch(carbonAppetite = 0.2).merge(ReplanPatch(budgetUsd = 1800.0, optimizations = listOf(SelectedOptimization("x", "X"))))
        val next = Replans.apply(request, union)!!
        assertEquals(0.2, next.carbonAppetite, 0.0)
        assertEquals(1800.0, next.budgetUsd!!, 0.0)
        assertEquals(listOf("x"), next.optimizations!!.map { it.id })
    }
}
