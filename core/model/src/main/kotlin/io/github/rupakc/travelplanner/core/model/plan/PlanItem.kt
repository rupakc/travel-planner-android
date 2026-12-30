package io.github.rupakc.travelplanner.core.model.plan

import io.github.rupakc.travelplanner.core.model.section.Activity
import io.github.rupakc.travelplanner.core.model.section.Eatery
import io.github.rupakc.travelplanner.core.model.section.Flight
import io.github.rupakc.travelplanner.core.model.section.Hotel
import io.github.rupakc.travelplanner.core.model.section.InsurancePlan
import io.github.rupakc.travelplanner.core.model.section.ItinerarySlot
import io.github.rupakc.travelplanner.core.model.section.PlaceToSee
import io.github.rupakc.travelplanner.core.model.section.ShoppingPlace
import io.github.rupakc.travelplanner.core.model.section.SimPlan
import io.github.rupakc.travelplanner.core.model.section.Tip
import io.github.rupakc.travelplanner.core.model.section.TransportOption
import io.github.rupakc.travelplanner.core.model.section.TravelEvent
import io.github.rupakc.travelplanner.core.model.section.WalkingTour

/**
 * One selectable thing in My Plan. Single-choice categories (flight, hotel,
 * sim; and one flight per multi-city leg) replace; list categories add/remove.
 * Identity ([key]) follows the web's dedupe rules (api-contract §5).
 */
sealed interface PlanItem {
    val key: String

    /** A flight. With a non-null `leg_index` it is a multi-city leg pick (stored in `flights`, one per leg). */
    data class FlightItem(val flight: Flight) : PlanItem {
        override val key: String
            get() = listOf(flight.legIndex, flight.priceUsd, flight.outbound?.airline, flight.outbound?.flightNumber).joinToString("|")
        val isLeg: Boolean get() = flight.legIndex != null
    }

    data class HotelItem(val hotel: Hotel) : PlanItem {
        override val key: String get() = hotel.name.orEmpty()
    }

    data class SimItem(val plan: SimPlan) : PlanItem {
        override val key: String get() = "${plan.provider}|${plan.planName}"
    }

    data class ActivityItem(val activity: Activity) : PlanItem {
        override val key: String get() = activity.name.orEmpty()
    }

    data class PlaceItem(val place: PlaceToSee) : PlanItem {
        override val key: String get() = place.name.orEmpty()
    }

    /** A Shopping Avenue line item (spot or thing to buy); dedupe by `name`. */
    data class ShoppingItem(val place: ShoppingPlace) : PlanItem {
        override val key: String get() = place.name.orEmpty()
    }

    /** A Gastronomy eatery (restaurant, fine dining, local/international chain, street food); dedupe by `name`. */
    data class EateryItem(val eatery: Eatery) : PlanItem {
        override val key: String get() = eatery.name.orEmpty()
    }

    /** Dedupe by `url`. */
    data class WalkingTourItem(val tour: WalkingTour) : PlanItem {
        override val key: String get() = tour.url.orEmpty()
    }

    data class EventItem(val event: TravelEvent) : PlanItem {
        override val key: String get() = event.name.orEmpty()
    }

    /** Dedupe by `title`. */
    data class TipItem(val tip: Tip) : PlanItem {
        override val key: String get() = tip.title.orEmpty()
    }

    /** A place fact; dedupe by its `id` (web `factSelection`). */
    data class PlaceFactItem(val fact: PlaceFactPick) : PlanItem {
        override val key: String get() = fact.id.orEmpty()
    }

    data class TransportItem(val option: TransportOption) : PlanItem {
        override val key: String get() = option.name.orEmpty()
    }

    /** A multimodal journey option ("How to get there"); dedupe by `from|to|mode|summary` (web `transport` selection). */
    data class JourneyItem(val pick: TransportPick) : PlanItem {
        override val key: String get() = pick.key
    }

    /** A travel-insurance plan; dedupe by `provider|name` (web `insurance` selection). */
    data class InsuranceItem(val plan: InsurancePlan) : PlanItem {
        override val key: String get() = "${plan.provider}|${plan.name}"
    }

    /** A layover's details (`selections.layovers`); dedupe by airport + leg ([LayoverPick.dedupeKey]). */
    data class LayoverItem(val pick: LayoverPick) : PlanItem {
        override val key: String get() = pick.dedupeKey
    }

    /** Dedupe by slot `key` ("<day>-<time_of_day>"). */
    data class SlotItem(val slot: ItinerarySlot) : PlanItem {
        override val key: String get() = slot.key.orEmpty()
    }
}

/** Pure selection rules shared by [PlanItem] consumers (CurrentPlanStore, chat plan actions). */
object PlanSelectionRules {
    // Exhaustive dispatch over every PlanItem subtype: the cyclomatic complexity is inherent to the sealed hierarchy
    // (one arm per kind), like its sibling [toggle] below.
    @Suppress("CyclomaticComplexMethod")
    fun isSelected(selections: PlanSelections, item: PlanItem): Boolean =
        when (item) {
            is PlanItem.FlightItem -> {
                if (item.isLeg) {
                    selections.flights.any { it.sameAs(item.flight) }
                } else {
                    selections.flight?.sameAs(item.flight) == true
                }
            }

            is PlanItem.HotelItem -> {
                selections.hotel?.name == item.hotel.name && selections.hotel != null
            }

            is PlanItem.SimItem -> {
                selections.sim?.let { PlanItem.SimItem(it).key == item.key } == true
            }

            is PlanItem.ActivityItem -> {
                selections.activities.any { it.name == item.activity.name }
            }

            is PlanItem.PlaceItem -> {
                selections.placesToSee.any { it.name == item.place.name }
            }

            is PlanItem.ShoppingItem -> {
                selections.shopping.any { it.name == item.place.name }
            }

            is PlanItem.EateryItem -> {
                selections.eateries.any { it.name == item.eatery.name }
            }

            is PlanItem.WalkingTourItem -> {
                selections.walkingTours.any { it.url == item.tour.url }
            }

            is PlanItem.EventItem -> {
                selections.events.any { it.name == item.event.name }
            }

            is PlanItem.TipItem -> {
                selections.tips.any { it.title == item.tip.title }
            }

            is PlanItem.PlaceFactItem -> {
                selections.placeFacts.any { it.id == item.fact.id }
            }

            is PlanItem.TransportItem -> {
                selections.gettingAround.any { it.name == item.option.name }
            }

            is PlanItem.JourneyItem -> {
                selections.transport.any { it.key == item.pick.key }
            }

            is PlanItem.InsuranceItem -> {
                selections.insurance.any { PlanItem.InsuranceItem(it).key == item.key }
            }

            is PlanItem.LayoverItem -> {
                selections.layovers.any { it.dedupeKey == item.pick.dedupeKey }
            }

            is PlanItem.SlotItem -> {
                selections.itinerarySlots.any { it.key == item.slot.key }
            }
        }

    /** Selects [item] if not selected, else deselects it. */
    @Suppress("CyclomaticComplexMethod")
    fun toggle(selections: PlanSelections, item: PlanItem): PlanSelections {
        val selected = isSelected(selections, item)
        return when (item) {
            is PlanItem.FlightItem -> {
                if (item.isLeg) {
                    val others = selections.flights.filterNot { it.legIndex == item.flight.legIndex }
                    selections.copy(flights = if (selected) others else (others + item.flight).sortedBy { it.legIndex })
                } else {
                    selections.copy(flight = if (selected) null else item.flight)
                }
            }

            is PlanItem.HotelItem -> {
                selections.copy(hotel = if (selected) null else item.hotel)
            }

            is PlanItem.SimItem -> {
                selections.copy(sim = if (selected) null else item.plan)
            }

            is PlanItem.ActivityItem -> {
                selections.copy(activities = selections.activities.toggled(item.activity, selected) { it.name })
            }

            is PlanItem.PlaceItem -> {
                selections.copy(placesToSee = selections.placesToSee.toggled(item.place, selected) { it.name })
            }

            is PlanItem.ShoppingItem -> {
                selections.copy(shopping = selections.shopping.toggled(item.place, selected) { it.name })
            }

            is PlanItem.EateryItem -> {
                selections.copy(eateries = selections.eateries.toggled(item.eatery, selected) { it.name })
            }

            is PlanItem.WalkingTourItem -> {
                selections.copy(walkingTours = selections.walkingTours.toggled(item.tour, selected) { it.url })
            }

            is PlanItem.EventItem -> {
                selections.copy(events = selections.events.toggled(item.event, selected) { it.name })
            }

            is PlanItem.TipItem -> {
                selections.copy(tips = selections.tips.toggled(item.tip, selected) { it.title })
            }

            is PlanItem.PlaceFactItem -> {
                selections.copy(placeFacts = selections.placeFacts.toggled(item.fact, selected) { it.id })
            }

            is PlanItem.TransportItem -> {
                selections.copy(gettingAround = selections.gettingAround.toggled(item.option, selected) { it.name })
            }

            is PlanItem.JourneyItem -> {
                selections.copy(transport = selections.transport.toggled(item.pick, selected) { it.key })
            }

            is PlanItem.InsuranceItem -> {
                selections.copy(insurance = selections.insurance.toggled(item.plan, selected) { PlanItem.InsuranceItem(it).key })
            }

            is PlanItem.LayoverItem -> {
                selections.copy(layovers = selections.layovers.toggled(item.pick, selected) { it.dedupeKey })
            }

            is PlanItem.SlotItem -> {
                selections.copy(itinerarySlots = selections.itinerarySlots.toggled(item.slot, selected) { it.key })
            }
        }
    }

    private inline fun <T> List<T>.toggled(item: T, selected: Boolean, key: (T) -> Any?): List<T> =
        if (selected) filterNot { key(it) == key(item) } else this + item
}
