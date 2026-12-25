package io.github.rupakc.travelplanner.core.domain.plan

import io.github.rupakc.travelplanner.core.domain.results.selectionsOf
import io.github.rupakc.travelplanner.core.model.json.TravelJson
import io.github.rupakc.travelplanner.core.model.plan.PlanSelections
import io.github.rupakc.travelplanner.core.model.section.Flight
import io.github.rupakc.travelplanner.core.model.section.Hotel
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The money ledger against the hand-worked cases it shares with the backend (`tests/fixtures/trip_cost/cases.json`,
 * copied to `src/test/resources/trip_cost/`) and the web. Only the "plan" cases apply here; a case that names
 * `android` under `skip` does not (the decoder reads "$45" as 45 before the ledger sees it).
 */
class TripCostTest {
    private val cases: List<JsonObject> by lazy {
        val text = checkNotNull(javaClass.getResourceAsStream("/trip_cost/cases.json")) { "cases.json missing" }.bufferedReader().readText()
        TravelJson.parseToJsonElement(text).jsonObject.getValue("cases").jsonArray.map { it.jsonObject }
            .filter { (it["mode"] as? JsonPrimitive)?.content == "plan" }
            .filter { c -> (c["skip"] as? JsonArray)?.none { (it as? JsonPrimitive)?.content == "android" } ?: true }
    }

    private fun JsonObject.text(key: String) = (this[key] as? JsonPrimitive)?.takeIf { it.isString }?.content

    private fun JsonObject.whole(key: String) = (this[key] as? JsonPrimitive)?.takeIf { !it.isString }?.intOrNull

    private fun facts(req: JsonObject): TripFacts {
        val search = req["search"] as? JsonObject ?: JsonObject(emptyMap())
        val covers = req["budget_covers"]
        return TripFacts(
            departureDate = search.text("departure_date"),
            returnDate = search.text("return_date"),
            travellers = wholeOrNull(search["num_travelers"]),
            children = wholeOrNull(search["children"]) ?: 0,
            infants = wholeOrNull(search["infants"]) ?: 0,
            stops = (search["destinations"] as? JsonArray).orEmpty().map { (it as? JsonPrimitive)?.takeIf { p -> p.isString }?.content.orEmpty() },
            stopNights = (search["destination_nights"] as? JsonArray)?.map(::nightsAskedOrNull),
            stopNames = (req["stop_names"] as? JsonArray)?.map { (it as? JsonPrimitive)?.takeIf { p -> p.isString }?.content },
            budgetUsd = (search["budget_usd"] as? JsonPrimitive)?.doubleOrNull,
            rooms = wholeOrNull(req["rooms"]),
            faresFresh = (req["fares_fresh"] as? JsonPrimitive)?.booleanOrNull == true,
            budgetCovers = if (covers == null || covers is JsonNull) null else (covers as JsonPrimitive).content,
        )
    }

    private fun num(e: Any?): Double? = (e as? JsonPrimitive)?.doubleOrNull

    /** Kind and reason of every unknown item, and the city, stop and visit of a stay where the case lists them (a listed null = absent). */
    private fun checkUnknown(name: String, out: TripCost, want: List<JsonObject>) {
        assertEquals("$name unknown", want.map { it.text("kind") to it.text("reason") }, out.unknown.map { it.kind.key to it.reason.key })
        want.forEachIndexed { i, w ->
            if ("city" in w) assertEquals("$name unknown[$i] city", w.text("city"), out.unknown[i].city)
            if ("stop" in w) assertEquals("$name unknown[$i] stop", w.whole("stop"), out.unknown[i].stop)
            if ("visit" in w) assertEquals("$name unknown[$i] visit", w.whole("visit"), out.unknown[i].visit)
        }
    }

    private fun check(name: String, out: TripCost, expect: JsonObject) {
        for ((key, want) in expect) {
            when (key) {
                "total" -> {
                    if (want is JsonNull) {
                        assertNull("$name total", out.total)
                    } else {
                        val w = want.jsonObject
                        assertEquals("$name total", num(w["lo"])!!, out.total!!, 0.0)
                        assertEquals("$name range", num(w["lo"]), num(w["hi"]))
                        assertEquals("$name basis", (w["basis"] as JsonPrimitive).content, out.basis!!.key)
                    }
                }

                "sure_lo" -> {
                    assertEquals("$name sure_lo", num(want)!!, out.sureLo, 0.0)
                }

                "verdict" -> {
                    assertEquals("$name verdict", (want as JsonPrimitive).content, out.budget!!.verdict.key)
                }

                "by_estimates" -> {
                    assertEquals("$name by_estimates", (want as JsonPrimitive).booleanOrNull, out.budget!!.byEstimates)
                }

                "limit" -> {
                    assertEquals("$name limit", num(want)!!, out.budget!!.limit, 0.0)
                }

                "covers" -> {
                    assertEquals("$name covers", (want as JsonPrimitive).content, out.budget!!.covers)
                }

                "budget" -> {
                    assertNull("$name budget", out.budget)
                }

                "unknown" -> {
                    checkUnknown(name, out, want.jsonArray.map { it.jsonObject })
                }

                "assumptions" -> {
                    assertEquals("$name assumptions", want.jsonArray.map { (it as JsonPrimitive).content }.sorted(), out.assumptions.map { it.key }.sorted())
                }

                "notes" -> {
                    assertEquals("$name notes", want.jsonArray.map { (it as JsonPrimitive).content }, out.notes.map { "sum_mismatch" })
                }

                "lines" -> {
                    assertEquals(
                        "$name lines",
                        want.jsonArray.map { l -> Triple(l.jsonObject.text("kind"), num(l.jsonObject["lo"]), l.jsonObject.text("basis")) },
                        out.lines.map { Triple(it.kind.key, it.amount, it.basis.key) },
                    )
                }

                "party" -> {
                    val w = want.jsonObject
                    assertEquals(
                        "$name party",
                        Triple(w.whole("travellers"), w.whole("nights"), w.whole("rooms")),
                        Triple(out.party.travellers, out.party.nights, out.party.rooms),
                    )
                }

                // The app does not show what a plan leaves out per key; the server and the web check this.
                "not_included" -> {
                    Unit
                }

                else -> {
                    error("$name: no check for '$key'")
                }
            }
        }
    }

    @Test
    fun `the shared hand-worked cases`() {
        assertTrue("plan cases", cases.size > 20)
        for (case in cases) {
            val name = case.text("name")!!
            val req = case.getValue("req").jsonObject
            val selections = (req["selections"] as? JsonObject)?.let(::selectionsOf)
            assertNotNull("$name selections", selections)
            check(name, computeTripCost(selections, facts(req)), case.getValue("expect").jsonObject)
        }
    }

    @Test
    fun `one room per two travellers, and absurd counts are not a party`() {
        assertEquals(listOf(1, 1, 2, 2, 3, 4, 5), listOf(1, 2, 3, 4, 5, 8, 9).map(::defaultRooms))
        assertEquals(1, defaultRooms(0))
        assertEquals(1, defaultRooms(Int.MAX_VALUE))
        val huge = computeTripCost(PlanSelections(flight = Flight(priceUsd = 5.0)), TripFacts(travellers = Int.MAX_VALUE))
        assertEquals(1, huge.party.travellers)
        assertTrue(CostAssumption.TRAVELLERS_DEFAULT in huge.assumptions)
    }

    @Test
    fun `cents round half up on the number as written`() {
        assertEquals(2000L, toCents(19.995))
        assertEquals(30L, toCents(0.1 + 0.2))
        assertEquals(164000L, toCents(1640.0))
    }

    @Test
    fun `a live fare is the party total, an AI fare is per person`() {
        assertEquals(1640.0, fareForParty(Flight(priceUsd = 1640.0, liveFare = true), 2)!!, 0.0)
        assertEquals(1600.0, fareForParty(Flight(priceUsd = 800.0), 2)!!, 0.0)
        assertNull(fareForParty(Flight(priceUsd = 0.0, liveFare = true), 2))
        assertNull(fareForParty(null, 2))
    }

    @Test
    fun `a stay is nightly x nights x rooms, else the stated stay x rooms`() {
        assertEquals(1680.0, stayForParty(Hotel(pricePerNightUsd = 140.0, totalPriceUsd = 900.0), 6, 2)!!, 0.0)
        assertEquals(1800.0, stayForParty(Hotel(totalPriceUsd = 900.0), null, 2)!!, 0.0)
        assertNull(stayForParty(Hotel(pricePerNightUsd = 140.0), null, 1))
    }

    @Test
    fun `the budget status never claims under while a price is missing`() {
        val facts = TripFacts(departureDate = "2027-04-01", returnDate = "2027-04-07", travellers = 2, budgetUsd = 3000.0)
        val tea = io.github.rupakc.travelplanner.core.model.section.Activity(name = "Tea ceremony")
        val under = planBudgetStatus(PlanSelections(flight = Flight(priceUsd = 1000.0)), facts)!!
        assertEquals(BudgetStatus(over = false, amount = 1000, byEstimates = true), under)
        val unknown = planBudgetStatus(PlanSelections(flight = Flight(priceUsd = 1000.0), activities = listOf(tea)), facts)!!
        assertTrue(unknown.unknown && !unknown.over && unknown.unknownCount == 1)
        val over = planBudgetStatus(PlanSelections(flight = Flight(priceUsd = 1600.0), activities = listOf(tea)), facts)!!
        assertEquals(BudgetStatus(over = true, amount = 200, byEstimates = true), over)
        val live = planBudgetStatus(PlanSelections(flight = Flight(priceUsd = 3200.0, liveFare = true)), facts)!!
        assertEquals(BudgetStatus(over = true, amount = 200), live)
        assertNull(planBudgetStatus(PlanSelections.EMPTY, facts))
        assertNull(planBudgetStatus(PlanSelections(flight = Flight(priceUsd = 100.0)), facts.copy(budgetUsd = null)))
    }

    @Test
    fun `the detail says who the total is for and what it rests on`() {
        val facts = TripFacts(departureDate = "2027-04-01", returnDate = "2027-04-07", travellers = 2, budgetUsd = 3000.0)
        val d = planCostDetail(PlanSelections(flight = Flight(priceUsd = 1640.0, liveFare = true), hotel = Hotel(name = "H", pricePerNightUsd = 140.0)), facts)
        assertEquals(listOf(CostPart(CostCategory.FLIGHTS, 1640.0), CostPart(CostCategory.HOTEL, 840.0)), d.parts)
        assertEquals(TripParty(2, 6, 1), d.party)
        assertEquals(1240.0, d.perPerson!!, 0.0)
        assertTrue(d.byEstimates && !d.allEstimates)
        assertEquals(FlightsPricing.PARTY, d.flightsPricing)
        assertEquals(setOf(CostAssumption.ROOMS_DEFAULT), d.assumptions)
    }

    @Test
    fun `trip facts are read from saved search data, an unknown traveller count stays unknown`() {
        val sd =
            TravelJson.parseToJsonElement(
                """{"departure_date":"2027-04-01","return_date":"2027-04-07","num_travelers":3,"children":1,
                "destinations":["A","B"],"destination_nights":[2,null,"3",2.5],"budget_usd":"2500"}""",
            ).jsonObject
        assertEquals(
            TripFacts(
                departureDate = "2027-04-01",
                returnDate = "2027-04-07",
                travellers = 3,
                children = 1,
                stops = listOf("A", "B"),
                stopNights = listOf(2, null, null, null),
                budgetUsd = 2500.0,
            ),
            tripFactsOf(sd),
        )
        assertNull(tripFactsOf(JsonObject(emptyMap())).travellers)
        assertEquals(TripFacts(), tripFactsOf(null))
    }

    private val paris = Hotel(name = "Lumen", city = "Paris", pricePerNightUsd = 150.0, totalPriceUsd = 1050.0)
    private val twoCities =
        TripFacts(
            departureDate = "2027-04-01",
            returnDate = "2027-04-08",
            travellers = 2,
            stops = listOf("Paris, France", "FCO"),
            stopNights = listOf(3, null),
            budgetUsd = 3000.0,
        )

    @Test
    fun `nights per city follow the server's split, a half going to the even number`() {
        fun nights(days: Int, asked: List<Int?>? = null, stops: List<String> = listOf("A", "B")) =
            stopNightsOrNull(TripFacts(departureDate = "2027-04-01", returnDate = "2027-04-%02d".format(1 + days), stops = stops, stopNights = asked))
        // backend allocate_city_days: 5 -> [2, 3], 7 -> [4, 3], 3 -> [2, 1]
        assertEquals(listOf(2, 3), nights(5))
        assertEquals(listOf(4, 3), nights(7))
        assertEquals(listOf(2, 1), nights(3))
        assertEquals(listOf(2, 3, 2), nights(7, stops = listOf("A", "B", "C")))
        assertEquals(listOf(3, 4), nights(7, listOf(3, null)))
        // nights that do not fit the trip are not honoured; nights of 0 or less are "not asked"
        assertEquals(listOf(3, 3), nights(6, listOf(9, null)))
        assertEquals(listOf(3, 3), nights(6, listOf(0, -2)))
        assertNull(nights(6, stops = listOf("A")))
        assertNull(stopNightsOrNull(TripFacts(departureDate = "2027-04-01", stops = listOf("A", "B"))))
    }

    @Test
    fun `a hotel is tied to its city by name, else by the index the server wrote, else not at all`() {
        val stops = listOf("Paris, France", "São Paulo", "CDG")
        assertEquals(0, hotelStop(Hotel(city = "paris"), stops))
        assertEquals(1, hotelStop(Hotel(city = "Sao Paulo, Brazil"), stops))
        assertEquals(0, hotelStop(Hotel(city = "Paris", stopIndex = 2), stops))
        assertEquals(2, hotelStop(Hotel(city = "Lyon", stopIndex = 2), stops))
        assertNull(hotelStop(Hotel(city = "Lyon"), stops))
        assertNull(hotelStop(Hotel(city = "Lyon", stopIndex = 3), stops))
        assertNull(hotelStop(Hotel(stopIndex = -1), stops))
        assertNull(hotelStop(Hotel(), stops))
    }

    @Test
    fun `a multi-city hotel is priced for its own city's nights and the other city's stay is listed`() {
        val d = planCostDetail(PlanSelections(flight = Flight(priceUsd = 400.0), hotel = paris), twoCities)
        // 400 x 2 travellers + 150 x 3 nights in Paris x 1 room; the stated 1,050 (the whole trip) is not used
        assertEquals(listOf(CostPart(CostCategory.FLIGHTS, 800.0), CostPart(CostCategory.HOTEL, 450.0)), d.parts)
        assertEquals(1250.0, d.total, 0.0)
        assertEquals(listOf(UnknownCost(CostKind.HOTEL, null, UnknownReason.NO_HOTEL, city = "FCO", stop = 1)), d.unknown)
        assertEquals(3, d.hotelNights)
        assertEquals("Paris, France", d.hotelCity)
        assertEquals(TripParty(2, 7, 1), d.party)
        // Rome's stay has no price, so "under budget" is never claimed
        val status = planBudgetStatus(d)!!
        assertTrue(status.unknown && status.unknownCount == 1)
        // for the screen: the code becomes its city, "Paris, France" becomes "Paris"
        val named = d.withCityNames(mapOf("FCO" to "Rome"))
        assertEquals(listOf(UnknownCost(CostKind.HOTEL, null, UnknownReason.NO_HOTEL, city = "Rome", stop = 1)), named.unknown)
        assertEquals("Paris", named.hotelCity)
        assertEquals("FCO", d.withCityNames(emptyMap()).unknown.single().city)
    }

    @Test
    fun `a hotel in no city of the trip, or with no city, has no price and nothing else is guessed`() {
        val osaka = computeTripCost(PlanSelections(hotel = Hotel(name = "Namba", city = "Osaka", pricePerNightUsd = 100.0)), twoCities)
        assertNull(osaka.total)
        assertEquals(listOf(UnknownCost(CostKind.HOTEL, "Namba", UnknownReason.CITY_NOT_IN_TRIP)), osaka.unknown)
        val nowhere = computeTripCost(PlanSelections(hotel = Hotel(name = "Namba", pricePerNightUsd = 100.0)), twoCities)
        assertEquals(listOf(UnknownCost(CostKind.HOTEL, "Namba", UnknownReason.NO_CITY)), nowhere.unknown)
        // no hotel picked: nothing about stays is listed, as on a one-city trip
        assertTrue(computeTripCost(PlanSelections(flight = Flight(priceUsd = 400.0)), twoCities).unknown.isEmpty())
    }

    @Test
    fun `a one-city hotel says the nights it was multiplied by, and none when a stated total was used`() {
        val facts = TripFacts(departureDate = "2027-04-01", returnDate = "2027-04-07", travellers = 2)
        val nightly = planCostDetail(PlanSelections(hotel = Hotel(name = "H", pricePerNightUsd = 140.0)), facts)
        assertEquals(6, nightly.hotelNights)
        assertNull(nightly.hotelCity)
        val stated = planCostDetail(PlanSelections(hotel = Hotel(name = "H", totalPriceUsd = 900.0)), facts)
        assertEquals(900.0, stated.total, 0.0)
        assertNull(stated.hotelNights)
    }

    @Test
    fun `a city visited twice - the picked hotel is one stay, the first, and the later visit can be told apart`() {
        val stops = listOf("Rome, Italy", "Florence, Italy", "Rome, Italy")
        assertEquals(listOf(1, null, 2), stopVisits(stopKeys(stops)))
        assertEquals(listOf<Int?>(null, null), stopVisits(stopKeys(listOf("ORY", "CDG"))))
        assertEquals(listOf(1, 2), stopVisits(stopKeys(listOf("ORY", "CDG"), listOf("Paris", "Paris, France"))))
        assertEquals(0, hotelStop(Hotel(city = "rome"), stops))
        val facts = TripFacts(departureDate = "2027-04-01", returnDate = "2027-04-08", travellers = 2, stops = stops, stopNights = listOf(1, null, null))
        val d = planCostDetail(PlanSelections(hotel = Hotel(name = "Sole", city = "Rome", pricePerNightUsd = 100.0)), facts)
        // 7 nights: 1 asked, then 3 + 3; the hotel is the first Rome stay
        assertEquals(100.0, d.total, 0.0)
        assertEquals(1, d.hotelNights)
        assertEquals(1, d.hotelStopNumber)
        assertEquals(
            listOf(
                UnknownCost(CostKind.HOTEL, null, UnknownReason.NO_HOTEL, city = "Florence, Italy", stop = 1),
                UnknownCost(CostKind.HOTEL, null, UnknownReason.NO_HOTEL, city = "Rome, Italy", stop = 2, visit = 2),
            ),
            d.unknown,
        )
        // a city visited once names no stop
        assertNull(planCostDetail(PlanSelections(hotel = paris), twoCities).hotelStopNumber)
    }

    @Test
    fun `stops held as airport codes are matched through the cities the caller looked up`() {
        val hotel = Hotel(name = "Sole", city = "Rome", pricePerNightUsd = 120.0)
        val request =
            io.github.rupakc.travelplanner.core.model.search.TravelSearchRequest(
                origin = "JFK",
                destination = "FCO",
                departureDate = "2027-04-01",
                returnDate = "2027-04-08",
                nationality = "American",
                numTravelers = 2,
                destinations = listOf("CDG", "FCO"),
            )
        // a plan saved before the server wrote stop_index, and nothing looked up: honestly unknown
        assertEquals(
            listOf(UnknownCost(CostKind.HOTEL, "Sole", UnknownReason.CITY_NOT_IN_TRIP)),
            computeTripCost(PlanSelections(hotel = hotel), request.tripFacts()).unknown,
        )
        // 7 nights split 4 + 3: 120 x 3 x 1 room
        val names = mapOf("CDG" to "Paris", "FCO" to "Rome")
        assertEquals(360.0, computePlanCost(PlanSelections(hotel = hotel), request, names), 0.0)
        assertEquals(listOf("Paris", "Rome"), request.tripFacts(names).stopNames)
        assertNull(request.tripFacts().stopNames)
        assertEquals(1, hotelStop(hotel, listOf("CDG", "FCO"), listOf(null, "Rome, Italy")))
        assertNull(hotelStop(hotel, listOf("CDG", "FCO"), listOf("Paris", null)))
        val saved =
            TravelJson.parseToJsonElement(
                """{"departure_date":"2027-04-01","return_date":"2027-04-08","num_travelers":2,"destinations":["CDG","FCO"]}""",
            ).jsonObject
        assertEquals(360.0, computePlanCost(PlanSelections(hotel = hotel), saved, names), 0.0)
        assertEquals(0.0, computePlanCost(PlanSelections(hotel = hotel), saved), 0.0)
    }

    @Test
    fun `counts are whole numbers however written, and a stop is read strictly`() {
        fun json(text: String) = TravelJson.parseToJsonElement(text)
        assertEquals(listOf(2, 2, -3, 0), listOf("2", "2.0", "-3.0", "0").map { wholeOrNull(json(it)) })
        listOf("2.5", "\"2\"", "true", "null", "[2]", "{}", "1e300").forEach { assertNull(it, wholeOrNull(json(it))) }
        assertNull(wholeOrNull(null))
        assertEquals(listOf(3, 3, null, null, null, null), listOf("3", "3.0", "0", "-1", "2.5", "\"3\"").map { nightsAskedOrNull(json(it)) })
        // far too many nights stay "asked" (they then fit no trip), never "not asked"
        assertEquals(4_000_000, nightsAskedOrNull(json("1000000000000")))
        assertEquals(
            listOf(4, 3),
            stopNightsOrNull(TripFacts("2027-04-01", "2027-04-08", stops = listOf("A", "B"), stopNights = listOf(Int.MAX_VALUE, Int.MAX_VALUE))),
        )
        // the hotel's own JSON decides: "1" and 1.4 are no stop, although the lenient field would read 1
        val stops = listOf("CDG", "FCO")

        fun hotel(stop: String) = selectionsOf(json("""{"hotel":{"name":"Sole","city":"Rome","stop_index":$stop}}""").jsonObject).hotel!!
        assertEquals(1, hotelStop(hotel("1"), stops))
        assertEquals(1, hotelStop(hotel("1.0"), stops))
        assertNull(hotelStop(hotel("\"1\""), stops))
        assertNull(hotelStop(hotel("1.4"), stops))
        assertNull(hotelStop(hotel("2"), stops))
    }
}
