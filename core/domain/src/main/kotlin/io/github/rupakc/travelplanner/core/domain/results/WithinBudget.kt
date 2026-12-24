package io.github.rupakc.travelplanner.core.domain.results

import io.github.rupakc.travelplanner.core.domain.plan.TripFacts
import io.github.rupakc.travelplanner.core.domain.plan.defaultRooms
import io.github.rupakc.travelplanner.core.domain.plan.exceedsBudget
import io.github.rupakc.travelplanner.core.domain.plan.fareForParty
import io.github.rupakc.travelplanner.core.domain.plan.hotelStop
import io.github.rupakc.travelplanner.core.domain.plan.perPersonForParty
import io.github.rupakc.travelplanner.core.domain.plan.stayForParty
import io.github.rupakc.travelplanner.core.domain.plan.stopNightsOrNull
import io.github.rupakc.travelplanner.core.domain.plan.tripFacts
import io.github.rupakc.travelplanner.core.domain.plan.tripNightsOrNull
import io.github.rupakc.travelplanner.core.model.json.RawBacked
import io.github.rupakc.travelplanner.core.model.json.decodeRawBacked
import io.github.rupakc.travelplanner.core.model.plan.PlanItem
import io.github.rupakc.travelplanner.core.model.plan.PlanSelectionRules
import io.github.rupakc.travelplanner.core.model.plan.PlanSelections
import io.github.rupakc.travelplanner.core.model.search.TravelSearchRequest
import io.github.rupakc.travelplanner.core.model.section.ActivitiesData
import io.github.rupakc.travelplanner.core.model.section.Activity
import io.github.rupakc.travelplanner.core.model.section.EventsData
import io.github.rupakc.travelplanner.core.model.section.Flight
import io.github.rupakc.travelplanner.core.model.section.FlightsData
import io.github.rupakc.travelplanner.core.model.section.Hotel
import io.github.rupakc.travelplanner.core.model.section.HotelsData
import io.github.rupakc.travelplanner.core.model.section.PlaceToSee
import io.github.rupakc.travelplanner.core.model.section.PlacesData
import io.github.rupakc.travelplanner.core.model.section.SectionData
import io.github.rupakc.travelplanner.core.model.section.TravelEvent
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.doubleOrNull

/** How ONE item stands against the whole trip budget (the backend's `budget_fit`). */
enum class WholeBudgetFit(val key: String) { WITHIN("within"), OVER("over"), UNKNOWN("unknown") }

/** A verdict and the cost for the whole party it was reached on ([cost] is null when the price is unknown). */
data class ItemBudgetFit(val fit: WholeBudgetFit, val cost: Double?)

/** One list as the default view shows it: [hidden] items are not in [shown]; [over] counts every item over the budget. */
data class BudgetSplit<T>(val shown: List<T>, val hidden: Int, val over: Int, val allOver: Boolean)

/** One results section as the default view shows it, with what was left out. */
data class SectionWithinBudget(val data: SectionData, val hidden: Int, val over: Int, val allOver: Boolean)

/**
 * Results within the budget: does ONE item, by itself, cost the party more than the whole trip budget?
 *
 * A mirror of the backend's `services/budget_fit.py` (`judge`) and the web's `utils/budgetFit.js`, checked against
 * the same hand-worked cases (`budget_fit/cases.json`). The server writes its verdict on every item (`budget_fit`:
 * within / over / unknown); a server that does not send one is an older server, and then the verdict is worked out
 * here with the same money arithmetic (`plan/TripCost.kt`), so the default view is the same either way.
 *
 * "Over" is certain whatever else is picked: the item alone is dearer than the whole budget. An item without a
 * usable price is "unknown": it is never over and never hidden. Without a budget nothing is judged at all.
 */
object WithinBudget {
    /** How many of the cheapest items stay on screen when not one fits. */
    const val CHEAPEST_SHOWN = 3
    private const val MAX_PRICE_TEXT = 80
    private const val FIT_KEY = "budget_fit"
    private const val COST_KEY = "budget_fit_cost"
    private val FREE = Regex("""^free\b""", RegexOption.IGNORE_CASE)

    // "$30", "$30-80", "from $30", "~$1,200.50": US dollars only, at the start
    private val USD_FROM =
        Regex("""^(?:from\s+|~\s*)?(?:US)?\$\s?([0-9]{1,3}(?:,[0-9]{3})+|[0-9]+)(\.[0-9]{1,2})?(?![0-9.,kKmM])""", RegexOption.IGNORE_CASE)

    /**
     * The cheapest ticket an event's `price` text states, in USD per person: 0 for "Free…", the first figure of
     * "$30-80" or "from $30"; null for anything else ("Varies", "€30", a bare number): unknown, never 0.
     */
    fun eventPriceFloor(text: String?): Double? {
        val s = text?.trim().orEmpty()
        if (s.isEmpty() || s.length > MAX_PRICE_TEXT) return null
        if (FREE.containsMatchIn(s)) return 0.0
        val match = USD_FROM.find(s) ?: return null
        return (match.groupValues[1].replace(",", "") + match.groupValues[2]).toDoubleOrNull()
    }

    /** The budget a search carries (a positive amount), else null. */
    fun budgetOf(facts: TripFacts): Double? = facts.budgetUsd?.takeIf { it.isFinite() && it > 0 }

    private fun travellers(facts: TripFacts): Int = facts.travellers?.takeIf { it >= 1 } ?: 1

    /**
     * The nights the party would spend in one hotel, or null when that cannot be told: a multi-city trip splits
     * its nights between the cities.
     */
    fun hotelNights(facts: TripFacts): Int? = if (facts.multiCity) null else tripNightsOrNull(facts.departureDate, facts.returnDate)

    /**
     * What one hotel costs the whole party, or null (unknown). On a multi-city trip it is priced for the hotel's
     * OWN city's nights (the stop it names, by a city already looked up, or the `stop_index` the server wrote),
     * so the budget filter judges a per-city stay, not the whole trip; a hotel in no city of the trip is unknown.
     */
    private fun hotelPartyCost(hotel: Hotel, facts: TripFacts, party: Int): Double? {
        val rooms = defaultRooms(party)
        val stops = facts.stops.takeIf { it.size >= 2 }?.map { it.trim() }
        if (stops != null) {
            val at = hotelStop(hotel, stops, facts.stopNames) ?: return null
            val nights = stopNightsOrNull(facts)?.getOrNull(at)?.takeIf { it >= 1 } ?: return null
            return stayForParty(hotel, nights, rooms)
        }
        return hotelNights(facts)?.let { stayForParty(hotel, it, rooms) }
    }

    /** What ONE item costs the whole party in dollars, or null when unknown. */
    fun partyCost(item: Any?, facts: TripFacts): Double? {
        val party = travellers(facts)
        return when (item) {
            is Flight -> fareForParty(item, party)
            is Hotel -> hotelPartyCost(item, facts, party)
            is Activity -> perPersonForParty(item.priceUsd, party)
            is PlaceToSee -> perPersonForParty(item.admissionFeeUsd, party)
            is TravelEvent -> eventPriceFloor(item.price)?.let { perPersonForParty(it, party) }
            else -> null
        }
    }

    /**
     * The verdict on one item against the search's budget, worked out here; null without a budget. "Over" only
     * when the item alone costs more than the whole budget, "unknown" (cost null) without a usable price.
     */
    fun judge(item: Any?, facts: TripFacts): ItemBudgetFit? {
        val budget = budgetOf(facts) ?: return null
        val cost = partyCost(item, facts) ?: return ItemBudgetFit(WholeBudgetFit.UNKNOWN, null)
        return ItemBudgetFit(if (exceedsBudget(cost, budget)) WholeBudgetFit.OVER else WholeBudgetFit.WITHIN, cost)
    }

    /**
     * The verdict to act on: the server's own (`budget_fit` on the item) when it sent one, else ours. Null
     * without a budget: then nothing is ever hidden.
     */
    fun fitOf(item: Any?, facts: TripFacts): ItemBudgetFit? {
        if (budgetOf(facts) == null) return null
        val raw = (item as? RawBacked<*>)?.raw
        val sent = (raw?.get(FIT_KEY) as? JsonPrimitive)?.takeIf { it.isString }?.content
        val verdict = WholeBudgetFit.entries.firstOrNull { it.key == sent } ?: return judge(item, facts)
        val cost = (raw?.get(COST_KEY) as? JsonPrimitive)?.takeIf { !it.isString }?.doubleOrNull?.takeIf { it.isFinite() }
        return ItemBudgetFit(verdict, cost ?: partyCost(item, facts))
    }

    private fun planItem(item: Any?): PlanItem? =
        when (item) {
            is Flight -> PlanItem.FlightItem(item)
            is Hotel -> PlanItem.HotelItem(item)
            is Activity -> PlanItem.ActivityItem(item)
            is PlaceToSee -> PlanItem.PlaceItem(item)
            is TravelEvent -> PlanItem.EventItem(item)
            else -> null
        }

    /** True when the item is in My Plan (such an item is never hidden). */
    fun inPlan(item: Any?, selections: PlanSelections?): Boolean {
        val plan = selections ?: return false
        return planItem(item)?.let { PlanSelectionRules.isSelected(plan, it) } == true
    }

    /** The traveller asked for these by name (places from an imported link). */
    private fun askedFor(item: Any?): Boolean = (item as? Activity)?.fromLink == true

    /**
     * Splits one list for the default view. [BudgetSplit.shown] keeps the list's order. An item is hidden only
     * when it is over the whole budget, is not in My Plan, was not asked for by name, and the traveller has not
     * asked to see everything ([revealed]). When not one item fits ([BudgetSplit.allOver]), the cheapest few stay
     * on screen instead of an empty list.
     */
    fun <T> split(items: List<T>, facts: TripFacts, selections: PlanSelections? = null, revealed: Boolean = false): BudgetSplit<T> {
        val none = BudgetSplit(items, hidden = 0, over = 0, allOver = false)
        if (budgetOf(facts) == null) return none
        val verdicts = items.map { fitOf(it, facts) }
        val overAt = verdicts.indices.filter { verdicts[it]?.fit == WholeBudgetFit.OVER }
        if (overAt.isEmpty()) return none
        val allOver = overAt.size == items.size
        if (revealed) return BudgetSplit(items, hidden = 0, over = overAt.size, allOver = allOver)
        val keep =
            if (allOver) {
                overAt.sortedWith(compareBy<Int> { verdicts[it]?.cost ?: Double.POSITIVE_INFINITY }.thenBy { it }).take(CHEAPEST_SHOWN).toSet()
            } else {
                emptySet()
            }
        val shown =
            items.filterIndexed { i, item ->
                verdicts[i]?.fit != WholeBudgetFit.OVER || i in keep || inPlan(item, selections) || askedFor(item)
            }
        return BudgetSplit(shown, hidden = items.size - shown.size, over = overAt.size, allOver = allOver)
    }

    /**
     * One results section as the default view shows it, or null when nothing in it is over the budget (or it is
     * not a priced list, has no budget, or failed). A multi-city flight search is split leg by leg (each leg
     * keeps its cheapest fares when none fits).
     */
    fun section(data: SectionData?, facts: TripFacts, selections: PlanSelections? = null, revealed: Boolean = false): SectionWithinBudget? {
        if (data == null || data.isError || budgetOf(facts) == null) return null
        var hidden = 0
        var over = 0
        var lists = 0
        var listsAllOver = 0

        fun <T> shown(items: List<T>): List<T> {
            val split = split(items, facts, selections, revealed)
            hidden += split.hidden
            over += split.over
            if (items.isNotEmpty()) {
                lists++
                if (split.allOver) listsAllOver++
            }
            return split.shown
        }
        val out: SectionData =
            when (data) {
                is FlightsData -> {
                    if (data.legs.isNotEmpty()) {
                        val legs = data.legs.map { it.copy(results = shown(it.results)) }
                        // A multi-city search repeats every leg's fares in `results`
                        data.copy(legs = legs, results = legs.flatMap { it.results })
                    } else {
                        data.copy(results = shown(data.results))
                    }
                }

                is HotelsData -> {
                    data.copy(results = shown(data.results))
                }

                is ActivitiesData -> {
                    data.copy(results = shown(data.results))
                }

                is PlacesData -> {
                    data.copy(results = shown(data.results))
                }

                is EventsData -> {
                    data.copy(results = shown(data.results))
                }

                else -> {
                    return null
                }
            }
        if (over == 0) return null
        return SectionWithinBudget(out, hidden, over, allOver = lists > 0 && listsAllOver == lists)
    }

    /**
     * A hotels section as JSON without the hotels that alone cost more than the whole budget, for the requests
     * that read the raw section (the carbon estimate, the health re-check). The section as it is when nothing is
     * over, when every hotel is, or without a budget.
     */
    fun hotelsJson(section: JsonObject?, request: TravelSearchRequest?): JsonObject? {
        val facts = request.tripFacts()
        val results = section?.get("results") as? JsonArray
        if (section == null || results == null || budgetOf(facts) == null) return section
        val kept = results.filter { fitOf(decodeRawBacked<Hotel>(Hotel.serializer(), it), facts)?.fit != WholeBudgetFit.OVER }
        return if (kept.isEmpty() || kept.size == results.size) section else JsonObject(section + ("results" to JsonArray(kept)))
    }

    private fun <T> strip(items: List<T>, facts: TripFacts, keepWhenAllOver: Boolean): List<T> {
        val kept = items.filter { fitOf(it, facts)?.fit != WholeBudgetFit.OVER }
        return if (kept.size == items.size || (keepWhenAllOver && kept.isEmpty())) items else kept
    }

    /**
     * The results a helper that PICKS for the traveller should read (the best-value package): nothing that alone
     * costs more than the whole budget. [keepWhenAllOver] (the Budget planner) leaves a list whose every item is
     * over as it is, so its counts still say "0 of 12 fit".
     */
    fun results(results: TripResults, request: TravelSearchRequest?, keepWhenAllOver: Boolean = false): TripResults {
        val facts = request.tripFacts()
        if (budgetOf(facts) == null) return results
        val flights =
            results.flights?.takeIf { !it.isError }?.let { data ->
                if (data.legs.isNotEmpty()) {
                    val legs = data.legs.map { it.copy(results = strip(it.results, facts, keepWhenAllOver)) }
                    data.copy(legs = legs, results = legs.flatMap { it.results })
                } else {
                    data.copy(results = strip(data.results, facts, keepWhenAllOver))
                }
            } ?: results.flights
        return results.copy(
            flights = flights,
            hotels = results.hotels?.takeIf { !it.isError }?.let { it.copy(results = strip(it.results, facts, keepWhenAllOver)) } ?: results.hotels,
            activities =
                results.activities?.takeIf { !it.isError }?.let { it.copy(results = strip(it.results, facts, keepWhenAllOver)) }
                    ?: results.activities,
            placesToSee =
                results.placesToSee?.takeIf { !it.isError }?.let { it.copy(results = strip(it.results, facts, keepWhenAllOver)) }
                    ?: results.placesToSee,
        )
    }
}
