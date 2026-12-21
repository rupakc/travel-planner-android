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
}
