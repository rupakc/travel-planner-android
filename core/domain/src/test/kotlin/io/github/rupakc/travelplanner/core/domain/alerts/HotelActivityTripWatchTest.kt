package io.github.rupakc.travelplanner.core.domain.alerts

import io.github.rupakc.travelplanner.core.domain.plan.CostKind
import io.github.rupakc.travelplanner.core.domain.plan.TripParty
import io.github.rupakc.travelplanner.core.domain.plan.UnknownCost
import io.github.rupakc.travelplanner.core.domain.plan.UnknownReason
import io.github.rupakc.travelplanner.core.domain.plan.computePlanCost
import io.github.rupakc.travelplanner.core.domain.plan.computeTripCost
import io.github.rupakc.travelplanner.core.domain.plan.tripFacts
import io.github.rupakc.travelplanner.core.domain.plan.tripFactsOf
import io.github.rupakc.travelplanner.core.domain.plan.withCityNames
import io.github.rupakc.travelplanner.core.model.alerts.PriceWatch
import io.github.rupakc.travelplanner.core.model.json.TravelJson
import io.github.rupakc.travelplanner.core.model.plan.Plan
import io.github.rupakc.travelplanner.core.model.plan.PlanSelections
import io.github.rupakc.travelplanner.core.model.search.TravelSearchRequest
import io.github.rupakc.travelplanner.core.model.section.Activity
import io.github.rupakc.travelplanner.core.model.section.Flight
import io.github.rupakc.travelplanner.core.model.section.Hotel
import io.github.rupakc.travelplanner.core.model.section.ItineraryData
import io.github.rupakc.travelplanner.core.model.section.ItineraryDay
import io.github.rupakc.travelplanner.core.model.section.ItinerarySlot
import io.github.rupakc.travelplanner.core.model.section.SimPlan
import java.time.LocalDate
import kotlinx.serialization.json.JsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Mirrors hotelWatch.test.js, activityWatch.test.js and tripWatch.test.js. */
class HotelActivityTripWatchTest {
    private val today = LocalDate.parse("2026-11-05")
    private val search =
        TravelSearchRequest(
            origin = "BER",
            destination = "Lisbon, Portugal",
            departureDate = "2026-12-10",
            returnDate = "2026-12-14",
            nationality = "",
            numTravelers = 2,
            adults = 2,
        )
    private val hotel = Hotel(name = "Lumen Hotel", pricePerNightUsd = 100.0, totalPriceUsd = 410.0)

    private fun json(text: String) = TravelJson.parseToJsonElement(text) as JsonObject

    @Test
    fun `hotel guests count every traveller, one room per two`() {
        assertEquals(HotelGuests(2, 1), hotelGuests(search.copy(adults = 2)))
        // one room per two guests, the one room rule of the app
        assertEquals(HotelGuests(4, 2), hotelGuests(search.copy(numTravelers = 4, adults = 2, children = 2)))
        assertEquals(HotelGuests(5, 3), hotelGuests(search.copy(adults = 0, numTravelers = 5)))
        assertEquals(HotelGuests(9, 5), hotelGuests(search.copy(numTravelers = 9, adults = 9)))
        assertEquals(HotelGuests(16, 8), hotelGuests(search.copy(numTravelers = 30, adults = 30)))
        assertEquals(HotelGuests(1, 1), hotelGuests(null))
        // without num_travelers: adults + seniors + children
        assertEquals(HotelGuests(4, 2), hotelGuests(search.copy(numTravelers = 0, adults = 2, children = 1, seniors = 1)))
    }

    @Test
    fun `hotel guests are the party the money ledger takes, infants included`() {
        // 2 adults and an infant: num_travelers is 3, and My Plan prices 2 rooms
        val family = search.copy(numTravelers = 3, adults = 2, infants = 1)
        assertEquals(HotelGuests(3, 2), hotelGuests(family))
        val party = computeTripCost(PlanSelections(), family.tripFacts()).party
        assertEquals(HotelGuests(party.travellers, party.rooms), hotelGuests(family))
        // the estimate is My Plan's hotel line: 110 a night × 4 nights × 2 rooms
        val h = Hotel(name = "Lumen Hotel", pricePerNightUsd = 110.0)
        val spec = hotelWatchSpec(h, family, today)!!
        assertEquals(880.0, spec.estimateTotal)
        assertEquals(computeTripCost(PlanSelections(hotel = h), family.tripFacts()).total, spec.estimateTotal)
    }

    @Test
    fun `hotel stay single and multi city`() {
        assertEquals(HotelStay("2026-12-10", "2026-12-14", "Lisbon, Portugal"), hotelStay(hotel, search, today))
        assertNull(hotelStay(hotel.copy(city = "Tokyo"), search, today))
        assertNull(hotelStay(hotel.copy(city = "lisboa"), search, today))
        assertNull(hotelStay(hotel, search.copy(returnDate = null), today))
        assertNull(hotelStay(hotel, search.copy(departureDate = "2026-11-05"), today))
        val multi =
            search.copy(
                destination = "Paris",
                destinations = listOf("Paris, France", "Rome, Italy", "Madrid"),
                departureDate = "2026-12-01",
                returnDate = "2026-12-10",
                destinationNights = listOf(2, null, null),
            )
        assertEquals(HotelStay("2026-12-01", "2026-12-03", "Paris"), hotelStay(hotel.copy(city = "Paris"), multi, today))
        assertEquals(HotelStay("2026-12-03", "2026-12-07", "rome"), hotelStay(hotel.copy(city = "rome"), multi, today))
        assertEquals(HotelStay("2026-12-07", "2026-12-10", "Madrid, Spain"), hotelStay(hotel.copy(city = "Madrid, Spain"), multi, today))
        assertNull(hotelStay(hotel, multi, today))
        assertNull(hotelStay(hotel.copy(city = "Berlin"), multi, today))
    }

    @Test
    fun `hotel spec carries the scaled AI estimate`() {
        val spec = hotelWatchSpec(hotel, search, today)!!
        assertEquals("Lumen Hotel", spec.name)
        assertEquals(2, spec.adults)
        assertEquals(1, spec.rooms)
        // 100 a night × 4 nights, as My Plan counts the stay (not the stated 410)
        assertEquals(400.0, spec.estimateTotal)
        assertEquals(360.0, hotelWatchSpec(Hotel(name = "X", pricePerNightUsd = 90.0), search, today)!!.estimateTotal)
        assertNull(hotelWatchSpec(Hotel(name = "X"), search, today)!!.estimateTotal)
        // six guests = three rooms
        assertEquals(1200.0, hotelWatchSpec(hotel, search.copy(numTravelers = 6, adults = 6), today)!!.estimateTotal)
        // 18 travellers: the watch stops at 16 guests in 8 rooms (100 × 4 × 8), while My Plan prices 9 rooms
        val big = search.copy(numTravelers = 18, adults = 18)
        val capped = hotelWatchSpec(Hotel(name = "X", pricePerNightUsd = 100.0), big, today)!!
        assertEquals(Triple(16, 8, 3200.0), Triple(capped.adults, capped.rooms, capped.estimateTotal))
        assertEquals(3600.0, computeTripCost(PlanSelections(hotel = Hotel(name = "X", pricePerNightUsd = 100.0)), big.tripFacts()).total)
        // only a stated total: it is for one room
        assertEquals(820.0, hotelWatchSpec(Hotel(name = "X", totalPriceUsd = 410.0), search.copy(numTravelers = 3), today)!!.estimateTotal)
        assertNull(hotelWatchSpec(hotel.copy(name = " "), search, today))
    }

    @Test
    fun `matched elsewhere`() {
        assertTrue(matchedElsewhere(PriceWatch(id = 1, title = "Lumen Hotel & The Lisbon Light Show", subject = json("""{"requested_name":"Lumen Hotel"}"""))))
        assertFalse(matchedElsewhere(PriceWatch(id = 1, title = "Lumen Hotel", subject = json("""{"requested_name":"lumen  hotel"}"""))))
        assertFalse(matchedElsewhere(PriceWatch(id = 1, title = "Lumen Hotel")))
    }

    @Test
    fun `activity spec uses the itinerary date after tomorrow and the estimate`() {
        val itinerary =
            ItineraryData(
                days =
                    listOf(
                        ItineraryDay(date = "2026-11-06", slots = listOf(ItinerarySlot(activity = "Tram 28 ride"))),
                        ItineraryDay(date = "2026-12-11", slots = listOf(ItinerarySlot(activity = "Sunset sail on the Tagus river"))),
                    ),
            )
        val spec = activityWatchSpec(Activity(name = "Sunset sail", priceUsd = 45.0), search, itinerary, today)!!
        assertEquals("Lisbon", spec.city)
        assertEquals(2, spec.travellers)
        assertEquals("2026-12-11", spec.date)
        assertEquals(45.0, spec.estimatePrice)
        assertNull(activityWatchSpec(Activity(name = "Tram 28 ride"), search, itinerary, today)!!.date)
        assertNull(activityWatchSpec(Activity(name = "X"), search.copy(destinations = listOf("A", "B")), null, today))
        assertNull(activityWatchSpec(Activity(name = " "), search, null, today))
    }

    @Test
    fun `activity helpers`() {
        assertEquals("GetYourGuide", providerName("getyourguide"))
        assertEquals("Viator", providerName("viator"))
        assertNull(providerName(null))
        assertTrue(titleDiffers("Sunset sail", "Lisbon Sunset Sailing Tour"))
        assertFalse(titleDiffers("Sunset Sail", "sunset-sail"))
        assertEquals(3, travellersFrom(search.copy(numTravelers = 0, adults = 2, children = 1)))
        val w = PriceWatch(id = 1, lastPrice = 23.26, subject = json("""{"travellers":2}"""))
        assertEquals(11.63, perPerson(w)!!, 0.001)
        assertEquals(9.9, perPerson(w.copy(lastObservation = json("""{"unit_price":9.9}""")))!!, 0.0)
        assertEquals("EUR", watchCurrency(PriceWatch(id = 1, subject = json("""{"currency":"EUR"}"""))))
    }

    private val flightRow = """{"id":"flight","type":"flight","group":"flights","label":"Flights","live":true,"status":"ok","price":542,"delta":-70}"""
    private val hotelRow = """{"id":"hotel","type":"hotel","group":"stay","label":"Lumen Hotel","live":true,"status":"ok","price":356,"delta":-42}"""
    private val simRow = """{"id":"sim","type":"other","group":"other","label":"SIM / eSIM","live":false,"status":"estimate","price":13}"""

    @Test
    fun `trip rows, groups and badges`() {
        val w = PriceWatch(id = 1, lastObservation = json("""{"breakdown":[$flightRow]}"""), subject = json("""{"components":[$simRow]}"""))
        assertEquals(listOf("flight"), tripRows(w).map { it.id })
        assertEquals(listOf("sim"), tripRows(w.copy(lastObservation = null)).map { it.id })
        val eur = """{"id":"a","group":"activities","price":50,"currency":"EUR","in_total":false}"""
        val rows = tripRows(PriceWatch(id = 1, subject = json("""{"components":[$simRow,$hotelRow,$flightRow,$eur]}""")))
        assertEquals(listOf(TripGroup.FLIGHTS to 542.0, TripGroup.STAY to 356.0, TripGroup.OTHER to 13.0), groupTotals(rows).map { it.group to it.amount })
        assertEquals(1.0, groupTotals(rows).sumOf { it.share }, 1e-9)
        assertEquals("<1%", percent(0.001))
        assertEquals("43%", percent(0.426))
        assertEquals(RowBadge.LIVE, rowBadge(rows[2]))
        assertEquals(RowBadge.ESTIMATE, rowBadge(rows[0]))
        assertEquals(RowBadge.UNAVAILABLE, rowBadge(rows[1].copy(status = "unavailable")))
        assertEquals(RowBadge.NOT_CHECKED, rowBadge(rows[1].copy(status = "error")))
        assertEquals(RowBadge.LIVE_EARLIER, rowBadge(rows[1].copy(status = "stale")))
        assertEquals(2, liveCount(rows.take(3)))
        assertEquals(1, estimateCount(rows.take(3)))
    }

    @Test
    fun `what changed in the last check`() {
        val w = PriceWatch(id = 1, checkCount = 2, lastObservation = json("""{"breakdown":[$hotelRow,$flightRow,$simRow]}"""))
        assertEquals(TripChange(listOf(GroupMove(TripGroup.FLIGHTS, -70.0), GroupMove(TripGroup.STAY, -42.0)), emptyList()), whatChanged(w))
        val gone = hotelRow.replace("\"ok\"", "\"unavailable\"").replace("-42", "0")
        val flat = flightRow.replace("-70", "0")
        assertEquals(TripChange(emptyList(), listOf("Lumen Hotel")), whatChanged(w.copy(lastObservation = json("""{"breakdown":[$flat,$gone]}"""))))
        assertNull(whatChanged(w.copy(checkCount = 1)))
        assertNull(whatChanged(PriceWatch(id = 1)))
    }

    @Test
    fun `plans, replan and preview parts`() {
        val plan = Plan(id = 3, searchData = json("""{"origin":"BER","destination":"LIS","departure_date":"2026-12-10","nationality":""}"""))
        assertTrue(isWatchablePlan(plan, today))
        assertFalse(
            isWatchablePlan(plan.copy(searchData = json("""{"origin":"BER","destination":"LIS","departure_date":"2026-11-05","nationality":""}""")), today),
        )
        val fare = """{"type":"flight","live":true,"subject":{"origin_label":"Berlin","destination_label":"Lisbon","departure_date":"2026-12-10"}}"""
        assertEquals("Berlin", tripReplanRequest(PriceWatch(id = 1, subject = json("""{"components":[$fare]}""")), null)!!.origin)
        assertNull(tripReplanRequest(PriceWatch(id = 1, subject = json("""{"components":[$simRow]}""")), null))
        val selections =
            PlanSelections(
                flight = Flight(priceUsd = 612.0),
                hotel = Hotel(totalPriceUsd = 398.0),
                activities = listOf(Activity(priceUsd = 30.0), Activity(priceUsd = 20.0)),
                sim = SimPlan(priceUsd = 13.0),
            )
        // 2 travellers, 4 nights, 1 room: an AI-written fare is per person (612 × 2), activities (30 + 20) × 2
        val parts = tripPreviewParts(selections, search.copy(departureDate = "2099-12-10", returnDate = "2099-12-14"))
        assertEquals(listOf(1224.0, 398.0, 100.0, 13.0), parts.map { it.amount })
        assertEquals(TripPart.Note.CHEAPEST_FARE, parts[0].note)
        assertEquals(TripPart.Note.PER_PERSON, parts[2].note)
        assertEquals(2, parts[2].travellers)
        assertTrue(tripPreviewParts(PlanSelections(activities = listOf(Activity(name = "Free walk"))), search).isEmpty())
    }

    // The family of the backend's own test (test_price_source_trip.py FAMILY) and the web's: 3 travellers
    // (2 adults and an infant), 4 nights, 2 rooms. By hand: flight 450 × 3 = 1,350; hotel 110 × 4 × 2 = 880;
    // activities 30 × 3 + 19.99 × 3 = 149.97; SIM 13; "Fado night" has no price. Total 2,392.97.
    private val family = search.copy(departureDate = "2099-12-10", returnDate = "2099-12-14", numTravelers = 3, adults = 2, infants = 1)
    private val familyPlan =
        PlanSelections(
            flight = Flight(priceUsd = 450.0),
            hotel = Hotel(name = "Lumen Hotel", pricePerNightUsd = 110.0),
            activities =
                listOf(
                    Activity(name = "Jeronimos Monastery", priceUsd = 30.0),
                    Activity(name = "Tram 28 ride", priceUsd = 19.99),
                    Activity(name = "Fado night"),
                ),
            sim = SimPlan(priceUsd = 13.0),
        )

    @Test
    fun `the preview prices the plan exactly as My Plan does - one ledger, one total`() {
        val preview = tripPreview(familyPlan, family)
        val ledger = computeTripCost(familyPlan, family.tripFacts())
        assertEquals(2392.97, preview.cost.total, 0.0)
        assertEquals(ledger.total, preview.cost.total)
        assertEquals(computePlanCost(familyPlan, family), preview.cost.total, 0.0)
        assertEquals(
            listOf(TripPart.Key.FLIGHTS to 1350.0, TripPart.Key.HOTEL to 880.0, TripPart.Key.ACTIVITIES to 149.97, TripPart.Key.SIM to 13.0),
            preview.parts.map { it.key to it.amount },
        )
        assertEquals(TripParty(3, 4, 2), preview.cost.party)
        // an item without a price is named, never counted as 0
        assertEquals(listOf(UnknownCost(CostKind.ACTIVITY, "Fado night", UnknownReason.NO_PRICE)), preview.cost.unknown)
        // the same reading from the saved plan's own search_data, as the plan screen reads it
        val saved = TravelJson.encodeToJsonElement(TravelSearchRequest.serializer(), family) as JsonObject
        val fromSaved = tripPreview(familyPlan, tripFactsOf(saved))
        assertEquals(preview.parts, fromSaved.parts)
        assertEquals(2392.97, fromSaved.cost.total, 0.0)
    }

    @Test
    fun `a multi-city trip watch counts the hotel for its own city's nights, as the ledger's line`() {
        // Lisbon then Porto, 4 nights with 1 asked for Lisbon: Porto has 3 (the backend's and the web's own test)
        val trip =
            search.copy(
                departureDate = "2099-12-10",
                returnDate = "2099-12-14",
                numTravelers = 2,
                destinations = listOf("LIS", "Porto, Portugal"),
                destinationNights = listOf(1, null),
            )
        val plan =
            PlanSelections(
                flights = listOf(Flight(priceUsd = 100.0), Flight(priceUsd = 150.0)),
                hotel = Hotel(name = "Casa do Rio", city = "Porto", pricePerNightUsd = 110.0, totalPriceUsd = 440.0),
            )
        val names = mapOf("LIS" to "Lisbon")
        val preview = tripPreview(plan, trip, names)
        val line = computeTripCost(plan, trip.tripFacts(names)).lines.single { it.kind == CostKind.HOTEL }
        // 110 x 3 nights in Porto x 1 room: never x the trip's 4 nights, never the stated 440
        assertEquals(330.0, preview.parts.single { it.key == TripPart.Key.HOTEL }.amount, 0.0)
        assertEquals(330.0, line.amount, 0.0)
        assertEquals(3 to "Porto, Portugal", line.nights to line.city)
        assertEquals(3, preview.cost.hotelNights)
        assertEquals("Porto, Portugal", preview.cost.hotelCity)
        assertEquals((100 + 150) * 2 + 330.0, preview.cost.total, 0.0)
        assertEquals(computePlanCost(plan, trip, names), preview.cost.total, 0.0)
        // the city with no hotel is named (its code as a city for the screen), in no total
        assertEquals(listOf(UnknownCost(CostKind.HOTEL, null, UnknownReason.NO_HOTEL, city = "LIS", stop = 0)), preview.cost.unknown)
        assertEquals("Lisbon", preview.cost.withCityNames(names).unknown.single().city)
        assertEquals("Porto", preview.cost.withCityNames(names).hotelCity)
    }

    @Test
    fun `a live fare is already for everyone and legs are not tracked as the cheapest fare`() {
        assertEquals(1640.0, tripPreviewParts(PlanSelections(flight = Flight(priceUsd = 1640.0, liveFare = true)), family).single().amount, 0.0)
        assertEquals(4920.0, tripPreviewParts(PlanSelections(flight = Flight(priceUsd = 1640.0)), family).single().amount, 0.0)
        val legs = tripPreviewParts(PlanSelections(flights = listOf(Flight(priceUsd = 100.0), Flight(priceUsd = 150.0))), family).single()
        assertEquals(750.0, legs.amount, 0.0)
        assertNull(legs.note)
    }

    @Test
    fun `unpriced parts of a watched trip are read from the server`() {
        val subject =
            """{"ledger":1,"unpriced":[{"id":"activity-2","type":"activity","group":"activities","label":"Fado night","reason":"no_price"},""" +
                """{"id":"flight","type":"flight","group":"flights","label":"Flight","reason":"no_price"},""" +
                """{"id":"hotel","type":"hotel","group":"stay","label":"Lumen Hotel","reason":"no_dates"},""" +
                """{"id":"sim","type":"other","group":"other","label":"Airalo Europe 5 GB","reason":"no_price"},""" +
                """{"id":"flight-1","type":"flight","group":"flights","label":"Flight CDG–LIS","reason":"no_price"},""" +
                """{"id":"sim","type":"other","group":"other","label":"SIM","reason":"no_price"},""" +
                """{"id":"hotel","type":"hotel","group":"stay","label":"Hotel","reason":"multi_city"},""" +
                """{"id":"stay-0","type":"hotel","group":"stay","label":"Stay in Lisbon","reason":"no_hotel","city":"Lisbon","stop":0},""" +
                """{"id":"stay-2","type":"hotel","group":"stay","label":"Stay in Rome (stop 3)","reason":"no_hotel","city":"Rome","stop":2,"visit":2},""" +
                """{"id":"activity-0","type":"activity","group":"activities","label":"Activity","reason":"no_price"}]}"""
        val watch = PriceWatch(id = 1, subject = json(subject))
        assertEquals(
            listOf(
                UnknownCost(CostKind.ACTIVITY, "Fado night", UnknownReason.NO_PRICE),
                UnknownCost(CostKind.FLIGHT, null, UnknownReason.NO_PRICE),
                UnknownCost(CostKind.HOTEL, "Lumen Hotel", UnknownReason.NO_DATES),
                UnknownCost(CostKind.SIM, "Airalo Europe 5 GB", UnknownReason.NO_PRICE),
                // a leg, and the ledger's plain words, carry no label: the UI names the category in the reader's language
                UnknownCost(CostKind.FLIGHT, null, UnknownReason.NO_PRICE),
                UnknownCost(CostKind.SIM, null, UnknownReason.NO_PRICE),
                // an older watch's reason this app no longer has: "no price"
                UnknownCost(CostKind.HOTEL, null, UnknownReason.NO_PRICE),
                // a city of a multi-city plan with no hotel: its city, stop and (visited twice) which visit
                UnknownCost(CostKind.HOTEL, null, UnknownReason.NO_HOTEL, city = "Lisbon", stop = 0),
                UnknownCost(CostKind.HOTEL, null, UnknownReason.NO_HOTEL, city = "Rome", stop = 2, visit = 2),
                UnknownCost(CostKind.ACTIVITY, null, UnknownReason.NO_PRICE),
            ),
            tripUnpriced(watch),
        )
        assertTrue(usesLedger(watch))
        // a watch made before the server listed them
        assertTrue(tripUnpriced(PriceWatch(id = 1)).isEmpty())
        assertFalse(usesLedger(PriceWatch(id = 1)))
    }

    @Test
    fun `total difference explains the gap - only live prices can differ`() {
        val rows = """[{"id":"flight","type":"flight","live":true,"price":612},{"id":"activity-0","type":"activity","live":true,"price":60}]"""
        val w = PriceWatch(id = 1, baselinePrice = 685.0, subject = json("""{"travellers":2,"ledger":1,"components":$rows}"""))
        assertEquals(TotalDifference(685.0, 640.0, 45.0, listOf(DiffReason.CHEAPEST_FARE, DiffReason.LIVE_ACTIVITIES), 2), totalDifference(w, 640.0))
        assertNull(totalDifference(w, 685.4))
        assertNull(totalDifference(w, null))
        // estimates alone never explain a difference: they are counted as My Plan counts them
        val est = """[{"id":"flight","type":"flight","live":true,"price":612},{"id":"activity-0","type":"activity","live":false,"price":60}]"""
        val e = PriceWatch(id = 1, baselinePrice = 685.0, subject = json("""{"travellers":2,"ledger":1,"components":$est}"""))
        assertEquals(listOf(DiffReason.CHEAPEST_FARE), totalDifference(e, 640.0)!!.reasons)
    }

    @Test
    fun `a watch started before estimates were counted for the whole party says so`() {
        val old = """[{"id":"flight","type":"flight","live":false,"price":640},{"id":"hotel","type":"hotel","live":true,"price":398}]"""
        val w = PriceWatch(id = 1, baselinePrice = 1038.0, subject = json("""{"travellers":2,"components":$old}"""))
        assertEquals(
            TotalDifference(1038.0, 1678.0, -640.0, listOf(DiffReason.LIVE_HOTEL, DiffReason.OLDER_ESTIMATES), 2),
            totalDifference(w, 1678.0),
        )
        // one traveller: the older estimates were the same
        val solo = PriceWatch(id = 1, baselinePrice = 1038.0, subject = json("""{"travellers":1,"components":$old}"""))
        assertEquals(listOf(DiffReason.LIVE_HOTEL), totalDifference(solo, 1100.0)!!.reasons)
    }
}
