package io.github.rupakc.travelplanner.core.domain.plan

import io.github.rupakc.travelplanner.core.domain.alerts.allocateDays
import io.github.rupakc.travelplanner.core.model.plan.PlanSelections
import io.github.rupakc.travelplanner.core.model.search.TravelSearchRequest
import io.github.rupakc.travelplanner.core.model.section.Activity
import io.github.rupakc.travelplanner.core.model.section.Flight
import io.github.rupakc.travelplanner.core.model.section.Hotel
import io.github.rupakc.travelplanner.core.model.section.SimPlan
import java.math.BigDecimal
import java.math.RoundingMode
import java.text.Normalizer
import java.util.Locale
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.max

/*
 * The money ledger of a plan: what My Plan costs for the whole party.
 *
 * A mirror of the "plan" half of the backend's `services/trip_cost.py` and of the web's
 * `utils/tripCost.js`, checked against the same hand-worked cases (`trip_cost/cases.json`).
 * The units, fixed once for the whole app:
 *   - the budget is for the whole party and the whole trip;
 *   - a live fare (`live_fare == true`) is already the total for everyone;
 *   - an AI-written fare and an activity price are per person;
 *   - a hotel rate is per room and night; rooms default to one per two travellers;
 *   - on a multi-city trip a hotel is priced for the nights of its own city only (the server's split of
 *     the trip); a city with no hotel is listed as a stay without a price, never left out.
 * A price we do not have is unknown and is listed; it is never counted as 0.
 * Amounts are whole cents inside, dollars outside.
 */

private const val MAX_PRICE = 1_000_000_000.0
private const val SUM_TOLERANCE_CENTS = 100L
private const val CENTS_PER_DOLLAR = 100.0

/** Travellers or rooms beyond this are not a real party (the backend's `MAX_COUNT`). */
private const val MAX_COUNT = 1000

/** How an amount was obtained, weakest first (the backend's `quantity.BASES`). */
enum class CostBasis(val key: String) { AGENT("agent"), ESTIMATE("estimate"), FACTOR("factor"), PUBLISHED("published"), OBSERVED("observed") }

/** How a total stands against the budget (the backend's `quantity.VERDICTS`). */
enum class BudgetVerdict(val key: String) { OVER("over"), MAY_BE_OVER("may_be_over"), CANNOT_TELL("cannot_tell"), WITHIN("within"), DEPENDS("depends") }

/** The kinds of line in the ledger (wire `kind`). */
enum class CostKind(val key: String) { FLIGHT("flight"), HOTEL("hotel"), ACTIVITY("activity"), SIM("sim") }

/**
 * Why an item has no price (wire `reason`). On a multi-city trip: [NO_HOTEL] is a city nobody picked a hotel for,
 * [NO_CITY] a hotel that names no city and [CITY_NOT_IN_TRIP] one in none of the trip's cities (so there are no
 * nights to price it for).
 */
enum class UnknownReason(val key: String) {
    NO_PRICE("no_price"),
    NO_DATES("no_dates"),
    NO_HOTEL("no_hotel"),
    NO_CITY("no_city"),
    CITY_NOT_IN_TRIP("city_not_in_trip"),
}

/** Assumptions the ledger made (wire `code`). */
enum class CostAssumption(val key: String) {
    BUDGET_COVERS_DEFAULT("budget_covers_default"),
    ROOMS_DEFAULT("rooms_default"),
    TRAVELLERS_DEFAULT("travellers_default"),
    LIVE_FARE_ALL_ADULTS("live_fare_all_adults"),
    CHILDREN_FULL_PRICE("children_full_price"),
}

/**
 * One priced item, for the whole party. [partyFare] is true for a live fare (already everyone's total).
 * A hotel priced by its nightly rate carries the [nights] it was multiplied by, and on a multi-city trip
 * the [city] (as the trip names it) whose nights those are.
 */
data class CostLine(
    val kind: CostKind,
    val label: String?,
    val amount: Double,
    val basis: CostBasis,
    val partyFare: Boolean = false,
    val nights: Int? = null,
    val city: String? = null,
)

/**
 * One item whose price is unknown: listed, never counted as 0. [city] is set for a stay on a multi-city trip:
 * the city (as the trip names it) of a hotel without a price, or with [UnknownReason.NO_HOTEL] and no [label]
 * the city nobody picked a hotel for.
 */
data class UnknownCost(val kind: CostKind, val label: String?, val reason: UnknownReason, val city: String? = null)

/** Who the total is for. [nights] is null without usable dates (seven nights are never assumed). */
data class TripParty(val travellers: Int, val nights: Int?, val rooms: Int)

/** The budget verdict; [limit] is for the whole party. */
data class TripBudget(val limit: Double, val covers: String, val verdict: BudgetVerdict, val byEstimates: Boolean)

/** A note about a sum that did not match its parts (wire `sum_mismatch`). */
data class SumMismatch(val what: String, val stated: Double, val recomputed: Double)

/** The ledger's answer. [total] is null when nothing has a price. */
data class TripCost(
    val total: Double?,
    val basis: CostBasis?,
    val sureLo: Double,
    val lines: List<CostLine>,
    val unknown: List<UnknownCost>,
    val notes: List<SumMismatch>,
    val assumptions: Set<CostAssumption>,
    val party: TripParty,
    val budget: TripBudget?,
)

/**
 * The trip facts the ledger reads. [travellers] null = not known (one traveller, as an assumption).
 * [budgetCovers] null = not stated (the party's total, as an assumption); "person" multiplies the limit.
 * [stops] are the request's `destinations` (two or more = a multi-city trip) and [stopNights] its
 * `destination_nights` (the nights asked per city, null = not asked).
 */
data class TripFacts(
    val departureDate: String? = null,
    val returnDate: String? = null,
    val travellers: Int? = null,
    val children: Int = 0,
    val infants: Int = 0,
    val stops: List<String> = emptyList(),
    val stopNights: List<Int?>? = null,
    val budgetUsd: Double? = null,
    val rooms: Int? = null,
    val faresFresh: Boolean = false,
    val budgetCovers: String? = COVERS_PARTY,
) {
    companion object {
        const val COVERS_PARTY = "party"
        const val COVERS_PERSON = "person"
    }
}

/** The facts of a search request (null request = nothing known). */
fun TravelSearchRequest?.tripFacts(): TripFacts =
    if (this == null) {
        TripFacts()
    } else {
        TripFacts(
            departureDate = departureDate,
            returnDate = returnDate,
            travellers = numTravelers,
            children = children,
            infants = infants,
            stops = destinations.orEmpty(),
            stopNights = destinationNights,
            budgetUsd = budgetUsd,
        )
    }

/** The one room rule of the app: one room per two travellers, rounded up. */
fun defaultRooms(travellers: Int): Int = max(1, ceil((travellers.takeIf { it in 1..MAX_COUNT } ?: 1) / 2.0).toInt())

private val ISO_DAY = Regex("[0-9]{4}-[0-9]{2}-[0-9]{2}")

/** A plain `YYYY-MM-DD` day in ASCII digits from year 1 on, as the backend reads it. */
private fun isIsoDay(value: String?): Boolean = value != null && ISO_DAY.matches(value) && !value.startsWith("0000")

/** Whole nights from departure to return (at least 1), or null without usable dates. */
fun tripNightsOrNull(departureDate: String?, returnDate: String?): Int? {
    if (!isIsoDay(departureDate) || !isIsoDay(returnDate)) return null
    val days = daysBetween(departureDate, returnDate) ?: return null
    return if (days < 0) null else max(1L, days).toInt()
}

/**
 * The first part of a place name, folded for matching: "Rome, Italy" and "rome" are the same city, and so are
 * "Kraków" and "Krakow" (the backend's `city_key`, the web's `cityKey`).
 */
private fun cityKey(text: String?): String =
    Normalizer.normalize(text.orEmpty().substringBefore(',').lowercase(Locale.ROOT).replace("ß", "ss"), Normalizer.Form.NFKD)
        .replace(COMBINING_MARKS, "")
        .trim()

private val COMBINING_MARKS = Regex("[\\u0300-\\u036f]")

/**
 * Which city of the trip a hotel is in: the index of the first of [stops] its `city` names, else the
 * `stop_index` the server wrote on it (the app keeps stops as airport codes, which a city name cannot be
 * matched to). Null when neither says.
 */
fun hotelStop(hotel: Hotel, stops: List<String>): Int? {
    val key = cityKey(hotel.city)
    if (key.isNotEmpty()) {
        val at = stops.indexOfFirst { cityKey(it) == key }
        if (at >= 0) return at
    }
    return hotel.stopIndex?.takeIf { it in stops.indices }
}

/**
 * Nights in each city of a multi-city trip, as the server split the trip when it planned it
 * (`TravelSearchRequest.city_stays`), or null for one city or without usable dates.
 */
fun stopNightsOrNull(facts: TripFacts): List<Int>? {
    val count = facts.stops.size
    if (count < 2) return null
    val nights = tripNightsOrNull(facts.departureDate, facts.returnDate) ?: return null
    return allocateDays(count, max(nights, count), facts.stopNights)
}

private fun known(value: Double?): Double? = value?.takeIf { it.isFinite() && it >= 0 && it <= MAX_PRICE }

private fun positive(value: Double?): Double? = known(value)?.takeIf { it > 0 }

/** Dollars to cents, rounding half up on the number as written (19.995 is 20.00). */
internal fun toCents(value: Double): Long = BigDecimal(value.toString()).movePointRight(2).setScale(0, RoundingMode.HALF_UP).toLong()

private fun usd(cents: Long): Double = cents / CENTS_PER_DOLLAR

/** True when a fare's price is already the total for all travellers. */
fun Flight.isPartyFare(): Boolean = liveFare == true

/** A fare's price for the whole party in dollars, or null when it has no price. */
fun fareForParty(fare: Flight?, travellers: Int): Double? {
    val price = positive(fare?.priceUsd) ?: return null
    val cents = toCents(price)
    return usd(if (fare?.isPartyFare() == true) cents else cents * max(1, travellers))
}

/** A hotel's cost for the stay and the party's rooms in dollars, or null. */
fun stayForParty(hotel: Hotel?, nights: Int?, rooms: Int): Double? {
    val nightly = positive(hotel?.pricePerNightUsd)
    if (nightly != null && nights != null) return usd(toCents(nightly) * nights * rooms)
    return positive(hotel?.totalPriceUsd)?.let { usd(toCents(it) * rooms) }
}

private class Ledger(private val facts: TripFacts) {
    val lines = mutableListOf<CostLine>()
    val unknown = mutableListOf<UnknownCost>()
    val notes = mutableListOf<SumMismatch>()
    val assumptions = linkedSetOf<CostAssumption>()
    private val cents = mutableListOf<Pair<Long, CostBasis>>()

    val travellers: Int = facts.travellers?.takeIf { it in 1..MAX_COUNT } ?: 1.also { assumptions += CostAssumption.TRAVELLERS_DEFAULT }
    private val young = facts.children >= 1 || facts.infants >= 1
    val nights: Int? = tripNightsOrNull(facts.departureDate, facts.returnDate)

    /** A multi-city trip: its cities in order and the nights in each. */
    private val stops: List<String>? = facts.stops.takeIf { it.size >= 2 }?.map { it.trim() }
    private val perStop: List<Int>? = stopNightsOrNull(facts)
    private val givenRooms: Int? = facts.rooms?.takeIf { it in 1..MAX_COUNT }
    private val roomsGiven = givenRooms != null
    val rooms: Int = givenRooms ?: defaultRooms(travellers)

    private fun line(kind: CostKind, label: String?, amount: Long, basis: CostBasis, partyFare: Boolean = false) {
        cents += amount to basis
        lines += CostLine(kind, label, usd(amount), basis, partyFare)
    }

    private fun stayLine(label: String?, amount: Long, nights: Int?, city: String?) {
        if (!roomsGiven) assumptions += CostAssumption.ROOMS_DEFAULT
        cents += amount to CostBasis.AGENT
        lines += CostLine(CostKind.HOTEL, label, usd(amount), CostBasis.AGENT, nights = nights, city = city)
    }

    private fun miss(kind: CostKind, label: String?, reason: UnknownReason, city: String? = null) {
        unknown += UnknownCost(kind, label, reason, city)
    }

    fun flight(f: Flight) {
        val a = f.outbound?.origin?.trim().orEmpty()
        val b = f.outbound?.destination?.trim().orEmpty()
        val label = if (a.isNotEmpty() && b.isNotEmpty()) "$a–$b" else null
        val price = positive(f.priceUsd) ?: return miss(CostKind.FLIGHT, label, UnknownReason.NO_PRICE)
        if (f.isPartyFare()) {
            val basis =
                if (facts.faresFresh && !young) {
                    CostBasis.OBSERVED
                } else {
                    if (young) assumptions += CostAssumption.LIVE_FARE_ALL_ADULTS
                    CostBasis.PUBLISHED
                }
            line(CostKind.FLIGHT, label, toCents(price), basis, partyFare = true)
        } else {
            if (young) assumptions += CostAssumption.CHILDREN_FULL_PRICE
            line(CostKind.FLIGHT, label, toCents(price) * travellers, CostBasis.AGENT)
        }
    }

    fun hotel(h: Hotel) {
        val label = h.name?.trim()?.takeIf(String::isNotEmpty)
        val cities = stops ?: return stay(h, label, at = null)
        // Multi-city: the hotel is for its own city's nights, and every other city is a stay nobody has priced yet
        val at =
            hotelStop(h, cities)
                ?: return miss(CostKind.HOTEL, label, if (cityKey(h.city).isEmpty()) UnknownReason.NO_CITY else UnknownReason.CITY_NOT_IN_TRIP)
        stay(h, label, at)
        cities.forEachIndexed { i, city -> if (i != at) miss(CostKind.HOTEL, null, UnknownReason.NO_HOTEL, city) }
    }

    /** A hotel's stay; [at] is its city on a multi-city trip (that city's nights, not the whole trip's). */
    private fun stay(h: Hotel, label: String?, at: Int?) {
        val city = at?.let { stops?.getOrNull(it) }
        val nightly = positive(h.pricePerNightUsd)
        val stated = positive(h.totalPriceUsd)
        val stayNights = if (at == null) nights else perStop?.getOrNull(at)?.takeIf { it >= 1 }
        if (nightly != null && stayNights != null) {
            val recomputed = toCents(nightly) * stayNights
            // On a multi-city trip a stated total may be for the whole trip, so it is no check
            if (at == null && stated != null && abs(toCents(stated) - recomputed) > SUM_TOLERANCE_CENTS) {
                notes += SumMismatch("hotel_total", usd(toCents(stated)), usd(recomputed))
            }
            stayLine(label, recomputed * rooms, stayNights, city)
        } else if (stated != null && (at == null || nightly == null)) {
            // A stated total stands in when there are no dates to multiply by; on a multi-city trip only
            // without a nightly rate (with one, the total may cover other nights than this city's)
            stayLine(label, toCents(stated) * rooms, nights = null, city = city)
        } else {
            miss(CostKind.HOTEL, label, if (nightly != null) UnknownReason.NO_DATES else UnknownReason.NO_PRICE, city)
        }
    }

    fun activity(a: Activity) {
        val label = a.name?.trim()?.takeIf(String::isNotEmpty)
        val price = known(a.priceUsd) ?: return miss(CostKind.ACTIVITY, label, UnknownReason.NO_PRICE)
        if (young) assumptions += CostAssumption.CHILDREN_FULL_PRICE
        line(CostKind.ACTIVITY, label, toCents(price) * travellers, CostBasis.AGENT)
    }

    fun sim(s: SimPlan) {
        val label = s.planName?.trim()?.takeIf(String::isNotEmpty)
        val price = positive(s.priceUsd) ?: return miss(CostKind.SIM, label, UnknownReason.NO_PRICE)
        line(CostKind.SIM, label, toCents(price), CostBasis.AGENT)
    }

    fun result(): TripCost {
        val totalCents = if (cents.isEmpty()) null else cents.sumOf { it.first }
        val basis = cents.minOfOrNull { it.second }
        val sureLo = cents.filter { it.second == CostBasis.OBSERVED }.sumOf { it.first }
        return TripCost(
            total = totalCents?.let(::usd),
            basis = basis,
            sureLo = usd(sureLo),
            lines = lines,
            unknown = unknown,
            notes = notes,
            assumptions = assumptions,
            party = TripParty(travellers, nights, rooms),
            budget = budget(totalCents, basis, sureLo),
        )
    }

    private fun budget(totalCents: Long?, basis: CostBasis?, sureLo: Long): TripBudget? {
        val limit = positive(facts.budgetUsd) ?: return null
        val covers = if (facts.budgetCovers == TripFacts.COVERS_PERSON) TripFacts.COVERS_PERSON else TripFacts.COVERS_PARTY
        if (facts.budgetCovers == null) assumptions += CostAssumption.BUDGET_COVERS_DEFAULT
        val limitCents = toCents(limit) * (if (covers == TripFacts.COVERS_PERSON) travellers else 1)
        // A budget that rounds to no cents is no budget
        if (limitCents <= 0) return null
        val verdict =
            when {
                sureLo > limitCents -> BudgetVerdict.OVER

                totalCents != null && totalCents > limitCents -> BudgetVerdict.MAY_BE_OVER

                unknown.isNotEmpty() || totalCents == null -> BudgetVerdict.CANNOT_TELL

                // a plan has one figure for each line, so the total is never a range
                else -> BudgetVerdict.WITHIN
            }
        val weak = basis == null || basis < CostBasis.PUBLISHED
        return TripBudget(usd(limitCents), covers, verdict, byEstimates = weak && verdict != BudgetVerdict.OVER)
    }
}

/** The cost of a plan's selections for the whole party. Never throws on bad data: what cannot be read is unknown. */
fun computeTripCost(selections: PlanSelections?, facts: TripFacts): TripCost {
    val ledger = Ledger(facts)
    if (selections != null) {
        selections.flight?.let(ledger::flight)
        selections.flights.forEach(ledger::flight)
        selections.hotel?.let(ledger::hotel)
        selections.activities.forEach(ledger::activity)
        selections.sim?.let(ledger::sim)
    }
    return ledger.result()
}
