package io.github.rupakc.travelplanner.feature.results.sections.info

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.style.TextOverflow
import io.github.rupakc.travelplanner.core.designsystem.component.TpCard
import io.github.rupakc.travelplanner.core.designsystem.theme.TravelShape
import io.github.rupakc.travelplanner.core.designsystem.theme.TravelTheme
import io.github.rupakc.travelplanner.core.model.plan.PlanItem
import io.github.rupakc.travelplanner.core.model.plan.TransportPick
import io.github.rupakc.travelplanner.core.model.section.SectionId
import io.github.rupakc.travelplanner.core.model.section.TransportData
import io.github.rupakc.travelplanner.core.model.section.TransportJourneyOption
import io.github.rupakc.travelplanner.core.model.section.TransportLeg
import io.github.rupakc.travelplanner.core.model.section.TransportPrice
import io.github.rupakc.travelplanner.core.ui.AddToPlanButton
import io.github.rupakc.travelplanner.feature.results.R
import io.github.rupakc.travelplanner.feature.results.sections.SectionActions
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject

// ---- How to get there ---------------------------------------------------------------------

/** Short mode tag shown in the accent square (Android getting-around uses text tags, not icons). */
internal fun transportModeTag(mode: String?): String =
    when (mode) {
        "train" -> "RAIL"
        "bus" -> "BUS"
        "car" -> "CAR"
        "mixed" -> "MIX"
        else -> "?"
    }

/** A whole number prints without a trailing `.0`; everything else as-is (web shows the raw figure). */
private fun Double.cleaned(): String = if (this % 1.0 == 0.0) toLong().toString() else toString()

/**
 * "How to get there" body (web `TransportSection`): one block per leg (from → to) with its journey option cards,
 * nearest-station hints, then the section notes. Each option carries an Add-to-plan button ([actions]).
 */
@Composable
internal fun TransportJourneyBody(data: TransportData, actions: SectionActions, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(TravelTheme.spacing.lg)) {
        data.legs.forEach { leg -> TransportLegBlock(leg, actions) }
        data.notes?.takeIf { it.isNotBlank() }?.let {
            Text(it, style = TravelTheme.typography.bodySmall, fontStyle = FontStyle.Italic, color = TravelTheme.colors.onSurfaceVariant)
        }
    }
}

@Composable
private fun TransportLegBlock(leg: TransportLeg, actions: SectionActions) {
    Column(verticalArrangement = Arrangement.spacedBy(TravelTheme.spacing.sm)) {
        val from = leg.from?.takeIf { it.isNotBlank() }
        val to = leg.to?.takeIf { it.isNotBlank() }
        if (from != null || to != null) SubHeading(listOfNotNull(from, to).joinToString(" → "))
        leg.options.forEach { TransportOptionCard(it, leg, actions) }
        NearestStations(leg)
    }
}

/**
 * The My Plan item for a journey option: the web stores `{from, to, ...option}`, so the leg endpoints are folded into
 * the option's own raw JSON, keeping every web field (duration, operators, carbon, booking_url, …) for a lossless
 * round-trip. The typed fields carry what the drawer and the money ledger read.
 */
private fun journeyPick(option: TransportJourneyOption, leg: TransportLeg): TransportPick {
    val merged: JsonObject =
        buildJsonObject {
            option.raw.forEach { (k, v) -> put(k, v) }
            leg.from?.takeIf { it.isNotBlank() }?.let { put("from", JsonPrimitive(it)) }
            leg.to?.takeIf { it.isNotBlank() }?.let { put("to", JsonPrimitive(it)) }
        }
    return TransportPick(
        from = leg.from?.takeIf { it.isNotBlank() },
        to = leg.to?.takeIf { it.isNotBlank() },
        mode = option.mode,
        summary = option.summary,
        price = option.price,
        bookingUrl = option.bookingUrl,
    ).withRaw(merged)
}

@Composable
private fun TransportOptionCard(option: TransportJourneyOption, leg: TransportLeg, actions: SectionActions) {
    val accent = TravelTheme.sectionAccents[SectionId.TRANSPORT]
    val planItem = PlanItem.JourneyItem(journeyPick(option, leg))
    val title = option.summary?.takeIf { it.isNotBlank() } ?: option.mode.orEmpty()
    TpCard(Modifier.fillMaxWidth(), selected = actions.isSelected(planItem), accent = accent.bar) {
        Column(verticalArrangement = Arrangement.spacedBy(TravelTheme.spacing.xs)) {
            Row(horizontalArrangement = Arrangement.spacedBy(TravelTheme.spacing.sm), verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier.size(TravelTheme.spacing.xxl).background(accent.tint, TravelShape.ItemCard),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(transportModeTag(option.mode), style = TravelTheme.typography.labelSmall, color = accent.text)
                }
                Column(Modifier.weight(1f)) {
                    Text(title, style = TravelTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    TransportMetaLine(option)
                }
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(TravelTheme.spacing.sm)) {
                PriceChip(option.price)
                option.carbonKg?.let {
                    Text(
                        "≈ ${it.cleaned()} ${stringResource(R.string.howto_carbon_unit)}",
                        style = TravelTheme.typography.labelSmall,
                        color = TravelTheme.colors.onSurfaceVariant,
                    )
                }
            }
            option.operators.filter { it.isNotBlank() }.takeIf { it.isNotEmpty() }?.let {
                Text(
                    it.joinToString(" · "),
                    style = TravelTheme.typography.labelSmall,
                    color = TravelTheme.colors.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                AddToPlanButton(actions.isSelected(planItem), title, { actions.onToggle(planItem) })
            }
        }
    }
}

@Composable
private fun TransportMetaLine(option: TransportJourneyOption) {
    val parts =
        listOfNotNull(
            option.duration?.takeIf { it.isNotBlank() },
            option.transfers?.let { if (it == 0) stringResource(R.string.howto_direct) else "$it ${stringResource(R.string.howto_transfers)}" },
        )
    if (parts.isNotEmpty()) {
        Text(parts.joinToString(" · "), style = TravelTheme.typography.labelSmall, color = TravelTheme.colors.onSurfaceVariant)
    }
}

/** The price pill: green "Live" for a published quote, amber "≈ … Estimated" otherwise (never an unlabelled number). */
@Composable
private fun PriceChip(price: TransportPrice?) {
    if (price == null) return
    // Never invent a currency: show the figure only when the backend sent both amount and currency; otherwise the
    // chip is label-only (Live / Estimated). A missing amount or currency is unknown, not an assumed USD.
    val amount = price.amount?.let { a -> price.currency?.takeIf { it.isNotBlank() }?.let { "$it ${a.cleaned()}" } }
    val live = price.basis == "live"
    val text =
        if (live) {
            listOfNotNull(amount, stringResource(R.string.howto_live)).joinToString(" · ")
        } else {
            listOfNotNull(amount?.let { "≈ $it" }, stringResource(R.string.howto_estimated)).joinToString(" · ")
        }
    InfoPill(text, tone = if (live) Tone.Success else Tone.Warning)
}

@Composable
private fun NearestStations(leg: TransportLeg) {
    val names =
        leg.accessPoints.values.flatMap { ends -> listOf(ends.from, ends.to) }
            .mapNotNull { side -> side.firstOrNull()?.name?.takeIf { it.isNotBlank() } }
            .distinct()
    if (names.isEmpty()) return
    FlowRow(horizontalArrangement = Arrangement.spacedBy(TravelTheme.spacing.md)) {
        names.forEach {
            Text(
                "${stringResource(R.string.howto_nearest_station)}: $it",
                style = TravelTheme.typography.labelSmall,
                color = TravelTheme.colors.onSurfaceVariant,
                modifier = Modifier.padding(top = TravelTheme.spacing.xxs),
            )
        }
    }
}
