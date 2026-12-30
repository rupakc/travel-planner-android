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
import io.github.rupakc.travelplanner.core.model.section.SectionId
import io.github.rupakc.travelplanner.core.model.section.TransportData
import io.github.rupakc.travelplanner.core.model.section.TransportJourneyOption
import io.github.rupakc.travelplanner.core.model.section.TransportLeg
import io.github.rupakc.travelplanner.core.model.section.TransportPrice
import io.github.rupakc.travelplanner.feature.results.R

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
 * nearest-station hints, then the section notes. Read-only in this phase — adding an option to My Plan arrives with
 * the transport plan item.
 */
@Composable
internal fun TransportJourneyBody(data: TransportData, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(TravelTheme.spacing.lg)) {
        data.legs.forEach { leg -> TransportLegBlock(leg) }
        data.notes?.takeIf { it.isNotBlank() }?.let {
            Text(it, style = TravelTheme.typography.bodySmall, fontStyle = FontStyle.Italic, color = TravelTheme.colors.onSurfaceVariant)
        }
    }
}

@Composable
private fun TransportLegBlock(leg: TransportLeg) {
    Column(verticalArrangement = Arrangement.spacedBy(TravelTheme.spacing.sm)) {
        val from = leg.from?.takeIf { it.isNotBlank() }
        val to = leg.to?.takeIf { it.isNotBlank() }
        if (from != null || to != null) SubHeading(listOfNotNull(from, to).joinToString(" → "))
        leg.options.forEach { TransportOptionCard(it) }
        NearestStations(leg)
    }
}

@Composable
private fun TransportOptionCard(option: TransportJourneyOption) {
    val accent = TravelTheme.sectionAccents[SectionId.TRANSPORT]
    TpCard(Modifier.fillMaxWidth(), accent = accent.bar) {
        Column(verticalArrangement = Arrangement.spacedBy(TravelTheme.spacing.xs)) {
            Row(horizontalArrangement = Arrangement.spacedBy(TravelTheme.spacing.sm), verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier.size(TravelTheme.spacing.xxl).background(accent.tint, TravelShape.ItemCard),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(transportModeTag(option.mode), style = TravelTheme.typography.labelSmall, color = accent.text)
                }
                Column(Modifier.weight(1f)) {
                    Text(
                        option.summary?.takeIf { it.isNotBlank() } ?: option.mode.orEmpty(),
                        style = TravelTheme.typography.titleSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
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
