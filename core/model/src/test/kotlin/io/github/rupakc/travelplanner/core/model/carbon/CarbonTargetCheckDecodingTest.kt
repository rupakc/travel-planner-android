package io.github.rupakc.travelplanner.core.model.carbon

import io.github.rupakc.travelplanner.core.model.json.TravelJson
import io.github.rupakc.travelplanner.core.model.section.SectionDecoder
import io.github.rupakc.travelplanner.core.model.section.SectionId
import io.github.rupakc.travelplanner.core.model.section.StressTestData
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The additive `target_check` (carbon) and `budget_check` (Trip Health Check) decode as sent, and are optional. */
class CarbonTargetCheckDecodingTest {
    private fun footprint(json: String) = TravelJson.decodeFromString(CarbonFootprint.serializer(), json)

    @Test
    fun `a missed total with the smallest levers decodes`() {
        val check =
            footprint(
                """{"total_kg":456.4,"target_check":{
                "total":{"target_kg":400,"actual_kg":456.4,"over_kg":56.4,"state":"missed","met":false},
                "categories":[{"key":"food","target_key":"food","target_kg":60,"actual_kg":101.2,"over_kg":41.2,"state":"missed","met":false},7],
                "not_higher":null,"weakest_method":"estimate","flight_methods":["factor","measured_tim"],"left_out":["activities_unmodelled"],
                "floor_kg":106,"reachable":true,
                "levers":[{"category":"food","code":"diet","label":"Eat vegan","saving_kg":61.1,"params":{"diet":"vegan"}},
                          {"category":"ground","code":"all","label":"x","saving_kg":12,"params":{},"levers":[{"code":"walk_cycle","params":{}},"junk"]}]}}""",
            ).targetCheck!!
        assertEquals(CarbonTargetState.MISSED, check.total!!.state)
        assertEquals(56.4, check.total!!.overKg!!, 0.0)
        assertEquals(listOf("food"), check.categories.map { it.key })
        assertEquals(listOf("diet", "all"), check.levers!!.map { it.code })
        assertEquals(listOf("walk_cycle"), check.levers!![1].levers.map { it.code })
        assertEquals(2, check.flightMethods.size)
        assertEquals(listOf("activities_unmodelled"), check.leftOut)
        assertTrue(check.reachable == true)
    }

    @Test
    fun `an unreachable target has no levers, and an older backend sends no check`() {
        val check =
            footprint(
                """{"target_check":{"total":{"target_kg":1,"actual_kg":300,"state":"missed"},"reachable":false,"levers":null,"floor_kg":180}}""",
            ).targetCheck!!
        assertNull(check.levers)
        assertFalse(check.reachable == true)
        assertNull(footprint("""{"total_kg":300}""").targetCheck)
        assertNull(footprint("""{"total_kg":300,"target_check":"odd"}""").targetCheck)
        assertNull(footprint("""{"target_check":{"total":"odd","levers":"odd"}}""").targetCheck!!.total)
    }

    @Test
    fun `the budget check and a rule-based finding decode on the Trip Health Check`() {
        val json =
            """{"overall":"green","score":92,"mitigated":[],"iterations":1,"revisions":0,
            "budget_check":{"verdict":"may_be_over","limit":3000,"covers":"party","by_estimates":true,"lo":4000,"hi":5200,"basis":"agent",
                            "unknown":0,"sure_lo":0,"travellers":2,"rooms":1},
            "findings":[{"id":"budget-over-budget-ledger","severity":"medium","category":"budget","origin":"engine","code":"over_budget",
                         "certainty":"may_clash","title":"t","detail":"d","issue":"d","suggestion":"","params":{"total":4000,"limit":3000}},
                        {"id":"pacing-x","severity":"low","category":"pacing","origin":"agent","title":"a","detail":"b","suggestion":"c"}]}"""
        val data = SectionDecoder.decode(SectionId.STRESS_TEST, TravelJson.parseToJsonElement(json).jsonObject) as StressTestData
        assertEquals("may_be_over", data.budgetCheck!!.verdict)
        assertEquals(4000.0, data.budgetCheck!!.lo!!, 0.0)
        assertEquals(listOf("engine", "agent"), data.findings.map { it.origin })
        assertEquals("over_budget", data.findings[0].code)
        assertEquals("may_clash", data.findings[0].certainty)
        val old = SectionDecoder.decode(SectionId.STRESS_TEST, TravelJson.parseToJsonElement("""{"overall":"green","score":90,"findings":[]}""").jsonObject)
        assertNull((old as StressTestData).budgetCheck)
    }
}
