package io.github.rupakc.travelplanner.core.model

import io.github.rupakc.travelplanner.core.model.json.TravelJson
import io.github.rupakc.travelplanner.core.model.plan.LayoverPick
import io.github.rupakc.travelplanner.core.model.plan.Plan
import io.github.rupakc.travelplanner.core.model.plan.PlanItem
import io.github.rupakc.travelplanner.core.model.plan.PlanSelectionRules
import io.github.rupakc.travelplanner.core.model.plan.PlanSelections
import io.github.rupakc.travelplanner.core.model.plan.SelectionKeys
import io.github.rupakc.travelplanner.core.model.plan.TransportPick
import io.github.rupakc.travelplanner.core.model.section.InsurancePlan
import io.github.rupakc.travelplanner.core.model.section.Tip
import io.github.rupakc.travelplanner.core.model.section.TransportPrice
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PlanSelectionsTest {
    private val webPlan =
        """
        {"id":7,"username":"alice","name":"Tokyo","search_data":{"origin":"NYC","destination":"Tokyo","departure_date":"2026-04-01","nationality":"American","web_only":1},
         "selections":{"flight":null,"flights":[],"hotel":{"name":"Park Hyatt","price_per_night_usd":"650","x_web":"keep"},
           "activities":[{"name":"Food tour","price_usd":120}],"places_to_see":[],"walking_tours":[],"sim":null,
           "tips":[{"title":"Cash","body":"Bring yen"}],"getting_around":[],"events":[],
           "itinerary_notes":{"1-morning":"Early!"},"itinerary_edits":{"1-evening":{"activity":"Ramen"}},
           "itinerary_slots":[{"key":"1-morning","day_number":1,"date":"2026-04-01","activity":"Senso-ji"}],
           "itinerary_layout":{"fingerprint":"abc","positions":{"1-morning":"2-morning","1-evening":null}},
           "packing_list":{"checked_items":{"Clothing-Jacket":true}},
           "itinerary":{"days":[],"total_estimated_cost_usd":500},"future_key":[1,2]},
         "created_at":"2026-01-01 10:00:00","updated_at":"2026-01-02 10:00:00","share_token":null}
        """.trimIndent()

    @Test
    fun `web plan decodes and re-encodes losslessly with web keys in order`() {
        val plan = TravelJson.decodeFromString(Plan.serializer(), webPlan)
        assertEquals(650.0, plan.selections.hotel?.pricePerNightUsd!!, 0.0)
        assertEquals("Early!", plan.selections.itineraryNotes["1-morning"])
        assertEquals(null, plan.selections.itineraryLayout?.positions?.get("1-evening"))
        assertEquals("Tokyo", plan.searchRequest?.destination)

        val encoded = TravelJson.encodeToJsonElement(Plan.serializer(), plan).jsonObject["selections"]!!.jsonObject
        assertEquals(JsonPrimitive("keep"), encoded["hotel"]!!.jsonObject["x_web"])
        assertEquals(JsonPrimitive("650"), encoded["hotel"]!!.jsonObject["price_per_night_usd"])
        assertEquals(2, encoded["future_key"]!!.jsonArray.size)
        assertEquals(JsonNull, encoded["flight"])
        assertEquals(SelectionKeys.ALL.filter { it in encoded }, encoded.keys.filter { it in SelectionKeys.ALL })
        assertTrue(encoded.containsKey(SelectionKeys.ITINERARY))
    }

    @Test
    fun `empty selections encode to the web EMPTY_SELECTIONS`() {
        val encoded = TravelJson.encodeToJsonElement(PlanSelections.serializer(), PlanSelections()) as JsonObject
        val expected =
            TravelJson.parseToJsonElement(
                """{"flight":null,"flights":[],"hotel":null,"activities":[],"places_to_see":[],"walking_tours":[],"shopping":[],""" +
                    """"eateries":[],"sim":null,"tips":[],""" +
                    """"getting_around":[],"insurance":[],"events":[],"itinerary_notes":{},"itinerary_edits":{},"itinerary_slots":[],""" +
                    """"itinerary_layout":null,"packing_list":null}""",
            )
        assertEquals(expected, encoded)
    }

    @Test
    fun `tips dedupe by title and count follows web countSelections`() {
        val tip = PlanItem.TipItem(Tip(title = "Cash"))
        var s = PlanSelectionRules.toggle(PlanSelections(), tip)
        s = PlanSelectionRules.toggle(s, PlanItem.TipItem(Tip(title = "Other")))
        assertEquals(2, s.count)
        s = PlanSelectionRules.toggle(s, tip)
        assertEquals(listOf("Other"), s.tips.map { it.title })
    }

    @Test
    fun `insurance plans dedupe by provider and name, count, and round-trip with web-only keys`() {
        val safetyWing = PlanItem.InsuranceItem(InsurancePlan(name = "Nomad Explorer", provider = "SafetyWing"))
        var s = PlanSelectionRules.toggle(PlanSelections(), safetyWing)
        s = PlanSelectionRules.toggle(s, PlanItem.InsuranceItem(InsurancePlan(name = "TravelCare Plus", provider = "Allianz")))
        assertEquals(2, s.count)
        assertTrue(PlanSelectionRules.isSelected(s, safetyWing))
        // Same provider + name is one entry (toggling it off removes exactly that one, even with other fields changed).
        s = PlanSelectionRules.toggle(s, PlanItem.InsuranceItem(InsurancePlan(name = "Nomad Explorer", provider = "SafetyWing", priceUsd = 99.0)))
        assertEquals(listOf("Allianz"), s.insurance.map { it.provider })

        // The `insurance` list keeps unknown web keys verbatim (RawBacked round-trip, web parity).
        val json =
            """{"flight":null,"flights":[],"hotel":null,"activities":[],"places_to_see":[],"walking_tours":[],"sim":null,
               "tips":[],"getting_around":[],
               "insurance":[{"name":"Nomad Explorer","provider":"SafetyWing","price_usd":48,"family_coverage":true,"x_web":"keep"}],
               "events":[],"itinerary_notes":{},"itinerary_edits":{},"itinerary_slots":[],"itinerary_layout":null,"packing_list":null}"""
        val selections = TravelJson.decodeFromString(PlanSelections.serializer(), json)
        assertEquals("Nomad Explorer", selections.insurance.single().name)
        assertEquals(true, selections.insurance.single().familyCoverage)

        val encoded = TravelJson.encodeToJsonElement(PlanSelections.serializer(), selections) as JsonObject
        val plan = encoded[SelectionKeys.INSURANCE]!!.jsonArray.single().jsonObject
        assertEquals(JsonPrimitive("keep"), plan["x_web"])
        assertEquals(JsonPrimitive("SafetyWing"), plan["provider"])
    }

    @Test
    fun `layovers dedupe by airport and leg, count, and are written only when present`() {
        val icnOut = LayoverPick(airportCode = "ICN", legKey = "out|JFK-ICN", title = "Layover at ICN (3h)")
        val icnRet = LayoverPick(airportCode = "ICN", legKey = "ret|ICN-JFK", title = "Layover at ICN (2h)")

        // Empty selections omit the `layovers` key entirely (matches web, which has none in EMPTY_SELECTIONS).
        val empty = TravelJson.encodeToJsonElement(PlanSelections.serializer(), PlanSelections()) as JsonObject
        assertTrue(!empty.containsKey(SelectionKeys.LAYOVERS))

        var s = PlanSelectionRules.toggle(PlanSelections(), PlanItem.LayoverItem(icnOut))
        s = PlanSelectionRules.toggle(s, PlanItem.LayoverItem(icnRet))
        assertEquals(2, s.count)
        assertTrue(PlanSelectionRules.isSelected(s, PlanItem.LayoverItem(icnOut)))

        // Same airport + same leg is one entry (toggling it off removes exactly that one).
        s = PlanSelectionRules.toggle(s, PlanItem.LayoverItem(icnOut.copy(title = "changed")))
        assertEquals(listOf("ret|ICN-JFK"), s.layovers.map { it.legKey })
    }

    @Test
    fun `a layover with web-only keys round-trips losslessly`() {
        val json =
            """{"flight":null,"flights":[],"hotel":null,"activities":[],"places_to_see":[],"walking_tours":[],"sim":null,
               "tips":[],"getting_around":[],"events":[],
               "layovers":[{"airport_code":"ICN","leg_key":"out|JFK-ICN","title":"Layover at ICN (3h)","summary":"You can relax airside.",
                 "bullets":["Terminal 1 to T2 by shuttle"],"sources":[{"title":"Incheon — Transit","url":"https://airport.kr","publisher":"ICN"}],
                 "x_web":"keep"}],
               "itinerary_notes":{},"itinerary_edits":{},"itinerary_slots":[],"itinerary_layout":null,"packing_list":null}"""
        val selections = TravelJson.decodeFromString(PlanSelections.serializer(), json)
        assertEquals("Layover at ICN (3h)", selections.layovers.single().title)
        assertEquals("Incheon — Transit", selections.layovers.single().sources.single().title)

        val encoded = TravelJson.encodeToJsonElement(PlanSelections.serializer(), selections) as JsonObject
        val layover = encoded[SelectionKeys.LAYOVERS]!!.jsonArray.single().jsonObject
        assertEquals(JsonPrimitive("keep"), layover["x_web"])
        assertEquals(JsonPrimitive("ICN"), layover["airport_code"])
    }

    @Test
    fun `transport journeys dedupe by from-to-mode-summary, count, and are written only when present`() {
        val train = PlanItem.JourneyItem(TransportPick(from = "Paris", to = "Lyon", mode = "train", summary = "TGV direct"))
        val bus = PlanItem.JourneyItem(TransportPick(from = "Paris", to = "Lyon", mode = "bus", summary = "FlixBus"))

        // Empty selections omit the `transport` key entirely (matches web EMPTY_SELECTIONS, which has none).
        val empty = TravelJson.encodeToJsonElement(PlanSelections.serializer(), PlanSelections()) as JsonObject
        assertTrue(!empty.containsKey(SelectionKeys.TRANSPORT))

        var s = PlanSelectionRules.toggle(PlanSelections(), train)
        s = PlanSelectionRules.toggle(s, bus)
        assertEquals(2, s.count)
        assertTrue(PlanSelectionRules.isSelected(s, train))

        // Same from+to+mode+summary is one entry (toggling it off removes exactly that one, even with other fields changed).
        val sameTrain =
            TransportPick(from = "Paris", to = "Lyon", mode = "train", summary = "TGV direct", price = TransportPrice(amount = 59.0, currency = "USD"))
        s = PlanSelectionRules.toggle(s, PlanItem.JourneyItem(sameTrain))
        assertEquals(listOf("bus"), s.transport.map { it.mode })
    }

    @Test
    fun `a transport journey with web-only keys round-trips losslessly`() {
        val json =
            """{"flight":null,"flights":[],"hotel":null,"activities":[],"places_to_see":[],"walking_tours":[],"sim":null,
               "tips":[],"getting_around":[],"events":[],
               "transport":[{"from":"Paris","to":"Lyon","mode":"train","summary":"TGV direct",
                 "price":{"amount":59,"currency":"EUR","per":"person","basis":"estimate"},
                 "booking_url":"https://sncf.example","legs":[{"mode":"train"}],"x_web":"keep"}],
               "itinerary_notes":{},"itinerary_edits":{},"itinerary_slots":[],"itinerary_layout":null,"packing_list":null}"""
        val selections = TravelJson.decodeFromString(PlanSelections.serializer(), json)
        val pick = selections.transport.single()
        assertEquals("TGV direct", pick.summary)
        assertEquals("EUR", pick.price?.currency)
        assertEquals("https://sncf.example", pick.bookingUrl)

        val encoded = TravelJson.encodeToJsonElement(PlanSelections.serializer(), selections) as JsonObject
        val t = encoded[SelectionKeys.TRANSPORT]!!.jsonArray.single().jsonObject
        assertEquals(JsonPrimitive("keep"), t["x_web"])
        assertEquals(JsonPrimitive("train"), t["mode"])
        // The web-only `legs` array rode along in raw and survived the round-trip.
        assertTrue(t.containsKey("legs"))
    }
}
