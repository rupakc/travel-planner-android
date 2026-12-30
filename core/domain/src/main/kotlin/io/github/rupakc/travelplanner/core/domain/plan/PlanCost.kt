package io.github.rupakc.travelplanner.core.domain.plan

import io.github.rupakc.travelplanner.core.domain.place.placeName
import io.github.rupakc.travelplanner.core.domain.search.shortCity
import io.github.rupakc.travelplanner.core.model.json.lenientDouble
import io.github.rupakc.travelplanner.core.model.plan.PlanSelections
import io.github.rupakc.travelplanner.core.model.search.TravelSearchRequest
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import kotlin.math.abs
import kotlin.math.roundToLong
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/*
 * Port of `frontend/src/utils/planHelpers.js` (cost, budget status, plan name).
 * One arithmetic for every screen that shows what a plan costs: the money ledger ([computeTripCost]).
 * Everything is for the whole party: a live fare as read, an AI-written fare and an activity price
 * × travellers, a hotel rate × nights × rooms. A price we do not have is listed as unknown, never
 * counted as 0.
 */

/** Cost categories of [computePlanCostBreakdown] (web keys `flights`, `hotel`, `transport`, `activities`, `sim`). */
enum class CostCategory(val key: String) { FLIGHTS("flights"), HOTEL("hotel"), TRANSPORT("transport"), ACTIVITIES("activities"), SIM("sim") }

/** One category's share of the plan cost (USD, whole party). Labels are resolved by the UI. */
data class CostPart(val category: CostCategory, val amount: Double)

/** How the flights part was priced: all live fares (party totals), all per person, or both. */
enum class FlightsPricing { PARTY, PER_PERSON, MIXED }

/**
 * Everything the cost views need, from one ledger (web `planCostDetail`). [parts] are the priced
 * categories, biggest first. [byEstimates] is true when any counted price is AI-written.
 * [perPerson] is null for one traveller or an empty total. [hotelNights] are the nights the hotel's nightly
 * rate was multiplied by (null when it was priced another way, or not at all); on a multi-city trip they are
 * the nights of [hotelCity] only, and [hotelStopNumber] (from 1) is set when the trip comes to that city more
 * than once, to say which of its stays this is.
 */
data class PlanCostDetail(
    val parts: List<CostPart>,
    val total: Double,
    val perPerson: Double?,
    val unknown: List<UnknownCost>,
    val byEstimates: Boolean,
    /** Every counted price is AI-written (false when a live fare is among them). */
    val allEstimates: Boolean,
    val party: TripParty,
    val assumptions: Set<CostAssumption>,
    val budget: TripBudget?,
    val flightsPricing: FlightsPricing?,
    val hotelNights: Int? = party.nights,
    val hotelCity: String? = null,
    val hotelStopNumber: Int? = null,
)

/** A stop of the trip as people say it: the city [names] holds for an airport code, and "Rome" for "Rome, Italy". */
private fun stopName(city: String?, names: Map<String, String>): String? = city?.let { shortCity(placeName(it, names)) }

/**
 * [this] with the cities of a multi-city trip's stays named for the screen: an airport code [names] knows
 * becomes its city, "Rome, Italy" becomes "Rome". A code the lookup does not know stays as it is.
 */
fun List<UnknownCost>.withCityNames(names: Map<String, String>): List<UnknownCost> = map { it.copy(city = stopName(it.city, names)) }

/** [this] with its stays' cities named for the screen (see [List.withCityNames]). */
fun PlanCostDetail.withCityNames(names: Map<String, String>): PlanCostDetail =
    copy(unknown = unknown.withCityNames(names), hotelCity = stopName(hotelCity, names))

private fun categoryOf(kind: CostKind): CostCategory =
    when (kind) {
        CostKind.FLIGHT -> CostCategory.FLIGHTS
        CostKind.HOTEL -> CostCategory.HOTEL
        CostKind.TRANSPORT -> CostCategory.TRANSPORT
        CostKind.ACTIVITY -> CostCategory.ACTIVITIES
        CostKind.SIM -> CostCategory.SIM
    }

/** Whole days between two ISO dates, or null when either is missing/unparseable. */
internal fun daysBetween(from: String?, to: String?): Long? {
    if (from.isNullOrBlank() || to.isNullOrBlank()) return null
    val start = runCatching { LocalDate.parse(from) }.getOrNull() ?: return null
    val end = runCatching { LocalDate.parse(to) }.getOrNull() ?: return null
    return ChronoUnit.DAYS.between(start, end)
}

/** The plan's cost for the whole party, with who it is for, what is unknown and what was assumed. */
fun planCostDetail(selections: PlanSelections?, facts: TripFacts): PlanCostDetail {
    val ledger = computeTripCost(selections, facts)
    val cents = linkedMapOf<CostCategory, Long>()
    for (line in ledger.lines) {
        val key = categoryOf(line.kind)
        cents[key] = (cents[key] ?: 0L) + toCents(line.amount)
    }
    val parts = cents.filterValues { it > 0 }.map { (k, v) -> CostPart(k, v / CENTS) }.sortedByDescending { it.amount }
    val total = ledger.total ?: 0.0
    val hotelLine = ledger.lines.firstOrNull { it.kind == CostKind.HOTEL }
    val flightLines = ledger.lines.filter { it.kind == CostKind.FLIGHT }
    val live = flightLines.count { it.partyFare }
    val flightsPricing =
        when {
            flightLines.isEmpty() -> null
            live == flightLines.size -> FlightsPricing.PARTY
            live == 0 -> FlightsPricing.PER_PERSON
            else -> FlightsPricing.MIXED
        }
    return PlanCostDetail(
        parts = parts,
        total = total,
        perPerson = if (ledger.party.travellers > 1 && total > 0) total / ledger.party.travellers else null,
        unknown = ledger.unknown,
        byEstimates = ledger.total != null && ledger.basis == CostBasis.AGENT,
        allEstimates = ledger.lines.isNotEmpty() && ledger.lines.all { it.basis == CostBasis.AGENT },
        party = ledger.party,
        assumptions = ledger.assumptions,
        budget = ledger.budget,
        flightsPricing = flightsPricing,
        hotelNights = hotelLine?.nights,
        hotelCity = hotelLine?.city,
        hotelStopNumber = hotelLine?.takeIf { it.visit != null }?.stop?.plus(1),
    )
}

private const val CENTS = 100.0

/** Per-category split of the plan's cost, biggest first; only categories with a priced item. */
fun computePlanCostBreakdown(selections: PlanSelections?, search: TravelSearchRequest? = null, names: Map<String, String> = emptyMap()): List<CostPart> =
    planCostDetail(selections, search.tripFacts(names)).parts

/**
 * [computePlanCostBreakdown] from the trip dates alone (a recap keeps only its dates). Without
 * [travellers] prices are for one traveller.
 */
fun computePlanCostBreakdown(selections: PlanSelections?, departureDate: String?, returnDate: String?, travellers: Int? = null): List<CostPart> =
    planCostDetail(selections, TripFacts(departureDate = departureDate, returnDate = returnDate, travellers = travellers)).parts

/**
 * Total plan cost in USD for the whole party (web `computePlanCost`). [names] are the cities already looked up
 * for airport codes, so a hotel can be placed by its city when the stops are codes.
 */
fun computePlanCost(selections: PlanSelections?, search: TravelSearchRequest? = null, names: Map<String, String> = emptyMap()): Double =
    planCostDetail(selections, search.tripFacts(names)).total

/** [computePlanCost] from the trip dates alone. */
fun computePlanCost(selections: PlanSelections?, departureDate: String?, returnDate: String?, travellers: Int? = null): Double =
    planCostDetail(selections, TripFacts(departureDate = departureDate, returnDate = returnDate, travellers = travellers)).total

/** [computePlanCost] for a saved or shared plan, from its `search_data` JSON. */
fun computePlanCost(selections: PlanSelections?, searchData: JsonObject?, names: Map<String, String> = emptyMap()): Double =
    planCostDetail(selections, tripFactsOf(searchData, names)).total

/**
 * The trip facts in a plan's `search_data` JSON (saved and shared plans keep only that). A missing or
 * unreadable traveller count stays unknown: prices are then for one traveller, as an assumption. Counts are
 * whole numbers however written (2 or 2.0; never "2" or 2.5), as in the other two ledgers. [names] are the
 * cities already looked up for airport codes.
 */
fun tripFactsOf(searchData: JsonObject?, names: Map<String, String> = emptyMap()): TripFacts {
    if (searchData == null) return TripFacts()

    fun text(key: String) = (searchData[key] as? JsonPrimitive)?.takeIf { it.isString }?.content

    val stops = (searchData["destinations"] as? JsonArray).orEmpty().map { (it as? JsonPrimitive)?.takeIf { p -> p.isString }?.content.orEmpty() }
    return TripFacts(
        departureDate = text("departure_date"),
        returnDate = text("return_date"),
        travellers = wholeOrNull(searchData["num_travelers"]),
        children = wholeOrNull(searchData["children"]) ?: 0,
        infants = wholeOrNull(searchData["infants"]) ?: 0,
        stops = stops,
        stopNights = (searchData["destination_nights"] as? JsonArray)?.map(::nightsAskedOrNull),
        stopNames = stopNamesOf(stops, names),
        budgetUsd = lenientDouble(searchData["budget_usd"]),
    )
}

/**
 * How a plan stands against the budget (web `planBudgetStatus`). [amount] is the rounded absolute
 * difference. [unknown] means an item has no price, so "under budget" cannot be claimed; a plan
 * already above the budget is [over] whatever is missing. [byEstimates]: the total rests on
 * AI-written prices.
 */
data class BudgetStatus(
    val over: Boolean,
    val amount: Long,
    val unknown: Boolean = false,
    val byEstimates: Boolean = false,
    val unknownCount: Int = 0,
)

/** Null without a budget, or with nothing priced and nothing unknown. */
fun planBudgetStatus(detail: PlanCostDetail): BudgetStatus? {
    val budget = detail.budget ?: return null
    if (detail.total <= 0 && detail.unknown.isEmpty()) return null
    val amount = abs(budget.limit - detail.total).roundToLong()
    return when (budget.verdict) {
        BudgetVerdict.OVER, BudgetVerdict.MAY_BE_OVER -> BudgetStatus(over = true, amount = amount, byEstimates = budget.byEstimates)
        BudgetVerdict.CANNOT_TELL -> BudgetStatus(over = false, amount = amount, unknown = true, unknownCount = detail.unknown.size)
        else -> BudgetStatus(over = false, amount = amount, byEstimates = budget.byEstimates)
    }
}

/** [planBudgetStatus] for a plan's selections and trip facts. */
fun planBudgetStatus(selections: PlanSelections?, facts: TripFacts): BudgetStatus? = planBudgetStatus(planCostDetail(selections, facts))

/**
 * A bare total against a budget, when there is no plan to read. Prefer [planBudgetStatus]: this
 * cannot know whether a price is missing. Null without a positive budget or a positive cost.
 */
fun getBudgetStatus(cost: Double, budgetUsd: Double?): BudgetStatus? {
    val budget = budgetUsd?.takeIf { it != 0.0 && it.isFinite() } ?: return null
    if (cost <= 0) return null
    val diff = budget - cost
    return if (diff >= 0) BudgetStatus(over = false, amount = diff.roundToLong()) else BudgetStatus(over = true, amount = abs(diff).roundToLong())
}

private val THEMES =
    mapOf(
        "food" to listOf("Foodie", "Culinary", "Gourmet", "Tasty"),
        "history" to listOf("Historic", "Ancient", "Timeless", "Heritage"),
        "adventure" to listOf("Wild", "Epic", "Daring", "Thrilling"),
        "culture" to listOf("Cultural", "Artistic", "Vibrant", "Soulful"),
        "nature" to listOf("Green", "Natural", "Serene", "Wilderness"),
        "shopping" to listOf("Shopaholic", "Boutique", "Bazaar", "Market"),
        "nightlife" to listOf("Midnight", "Neon", "After-Dark", "Starlit"),
        "wellness" to listOf("Zen", "Blissful", "Peaceful", "Tranquil"),
        "art" to listOf("Artsy", "Creative", "Gallery", "Canvas"),
        "family" to listOf("Family", "Joyful", "Sunny", "Playful"),
    )

private val TRIP_NOUNS = listOf("Adventure", "Escape", "Journey", "Odyssey", "Expedition", "Quest", "Voyage", "Getaway", "Trail", "Safari")

private val SEASONAL =
    mapOf(
        "spring" to listOf("Blossom", "Fresh", "Springtime"),
        "summer" to listOf("Sunny", "Sizzling", "Tropical"),
        "fall" to listOf("Golden", "Autumn", "Amber"),
        "winter" to listOf("Frosty", "Cozy", "Snowbound"),
    )

private val GENERIC = listOf("Grand", "Dreamy", "Cosmic", "Wanderlust")

@Suppress("MagicNumber")
private fun season(date: String?): String? {
    val month = date?.let { runCatching { LocalDate.parse(it.take(10)).monthValue }.getOrNull() } ?: return null
    return when (month) {
        in 3..5 -> "spring"
        in 6..8 -> "summer"
        in 9..11 -> "fall"
        else -> "winter"
    }
}

/**
 * Web `generatePlanName`: "The {Adj} {Destination} {Noun}". The adjective comes
 * from the first interest's theme, else the departure season, else a generic list.
 * English by design (the web stores the generated name; it is user-editable).
 */
fun generatePlanName(
    destination: String?,
    interests: List<String> = emptyList(),
    departureDate: String? = null,
    random: kotlin.random.Random = kotlin.random.Random.Default,
): String {
    val adjectives = interests.firstOrNull()?.let(THEMES::get) ?: season(departureDate)?.let(SEASONAL::get) ?: GENERIC
    val dest = destination?.takeIf(String::isNotBlank) ?: "Mystery"
    return "The ${adjectives.random(random)} $dest ${TRIP_NOUNS.random(random)}"
}
