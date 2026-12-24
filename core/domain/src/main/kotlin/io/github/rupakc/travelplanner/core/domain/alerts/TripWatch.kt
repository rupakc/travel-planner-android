package io.github.rupakc.travelplanner.core.domain.alerts

import io.github.rupakc.travelplanner.core.domain.plan.CostCategory
import io.github.rupakc.travelplanner.core.domain.plan.CostKind
import io.github.rupakc.travelplanner.core.domain.plan.PlanCostDetail
import io.github.rupakc.travelplanner.core.domain.plan.TripFacts
import io.github.rupakc.travelplanner.core.domain.plan.UnknownCost
import io.github.rupakc.travelplanner.core.domain.plan.UnknownReason
import io.github.rupakc.travelplanner.core.domain.plan.planCostDetail
import io.github.rupakc.travelplanner.core.domain.plan.tripFacts
import io.github.rupakc.travelplanner.core.domain.plan.wholeOrNull
import io.github.rupakc.travelplanner.core.model.alerts.PriceWatch
import io.github.rupakc.travelplanner.core.model.plan.Plan
import io.github.rupakc.travelplanner.core.model.plan.PlanSelections
import io.github.rupakc.travelplanner.core.model.preferences.Preferences
import io.github.rupakc.travelplanner.core.model.search.TravelSearchRequest
import java.time.LocalDate
import kotlin.math.abs
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject

// Port of frontend/src/utils/tripWatch.js. A trip watch's parts come from the server:
// subject.components (frozen at creation) and, per check, last_observation.breakdown.

/** Stacked-bar groups, in order. */
enum class TripGroup(val key: String) {
    FLIGHTS("flights"),
    STAY("stay"),
    ACTIVITIES("activities"),
    OTHER("other"),
    ;

    companion object {
        fun of(key: String?): TripGroup = entries.firstOrNull { it.key == key } ?: OTHER
    }
}

/** One part of a watched trip (`{id, type, group, label, detail?, live, price, currency, in_total, status, delta?}`). */
data class TripRow(
    val id: String,
    val type: String?,
    val group: String?,
    val label: String,
    val detail: String?,
    val live: Boolean,
    val price: Double?,
    val currency: String,
    val inTotal: Boolean,
    val status: String?,
    val delta: Double?,
) {
    val countsInTotal: Boolean get() = inTotal && price != null

    companion object {
        fun from(obj: JsonObject, index: Int): TripRow =
            TripRow(
                id = obj.string("id") ?: index.toString(),
                type = obj.string("type"),
                group = obj.string("group"),
                label = obj.string("label").orEmpty(),
                detail = obj.string("detail"),
                live = obj.bool("live") == true,
                price = obj.double("price"),
                currency = obj.string("currency") ?: "USD",
                inTotal = obj.bool("in_total") != false,
                status = obj.string("status"),
                delta = obj.double("delta"),
            )
    }
}

private fun JsonObject?.rows(key: String): List<TripRow> =
    (this?.get(key) as? JsonArray).orEmpty().mapIndexedNotNull { i, e -> (e as? JsonObject)?.let { TripRow.from(it, i) } }

/** The watch's parts as of its latest look (creation if none). */
fun tripRows(watch: PriceWatch): List<TripRow> = watch.lastObservation.rows("breakdown").ifEmpty { watch.subject.rows("components") }

/** One stacked-bar group with its share of the total. */
data class GroupTotal(val group: TripGroup, val amount: Double, val share: Double)

fun groupTotals(rows: List<TripRow>): List<GroupTotal> {
    val sums = TripGroup.entries.associateWith { 0.0 }.toMutableMap()
    rows.filter { it.countsInTotal }.forEach { r -> TripGroup.of(r.group).let { g -> sums[g] = sums.getValue(g) + r.price!! } }
    val total = sums.values.sum()
    return TripGroup.entries.filter { sums.getValue(it) > 0 }.map { GroupTotal(it, sums.getValue(it), if (total > 0) sums.getValue(it) / total else 0.0) }
}

/** "<1%" for a sliver, else a rounded percent ("42%"). */
fun percent(share: Double): String = if (share > 0 && share < SLIVER) "<1%" else "${jsRound(share * HUNDRED)}%"

/** What kind of price a part is and how fresh (web `rowBadge`). */
enum class RowBadge(val tone: Tone) {
    ESTIMATE(Tone.NEUTRAL),
    UNAVAILABLE(Tone.WARN),
    NOT_CHECKED(Tone.WARN),
    LIVE_EARLIER(Tone.INFO),
    LIVE(Tone.GOOD),
}

fun rowBadge(row: TripRow): RowBadge =
    when {
        !row.live -> RowBadge.ESTIMATE
        row.status == "unavailable" -> RowBadge.UNAVAILABLE
        row.status == "error" -> RowBadge.NOT_CHECKED
        row.status == "stale" -> RowBadge.LIVE_EARLIER
        else -> RowBadge.LIVE
    }

/** One group's move in the last check ("flights −$70"). */
data class GroupMove(val group: TripGroup, val delta: Double)

/** The latest check in parts: which live groups moved, and which live parts couldn't be priced. */
data class TripChange(val moves: List<GroupMove>, val missing: List<String>)

/** Null before the first re-check (web `whatChanged`). */
fun whatChanged(watch: PriceWatch): TripChange? {
    val rows = watch.lastObservation.rows("breakdown")
    if ((watch.lastObservation?.get("breakdown") as? JsonArray) == null || (watch.checkCount ?: 0) < 2) return null
    val byGroup = linkedMapOf<TripGroup, Double>()
    rows.filter { it.live && it.status == "ok" && it.delta != null && it.countsInTotal }.forEach { r ->
        val g = TripGroup.of(r.group)
        byGroup[g] = (byGroup[g] ?: 0.0) + r.delta!!
    }
    val moves = byGroup.filter { jsRound(it.value) != 0L }.map { GroupMove(it.key, it.value) }.sortedBy { it.delta }
    val missing = rows.filter { it.live && (it.status == "unavailable" || it.status == "error") }.map { it.label }
    return TripChange(moves, missing)
}

fun liveCount(rows: List<TripRow>): Int = rows.count { it.live }

fun estimateCount(rows: List<TripRow>): Int = rows.count { !it.live }

/** A saved plan can be watched when it has an id and hasn't departed. */
fun isWatchablePlan(plan: Plan?, today: LocalDate): Boolean {
    val dep = parseIsoDate(plan?.searchRequest?.departureDate) ?: return false
    return dep.isAfter(today)
}

/** A fresh search for the watched trip from its live flight's route; null without one (web `tripReplanFare`). */
fun tripReplanRequest(watch: PriceWatch, preferences: Preferences?): TravelSearchRequest? {
    val components = (watch.subject["components"] as? JsonArray).orEmpty().mapNotNull { it as? JsonObject }
    val subject = components.firstOrNull { it.string("type") == "flight" && it.obj("subject").string("origin_label") != null }?.obj("subject") ?: return null
    val origin = subject.string("origin_label")
    val destination = subject.string("destination_label") ?: subject.string("destination_code")
    val departure = subject.string("departure_date")
    if (origin == null || destination == null || departure == null) return null
    return replanFrom(origin, destination, departure, subject.string("return_date"), subject.int("num_travelers") ?: 1, preferences)
}

/** One line of "Your plan, as we'll count it". [note] says how it is counted. */
data class TripPart(val key: Key, val amount: Double, val note: Note?, val travellers: Int = 1) {
    enum class Key(val category: CostCategory) {
        FLIGHTS(CostCategory.FLIGHTS),
        HOTEL(CostCategory.HOTEL),
        ACTIVITIES(CostCategory.ACTIVITIES),
        SIM(CostCategory.SIM),
    }

    enum class Note { CHEAPEST_FARE, PER_PERSON }
}

/**
 * The plan as a trip watch will count it before any live look (web `tripPreview`): [parts] in the
 * watch's order and [cost], My Plan's own cost they are read from.
 */
data class TripPreview(val parts: List<TripPart>, val cost: PlanCostDetail)

/**
 * The plan as a trip watch will count it. It is My Plan's own cost ([planCostDetail], the money
 * ledger), because the server prices a watch's estimates with the same ledger: one party, one room
 * rule, an AI-written fare and an activity price × travellers, a live fare as read, a hotel rate ×
 * nights × rooms. An item without a price is in `cost.unknown`: named, never counted as 0.
 */
fun tripPreview(selections: PlanSelections, facts: TripFacts): TripPreview {
    val cost = planCostDetail(selections, facts)
    val n = cost.party.travellers
    val parts =
        TripPart.Key.entries.mapNotNull { key ->
            val amount = cost.parts.firstOrNull { it.category == key.category }?.amount ?: return@mapNotNull null
            val note =
                when (key) {
                    TripPart.Key.FLIGHTS -> TripPart.Note.CHEAPEST_FARE.takeIf { selections.flight != null && selections.flights.isEmpty() }
                    TripPart.Key.ACTIVITIES -> TripPart.Note.PER_PERSON.takeIf { n > 1 }
                    else -> null
                }
            TripPart(key, amount, note, n)
        }
    return TripPreview(parts, cost)
}

/** [tripPreview] for a search request; [names] are the cities already looked up for airport codes (see `tripFacts`). */
fun tripPreview(selections: PlanSelections, request: TravelSearchRequest?, names: Map<String, String> = emptyMap()): TripPreview =
    tripPreview(selections, request.tripFacts(names))

/** The preview's priced parts (web `tripPreviewParts`). */
fun tripPreviewParts(selections: PlanSelections, request: TravelSearchRequest?, names: Map<String, String> = emptyMap()): List<TripPart> =
    tripPreview(selections, request, names).parts

/**
 * The parts of a watched trip that are in no total because they have neither a live price nor an
 * estimate (`subject.unpriced`, written by the server; web `tripUnpriced`). The label is the ledger's
 * own name for the item; a flight, and the ledger's plain "Hotel" / "Activity" / "SIM" / "Flight",
 * carry no label here, so the UI names them by category in the reader's language (web `unknownNames`).
 * Empty for a watch made before the server listed them. A reason this app does not know (an older watch's
 * `multi_city`) reads as "no price".
 */
fun tripUnpriced(watch: PriceWatch): List<UnknownCost> =
    (watch.subject["unpriced"] as? JsonArray).orEmpty().mapNotNull { it as? JsonObject }.map { row ->
        val kind =
            when (row.string("type")) {
                "flight" -> CostKind.FLIGHT
                "hotel" -> CostKind.HOTEL
                "other" -> CostKind.SIM
                else -> CostKind.ACTIVITY
            }
        val reason = UnknownReason.entries.firstOrNull { it.key == row.string("reason") } ?: UnknownReason.NO_PRICE
        if (reason == UnknownReason.NO_HOTEL) {
            // a city of a multi-city plan with no hotel: named by its city ("stay in Rome"), never by the server's English label
            UnknownCost(kind, null, reason, city = row.string("city"), stop = wholeOrNull(row["stop"]), visit = wholeOrNull(row["visit"]))
        } else {
            UnknownCost(kind, row.string("label")?.takeIf { it.isNotBlank() && kind != CostKind.FLIGHT && it !in LEDGER_PLAIN_LABELS }, reason)
        }
    }

/** The ledger's English fallback labels (backend `trip_cost`): shown as the category, in the reader's language. */
private val LEDGER_PLAIN_LABELS = setOf("Hotel", "Activity", "SIM", "Flight")

/** True when the watch's estimates were priced by the money ledger, as My Plan (`subject.ledger`). */
fun usesLedger(watch: PriceWatch): Boolean = (watch.subject.int("ledger") ?: 0) >= 1

/**
 * Why the watched total isn't the My Plan total. [ACTIVITIES_PER_PERSON] is no longer given: My Plan
 * counts activities per person too. [OLDER_ESTIMATES]: the watch was started before its fare and
 * hotel estimates were counted for the whole party.
 */
enum class DiffReason { CHEAPEST_FARE, LIVE_HOTEL, ACTIVITIES_PER_PERSON, LIVE_ACTIVITIES, OLDER_ESTIMATES }

data class TotalDifference(val watched: Double, val plan: Double, val delta: Double, val reasons: List<DiffReason>, val travellers: Int)

/**
 * Null when they agree (within $1) or there's nothing to compare (web `totalDifference`). Estimates
 * are counted exactly as My Plan counts them, so only a live price can differ, except in a watch
 * started before that was so.
 */
fun totalDifference(watch: PriceWatch, planTotal: Double?): TotalDifference? {
    val watched = watch.baselinePrice ?: return null
    if (planTotal == null || planTotal <= 0) return null
    val delta = (watched - planTotal).roundCents()
    if (abs(delta) < 1) return null
    val rows = watch.subject.rows("components")
    val n = watch.subject.int("travellers") ?: 1
    val reasons = mutableListOf<DiffReason>()
    if (rows.any { it.type == "flight" && it.live }) reasons += DiffReason.CHEAPEST_FARE
    if (rows.any { it.type == "hotel" && it.live }) reasons += DiffReason.LIVE_HOTEL
    if (rows.any { it.type == "activity" && it.live }) reasons += DiffReason.LIVE_ACTIVITIES
    val olderEstimate = rows.any { !it.live && (it.type == "flight" || it.type == "hotel") }
    if (olderEstimate && n > 1 && !usesLedger(watch)) reasons += DiffReason.OLDER_ESTIMATES
    return TotalDifference(watched, planTotal, delta, reasons, n)
}

private const val SLIVER = 0.005
private const val HUNDRED = 100.0
