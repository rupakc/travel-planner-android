package io.github.rupakc.travelplanner.core.domain.results

import io.github.rupakc.travelplanner.core.domain.plan.TripFacts
import io.github.rupakc.travelplanner.core.domain.plan.tripFacts
import io.github.rupakc.travelplanner.core.model.json.TravelJson
import io.github.rupakc.travelplanner.core.model.json.decodeRawBacked
import io.github.rupakc.travelplanner.core.model.section.Activity
import io.github.rupakc.travelplanner.core.model.section.EventsData
import io.github.rupakc.travelplanner.core.model.section.Flight
import io.github.rupakc.travelplanner.core.model.section.Hotel
import io.github.rupakc.travelplanner.core.model.section.PlaceToSee
import io.github.rupakc.travelplanner.core.model.section.SectionDecoder
import io.github.rupakc.travelplanner.core.model.section.SectionId
import io.github.rupakc.travelplanner.core.model.section.TravelEvent
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Results within the budget against the hand-worked cases shared with the backend (`tests/fixtures/budget_fit/
 * cases.json`, copied to `src/test/resources/budget_fit/`) and the web, then the default view built on them.
 * A case that names `android` under `skip` does not apply here (the lenient decoder reads `live_fare: 1` as true).
 */
class WithinBudgetTest {
    private val fixture: JsonObject by lazy {
        val text = checkNotNull(javaClass.getResourceAsStream("/budget_fit/cases.json")) { "cases.json missing" }.bufferedReader().readText()
        TravelJson.parseToJsonElement(text).jsonObject
    }

    private fun JsonObject.text(key: String) = (this[key] as? JsonPrimitive)?.takeIf { it.isString }?.content

    private fun JsonObject.whole(key: String) = (this[key] as? JsonPrimitive)?.takeIf { !it.isString }?.intOrNull

    private fun num(e: Any?): Double? = (e as? JsonPrimitive)?.takeIf { it !is JsonNull }?.doubleOrNull

    private fun facts(search: JsonObject) =
        TripFacts(
            departureDate = search.text("departure_date"),
            returnDate = search.text("return_date"),
            travellers = search.whole("num_travelers"),
            stops = (search["destinations"] as? JsonArray).orEmpty().map { (it as? JsonPrimitive)?.takeIf { p -> p.isString }?.content.orEmpty() },
            stopNights = (search["destination_nights"] as? JsonArray)?.map { (it as? JsonPrimitive)?.takeIf { p -> !p.isString }?.intOrNull },
            budgetUsd = num(search["budget_usd"]),
        )

    private fun item(kind: String, json: JsonObject): Any? =
        when (kind) {
            "flight" -> decodeRawBacked<Flight>(Flight.serializer(), json)
            "hotel" -> decodeRawBacked<Hotel>(Hotel.serializer(), json)
            "activity" -> decodeRawBacked<Activity>(Activity.serializer(), json)
            "place" -> decodeRawBacked<PlaceToSee>(PlaceToSee.serializer(), json)
            "event" -> decodeRawBacked<TravelEvent>(TravelEvent.serializer(), json)
            else -> error("unknown kind $kind")
        }

    @Test
    fun `the shared cases`() {
        val cases =
            fixture.getValue("cases").jsonArray.map { it.jsonObject }
                .filter { c -> (c["skip"] as? JsonArray)?.none { (it as? JsonPrimitive)?.content == "android" } ?: true }
        assertTrue(cases.size > 30)
        for (c in cases) {
            val name = c.text("name")
            val out = WithinBudget.judge(item(c.text("kind")!!, c.getValue("item").jsonObject), facts(c.getValue("search").jsonObject))
            assertEquals("$name fit", c.text("fit"), out?.fit?.key)
            assertEquals("$name cost", num(c["cost"]), out?.cost)
        }
    }

    @Test
    fun `the shared event price texts`() {
        for (row in fixture.getValue("event_prices").jsonArray.map { it.jsonObject }) {
            assertEquals(row.text("text"), num(row["floor"]), WithinBudget.eventPriceFloor(row.text("text")))
        }
        assertNull(WithinBudget.eventPriceFloor(null))
        assertNull(WithinBudget.eventPriceFloor("$" + "9".repeat(90)))
    }

    // 2 travellers, 7 nights, one room, $1,500 for everything
    private val trip = search(departure = "2027-04-01", returnDate = "2027-04-08", budget = 1500.0, numTravelers = 2)
    private val facts = trip.tripFacts()

    private fun hotel(name: String, nightly: Any?, vararg over: Pair<String, Any?>) = obj("name" to name, "price_per_night_usd" to nightly).with(*over)

    private fun hotels(vararg h: JsonObject) = hotelsOf(obj("results" to h.toList()))

    private val grand = hotel("Grand", 600) // 4,200: over
    private val palace = hotel("Palace", 900) // 6,300: over
    private val ritz = hotel("Ritz", 700) // 4,900: over
    private val tower = hotel("Tower", 650) // 4,550: over
    private val inn = hotel("Inn", 100) // 700: within
    private val mystery = obj("name" to "Mystery") // no price: unknown

    private fun names(split: BudgetSplit<Hotel>) = split.shown.map { it.name }

    @Test
    fun `fitOf takes the verdict the server wrote, else works it out`() {
        val judged = hotels(inn.with("budget_fit" to "over", "budget_fit_cost" to 9000)).results.single()
        assertEquals(ItemBudgetFit(WholeBudgetFit.OVER, 9000.0), WithinBudget.fitOf(judged, facts))
        val junk = hotels(grand.with("budget_fit" to "cheap")).results.single()
        assertEquals(ItemBudgetFit(WholeBudgetFit.OVER, 4200.0), WithinBudget.fitOf(junk, facts))
        assertEquals(ItemBudgetFit(WholeBudgetFit.WITHIN, 700.0), WithinBudget.fitOf(hotels(inn).results.single(), facts))
        assertEquals(ItemBudgetFit(WholeBudgetFit.UNKNOWN, null), WithinBudget.fitOf(hotels(mystery).results.single(), facts))
    }

    @Test
    fun `nothing is judged without a budget, whatever the item says`() {
        val marked = hotels(grand.with("budget_fit" to "over")).results.single()
        for (budget in listOf(null, 0.0, -5.0, Double.NaN)) {
            val none = facts.copy(budgetUsd = budget)
            assertNull(WithinBudget.fitOf(marked, none))
            assertNull(WithinBudget.judge(marked, none))
            assertEquals(1, WithinBudget.split(listOf(marked), none).shown.size)
        }
        assertNull(WithinBudget.partyCost("not an item", facts))
        assertNull(WithinBudget.partyCost(null, facts))
    }

    @Test
    fun `split hides only what alone costs more than the whole budget`() {
        val out = WithinBudget.split(hotels(grand, inn, mystery, palace).results, facts)
        assertEquals(listOf("Inn", "Mystery"), names(out))
        assertEquals(Triple(2, 2, false), Triple(out.hidden, out.over, out.allOver))
    }

    @Test
    fun `split shows everything once the traveller asks`() {
        val out = WithinBudget.split(hotels(grand, inn, palace).results, facts, revealed = true)
        assertEquals(listOf("Grand", "Inn", "Palace"), names(out))
        assertEquals(Triple(0, 2, false), Triple(out.hidden, out.over, out.allOver))
    }

    @Test
    fun `split never hides what is in My Plan`() {
        val out = WithinBudget.split(hotels(grand, inn, palace).results, facts, selections = selectionsOf(obj("hotel" to grand)))
        assertEquals(listOf("Grand", "Inn"), names(out))
        assertEquals(1 to 2, out.hidden to out.over)
    }

    @Test
    fun `split never hides a place the traveller asked for by name`() {
        val list =
            activitiesOf(
                obj(
                    "results" to
                        listOf(
                            obj("name" to "Private dinner", "price_usd" to 900, "from_link" to true),
                            obj("name" to "Helicopter", "price_usd" to 800),
                            obj("name" to "Tea", "price_usd" to 45),
                        ),
                ),
            ).results
        val out = WithinBudget.split(list, facts)
        assertEquals(listOf("Private dinner", "Tea"), out.shown.map { it.name })
        assertEquals(1 to 2, out.hidden to out.over)
    }

    @Test
    fun `split keeps the cheapest three, in list order, when not one fits`() {
        val out = WithinBudget.split(hotels(palace, grand, ritz, tower).results, facts)
        assertEquals(listOf("Grand", "Ritz", "Tower"), names(out))
        assertEquals(Triple(1, 4, true), Triple(out.hidden, out.over, out.allOver))
        val two = WithinBudget.split(hotels(palace, grand).results, facts)
        assertEquals(listOf("Palace", "Grand"), names(two))
        assertEquals(Triple(0, 2, true), Triple(two.hidden, two.over, two.allOver))
        // an item of unknown price is on screen, so it is not "nothing fits"
        assertFalse(WithinBudget.split(hotels(palace, grand, mystery).results, facts).allOver)
    }

    @Test
    fun `section is null when nothing is over, for a section that is no priced list, and for a failed one`() {
        assertNull(WithinBudget.section(hotels(inn), facts))
        assertNull(WithinBudget.section(null, facts))
        assertNull(WithinBudget.section(hotels(grand), facts.copy(budgetUsd = null)))
        assertNull(WithinBudget.section(simOf(obj("plans" to listOf(obj("provider" to "A", "price_usd" to 99999)))), facts))
        assertNull(WithinBudget.section(hotelsOf(obj("error" to "boom", "results" to listOf(grand))), facts))
    }

    @Test
    fun `section judges each kind by its own price`() {
        val hotelsView = WithinBudget.section(hotels(grand, inn), facts)!!
        assertEquals(listOf("Inn"), (hotelsView.data as io.github.rupakc.travelplanner.core.model.section.HotelsData).results.map { it.name })
        val acts = activitiesOf(obj("results" to listOf(obj("name" to "Heli", "price_usd" to 800), obj("name" to "Tea", "price_usd" to 45))))
        assertEquals(1, WithinBudget.section(acts, facts)!!.hidden)
        val places = placesOf(obj("results" to listOf(obj("name" to "Island", "admission_fee_usd" to 760), obj("name" to "Shrine", "admission_fee_usd" to 0))))
        assertEquals(1, WithinBudget.section(places, facts)!!.hidden)
        val events =
            SectionDecoder.decode(
                SectionId.EVENTS,
                obj("results" to listOf(obj("name" to "Gala", "price" to "$800"), obj("name" to "Fest", "price" to "Varies"))),
            ) as EventsData
        val eventsView = WithinBudget.section(events, facts)!!
        assertEquals(listOf("Fest"), (eventsView.data as EventsData).results.map { it.name })
        val fares = flightsOf(obj("results" to listOf(obj("price_usd" to 1600, "live_fare" to true), obj("price_usd" to 700))))
        assertEquals(1, WithinBudget.section(fares, facts)!!.hidden)
    }

    @Test
    fun `section splits a multi-city flight search leg by leg`() {
        val cheap = obj("leg_index" to 0, "price_usd" to 100)
        val dear = obj("leg_index" to 0, "price_usd" to 800)
        val only = obj("leg_index" to 1, "price_usd" to 900)
        val data =
            flightsOf(
                obj(
                    "legs" to listOf(obj("leg_index" to 0, "results" to listOf(dear, cheap)), obj("leg_index" to 1, "results" to listOf(only))),
                    "results" to listOf(dear, cheap, only),
                ),
            )
        val out = WithinBudget.section(data, facts)!!
        val shown = out.data as io.github.rupakc.travelplanner.core.model.section.FlightsData
        // Leg 1 keeps its cheapest fare; leg 2 has nothing that fits, so its only fare stays
        assertEquals(listOf(listOf(100.0), listOf(900.0)), shown.legs.map { leg -> leg.results.map { it.priceUsd } })
        assertEquals(listOf(100.0, 900.0), shown.results.map { it.priceUsd })
        assertEquals(Triple(1, 2, false), Triple(out.hidden, out.over, out.allOver))
    }

    @Test
    fun `results drops what is over for the helpers that pick, and is the same object when nothing changes`() {
        val all =
            results(
                obj(
                    "hotels" to obj("results" to listOf(grand, inn, mystery)),
                    "activities" to obj("results" to listOf(obj("name" to "Heli", "price_usd" to 800))),
                ),
            )
        val out = WithinBudget.results(all, trip)
        assertEquals(listOf("Inn", "Mystery"), out.hotels!!.results.map { it.name })
        assertTrue(out.activities!!.results.isEmpty())
        // the Budget planner keeps a list in which nothing fits as it is
        assertEquals(1, WithinBudget.results(all, trip, keepWhenAllOver = true).activities!!.results.size)
        assertSame(all, WithinBudget.results(all, trip.copy(budgetUsd = null)))
        val fine = results(obj("hotels" to obj("results" to listOf(inn))))
        assertSame(fine.hotels!!.results, WithinBudget.results(fine, trip).hotels!!.results)
    }

    @Test
    fun `the best-value package never picks a hotel that is hidden`() {
        val loved = hotel("Grand", 600, "star_rating" to 3, "review_score" to 9.9)
        val plain = hotel("Inn", 100, "star_rating" to 3, "review_score" to 8)
        val all = results(obj("hotels" to obj("results" to listOf(loved, plain))))
        assertEquals("Inn", BestValuePackage.build(WithinBudget.results(all, trip), trip)!!.selections.hotel!!.name)
        val none = BestValuePackage.build(WithinBudget.results(results(obj("hotels" to obj("results" to listOf(loved)))), trip), trip)
        assertNull(none?.selections?.hotel)
    }

    @Test
    fun `the best-value package never picks an activity that is hidden`() {
        val all =
            results(
                obj(
                    "hotels" to obj("results" to listOf(inn)),
                    "activities" to obj("results" to listOf(obj("name" to "Helicopter", "price_usd" to 800, "similarity_score" to 0.99))),
                ),
            )
        // Left to itself the package takes the best-matching activity, whatever it costs
        assertEquals(listOf("Helicopter"), BestValuePackage.build(all, trip)!!.selections.activities.map { it.name })
        assertTrue(BestValuePackage.build(WithinBudget.results(all, trip), trip)!!.selections.activities.isEmpty())
    }

    @Test
    fun `the Budget planner counts the hotels on screen`() {
        val shown = WithinBudget.results(results(obj("hotels" to obj("results" to listOf(grand, palace, inn)))), trip, keepWhenAllOver = true)
        val allocation = BudgetPlanner.defaultAllocation(trip, shown)!!
        assertEquals(700.0, allocation.stay, 0.0) // the median of what is shown, not of a $4,200 stay
        val fit = BudgetPlanner.fitResults(shown, allocation, trip).hotels
        assertEquals(1 to 1, fit.count to fit.total)
    }

    @Test
    fun `hotelsJson leaves out what is over for the carbon estimate and the health re-check`() {
        val section = obj("results" to listOf(grand, inn), "source" to "ai")
        val out = WithinBudget.hotelsJson(section, trip)!!
        assertEquals(listOf("Inn"), out.getValue("results").jsonArray.map { it.jsonObject.text("name") })
        assertEquals(JsonPrimitive("ai"), out["source"])
        // as it is when every hotel is over, when none is, and without a budget
        val dear = obj("results" to listOf(grand, palace))
        assertSame(dear, WithinBudget.hotelsJson(dear, trip))
        val fine = obj("results" to listOf(inn))
        assertSame(fine, WithinBudget.hotelsJson(fine, trip))
        assertSame(section, WithinBudget.hotelsJson(section, trip.copy(budgetUsd = null)))
        assertNull(WithinBudget.hotelsJson(null, trip))
    }
}
