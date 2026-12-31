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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.style.TextOverflow
import io.github.rupakc.travelplanner.core.designsystem.component.TpCard
import io.github.rupakc.travelplanner.core.designsystem.theme.TravelShape
import io.github.rupakc.travelplanner.core.designsystem.theme.TravelTheme
import io.github.rupakc.travelplanner.core.domain.live.googleMapsDirectionsUrl
import io.github.rupakc.travelplanner.core.domain.live.googleSearchUrl
import io.github.rupakc.travelplanner.core.domain.live.safeWebUri
import io.github.rupakc.travelplanner.core.model.plan.PlanItem
import io.github.rupakc.travelplanner.core.model.plan.TransportPick
import io.github.rupakc.travelplanner.core.model.section.SectionId
import io.github.rupakc.travelplanner.core.model.section.TransportData
import io.github.rupakc.travelplanner.core.model.section.TransportJourneyOption
import io.github.rupakc.travelplanner.core.model.section.TransportLeg
import io.github.rupakc.travelplanner.core.model.section.TransportPrice
import io.github.rupakc.travelplanner.core.ui.AddToPlanButton
import io.github.rupakc.travelplanner.core.ui.rememberLinkOpener
import io.github.rupakc.travelplanner.feature.results.R
import io.github.rupakc.travelplanner.feature.results.sections.SectionActions
import io.github.rupakc.travelplanner.feature.results.sections.ViewDetailsButton
import io.github.rupakc.travelplanner.feature.results.sections.detailFacts
import io.github.rupakc.travelplanner.feature.results.ui.DetailContent
import io.github.rupakc.travelplanner.feature.results.ui.DetailLink
import io.github.rupakc.travelplanner.feature.results.ui.DetailRow
import io.github.rupakc.travelplanner.feature.results.ui.ItemDetailSheet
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
        data.legs.forEach { leg -> TransportLegBlock(leg, data.notes, actions) }
        data.notes?.takeIf { it.isNotBlank() }?.let {
            Text(it, style = TravelTheme.typography.bodySmall, fontStyle = FontStyle.Italic, color = TravelTheme.colors.onSurfaceVariant)
        }
    }
}

@Composable
private fun TransportLegBlock(leg: TransportLeg, notes: String?, actions: SectionActions) {
    Column(verticalArrangement = Arrangement.spacedBy(TravelTheme.spacing.sm)) {
        val from = leg.from?.takeIf { it.isNotBlank() }
        val to = leg.to?.takeIf { it.isNotBlank() }
        if (from != null || to != null) SubHeading(listOfNotNull(from, to).joinToString(" → "))
        leg.options.forEach { TransportOptionCard(it, leg, notes, actions) }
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
private fun TransportOptionCard(option: TransportJourneyOption, leg: TransportLeg, notes: String?, actions: SectionActions) {
    val accent = TravelTheme.sectionAccents[SectionId.TRANSPORT]
    val planItem = PlanItem.JourneyItem(journeyPick(option, leg))
    val title = option.summary?.takeIf { it.isNotBlank() } ?: option.mode.orEmpty()
    val selected = actions.isSelected(planItem)
    var detail by remember { mutableStateOf<DetailContent?>(null) }
    val detailContent = journeyDetail(option, leg, notes)
    val mapsUrl = transportMapsUrl(option, leg)
    val openLink = rememberLinkOpener()
    TpCard(Modifier.fillMaxWidth(), selected = selected, accent = accent.bar) {
        Column(verticalArrangement = Arrangement.spacedBy(TravelTheme.spacing.xs)) {
            Row(horizontalArrangement = Arrangement.spacedBy(TravelTheme.spacing.sm), verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier.size(TravelTheme.spacing.xxl).background(accent.tint, TravelShape.ItemCard),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(transportModeTag(option.mode), style = TravelTheme.typography.labelSmall, color = accent.text)
                }
                Text(title, style = TravelTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            }
            TransportPills(option)
            option.operators.filter { it.isNotBlank() }.takeIf { it.isNotEmpty() }?.let {
                Text(
                    it.joinToString(" · "),
                    style = TravelTheme.typography.labelSmall,
                    color = TravelTheme.colors.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            // Every card carries a Google Maps directions link for the proposed route (navigation help, not a source).
            mapsUrl?.let { url -> MapsLink(url, openLink) }
            LinkAndAddRow(
                link = { ViewDetailsButton(title, "transport_details", onClick = { detail = detailContent }) },
                add = { AddToPlanButton(selected, title, { actions.onToggle(planItem) }) },
            )
        }
    }
    detail?.let {
        ItemDetailSheet(content = it, isSelected = selected, onAddToPlan = { actions.onToggle(planItem) }, onDismiss = { detail = null })
    }
}

/** The card's "Open in Maps" link — a Google Maps directions deep link for the route, opened in a Custom Tab. */
@Composable
private fun MapsLink(url: String, onOpen: (String) -> Unit) {
    LinkButton(stringResource(R.string.howto_open_in_maps), url, onOpen = onOpen, modifier = Modifier.testTag("transport_maps_link"))
}

/** The card's badge row: duration, transfers (Direct / N transfers), the labelled price, and carbon — each shown only when present. */
@Composable
private fun TransportPills(option: TransportJourneyOption) {
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(TravelTheme.spacing.sm),
        verticalArrangement = Arrangement.spacedBy(TravelTheme.spacing.xs),
    ) {
        option.duration?.takeIf { it.isNotBlank() }?.let { InfoPill(it, tone = Tone.Neutral) }
        option.transfers?.let {
            if (it == 0) {
                InfoPill(stringResource(R.string.howto_direct), tone = Tone.Success)
            } else {
                InfoPill("$it ${stringResource(R.string.howto_transfers)}", tone = Tone.Neutral)
            }
        }
        PriceChip(option.price)
        option.carbonKg?.let { InfoPill("≈ ${it.cleaned()} ${stringResource(R.string.howto_carbon_unit)}", tone = Tone.Neutral) }
    }
}

/**
 * The comprehensive View-Details content for a journey option, rendered by the shared [ItemDetailSheet]: route facts
 * (mode, duration, transfers, price, carbon), the step-by-step route (segments), operators as chips, nearest stations,
 * section caveats ([notes]), a source link to the actual route and a Google Maps directions link. Every value is
 * feature-detected; [detailFacts] and the self-suppressing rows mean a sparse option still shows only what it has.
 */
@Composable
internal fun journeyDetail(option: TransportJourneyOption, leg: TransportLeg, notes: String?): DetailContent {
    val route = listOfNotNull(leg.from?.takeIf { it.isNotBlank() }, leg.to?.takeIf { it.isNotBlank() }).joinToString(" → ")
    val realUrl = safeWebUri(option.bookingUrl)
    val modeNames =
        mapOf(
            "train" to stringResource(R.string.howto_mode_train),
            "bus" to stringResource(R.string.howto_mode_bus),
            "car" to stringResource(R.string.howto_mode_car),
            "mixed" to stringResource(R.string.howto_mode_mixed),
        )
    // Title mirrors web: the summary, else the mode name (never the route), so the route subtitle never duplicates it.
    val title = option.summary?.takeIf { it.isNotBlank() } ?: option.mode?.let { modeNames[it] ?: it } ?: route
    val mapsUrl = transportMapsUrl(option, leg)
    return DetailContent(
        title = title,
        subtitle = route.takeIf { it.isNotBlank() && it != title },
        accent = TravelTheme.sectionAccents[SectionId.TRANSPORT].bar,
        rows =
            listOf(
                detailFacts(
                    listOf(
                        stringResource(R.string.howto_f_mode) to modeLabel(option.mode),
                        stringResource(R.string.howto_f_duration) to option.duration?.takeIf { it.isNotBlank() },
                        stringResource(R.string.howto_f_transfers) to transfersLabel(option.transfers),
                        stringResource(R.string.detail_f_price) to priceLabel(option.price),
                        stringResource(R.string.howto_f_carbon) to option.carbonKg?.let { "≈ ${it.cleaned()} ${stringResource(R.string.howto_carbon_unit)}" },
                    ),
                ),
                // The step-by-step route — one "ModeLabel · from → to · operator · duration" line per segment.
                // Empty for a single-mode direct leg → BulletsRow self-suppresses.
                DetailRow.Bullets(stringResource(R.string.howto_t_route), segmentLines(option, modeNames)),
                DetailRow.Chips(stringResource(R.string.howto_t_operators), option.operators.filter { it.isNotBlank() }),
                // Nearest stations — one "Mode: from → to" line per relevant mode, filtered to the option's own mode
                // (a `mixed` route spans every mode; a concrete mode with no matching access point shows none). Mirrors
                // the web build exactly. Empty → BulletsRow self-suppresses.
                DetailRow.Bullets(stringResource(R.string.howto_t_stations), stationLines(leg, option.mode, modeNames)),
                // Section-level honest caveats (seasonal service, book ahead, …). ParagraphRow self-suppresses when blank.
                DetailRow.Paragraph(stringResource(R.string.howto_t_notes), notes.orEmpty()),
            ),
        bookingUrl = transportRouteUrl(option, leg),
        bookingLabel = if (realUrl != null) stringResource(R.string.howto_view_route) else stringResource(R.string.howto_find_online),
        // A Google Maps directions deep link for the route, alongside the source link. The footer renders a
        // DetailLink as "Open {providerName}" (BookingLinkButton), so the label is the bare provider ("Google Maps")
        // → "Open Google Maps", matching the app's other footer links; the card's own link reads "Open in Maps".
        bookingLinks = listOfNotNull(mapsUrl?.let { DetailLink(stringResource(R.string.howto_maps_provider), it) }),
    )
}

/** A localized name for a known mode; an unknown mode is shown as-is; null when absent. */
@Composable
private fun modeLabel(mode: String?): String? =
    when (mode) {
        "train" -> stringResource(R.string.howto_mode_train)
        "bus" -> stringResource(R.string.howto_mode_bus)
        "car" -> stringResource(R.string.howto_mode_car)
        "mixed" -> stringResource(R.string.howto_mode_mixed)
        else -> mode?.takeIf { it.isNotBlank() }
    }

/** "Direct" for zero transfers, else "N transfers"; null when the count is absent. */
@Composable
private fun transfersLabel(transfers: Int?): String? =
    transfers?.let { if (it == 0) stringResource(R.string.howto_direct) else "$it ${stringResource(R.string.howto_transfers)}" }

/**
 * The money-honest price line: figure (only with a currency — never an assumed USD), the Live/Estimated basis, and
 * the per-person/per-group scope. Null only when there is no price at all.
 */
@Composable
private fun priceLabel(price: TransportPrice?): String? {
    if (price == null) return null
    val amount = price.amount?.let { a -> price.currency?.takeIf { it.isNotBlank() }?.let { "$it ${a.cleaned()}" } }
    val live = price.basis == "live"
    val figure = amount?.let { if (live) it else "≈ $it" }
    val basis = if (live) stringResource(R.string.howto_live) else stringResource(R.string.howto_estimated)
    // The per-scope is meaningful only beside an actual figure (matches web: no figure → label only, no scope).
    val per =
        figure?.let {
            when (price.per) {
                "person" -> stringResource(R.string.howto_per_person)
                "party" -> stringResource(R.string.howto_per_party)
                else -> null
            }
        }
    return listOfNotNull(figure, basis, per).joinToString(" · ")
}

/**
 * One readable nearest-station line per relevant mode — "ModeLabel: from → to" (or whichever endpoint is known). Prefers
 * the option's own [mode]; a `mixed` route legitimately spans several so it shows every mode; a concrete mode with no
 * matching access points shows none (rather than another mode's stations). Mirrors the web build. Pure — mode names
 * ([modeNames]) are resolved by the caller.
 */
private fun stationLines(leg: TransportLeg, mode: String?, modeNames: Map<String, String>): List<String> {
    val ap = leg.accessPoints
    val modes =
        when {
            mode != null && ap.containsKey(mode) -> listOf(mode)
            mode == "mixed" -> ap.keys.toList()
            else -> emptyList()
        }
    return modes.mapNotNull { m ->
        val ends = ap[m] ?: return@mapNotNull null
        val from = ends.from.firstOrNull()?.name?.takeIf { it.isNotBlank() }
        val to = ends.to.firstOrNull()?.name?.takeIf { it.isNotBlank() }
        val label = modeNames[m] ?: m
        when {
            from != null && to != null -> "$label: $from → $to"
            from != null -> "$label: $from"
            to != null -> "$label: $to"
            else -> null
        }
    }
}

/**
 * The source link for a journey option: the real [TransportJourneyOption.bookingUrl] when it is an http(s) link, else
 * a clearly-labelled Google search of the route (mode + endpoints) — a search, never a claimed source (mirrors the
 * events "Find online" fallback; honours never-invent-data).
 */
internal fun transportRouteUrl(option: TransportJourneyOption, leg: TransportLeg): String {
    safeWebUri(option.bookingUrl)?.let { return it }
    val terms =
        listOfNotNull(
            option.mode?.trim()?.takeIf { it.isNotEmpty() },
            leg.from?.trim()?.takeIf { it.isNotEmpty() }?.let { "from $it" },
            leg.to?.trim()?.takeIf { it.isNotEmpty() }?.let { "to $it" },
        )
    return googleSearchUrl(terms.joinToString(" ").ifEmpty { "transport route" })
}

/**
 * The step-by-step route: one "ModeLabel · from → to · operator · duration" line per segment, blank parts dropped. A
 * segment that carries no place and no mode is skipped. Pure — mode names ([modeNames]) are resolved by the caller;
 * an unknown segment mode (e.g. `ferry`) is shown verbatim. Empty when the option has no segments (a direct single-mode
 * leg), so the "Route" bullet list self-suppresses.
 */
internal fun segmentLines(option: TransportJourneyOption, modeNames: Map<String, String>): List<String> =
    option.segments.mapNotNull { seg ->
        val from = seg.from?.trim()?.takeIf { it.isNotEmpty() }
        val to = seg.to?.trim()?.takeIf { it.isNotEmpty() }
        val hop =
            when {
                from != null && to != null -> "$from → $to"
                from != null -> from
                to != null -> to
                else -> null
            }
        val modeName = seg.mode?.trim()?.takeIf { it.isNotEmpty() }?.let { modeNames[it] ?: it }
        if (hop == null && modeName == null) {
            null
        } else {
            listOfNotNull(
                modeName,
                hop,
                seg.operator?.trim()?.takeIf { it.isNotEmpty() },
                seg.duration?.trim()?.takeIf { it.isNotEmpty() },
            ).joinToString(" · ").takeIf { it.isNotBlank() }
        }
    }

/**
 * A Google Maps directions deep link for the leg's proposed route, or null when the endpoints are unknown. Origin and
 * destination fall back to the first/last segment when the leg omits them; intermediate segment boundaries become
 * waypoints so the drawn route follows the model's own plan. Navigation help for the proposed route, never a data
 * source (honours never-invent-data — nothing is sent that the option didn't already contain).
 */
internal fun transportMapsUrl(option: TransportJourneyOption, leg: TransportLeg): String? {
    val origin = leg.from?.trim()?.takeIf { it.isNotEmpty() } ?: option.segments.firstOrNull()?.from
    val destination = leg.to?.trim()?.takeIf { it.isNotEmpty() } ?: option.segments.lastOrNull()?.to
    val waypoints = option.segments.dropLast(1).mapNotNull { it.to }
    return googleMapsDirectionsUrl(origin, destination, option.mode, waypoints)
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
