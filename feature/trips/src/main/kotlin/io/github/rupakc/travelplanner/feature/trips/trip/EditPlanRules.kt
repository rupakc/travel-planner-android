package io.github.rupakc.travelplanner.feature.trips.trip

import androidx.compose.runtime.Immutable
import io.github.rupakc.travelplanner.core.model.plan.PlanItem
import io.github.rupakc.travelplanner.core.model.plan.PlanSelectionRules
import io.github.rupakc.travelplanner.core.model.plan.PlanSelections
import io.github.rupakc.travelplanner.core.model.section.Flight

/**
 * Pure rules for the Trips Overview plan editor (web parity: `PlanViewModal` rendered inline on the overview, item 8).
 *
 * The editor lets the user remove any selected item, edit itinerary slot notes and rename the plan; the alternatives a
 * user could swap to are not loaded on the Trips screen (only the saved plan is), so a swap is not offered here — the web
 * modal does not offer one either. Everything is a local edit of a working [PlanSelections]; the ViewModel persists the
 * whole thing through `PlansRepository.update`.
 */
internal enum class EditCategory {
    FLIGHTS,
    TRANSPORT,
    HOTEL,
    ACTIVITIES,
    PLACES,
    WALKING_TOURS,
    SIM,
    GETTING_AROUND,
    TIPS,
    PLACE_FACTS,
    EVENTS,
}

/** One editable row, already reduced to what the UI shows. Every value comes from the plan JSON; [item] is the shared
 * [PlanItem] its Remove button toggles off (reusing [PlanSelectionRules], so dedupe stays identical to My Plan). */
@Immutable
internal data class EditEntry(
    val key: String,
    val title: String?,
    val subtitle: String? = null,
    val item: PlanItem,
)

@Immutable
internal data class EditGroup(val category: EditCategory, val entries: List<EditEntry>)

internal object EditPlanRules {
    /** The non-empty, removable item groups of [selections], in the web drawer's order. The full itinerary (slots + notes)
     * is edited in its own section of the screen, not here. */
    @Suppress("LongMethod") // One declarative mapping per group; splitting it hides the order.
    fun groups(selections: PlanSelections): List<EditGroup> =
        listOf(
            EditGroup(
                EditCategory.FLIGHTS,
                buildList {
                    selections.flight?.let { add(flightEntry(it, null)) }
                    selections.flights.forEachIndexed { i, f -> add(flightEntry(f, (f.legIndex ?: i) + 1)) }
                },
            ),
            EditGroup(
                EditCategory.TRANSPORT,
                selections.transport.map { t ->
                    val route = listOfNotNull(t.from?.trim(), t.to?.trim()).filter(String::isNotEmpty).joinToString(" → ")
                    EditEntry(
                        key = "journey|${t.key}",
                        title = route.ifEmpty { t.summary },
                        subtitle = t.mode?.replace('_', ' '),
                        item = PlanItem.JourneyItem(t),
                    )
                },
            ),
            EditGroup(
                EditCategory.HOTEL,
                listOfNotNull(selections.hotel).map { h ->
                    EditEntry(
                        key = "hotel|${h.name}",
                        title = h.name,
                        subtitle = listOfNotNull(h.location, h.city).firstOrNull(),
                        item = PlanItem.HotelItem(h),
                    )
                },
            ),
            EditGroup(
                EditCategory.ACTIVITIES,
                selections.activities.map { a ->
                    EditEntry(
                        key = "activity|${a.name}",
                        title = a.name,
                        subtitle = a.location ?: a.city,
                        item = PlanItem.ActivityItem(a),
                    )
                },
            ),
            EditGroup(
                EditCategory.PLACES,
                selections.placesToSee.map { p ->
                    EditEntry(
                        key = "place|${p.name}",
                        title = p.name,
                        subtitle = p.neighbourhood ?: p.address,
                        item = PlanItem.PlaceItem(p),
                    )
                },
            ),
            EditGroup(
                EditCategory.WALKING_TOURS,
                selections.walkingTours.map { t ->
                    EditEntry(
                        key = "tour|${t.url}",
                        title = t.name,
                        subtitle = listOfNotNull(t.provider, t.city).firstOrNull(),
                        item = PlanItem.WalkingTourItem(t),
                    )
                },
            ),
            EditGroup(
                EditCategory.SIM,
                listOfNotNull(selections.sim).map { s ->
                    EditEntry(
                        key = "sim|${s.provider}|${s.planName}",
                        title = listOfNotNull(s.provider, s.planName).joinToString(" — ").ifEmpty { null },
                        subtitle = s.purchaseLocation,
                        item = PlanItem.SimItem(s),
                    )
                },
            ),
            EditGroup(
                EditCategory.GETTING_AROUND,
                selections.gettingAround.map { o ->
                    EditEntry(
                        key = "transport|${o.name}",
                        title = o.name,
                        subtitle = o.type?.replace('_', ' '),
                        item = PlanItem.TransportItem(o),
                    )
                },
            ),
            EditGroup(
                EditCategory.TIPS,
                selections.tips.map { t ->
                    EditEntry(
                        key = "tip|${t.title}",
                        title = t.title,
                        subtitle = t.body,
                        item = PlanItem.TipItem(t),
                    )
                },
            ),
            EditGroup(
                EditCategory.PLACE_FACTS,
                selections.placeFacts.filter { !it.text.isNullOrBlank() }.map { f ->
                    EditEntry(
                        key = "fact|${f.id}",
                        title = f.text,
                        item = PlanItem.PlaceFactItem(f),
                    )
                },
            ),
            EditGroup(
                EditCategory.EVENTS,
                selections.events.map { e ->
                    val dates = listOfNotNull(e.startDate, e.endDate?.takeIf { it != e.startDate }).joinToString(" – ")
                    EditEntry(
                        key = "event|${e.name}",
                        title = e.name,
                        subtitle = listOfNotNull(dates.ifEmpty { null }, e.location).firstOrNull(),
                        item = PlanItem.EventItem(e),
                    )
                },
            ),
        ).filter { it.entries.isNotEmpty() }

    /** [selections] without [item] (a no-op when it is already gone). Reuses the shared toggle so dedupe matches My Plan. */
    fun remove(selections: PlanSelections, item: PlanItem): PlanSelections =
        if (PlanSelectionRules.isSelected(selections, item)) PlanSelectionRules.toggle(selections, item) else selections

    /** The note stored against [slotKey], or "" when there is none. */
    fun noteFor(selections: PlanSelections, slotKey: String): String = selections.itineraryNotes[slotKey].orEmpty()

    /** Sets (or, when [text] is blank, clears) the itinerary note on [slotKey]. Mirrors the web's note handling. */
    fun setNote(selections: PlanSelections, slotKey: String, text: String): PlanSelections {
        val trimmed = text.trim()
        return selections.copy(
            itineraryNotes =
                if (trimmed.isEmpty()) {
                    selections.itineraryNotes - slotKey
                } else {
                    selections.itineraryNotes + (slotKey to trimmed)
                },
        )
    }

    /** The [PlanItem] for a picked itinerary slot ([slotKey]); null when the slot is part of the saved full-itinerary
     * snapshot (those are shown but, like the web modal, not individually removable). */
    fun pickedSlotItem(selections: PlanSelections, slotKey: String?): PlanItem? =
        slotKey?.let { key -> selections.itinerarySlots.firstOrNull { it.key == key }?.let { PlanItem.SlotItem(it) } }

    private fun flightEntry(f: Flight, legNumber: Int?): EditEntry {
        val leg = f.outbound
        val route =
            if (leg?.origin != null && leg.destination != null) {
                "${leg.origin} → ${leg.destination}"
            } else {
                listOfNotNull(f.legFrom, f.legTo).joinToString(" → ") { it.substringBefore(',').trim() }.ifEmpty { null }
            }
        val airline = listOfNotNull(leg?.airline, leg?.flightNumber).joinToString(" ").ifEmpty { null }
        return EditEntry(
            key = "flight|${if (legNumber != null) "leg$legNumber|" else ""}${PlanItem.FlightItem(f).key}",
            title = route ?: airline,
            subtitle = if (route != null) airline else null,
            item = PlanItem.FlightItem(f),
        )
    }
}
