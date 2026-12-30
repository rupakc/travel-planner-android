package io.github.rupakc.travelplanner.feature.plan.model

import androidx.compose.runtime.Immutable
import io.github.rupakc.travelplanner.core.domain.itinerary.PlanItinerary
import io.github.rupakc.travelplanner.core.domain.itinerary.ScheduledDay
import io.github.rupakc.travelplanner.core.domain.itinerary.SlotEdit
import io.github.rupakc.travelplanner.core.model.plan.LayoverPick
import io.github.rupakc.travelplanner.core.model.plan.PlaceFactPick
import io.github.rupakc.travelplanner.core.model.plan.PlanItem
import io.github.rupakc.travelplanner.core.model.plan.PlanSelections
import io.github.rupakc.travelplanner.core.model.section.Flight
import io.github.rupakc.travelplanner.core.model.section.SectionId
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.intOrNull

/**
 * The My Plan groups, in the web drawer's order. [section] picks the accent colour and the
 * shared section title where one exists.
 */
internal enum class PlanCategory(val section: SectionId) {
    FLIGHT(SectionId.FLIGHTS),
    FLIGHT_LEGS(SectionId.FLIGHTS),
    TRANSPORT(SectionId.TRANSPORT),
    HOTEL(SectionId.HOTELS),
    ACTIVITIES(SectionId.ACTIVITIES),
    PLACES(SectionId.PLACES_TO_SEE),
    SHOPPING(SectionId.SHOPPING),
    EATERIES(SectionId.GASTRONOMY),
    WALKING_TOURS(SectionId.WALKING_TOURS),
    SIM(SectionId.SIM),
    GETTING_AROUND(SectionId.GETTING_AROUND),
    INSURANCE(SectionId.INSURANCE),
    TIPS(SectionId.TIPS),
    PLACE_FACTS(SectionId.PLACE_FACTS),
    EVENTS(SectionId.EVENTS),
    LAYOVERS(SectionId.FLIGHTS),
    NOTES(SectionId.ITINERARY),
    ITINERARY_SLOTS(SectionId.ITINERARY),
    PACKING_LIST(SectionId.PACKING_LIST),
}

/** How an entry leaves the plan (null = it cannot be removed on its own). */
internal sealed interface Removal {
    data class Item(val item: PlanItem) : Removal

    data class Note(val slotKey: String) : Removal

    data object PackingList : Removal
}

/** One selected thing, already reduced to what the UI shows. Every value comes from the plan JSON. */
@Immutable
internal data class SelectionEntry(
    val key: String,
    val title: String?,
    val details: List<String> = emptyList(),
    val priceUsd: Double? = null,
    val isEstimate: Boolean = false,
    val perNight: Boolean = false,
    /** Place with `admission_fee_usd == 0` (web "Free entry"). */
    val isFree: Boolean = false,
    val url: String? = null,
    /** Multi-city leg number (1-based) for flight legs. */
    val legNumber: Int? = null,
    /** Itinerary slot / note position. */
    val dayNumber: Int? = null,
    val timeOfDay: String? = null,
    /** SIM data allowance as sent ("5", "unlimited"), formatted by the UI. */
    val dataGb: String? = null,
    /** Packing list progress. */
    val packedCount: Int? = null,
    val packTotal: Int? = null,
    /** A place fact: shown as the web's `SelectedFact` (text, then its source line or the AI label). */
    val fact: PlaceFactPick? = null,
    /** A layover: shown as title + summary + bullets + source links (Layover Details "Add to Plan"). */
    val layover: LayoverPick? = null,
    /** Group-voting target for this item (kind + key matching the web exactly), or null when it can't be voted on. */
    val voteTarget: VoteTarget? = null,
    val removal: Removal? = null,
)

@Immutable
internal data class SelectionGroup(val category: PlanCategory, val entries: List<SelectionEntry>)

/**
 * A group-voting target. [kind] + [key] must match the web (`PlanViewModal` `itemVotes`) exactly so a vote
 * cast on either client aggregates to the same item; [key] is capped at 300 chars like the web.
 */
internal data class VoteTarget(val kind: String, val key: String, val label: String) {
    companion object {
        private const val MAX_KEY = 300

        /** Null when the item has no usable key (nothing to aggregate on), so no vote pills are shown. */
        fun of(kind: String, key: String?, label: String?): VoteTarget? {
            val k = key?.takeIf { it.isNotBlank() } ?: return null
            return VoteTarget(kind, k.take(MAX_KEY), label ?: k)
        }
    }
}

internal object SelectionGroups {
    @Suppress("LongMethod") // One declarative mapping per web drawer category; splitting it hides the order.
    fun of(selections: PlanSelections): List<SelectionGroup> =
        listOf(
            group(PlanCategory.FLIGHT, listOfNotNull(selections.flight).map { flightEntry(it, null) }),
            group(PlanCategory.FLIGHT_LEGS, selections.flights.mapIndexed { i, f -> flightEntry(f, (f.legIndex ?: i) + 1) }),
            group(
                PlanCategory.TRANSPORT,
                selections.transport.map { t ->
                    val route = listOfNotNull(t.from?.trim(), t.to?.trim()).filter(String::isNotEmpty).joinToString(" → ")
                    val usdAmount = t.price?.takeIf { it.currency.equals("USD", ignoreCase = true) }?.amount?.takeIf { it > 0 }
                    SelectionEntry(
                        key = "journey|${t.key}",
                        title = route.ifEmpty { t.summary },
                        details = listOfNotNull(t.mode?.replace('_', ' '), t.summary?.takeIf { route.isNotEmpty() }),
                        priceUsd = usdAmount,
                        isEstimate = t.price?.basis != "live",
                        url = t.bookingUrl,
                        removal = Removal.Item(PlanItem.JourneyItem(t)),
                    )
                },
            ),
            group(
                PlanCategory.HOTEL,
                listOfNotNull(selections.hotel).map { h ->
                    val total = h.totalPriceUsd?.takeIf { it > 0 }
                    SelectionEntry(
                        key = "hotel|${h.name}",
                        title = h.name,
                        details = listOfNotNull(h.location, h.city),
                        priceUsd = total ?: h.pricePerNightUsd?.takeIf { it > 0 },
                        perNight = total == null && h.pricePerNightUsd != null,
                        isEstimate = h.source == ESTIMATE,
                        url = h.bookingUrl,
                        removal = Removal.Item(PlanItem.HotelItem(h)),
                    )
                },
            ),
            group(
                PlanCategory.ACTIVITIES,
                selections.activities.map { a ->
                    SelectionEntry(
                        key = "activity|${a.name}",
                        title = a.name,
                        details = listOfNotNull(a.location ?: a.city),
                        priceUsd = a.priceUsd?.takeIf { it > 0 },
                        url = a.bookingUrl,
                        voteTarget = VoteTarget.of("activity", a.name, a.name),
                        removal = Removal.Item(PlanItem.ActivityItem(a)),
                    )
                },
            ),
            group(
                PlanCategory.PLACES,
                selections.placesToSee.map { p ->
                    SelectionEntry(
                        key = "place|${p.name}",
                        title = p.name,
                        details = listOfNotNull(p.neighbourhood ?: p.address),
                        priceUsd = p.admissionFeeUsd?.takeIf { it > 0 },
                        isFree = p.admissionFeeUsd == 0.0,
                        url = p.infoUrl,
                        voteTarget = VoteTarget.of("place", p.name, p.name),
                        removal = Removal.Item(PlanItem.PlaceItem(p)),
                    )
                },
            ),
            group(
                PlanCategory.SHOPPING,
                selections.shopping.map { s ->
                    SelectionEntry(
                        key = "shopping|${s.name}",
                        title = s.name,
                        details = listOfNotNull(s.category, s.neighbourhood ?: s.address, s.priceNote),
                        url = s.infoUrl,
                        removal = Removal.Item(PlanItem.ShoppingItem(s)),
                    )
                },
            ),
            group(
                PlanCategory.EATERIES,
                selections.eateries.map { e ->
                    SelectionEntry(
                        key = "eatery|${e.name}",
                        title = e.name,
                        details = listOfNotNull(e.cuisine ?: e.category, e.neighbourhood ?: e.address, e.priceTier ?: e.priceNote),
                        url = e.reservationUrl ?: e.infoUrl,
                        removal = Removal.Item(PlanItem.EateryItem(e)),
                    )
                },
            ),
            group(
                PlanCategory.WALKING_TOURS,
                selections.walkingTours.map { t ->
                    SelectionEntry(
                        key = "tour|${t.url}",
                        title = t.name,
                        details = listOfNotNull(t.provider, t.city),
                        url = t.url,
                        voteTarget = VoteTarget.of("walking_tour", t.url?.takeIf { it.isNotBlank() } ?: t.name, t.name),
                        removal = Removal.Item(PlanItem.WalkingTourItem(t)),
                    )
                },
            ),
            group(
                PlanCategory.SIM,
                listOfNotNull(selections.sim).map { s ->
                    SelectionEntry(
                        key = "sim|${s.provider}|${s.planName}",
                        title = listOfNotNull(s.provider, s.planName).joinToString(" — ").ifEmpty { null },
                        details = listOfNotNull(s.purchaseLocation),
                        dataGb = s.dataGb,
                        priceUsd = s.priceUsd?.takeIf { it > 0 },
                        url = s.url,
                        removal = Removal.Item(PlanItem.SimItem(s)),
                    )
                },
            ),
            group(
                PlanCategory.GETTING_AROUND,
                selections.gettingAround.map { o ->
                    SelectionEntry(
                        key = "transport|${o.name}",
                        title = o.name,
                        details = listOfNotNull(o.type?.replace('_', ' '), o.priceInfo),
                        url = o.bookingUrl,
                        removal = Removal.Item(PlanItem.TransportItem(o)),
                    )
                },
            ),
            group(
                PlanCategory.INSURANCE,
                selections.insurance.map { ins ->
                    SelectionEntry(
                        key = "insurance|${ins.provider}|${ins.name}",
                        title = listOfNotNull(ins.provider, ins.name).joinToString(" — ").ifEmpty { null },
                        details = listOfNotNull(ins.planType, ins.priceInfo),
                        priceUsd = ins.priceUsd?.takeIf { it > 0 },
                        url = ins.bookingUrl ?: ins.infoUrl,
                        removal = Removal.Item(PlanItem.InsuranceItem(ins)),
                    )
                },
            ),
            group(
                PlanCategory.TIPS,
                selections.tips.map { t ->
                    SelectionEntry(
                        key = "tip|${t.title}",
                        title = t.title,
                        details = listOfNotNull(t.body),
                        url = t.sourceUrl,
                        removal = Removal.Item(PlanItem.TipItem(t)),
                    )
                },
            ),
            group(
                PlanCategory.PLACE_FACTS,
                selections.placeFacts.filter { !it.text.isNullOrBlank() }.map { f ->
                    SelectionEntry(
                        key = "fact|${f.id}",
                        title = f.text,
                        fact = f,
                        removal = Removal.Item(PlanItem.PlaceFactItem(f)),
                    )
                },
            ),
            group(
                PlanCategory.EVENTS,
                selections.events.map { e ->
                    val dates = listOfNotNull(e.startDate, e.endDate?.takeIf { it != e.startDate }).joinToString(" – ")
                    SelectionEntry(
                        key = "event|${e.name}",
                        title = e.name,
                        details = listOfNotNull(dates.ifEmpty { null }, e.location, e.price),
                        voteTarget = VoteTarget.of("event", e.name, e.name),
                        removal = Removal.Item(PlanItem.EventItem(e)),
                    )
                },
            ),
            group(
                PlanCategory.LAYOVERS,
                selections.layovers.map { lp ->
                    SelectionEntry(
                        key = "layover|${lp.dedupeKey}",
                        title = lp.title,
                        layover = lp,
                        removal = Removal.Item(PlanItem.LayoverItem(lp)),
                    )
                },
            ),
            group(
                PlanCategory.NOTES,
                selections.itineraryNotes.filterValues(String::isNotBlank).map { (key, text) ->
                    val (day, tod) = parseSlotKey(key)
                    SelectionEntry(key = "note|$key", title = text, dayNumber = day, timeOfDay = tod, removal = Removal.Note(key))
                },
            ),
            group(
                PlanCategory.ITINERARY_SLOTS,
                selections.itinerarySlots.map { s ->
                    SelectionEntry(
                        key = "slot|${s.key}",
                        title = s.activity,
                        details = listOfNotNull(s.location),
                        priceUsd = s.estimatedCostUsd?.takeIf { it > 0 },
                        isEstimate = s.estimatedCostUsd != null,
                        dayNumber = s.dayNumber,
                        timeOfDay = s.timeOfDay,
                        removal = Removal.Item(PlanItem.SlotItem(s)),
                    )
                },
            ),
            group(
                PlanCategory.PACKING_LIST,
                listOfNotNull(selections.packingList).map { p ->
                    SelectionEntry(
                        key = "packing",
                        title = null,
                        packedCount = p.int("checked_count"),
                        packTotal = p.int("total_items"),
                        removal = Removal.PackingList,
                    )
                },
            ),
        ).filter { it.entries.isNotEmpty() }

    /** [selections] without the entry [removal] points at. */
    fun remove(selections: PlanSelections, removal: Removal): PlanSelections =
        when (removal) {
            is Removal.Item -> {
                if (io.github.rupakc.travelplanner.core.model.plan.PlanSelectionRules.isSelected(selections, removal.item)) {
                    io.github.rupakc.travelplanner.core.model.plan.PlanSelectionRules.toggle(selections, removal.item)
                } else {
                    selections
                }
            }

            is Removal.Note -> {
                selections.copy(itineraryNotes = selections.itineraryNotes - removal.slotKey)
            }

            Removal.PackingList -> {
                selections.copy(packingList = null)
            }
        }

    /** "2-afternoon" (or "2-afternoon#2") → (2, "afternoon"). */
    fun parseSlotKey(key: String): Pair<Int?, String?> {
        val base = key.substringBefore('#')
        val day = base.substringBefore('-', "").toIntOrNull()
        return day to base.substringAfter('-', "").ifEmpty { null }
    }

    private fun flightEntry(f: Flight, legNumber: Int?): SelectionEntry {
        val leg = f.outbound
        val route =
            if (leg?.origin != null && leg.destination != null) {
                "${leg.origin} → ${leg.destination}"
            } else {
                listOfNotNull(f.legFrom, f.legTo).joinToString(" → ") { it.substringBefore(',').trim() }.ifEmpty { null }
            }
        val departs = listOfNotNull(leg?.departureDate ?: f.legDate, leg?.departureTime).joinToString(" ").ifEmpty { null }
        return SelectionEntry(
            key = "flight|${PlanItem.FlightItem(f).key}",
            title = listOfNotNull(leg?.airline, leg?.flightNumber).joinToString(" ").ifEmpty { null },
            details = listOfNotNull(route, departs),
            priceUsd = f.priceUsd?.takeIf { it > 0 },
            isEstimate = f.isEstimate,
            url = f.bookingUrl,
            legNumber = legNumber,
            removal = Removal.Item(PlanItem.FlightItem(f)),
        )
    }

    private fun group(category: PlanCategory, entries: List<SelectionEntry>) = SelectionGroup(category, entries)

    private fun JsonObject.int(key: String): Int? = (this[key] as? JsonPrimitive)?.intOrNull

    private const val ESTIMATE = "estimate"
}

/**
 * The plan's arranged, scheduled itinerary (same days the .ics export uses) with the edits and notes the
 * shared core/ui itinerary composables apply.
 */
@Immutable
internal data class PlanItineraryUi(
    val days: List<ScheduledDay> = emptyList(),
    val edits: Map<String, SlotEdit> = emptyMap(),
    val notes: Map<String, String> = emptyMap(),
) {
    fun isEmpty(): Boolean = days.isEmpty()

    companion object {
        fun of(selections: PlanSelections, liveItinerary: JsonObject? = null): PlanItineraryUi =
            PlanItineraryUi(
                days = PlanItinerary.days(selections, liveItinerary),
                edits = SlotEdit.fromSelections(selections.itineraryEdits),
                notes = selections.itineraryNotes.filterValues(String::isNotBlank),
            )
    }
}
