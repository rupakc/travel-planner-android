package io.github.rupakc.travelplanner.feature.results.replan

import io.github.rupakc.travelplanner.core.model.carbon.CarbonCategory
import io.github.rupakc.travelplanner.core.model.carbon.CarbonFootprint
import io.github.rupakc.travelplanner.core.model.carbon.CarbonTargetCategory
import io.github.rupakc.travelplanner.core.model.carbon.CarbonTargetsHint
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Pure Carbon planner rules: ranges from `targets_hint` or the 30 % fallback, totals, the dial and the patch. */
class CarbonPlannerTest {
    private val hinted =
        CarbonFootprint(
            totalKg = 300.0,
            categories = listOf(CarbonCategory("flights", 200.0), CarbonCategory("stays", 60.0), CarbonCategory("ground", 40.0), CarbonCategory("food", 0.0)),
            targetsHint =
                CarbonTargetsHint(
                    categories =
                        listOf(
                            CarbonTargetCategory(key = "flights", targetKey = "flights", currentKg = 200.0, floorKg = 120.0),
                            CarbonTargetCategory(key = "stays", targetKey = "stays", currentKg = 60.0, floorKg = 60.0, noteCode = "hotel_country_average"),
                            CarbonTargetCategory(key = "ground", targetKey = "transport", currentKg = 40.0, floorKg = 10.0),
                        ),
                ),
        )

    @Test
    fun `rows come from the hint in category order, empty categories left out`() {
        val rows = CarbonPlanner.rows(hinted)
        assertEquals(listOf("flights", "stays", "ground"), rows.map { it.key })
        assertEquals("transport", rows[2].targetKey)
        assertEquals(120.0, rows[0].floorKg, 0.0)
        assertFalse(rows[1].adjustable)
        assertEquals("hotel_country_average", rows[1].noteCode)
        assertTrue(rows.all { it.fromHint })
    }

    @Test
    fun `without a hint the range is 30 to 100 percent of today`() {
        val rows = CarbonPlanner.rows(hinted.copy(targetsHint = null))
        assertEquals(60.0, rows.first { it.key == "flights" }.floorKg, 1e-9)
        assertEquals("transport", rows.first { it.key == "ground" }.targetKey)
        assertFalse(rows.any { it.fromHint })
    }

    @Test
    fun `targets are clamped and the total spreads over the headroom`() {
        val rows = CarbonPlanner.rows(hinted)
        assertEquals(120.0, CarbonPlanner.targets(rows, mapOf("flights" to 5.0)).getValue("flights"), 0.0)
        // headroom 80 + 30 = 110; asking for 245 cuts 55 = half of each row's headroom
        val split = CarbonPlanner.withTotal(rows, 245.0)
        assertEquals(160.0, split.getValue("flights"), 1e-9)
        assertEquals(60.0, split.getValue("stays"), 1e-9)
        assertEquals(25.0, split.getValue("ground"), 1e-9)
        assertEquals(245.0, CarbonPlanner.targetTotal(rows, split), 1e-9)
    }

    @Test
    fun `the dial follows the backend rule and never loosens the traveller's choice`() {
        assertEquals(1.0, CarbonPlanner.appetite(300.0, 300.0, requestAppetite = 1.0), 0.0)
        assertEquals(0.5, CarbonPlanner.appetite(300.0, 300.0, requestAppetite = null), 0.0)
        // 15 % cut → 1 − 0.15 / 0.45 = 0.67
        assertEquals(0.67, CarbonPlanner.appetite(100.0, 85.0, requestAppetite = 0.9), 0.0)
        assertEquals(0.4, CarbonPlanner.appetite(100.0, 85.0, requestAppetite = 0.4), 0.0)
        assertEquals(0.0, CarbonPlanner.appetite(100.0, 40.0, requestAppetite = 0.5), 0.0)
        assertEquals(0.3, CarbonPlanner.appetite(100.0, 99.0, requestAppetite = 0.8, suggested = 0.3), 0.0)
    }

    @Test
    fun `the patch carries request keys and needs a real cut`() {
        val rows = CarbonPlanner.rows(hinted)
        assertNull(CarbonPlanner.patch(rows, emptyMap(), requestAppetite = 0.5))
        val patch = CarbonPlanner.patch(rows, mapOf("flights" to 150.0, "ground" to 20.0), requestAppetite = 0.5)!!
        assertEquals(230.0, patch.carbonTargetKg!!, 0.0)
        assertEquals(mapOf("flights" to 150.0, "stays" to 60.0, "transport" to 20.0), patch.carbonTargets)
        // cut 70/300 = 23.3 % → 1 − 0.2333 / 0.45 = 0.48, below the 0.5 chosen
        assertEquals(0.48, patch.carbonAppetite!!, 0.0)
        assertNull(patch.optimizations)
    }
}
