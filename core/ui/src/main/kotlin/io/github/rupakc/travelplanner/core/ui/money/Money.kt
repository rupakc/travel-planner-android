package io.github.rupakc.travelplanner.core.ui.money

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import io.github.rupakc.travelplanner.core.designsystem.theme.TravelTheme
import io.github.rupakc.travelplanner.core.domain.plan.BudgetStatus
import io.github.rupakc.travelplanner.core.domain.plan.CostAssumption
import io.github.rupakc.travelplanner.core.domain.plan.CostCategory
import io.github.rupakc.travelplanner.core.domain.plan.CostKind
import io.github.rupakc.travelplanner.core.domain.plan.FlightsPricing
import io.github.rupakc.travelplanner.core.domain.plan.PlanCostDetail
import io.github.rupakc.travelplanner.core.domain.plan.UnknownCost
import io.github.rupakc.travelplanner.core.domain.plan.UnknownReason
import io.github.rupakc.travelplanner.core.domain.plan.isPartyFare
import io.github.rupakc.travelplanner.core.model.section.Flight
import io.github.rupakc.travelplanner.core.ui.R
import io.github.rupakc.travelplanner.core.ui.format.localPrice

/*
 * Money said in sentences, the same on every screen (web `utils/planHelpers.js`, `utils/fareLabel.js`,
 * `components/CostBreakdown.jsx`). Everything is for the whole party. Nothing here is a badge.
 */

/**
 * How a plan stands against the budget: "$200 over budget, by estimates", "$1,000 under budget", or
 * "Budget: cannot tell yet, 1 item has no price" when a price is missing ("under" is then never claimed).
 */
@Composable
fun budgetStatusLabel(status: BudgetStatus): String {
    if (status.unknown) return pluralStringResource(R.plurals.ui_money_budget_unknown, status.unknownCount, status.unknownCount)
    val amount = localPrice(status.amount.toDouble())
    val id =
        when {
            status.over && status.byEstimates -> R.string.ui_money_budget_over_est
            status.over -> R.string.ui_money_budget_over
            status.byEstimates -> R.string.ui_money_budget_under_est
            else -> R.string.ui_money_budget_under
        }
    return stringResource(id, amount)
}

/**
 * What a fare's price covers: "per person", or "total for 2 travellers" for a live fare of a party
 * (a live fare is already the total for all travellers; an AI-written fare is per person).
 */
@Composable
fun fareUnitLabel(fare: Flight, travellers: Int, roundTrip: Boolean = false): String {
    val n = travellers.coerceAtLeast(1)
    return when {
        fare.isPartyFare() && n > 1 && roundTrip -> pluralStringResource(R.plurals.ui_money_fare_round_trip_party_total, n, n)
        fare.isPartyFare() && n > 1 -> pluralStringResource(R.plurals.ui_money_fare_party_total, n, n)
        roundTrip -> stringResource(R.string.ui_money_fare_round_trip_per_person)
        else -> stringResource(R.string.ui_money_fare_per_person)
    }
}

/** "for 2 travellers": the unit of a party total; null for one traveller. */
@Composable
fun partyUnitLabel(travellers: Int): String? = if (travellers > 1) pluralStringResource(R.plurals.ui_money_for_travellers, travellers, travellers) else null

/** "Total for all 2 travellers. Prices written by AI are estimates." (under a package total). */
@Composable
fun packageTotalNote(travellers: Int): String {
    val n = travellers.coerceAtLeast(1)
    return pluralStringResource(R.plurals.ui_money_package_total, n, n)
}

/** "for all 2 travellers together · $1,500 per person" (beside a budget total). */
@Composable
fun budgetCoversLabel(travellers: Int, total: Double): String {
    val n = travellers.coerceAtLeast(1)
    val party = pluralStringResource(R.plurals.ui_money_budget_for_party, n, n)
    return if (n > 1 && total > 0) "$party · ${stringResource(R.string.ui_money_per_person, localPrice(total / n))}" else party
}

/** How one category of the cost was worked out ("price per person × 2"), or null when there is nothing to add. */
@Composable
fun costHowLabel(category: CostCategory, detail: PlanCostDetail): String? {
    val n = detail.party.travellers
    return when (category) {
        CostCategory.FLIGHTS -> {
            when (detail.flightsPricing) {
                FlightsPricing.PARTY -> stringResource(R.string.ui_money_how_flight_party)
                FlightsPricing.MIXED -> stringResource(R.string.ui_money_how_flight_mixed)
                FlightsPricing.PER_PERSON -> if (n > 1) stringResource(R.string.ui_money_how_per_person, n) else null
                null -> null
            }
        }

        CostCategory.HOTEL -> {
            // The nights the rate was multiplied by: on a multi-city trip its own city's, and we say which
            val stay = detail.hotelNights
            val city = detail.hotelCity?.takeIf(String::isNotBlank)
            // a city the trip comes to twice: say which stop this stay is
            val stop = detail.hotelStopNumber
            when {
                stay == null -> null
                city != null && stop != null -> stringResource(R.string.ui_money_how_hotel_city_stop, city, stop, stay, detail.party.rooms)
                city != null -> stringResource(R.string.ui_money_how_hotel_city, city, stay, detail.party.rooms)
                else -> stringResource(R.string.ui_money_how_hotel, stay, detail.party.rooms)
            }
        }

        CostCategory.ACTIVITIES -> {
            if (n > 1) stringResource(R.string.ui_money_how_per_person, n) else null
        }

        // Transport mixes per-person and whole-party fares in one category, so no single "how" note is accurate.
        CostCategory.TRANSPORT -> {
            null
        }

        CostCategory.SIM -> {
            null
        }
    }
}

@Composable
private fun kindLabel(kind: CostKind): String =
    stringResource(
        when (kind) {
            CostKind.FLIGHT -> R.string.ui_money_kind_flights
            CostKind.HOTEL -> R.string.ui_money_kind_hotel
            CostKind.TRANSPORT -> R.string.ui_money_kind_transport
            CostKind.ACTIVITY -> R.string.ui_money_kind_activities
            CostKind.SIM -> R.string.ui_money_kind_sim
        },
    )

/**
 * What an item without a price is called: its own name, else its category; a city of a multi-city trip with
 * no hotel picked reads "stay in Rome (no hotel picked)", with its stop when the trip comes to that city more than
 * once. [flightsLabel] names a flight (null: its route or category).
 */
@Composable
private fun unknownName(item: UnknownCost, flightsLabel: String? = null): String =
    when {
        item.reason == UnknownReason.NO_HOTEL -> {
            val city = item.city?.takeIf(String::isNotBlank)
            val stop = item.stop?.takeIf { item.visit != null }
            when {
                city == null -> stringResource(R.string.ui_money_stay_no_hotel)

                // a city the trip comes to twice: say which stop this stay is
                stop != null -> stringResource(R.string.ui_money_stay_in_stop, city, stop + 1)

                else -> stringResource(R.string.ui_money_stay_in, city)
            }
        }

        item.kind == CostKind.FLIGHT && flightsLabel != null -> {
            flightsLabel
        }

        else -> {
            item.label ?: kindLabel(item.kind)
        }
    }

/** "1 item has no price and is not counted: Hotel." for a list of unpriced items (a package, a plan). */
@Composable
fun unknownCostsNote(unknown: List<UnknownCost>): String {
    val names = unknown.map { unknownName(it) }.distinct()
    return pluralStringResource(R.plurals.ui_money_unknown, unknown.size, unknown.size, names.joinToString(", "))
}

/**
 * "We cannot tell which city of this trip Namba is in, …": one sentence for each hotel left out because nobody
 * can say which city of a multi-city trip it is in (so there are no nights to price it for).
 */
@Composable
fun unplacedHotelNotes(unknown: List<UnknownCost>): List<String> =
    unknown
        .filter { it.kind == CostKind.HOTEL && (it.reason == UnknownReason.NO_CITY || it.reason == UnknownReason.CITY_NOT_IN_TRIP) }
        .map { stringResource(R.string.ui_money_hotel_city, it.label ?: kindLabel(it.kind)) }

/** "Prices in the list are as listed: per person for …" under a package whose rows show each item's own price. */
@Composable
fun packageRowsNote(): String = stringResource(R.string.ui_money_package_rows_note)

/**
 * The plain sentences under a cost breakdown: who the total is for, that AI-written prices are
 * estimates, which items have no price (they are not counted, and never shown as $0), what was
 * assumed and what is left out. On a multi-city trip a city with no hotel picked is named among the items
 * without a price. [flightsLabel] names a flight that has no route to show.
 */
@Composable
fun CostNotes(detail: PlanCostDetail, flightsLabel: String, modifier: Modifier = Modifier) {
    val style = TravelTheme.typography.bodySmall
    val muted = TravelTheme.colors.onSurfaceVariant
    Column(modifier.testTag("cost_notes"), verticalArrangement = Arrangement.spacedBy(TravelTheme.spacing.xxs)) {
        if (detail.parts.isNotEmpty()) {
            val party = pluralStringResource(R.plurals.ui_money_party, detail.party.travellers, detail.party.travellers)
            val each = detail.perPerson?.let { " · " + stringResource(R.string.ui_money_per_person, localPrice(it)) }.orEmpty()
            Text(party + each, style = style, color = muted)
        }
        if (detail.byEstimates) {
            val id = if (detail.allEstimates) R.string.ui_money_by_estimates else R.string.ui_money_some_estimates
            Text(stringResource(id), style = style, color = muted)
        }
        if (detail.unknown.isNotEmpty()) {
            // The item's own name, else its category; each name once
            val names = detail.unknown.map { unknownName(it, flightsLabel) }.distinct()
            Text(
                pluralStringResource(R.plurals.ui_money_unknown, detail.unknown.size, detail.unknown.size, names.joinToString(", ")),
                modifier = Modifier.testTag("cost_unknown"),
                style = style,
                color = TravelTheme.colors.onSurface,
            )
        }
        unplacedHotelNotes(detail.unknown).forEach { Text(it, style = style, color = TravelTheme.colors.onSurface) }
        if (CostAssumption.ROOMS_DEFAULT in detail.assumptions) {
            Text(pluralStringResource(R.plurals.ui_money_assume_rooms, detail.party.rooms, detail.party.rooms), style = style, color = muted)
        }
        if (CostAssumption.CHILDREN_FULL_PRICE in detail.assumptions) Text(stringResource(R.string.ui_money_assume_children), style = style, color = muted)
        if (CostAssumption.LIVE_FARE_ALL_ADULTS in detail.assumptions) Text(stringResource(R.string.ui_money_assume_live_adults), style = style, color = muted)
        if (CostAssumption.TRAVELLERS_DEFAULT in detail.assumptions) Text(stringResource(R.string.ui_money_assume_travellers), style = style, color = muted)
        Text(stringResource(R.string.ui_money_not_included), style = style, color = muted)
    }
}
