package io.github.rupakc.travelplanner.core.domain.plan

import io.github.rupakc.travelplanner.core.model.plan.PlanSelections
import io.github.rupakc.travelplanner.core.model.plan.TransportPick
import io.github.rupakc.travelplanner.core.model.section.TransportPrice
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The money-ledger rules for a picked transport journey ("How to get there"), as explicit cases rather than the
 * shared `cases.json` fixture (the fixture is co-owned by the backend and web; transport is Android-only for now).
 * Mirrors the web `tripCost` transport semantics: USD only, `per == "party"` is the whole-party total as-is, else
 * per person × travellers; `basis == "live"` is published, else an agent estimate; no USD price → unknown, listed.
 */
class TransportTripCostTest {
    private fun facts(travellers: Int = 2, children: Int = 0) = TripFacts(travellers = travellers, children = children)

    private fun cost(pick: TransportPick, travellers: Int = 2, children: Int = 0) =
        computeTripCost(PlanSelections(transport = listOf(pick)), facts(travellers, children))

    @Test
    fun `a per-person estimate is multiplied by the travellers`() {
        val pick =
            TransportPick(
                from = "Paris",
                to = "Lyon",
                mode = "train",
                price = TransportPrice(amount = 50.0, currency = "USD", per = "person", basis = "estimate"),
            )
        val line = cost(pick, travellers = 2).lines.single { it.kind == CostKind.TRANSPORT }
        assertEquals(100.0, line.amount, 0.0)
        assertEquals(CostBasis.AGENT, line.basis)
        assertEquals("Paris–Lyon by train", line.label)
    }

    @Test
    fun `a per-party fare is counted as-is, not multiplied`() {
        val pick =
            TransportPick(
                from = "Paris",
                to = "Lyon",
                mode = "bus",
                price = TransportPrice(amount = 200.0, currency = "USD", per = "party", basis = "estimate"),
            )
        val line = cost(pick, travellers = 3).lines.single { it.kind == CostKind.TRANSPORT }
        assertEquals(200.0, line.amount, 0.0)
        assertTrue(line.partyFare)
    }

    @Test
    fun `a live fare is a published quote, not an estimate`() {
        val pick =
            TransportPick(from = "Paris", to = "Lyon", mode = "train", price = TransportPrice(amount = 120.0, currency = "USD", per = "party", basis = "live"))
        val line = cost(pick, travellers = 2).lines.single { it.kind == CostKind.TRANSPORT }
        assertEquals(CostBasis.PUBLISHED, line.basis)
        assertEquals(120.0, line.amount, 0.0)
    }

    @Test
    fun `a non-USD price is unknown, listed and never counted`() {
        val pick =
            TransportPick(
                from = "Paris",
                to = "Lyon",
                mode = "train",
                price = TransportPrice(amount = 59.0, currency = "EUR", per = "person", basis = "estimate"),
            )
        val result = cost(pick, travellers = 2)
        assertTrue(result.lines.none { it.kind == CostKind.TRANSPORT })
        val miss = result.unknown.single { it.kind == CostKind.TRANSPORT }
        assertEquals(UnknownReason.NO_PRICE, miss.reason)
        assertEquals("Paris–Lyon by train", miss.label)
    }

    @Test
    fun `a journey with no price is unknown, listed and never counted`() {
        val pick = TransportPick(from = "Paris", to = "Lyon", mode = "train", summary = "TGV direct")
        val result = cost(pick, travellers = 2)
        assertTrue(result.lines.none { it.kind == CostKind.TRANSPORT })
        assertEquals(UnknownReason.NO_PRICE, result.unknown.single { it.kind == CostKind.TRANSPORT }.reason)
    }

    @Test
    fun `the label falls back to the route, then the summary, when the mode or endpoints are missing`() {
        val routeOnly = TransportPick(from = "Paris", to = "Lyon", price = TransportPrice(amount = 10.0, currency = "USD", per = "party"))
        assertEquals("Paris–Lyon", cost(routeOnly).lines.single { it.kind == CostKind.TRANSPORT }.label)

        val summaryOnly = TransportPick(summary = "Overnight ferry", price = TransportPrice(amount = 10.0, currency = "USD", per = "party"))
        assertEquals("Overnight ferry", cost(summaryOnly).lines.single { it.kind == CostKind.TRANSPORT }.label)
    }
}
