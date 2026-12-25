package io.github.rupakc.travelplanner.feature.results.sections

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Info
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import io.github.rupakc.travelplanner.core.designsystem.component.TpCard
import io.github.rupakc.travelplanner.core.designsystem.component.TpIconButton
import io.github.rupakc.travelplanner.core.designsystem.component.TpTextButton
import io.github.rupakc.travelplanner.core.designsystem.theme.TravelTheme
import io.github.rupakc.travelplanner.core.domain.plan.fareForParty
import io.github.rupakc.travelplanner.core.domain.plan.isPartyFare
import io.github.rupakc.travelplanner.core.domain.results.airlineName
import io.github.rupakc.travelplanner.core.domain.results.flightNo
import io.github.rupakc.travelplanner.core.domain.results.outboundMinutes
import io.github.rupakc.travelplanner.core.domain.results.outboundStops
import io.github.rupakc.travelplanner.core.domain.results.sameFlight
import io.github.rupakc.travelplanner.core.model.carbon.timEmissions
import io.github.rupakc.travelplanner.core.model.plan.PlanItem
import io.github.rupakc.travelplanner.core.model.section.Flight
import io.github.rupakc.travelplanner.core.model.section.FlightLeg
import io.github.rupakc.travelplanner.core.model.section.FlightLegGroup
import io.github.rupakc.travelplanner.core.model.section.FlightsData
import io.github.rupakc.travelplanner.core.model.section.SectionId
import io.github.rupakc.travelplanner.core.ui.AddToPlanButton
import io.github.rupakc.travelplanner.core.ui.BookingLinkButton
import io.github.rupakc.travelplanner.core.ui.carbon.EmissionsChip
import io.github.rupakc.travelplanner.core.ui.format.localPrice
import io.github.rupakc.travelplanner.core.ui.money.fareUnitLabel
import io.github.rupakc.travelplanner.core.ui.money.partyUnitLabel
import io.github.rupakc.travelplanner.core.ui.verification.ItemVerificationBadge
import io.github.rupakc.travelplanner.core.ui.verification.ItemVerificationKind
import io.github.rupakc.travelplanner.feature.results.R
import io.github.rupakc.travelplanner.feature.results.ResultsEvent
import io.github.rupakc.travelplanner.feature.results.sections.commerce.BookViaCaption
import io.github.rupakc.travelplanner.feature.results.sections.commerce.BudgetNote
import io.github.rupakc.travelplanner.feature.results.sections.commerce.ChipRow
import io.github.rupakc.travelplanner.feature.results.sections.commerce.FareCalendarStrip
import io.github.rupakc.travelplanner.feature.results.sections.commerce.FlightBookingTargets
import io.github.rupakc.travelplanner.feature.results.sections.commerce.FlightCompareLinks
import io.github.rupakc.travelplanner.feature.results.sections.commerce.LocalCommerceContext
import io.github.rupakc.travelplanner.feature.results.sections.commerce.Pill
import io.github.rupakc.travelplanner.feature.results.sections.commerce.PillTone
import io.github.rupakc.travelplanner.feature.results.sections.commerce.PriceInsightsChip
import io.github.rupakc.travelplanner.feature.results.sections.commerce.PricingAdvisorBanner
import io.github.rupakc.travelplanner.feature.results.sections.commerce.flightBookingTargets
import io.github.rupakc.travelplanner.feature.results.sections.commerce.isOneWay
import io.github.rupakc.travelplanner.feature.results.sections.commerce.shortCity
import io.github.rupakc.travelplanner.feature.results.sections.commerce.visibleReturnLeg
import io.github.rupakc.travelplanner.feature.results.ui.DetailContent
import io.github.rupakc.travelplanner.feature.results.ui.DetailLink
import io.github.rupakc.travelplanner.feature.results.ui.ItemDetailSheet
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

/** Web: layovers of 5 h or more are "long" (amber) and get "Make the most of it". */
private const val LONG_LAYOVER_HOURS = 5.0
private const val MINUTES_PER_HOUR = 60
private const val DIM_ALPHA = 0.6f

/**
 * Flights section body: pricing advisor, Google price verdict, fare calendar,
 * then round-trip/one-way cards (or one group per leg on a multi-city trip).
 * Budget-planner dimming/hiding follows the web: a selected card always stays visible.
 * The results screen renders the cards as separate lazy items ([commerceRows]); this
 * function renders the same rows in a column for other callers.
 */
@Composable
internal fun FlightsSectionContent(data: FlightsData, actions: SectionActions, modifier: Modifier = Modifier) {
    val ctx = LocalCommerceContext.current
    val rows = commerceRows(SectionId.FLIGHTS, data, ctx.budget, currentSelections(actions))
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(TravelTheme.spacing.md)) {
        FlightsLead(data, actions)
        rows.forEach { row -> key(row.key) { CommerceRowContent(row, actions) } }
    }
}

/** Everything above the flight cards (stays inside the section card). */
@Composable
internal fun FlightsLead(data: FlightsData, actions: SectionActions) {
    val ctx = LocalCommerceContext.current
    Column(verticalArrangement = Arrangement.spacedBy(TravelTheme.spacing.md)) {
        ctx.pricingAdvisor?.let { PricingAdvisorBanner(it, ctx.daysUntilDeparture) }
        if (!data.isMultiCity) PriceInsightsChip(data.priceInsights)
        if (ctx.fareCalendar.open && ctx.fareCalendar.available) FareCalendarStrip(ctx.fareCalendar, ctx.onEvent)
        when {
            data.legs.isNotEmpty() -> {
                MultiCityBanner(data.legs, actions)
            }

            data.results.isEmpty() -> {
                Text(
                    stringResource(R.string.results_flights_empty),
                    style = TravelTheme.typography.bodyMedium,
                    color = TravelTheme.colors.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun MultiCityBanner(legs: List<FlightLegGroup>, actions: SectionActions) {
    val selections = currentSelections(actions)
    val chosen = selections.flights.filter { f -> legs.any { leg -> leg.results.any { sameFlight(it, f) } } }
    // Each leg's fare for the whole party (a live fare as read, an AI fare × travellers)
    val travellers = LocalCommerceContext.current.request?.numTravelers?.coerceAtLeast(1) ?: 1
    val total = chosen.sumOf { fareForParty(it, travellers) ?: 0.0 }
    Pill(text = stringResource(R.string.results_flights_multi_banner, chosen.size, legs.size), tone = PillTone.Info)
    if (total > 0) {
        val unit = partyUnitLabel(travellers)?.let { " $it" }.orEmpty()
        Text(stringResource(R.string.results_flights_multi_total, localPrice(total)) + unit, style = TravelTheme.typography.titleSmall)
    }
}

/** "Leg N" + "From → To · date" heading of a multi-city leg. */
@Composable
internal fun LegHeader(leg: FlightLegGroup, number: Int, modifier: Modifier = Modifier) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(TravelTheme.spacing.sm)) {
        Pill(stringResource(R.string.results_flights_leg, number), tone = PillTone.Info)
        Text(
            listOfNotNull("${shortCity(leg.from)} → ${shortCity(leg.to)}", leg.date).joinToString(" · "),
            style = TravelTheme.typography.titleSmall,
            modifier = Modifier.semantics { heading() },
        )
    }
}

@Composable
internal fun LegEmpty(modifier: Modifier = Modifier) {
    Text(stringResource(R.string.results_flights_leg_empty), modifier, style = TravelTheme.typography.bodySmall, color = TravelTheme.colors.onSurfaceVariant)
}

@Composable
internal fun FlightCard(
    flight: Flight,
    selected: Boolean,
    over: Boolean,
    perLeg: Boolean,
    onToggle: () -> Unit,
    onLayover: (io.github.rupakc.travelplanner.core.model.section.FlightLayover) -> Unit,
    onLayoverDetails: (io.github.rupakc.travelplanner.feature.results.LayoverRef) -> Unit,
    modifier: Modifier = Modifier,
    travellers: Int = 1,
) {
    val accent = TravelTheme.sectionAccents[SectionId.FLIGHTS].bar
    val oneWay = flight.isOneWay
    val returnLeg = flight.visibleReturnLeg()
    val booking = remember(flight) { flightBookingTargets(flight) }
    val name = listOfNotNull(flight.airlineName, flight.flightNo).joinToString(" ").ifBlank { stringResource(R.string.results_flight_fallback_name) }
    var detail by remember { mutableStateOf<DetailContent?>(null) }
    val detailContent = flightDetail(flight, name, oneWay, booking)
    TpCard(modifier, selected = selected, accent = accent, onClick = onToggle) {
        if (over) {
            Pill(stringResource(R.string.results_budget_over_flight), tone = PillTone.Warning)
            // A live fare is an observed price; any other fare was written by AI, and this sentence says so
            if (!flight.isPartyFare()) BudgetNote(stringResource(R.string.results_wording_note_est))
        }
        Column(Modifier.alpha(if (over && !selected) DIM_ALPHA else 1f), verticalArrangement = Arrangement.spacedBy(TravelTheme.spacing.sm)) {
            Row(verticalAlignment = Alignment.Top) {
                ChipRow(Modifier.weight(1f)) {
                    if (!perLeg) Pill(stringResource(if (oneWay) R.string.results_flight_one_way else R.string.results_flight_round_trip), tone = PillTone.Info)
                    flight.source?.let { Pill(it.replace('_', ' ')) }
                    if (flight.isEstimate) Pill(stringResource(R.string.results_estimate), tone = PillTone.Warning)
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        localPrice(flight.priceUsd).ifEmpty { "—" },
                        style = TravelTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = TravelTheme.colors.primary,
                    )
                    Text(
                        // A live fare is the total for all travellers; an AI-written fare is per person
                        fareUnitLabel(flight, travellers, roundTrip = !(oneWay || perLeg)),
                        style = TravelTheme.typography.labelSmall,
                        color = TravelTheme.colors.onSurfaceVariant,
                    )
                }
            }
            FlightLegRow(flight.outbound ?: flatLeg(flight), outbound = true, onLayover = onLayover, onLayoverDetails = onLayoverDetails)
            returnLeg?.let {
                HorizontalDivider(color = TravelTheme.colors.outlineVariant)
                FlightLegRow(it, outbound = false, onLayover = onLayover, onLayoverDetails = onLayoverDetails)
            }
            val emissions = remember(flight) { flight.timEmissions() }
            EmissionsChip(emissions)
            ChipRow {
                ViewDetailsButton(itemName = name, tag = "flight_details", onClick = { detail = detailContent })
                // Positive-only trust chip: "Official" / "Verified" (route & airline) or "Live fare" (web kind="flight").
                ItemVerificationBadge(
                    verification = flight.verification,
                    kind = ItemVerificationKind.Flight,
                    subject = name,
                    liveFare = flight.liveFare == true,
                )
                BookingLinkButton(booking.primaryUrl, accessibilityLabel = stringResource(R.string.results_book_a11y, name))
                BookViaCaption(booking)
                AddToPlanButton(selected = selected, itemName = name, onToggle = onToggle)
            }
            FlightCompareLinks(booking, flightName = name)
        }
    }
    detail?.let { ItemDetailSheet(content = it, isSelected = selected, onAddToPlan = onToggle, onDismiss = { detail = null }) }
}

/** Builds the [DetailContent] for a flight's detail sheet (fields are feature-detected; blanks dropped). */
@Composable
internal fun flightDetail(flight: Flight, name: String, oneWay: Boolean, booking: FlightBookingTargets): DetailContent {
    val leg = flight.outbound ?: flatLeg(flight)
    val price = localPrice(flight.priceUsd).ifEmpty { null }
    val duration = leg.durationMinutes?.let { stringResource(R.string.results_duration_hm, it / MINUTES_PER_HOUR, it % MINUTES_PER_HOUR) }
    val stops =
        leg.stops?.let {
            if (it == 0) stringResource(R.string.results_flight_direct) else pluralStringResource(R.plurals.results_flight_stops, it, it)
        }
    val times = leg.departureTime?.let { dep -> leg.arrivalTime?.let { arr -> "$dep – $arr" } }
    val layovers = leg.layovers.mapNotNull { it.city ?: it.airport }.joinToString(", ").ifBlank { null }
    val tripType = stringResource(if (oneWay) R.string.results_flight_one_way else R.string.results_flight_round_trip)
    return DetailContent(
        title = name,
        subtitle = listOfNotNull(price, tripType, duration).joinToString(" · ").ifBlank { null },
        accent = TravelTheme.sectionAccents[SectionId.FLIGHTS].bar,
        rows =
            listOf(
                detailFacts(
                    listOf(
                        stringResource(R.string.detail_f_airline) to (leg.airline ?: flight.airlineName),
                        stringResource(R.string.detail_f_price) to price,
                        stringResource(R.string.detail_f_duration) to duration,
                        stringResource(R.string.detail_f_stops) to stops,
                        stringResource(R.string.detail_f_times) to times,
                        stringResource(R.string.detail_f_layovers) to layovers,
                    ),
                ),
            ),
        bookingUrl = booking.primaryUrl,
        bookingLabel = stringResource(R.string.detail_book),
        // Other providers' route + dates deep links (already http(s)-only, primary excluded, one per provider).
        bookingLinks = booking.compare.map { DetailLink(it.name, it.url) },
    )
}

/** Legacy flat flights carry the leg fields at the top level (web table fallback). */
private fun flatLeg(f: Flight): FlightLeg {
    fun s(k: String) = (f.raw[k] as? JsonPrimitive)?.contentOrNull
    return FlightLeg(
        airline = f.airlineName,
        flightNumber = f.flightNo,
        departureTime = s("departure_time"),
        arrivalTime = s("arrival_time"),
        durationMinutes = f.outboundMinutes,
        stops = f.outboundStops,
    )
}

@Suppress("CyclomaticComplexMethod", "LongMethod")
@Composable
private fun FlightLegRow(
    leg: FlightLeg,
    outbound: Boolean,
    onLayover: (io.github.rupakc.travelplanner.core.model.section.FlightLayover) -> Unit,
    onLayoverDetails: (io.github.rupakc.travelplanner.feature.results.LayoverRef) -> Unit,
) {
    val layoverDetailsEnabled = LocalCommerceContext.current.layoverDetailsEnabled
    Column(verticalArrangement = Arrangement.spacedBy(TravelTheme.spacing.xs)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(TravelTheme.spacing.sm)) {
            Pill(
                stringResource(if (outbound) R.string.results_flight_depart else R.string.results_flight_return),
                tone = if (outbound) PillTone.Info else PillTone.Accent,
            )
            Text(
                listOfNotNull(leg.airline ?: "—", leg.flightNumber).joinToString(" "),
                style = TravelTheme.typography.titleSmall,
                modifier = Modifier.weight(1f),
            )
            leg.stops?.let { stops ->
                if (stops == 0) {
                    Pill(stringResource(R.string.results_flight_direct), tone = PillTone.Positive)
                } else {
                    Pill(pluralStringResource(R.plurals.results_flight_stops, stops, stops), tone = PillTone.Warning)
                }
            }
        }
        val duration = leg.durationMinutes?.let { stringResource(R.string.results_duration_hm, it / MINUTES_PER_HOUR, it % MINUTES_PER_HOUR) }
        Text(
            listOfNotNull(
                "${leg.origin ?: "—"} → ${leg.destination ?: "—"}",
                "${leg.departureTime ?: "—"} – ${leg.arrivalTime ?: "—"}",
                duration,
            ).joinToString(" · "),
            style = TravelTheme.typography.bodySmall,
            color = TravelTheme.colors.onSurfaceVariant,
        )
        val layovers = leg.layovers.filter { it.city != null || it.airport != null }
        if (layovers.isNotEmpty()) {
            ChipRow {
                layovers.forEach { lv ->
                    val place = lv.city ?: lv.airport.orEmpty()
                    val long = (lv.durationHours ?: 0.0) >= LONG_LAYOVER_HOURS
                    val text =
                        lv.durationHours?.let { stringResource(R.string.results_layover_hours, formatHours(it), place) }
                            ?: stringResource(R.string.results_layover_stop, place)
                    Pill(text, tone = if (long) PillTone.Warning else PillTone.Neutral)
                    // New feature: a "Layover Details" info icon + a "View Layover Details" label next to EVERY layover
                    // (needs an airport code to look up). The label opens the SAME sheet as the icon.
                    if (layoverDetailsEnabled) {
                        layoverRefOf(lv, leg, outbound)?.let { ref ->
                            TpIconButton(onClick = { onLayoverDetails(ref) }, tid = "results.layover_details") {
                                Icon(
                                    Icons.Filled.Info,
                                    contentDescription = stringResource(R.string.results_layover_details_a11y, place),
                                    tint = TravelTheme.colors.primary,
                                )
                            }
                            TpTextButton(onClick = { onLayoverDetails(ref) }, tid = "results.layover_details_label") {
                                Text(stringResource(R.string.results_layover_details_view), style = TravelTheme.typography.labelMedium)
                            }
                        }
                    }
                    if (long) {
                        TpTextButton(onClick = { onLayover(lv) }, tid = "results.results_layover_make_most") {
                            Text(stringResource(R.string.results_layover_make_most), style = TravelTheme.typography.labelMedium)
                        }
                    }
                }
            }
        }
    }
}

/** "6" / "6.5" like the web's raw number. */
internal fun formatHours(hours: Double): String = if (hours % 1.0 == 0.0) hours.toLong().toString() else hours.toString()

/**
 * A [io.github.rupakc.travelplanner.feature.results.LayoverRef] for the Layover Details request, or null when the
 * layover has no airport code (the endpoint keys on `airport_code`, so without one there is nothing to look up).
 * [legKey] is direction + route so the same airport on two legs dedupes as two My Plan entries.
 */
internal fun layoverRefOf(
    lv: io.github.rupakc.travelplanner.core.model.section.FlightLayover,
    leg: FlightLeg,
    outbound: Boolean,
): io.github.rupakc.travelplanner.feature.results.LayoverRef? {
    val code = lv.airport?.trim()?.takeIf { it.isNotEmpty() } ?: return null
    return io.github.rupakc.travelplanner.feature.results.LayoverRef(
        airportCode = code,
        city = lv.city,
        durationHours = lv.durationHours,
        airline = leg.airline,
        legKey = "${if (outbound) "out" else "ret"}|${leg.origin.orEmpty()}-${leg.destination.orEmpty()}",
    )
}
