package io.github.rupakc.travelplanner.feature.results.sections.info

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import io.github.rupakc.travelplanner.core.designsystem.component.EmptyState
import io.github.rupakc.travelplanner.core.designsystem.component.TpCard
import io.github.rupakc.travelplanner.core.designsystem.component.TpChip
import io.github.rupakc.travelplanner.core.designsystem.theme.TravelShape
import io.github.rupakc.travelplanner.core.designsystem.theme.TravelTheme
import io.github.rupakc.travelplanner.core.model.plan.PlanItem
import io.github.rupakc.travelplanner.core.model.section.NetworkQuality
import io.github.rupakc.travelplanner.core.model.section.PortableWifi
import io.github.rupakc.travelplanner.core.model.section.PortableWifiItem
import io.github.rupakc.travelplanner.core.model.section.SectionId
import io.github.rupakc.travelplanner.core.model.section.SimData
import io.github.rupakc.travelplanner.core.model.section.SimPlan
import io.github.rupakc.travelplanner.core.model.section.SimSource
import io.github.rupakc.travelplanner.core.model.section.Starlink
import io.github.rupakc.travelplanner.core.model.section.Tip
import io.github.rupakc.travelplanner.core.model.section.TipsData
import io.github.rupakc.travelplanner.core.model.section.TransportOption
import io.github.rupakc.travelplanner.core.model.settings.ThemeMode
import io.github.rupakc.travelplanner.core.ui.AddToPlanButton
import io.github.rupakc.travelplanner.core.ui.PriceText
import io.github.rupakc.travelplanner.feature.results.R

// ---- SIM ----------------------------------------------------------------------------------

/** Coverage chip tone (web: excellent green, good blue, moderate yellow, other red). */
internal fun coverageTone(rating: String?): Tone =
    when (rating) {
        "excellent" -> Tone.Success
        "good" -> Tone.Info
        "moderate" -> Tone.Warning
        else -> Tone.Danger
    }

@Composable
internal fun SimBody(
    data: SimData,
    isSelected: (PlanItem) -> Boolean,
    onToggle: (PlanItem) -> Unit,
    onOpenLink: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val wifi = data.portableWifi?.takeIf { it.hasContent }
    val starlink = data.starlink?.takeIf { it.hasContent }
    // SIM v2: the section is empty only when there are no plans AND no connectivity extras.
    if (data.plans.isEmpty() && wifi == null && starlink == null) {
        EmptyState(stringResource(R.string.sim_empty), modifier)
        return
    }
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(TravelTheme.spacing.lg)) {
        if (data.plans.isNotEmpty()) {
            AdaptiveGrid(data.plans) { plan, cell ->
                val item = PlanItem.SimItem(plan)
                SimCard(plan, isSelected(item), { onToggle(item) }, onOpenLink, cell)
            }
        }
        wifi?.let { PortableWifiBlock(it, isSelected, onToggle, onOpenLink) }
        starlink?.let { StarlinkBlock(it, isSelected, onToggle, onOpenLink) }
    }
}

// ---- SIM v2: portable WiFi / pocket routers --------------------------------------------------

/** rental / purchase label + tone; text always carries the meaning (colour is never the only signal). */
internal enum class WifiType(val tone: Tone, val label: Int) {
    RENTAL(Tone.Info, R.string.sim_wifi_rental),
    PURCHASE(Tone.Violet, R.string.sim_wifi_purchase),
    ;

    companion object {
        fun of(type: String?): WifiType? =
            when (type?.trim()?.lowercase()) {
                "rental" -> RENTAL
                "purchase" -> PURCHASE
                else -> null
            }
    }
}

@Composable
private fun PortableWifiBlock(
    wifi: PortableWifi,
    isSelected: (PlanItem) -> Boolean,
    onToggle: (PlanItem) -> Unit,
    onOpenLink: (String) -> Unit,
) {
    Column(Modifier.testTag("sim_portable_wifi"), verticalArrangement = Arrangement.spacedBy(TravelTheme.spacing.sm)) {
        SubHeading(stringResource(R.string.sim_portable_wifi_title))
        if (wifi.items.isNotEmpty()) {
            AdaptiveGrid(wifi.items) { item, cell -> PortableWifiCard(item, isSelected, onToggle, onOpenLink, cell) }
        }
        wifi.notes?.takeIf { it.isNotBlank() }?.let { Callout(it, tone = Tone.Info) }
    }
}

/**
 * SIM v2.1 mapping: a portable-WiFi option becomes a `getting_around` [TransportOption] so it can be added to My
 * Plan through the EXISTING selection path (byte-identical wire schema; no new selection kind, `selections.sim`
 * untouched). `raw` stays [EmptyJsonObject], so only the typed fields set here serialize.
 */
private fun PortableWifiItem.toTransportOption(): TransportOption =
    TransportOption(name = name, type = "pocket_wifi", scope = "portable_wifi", priceInfo = priceInfo, tips = tips, bookingUrl = bookingUrl)

@Composable
private fun PortableWifiCard(
    item: PortableWifiItem,
    isSelected: (PlanItem) -> Boolean,
    onToggle: (PlanItem) -> Unit,
    onOpenLink: (String) -> Unit,
    modifier: Modifier,
) {
    val accent = TravelTheme.sectionAccents[SectionId.SIM]
    val planItem = PlanItem.TransportItem(item.toTransportOption())
    TpCard(modifier.fillMaxWidth(), selected = isSelected(planItem), accent = accent.bar) {
        Column(verticalArrangement = Arrangement.spacedBy(TravelTheme.spacing.sm)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Top) {
                Text(item.name.orEmpty(), style = TravelTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                item.priceInfo?.takeIf { it.isNotBlank() }?.let { MetaText(it) }
            }
            WifiType.of(item.type)?.let { InfoPill(stringResource(it.label), tone = it.tone) }
            LabeledLine(stringResource(R.string.sim_wifi_where), item.providerLocation.orEmpty().takeIf { it.isNotBlank() })
            LabeledLine(stringResource(R.string.sim_wifi_coverage), item.coverage.orEmpty().takeIf { it.isNotBlank() })
            LabeledLine(stringResource(R.string.sim_wifi_device), item.device.orEmpty().takeIf { it.isNotBlank() })
            item.tips?.takeIf { it.isNotBlank() }?.let {
                Text(it, style = TravelTheme.typography.bodySmall, color = TravelTheme.colors.onSurfaceVariant)
            }
            LocationTags(item.locations)
            SimSourcesRow(item.sources, onOpenLink)
            LinkAndAddRow(
                link = { LinkButton(stringResource(R.string.sim_wifi_book), item.bookingUrl, onOpenLink) },
                add = { AddToPlanButton(isSelected(planItem), item.name.orEmpty(), { onToggle(planItem) }) },
            )
        }
    }
}

/**
 * SIM v2 (sources) — grounded provenance for a connectivity card's claim. Feature-detected: absent or non-http
 * sources render nothing. Each source is a plain tappable link labelled by its publisher (or title, then url).
 */
@Composable
private fun SimSourcesRow(sources: List<SimSource>, onOpenLink: (String) -> Unit) {
    val valid = sources.filter { safeHttpUrl(it.url) != null }
    if (valid.isEmpty()) return
    SubHeading(stringResource(R.string.sim_sources))
    valid.forEach { source ->
        val label =
            source.publisher?.takeIf { it.isNotBlank() }
                ?: source.title?.takeIf { it.isNotBlank() }
                ?: source.url.orEmpty()
        LinkButton(label, source.url, onOpenLink)
    }
}

// ---- SIM v2: Starlink -----------------------------------------------------------------------

/**
 * SIM v2.1 mapping: Starlink becomes a `getting_around` [TransportOption] (existing selection path; byte-identical
 * wire schema). Only ever built when [Starlink.available] is `true` — adding an unavailable/unknown service to a
 * plan would be dishonest. The plan name is the stable English product name (NOT the localized title) so a plan
 * round-trips byte-identically with the web; [service] qualifies it when present.
 */
private fun Starlink.toTransportOption(): TransportOption =
    TransportOption(
        name = "Starlink Satellite Internet" + (service?.trim()?.takeIf { it.isNotBlank() }?.let { " ($it)" } ?: ""),
        type = "satellite_internet",
        scope = "starlink",
        tips = notes,
    )

@Composable
private fun StarlinkBlock(
    sl: Starlink,
    isSelected: (PlanItem) -> Boolean,
    onToggle: (PlanItem) -> Unit,
    onOpenLink: (String) -> Unit,
) {
    // Honest availability status: true / false / null (null = coverage could not be determined).
    val (statusLabel, statusTone) =
        when (sl.available) {
            true -> R.string.sim_starlink_available to Tone.Success
            false -> R.string.sim_starlink_unavailable to Tone.Neutral
            null -> R.string.sim_starlink_unknown to Tone.Warning
        }
    val accent = TravelTheme.sectionAccents[SectionId.SIM]
    // +Add only when Starlink is genuinely available (never for a false/unknown coverage claim).
    val option = sl.takeIf { it.available == true }?.toTransportOption()
    val planItem = option?.let { PlanItem.TransportItem(it) }
    Column(Modifier.testTag("sim_starlink"), verticalArrangement = Arrangement.spacedBy(TravelTheme.spacing.sm)) {
        SubHeading(stringResource(R.string.sim_starlink_title))
        TpCard(Modifier.fillMaxWidth(), selected = planItem?.let { isSelected(it) } == true, accent = accent.bar) {
            Column(verticalArrangement = Arrangement.spacedBy(TravelTheme.spacing.sm)) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(TravelTheme.spacing.sm),
                    verticalArrangement = Arrangement.spacedBy(TravelTheme.spacing.xs),
                    itemVerticalAlignment = Alignment.CenterVertically,
                ) {
                    InfoPill(stringResource(statusLabel), tone = statusTone)
                    sl.asOf?.takeIf { it.isNotBlank() }?.let { MetaText(stringResource(R.string.sim_starlink_as_of, it)) }
                }
                LabeledLine(stringResource(R.string.sim_starlink_service), sl.service.orEmpty().takeIf { it.isNotBlank() })
                LocationTags(sl.locations)
                sl.notes?.takeIf { it.isNotBlank() }?.let {
                    Text(it, style = TravelTheme.typography.bodySmall, color = TravelTheme.colors.onSurfaceVariant)
                }
                SimSourcesRow(sl.sources, onOpenLink)
                if (option != null && planItem != null) {
                    LinkAndAddRow(
                        link = {},
                        add = { AddToPlanButton(isSelected(planItem), option.name.orEmpty(), { onToggle(planItem) }) },
                    )
                }
            }
        }
    }
}

/**
 * Informational place chips (where an option applies) — NOT trust/verification badges. Reuses the
 * [CityChip] place look; chips wrap onto as many rows as needed and never scroll off-screen.
 */
@Composable
private fun LocationTags(locations: List<String>, modifier: Modifier = Modifier) {
    val tags = locations.map { it.trim() }.filter { it.isNotEmpty() }
    if (tags.isEmpty()) return
    FlowRow(
        modifier.testTag("sim_location_tags"),
        horizontalArrangement = Arrangement.spacedBy(TravelTheme.spacing.sm),
        verticalArrangement = Arrangement.spacedBy(TravelTheme.spacing.xs),
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        tags.forEach { CityChip(it) }
    }
}

@Composable
private fun SimCard(plan: SimPlan, selected: Boolean, onToggle: () -> Unit, onOpenLink: (String) -> Unit, modifier: Modifier) {
    val accent = TravelTheme.sectionAccents[SectionId.SIM]
    TpCard(modifier.fillMaxWidth(), selected = selected, accent = accent.bar) {
        Column(verticalArrangement = Arrangement.spacedBy(TravelTheme.spacing.sm)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Top) {
                Text(plan.provider.orEmpty(), style = TravelTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                PriceText(plan.priceUsd, style = TravelTheme.typography.titleMedium, hideWhenUnknown = true)
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(TravelTheme.spacing.sm), itemVerticalAlignment = Alignment.CenterVertically) {
                plan.planName?.let { MetaText(it) }
                CityChip(cityOf(plan.raw))
            }
            MetaText(plan.dataGb?.takeIf { it.isNotBlank() }?.let { stringResource(R.string.sim_data, it) } ?: stringResource(R.string.sim_unlimited))
            plan.validityDays?.takeIf { it > 0 }?.let { MetaText(pluralStringResource(R.plurals.sim_validity, it, it)) }
            plan.networkQuality?.let { NetworkLine(it) }
            LinkAndAddRow(
                link = { LinkButton(stringResource(R.string.sim_get_plan), plan.url, onOpenLink) },
                add = { AddToPlanButton(selected, listOfNotNull(plan.provider, plan.planName).joinToString(" "), onToggle) },
            )
        }
    }
}

@Composable
private fun NetworkLine(quality: NetworkQuality) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(TravelTheme.spacing.sm), itemVerticalAlignment = Alignment.CenterVertically) {
        quality.speed?.takeIf { it.isNotBlank() }?.let { MetaText(it) }
        quality.coverageRating?.takeIf { it.isNotBlank() }?.let { InfoPill(it, tone = coverageTone(it)) }
    }
    quality.coverageDescription?.takeIf { it.isNotBlank() }?.let {
        Text(it, style = TravelTheme.typography.bodySmall, color = TravelTheme.colors.onSurfaceVariant)
    }
}

// ---- Tips ---------------------------------------------------------------------------------

/** Web `sc` map: danger / warning / info (anything else reads as info). */
internal enum class TipSeverity(val tone: Tone, val icon: ImageVector, val label: Int) {
    DANGER(Tone.Danger, Icons.Filled.Warning, R.string.tips_severity_danger),
    WARNING(Tone.Warning, Icons.Filled.Warning, R.string.tips_severity_warning),
    INFO(Tone.Info, Icons.Filled.Info, R.string.tips_severity_info),
    ;

    companion object {
        fun of(severity: String?): TipSeverity =
            when (severity) {
                "danger" -> DANGER
                "warning" -> WARNING
                else -> INFO
            }
    }
}

@Composable
internal fun TipsBody(
    data: TipsData,
    isSelected: (PlanItem) -> Boolean,
    onToggle: (PlanItem) -> Unit,
    onOpenLink: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (data.tips.isEmpty()) {
        EmptyState(stringResource(R.string.tips_empty), modifier)
        return
    }
    // Multi-select category filter (web/Flights/Hotels parity): the user may pick any number of
    // categories; any selected category's tips show, and none selected shows all. Tips are already
    // loaded, so the filtering is client-side. A single category shows its tips without a filter row.
    val other = stringResource(R.string.tips_other)
    val grouped =
        remember(data.tips, other) {
            val cats = LinkedHashMap<String, MutableList<Tip>>()
            data.tips.forEach { tip ->
                val cat = tip.category?.trim()?.takeUnless { it.isEmpty() } ?: other
                cats.getOrPut(cat) { mutableListOf() }.add(tip)
            }
            cats
        }
    val categories = grouped.keys.toList()
    var selected by rememberSaveable { mutableStateOf(emptyList<String>()) }
    val active = selected.filter { it in grouped }
    val shown =
        remember(grouped, active) {
            if (active.isEmpty()) grouped.values.flatten() else categories.filter { it in active }.flatMap { grouped[it].orEmpty() }
        }
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(TravelTheme.spacing.sm)) {
        if (categories.size > 1) {
            TipCategoryFilter(
                categories = categories,
                counts = grouped,
                active = active,
                onToggle = { cat -> selected = if (cat in active) active - cat else active + cat },
                onClear = { selected = emptyList() },
            )
        }
        shown.forEach { tip ->
            val item = PlanItem.TipItem(tip)
            TipRow(tip, isSelected(item), { onToggle(item) }, onOpenLink)
        }
    }
}

/**
 * Multi-select category chips (web/Flights/Hotels filter parity). The "All" chip is selected when
 * nothing is picked and clears the selection; each category chip toggles its own membership and
 * shows its tip count. Chips wrap onto as many rows as needed so they never scroll off-screen.
 */
@Composable
private fun TipCategoryFilter(
    categories: List<String>,
    counts: Map<String, List<Tip>>,
    active: List<String>,
    onToggle: (String) -> Unit,
    onClear: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(TravelTheme.spacing.xs)) {
        Text(stringResource(R.string.tips_filter_label), style = TravelTheme.typography.titleSmall)
        FlowRow(
            Modifier.fillMaxWidth().testTag("tips_category_filter"),
            horizontalArrangement = Arrangement.spacedBy(TravelTheme.spacing.sm),
            verticalArrangement = Arrangement.spacedBy(TravelTheme.spacing.xs),
        ) {
            TpChip(
                label = stringResource(R.string.tips_filter_all),
                selected = active.isEmpty(),
                onClick = onClear,
                tid = "results.tips_filter_all",
            )
            categories.forEach { cat ->
                TpChip(
                    label = "$cat (${counts[cat]?.size ?: 0})",
                    selected = cat in active,
                    onClick = { onToggle(cat) },
                    tid = "results.tips_filter_category",
                )
            }
        }
    }
}

@Composable
private fun TipRow(tip: Tip, selected: Boolean, onToggle: () -> Unit, onOpenLink: (String) -> Unit) {
    val severity = TipSeverity.of(tip.severity)
    val colors = toneColors(severity.tone)
    val border = if (selected) TravelTheme.sectionAccents[SectionId.TIPS].bar else colors.content.copy(alpha = BORDER_ALPHA)
    Surface(
        shape = TravelShape.ItemCard,
        color = colors.container,
        border = BorderStroke(if (selected) InfoDimens.Border * 2 else InfoDimens.Border, border),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(Modifier.padding(TravelTheme.spacing.md), horizontalArrangement = Arrangement.spacedBy(TravelTheme.spacing.md)) {
            Icon(severity.icon, contentDescription = null, tint = colors.content, modifier = Modifier.size(InfoDimens.SmallIcon))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(TravelTheme.spacing.xs)) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(TravelTheme.spacing.sm),
                    verticalArrangement = Arrangement.spacedBy(TravelTheme.spacing.xs),
                    itemVerticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(tip.title.orEmpty(), style = TravelTheme.typography.titleSmall)
                    InfoPill(stringResource(severity.label), tone = severity.tone)
                    CityChip(cityOf(tip.raw))
                }
                tip.body?.let { Text(it, style = TravelTheme.typography.bodyMedium, color = colors.content) }
                LinkAndAddRow(
                    link = { LinkButton(stringResource(R.string.info_source), tip.sourceUrl, onOpenLink) },
                    add = { AddToPlanButton(selected, tip.title.orEmpty(), onToggle) },
                    addAtEnd = false,
                )
            }
        }
    }
}

private const val BORDER_ALPHA = 0.3f

private val previewSim =
    SimData(
        plans =
            listOf(
                SimPlan(
                    provider = "Vodafone PT",
                    planName = "Tourist 15GB",
                    dataGb = "15",
                    validityDays = 15,
                    priceUsd = 20.0,
                    url = "https://example.org/sim",
                ),
                SimPlan(
                    provider = "Airalo",
                    planName = "Portugal eSIM",
                    validityDays = 7,
                    priceUsd = 9.5,
                    networkQuality = NetworkQuality("4G/5G", "excellent"),
                ),
            ),
        portableWifi =
            PortableWifi(
                available = true,
                items =
                    listOf(
                        PortableWifiItem(
                            name = "Vodafone pocket router",
                            type = "rental",
                            providerLocation = "Lisbon airport counters; online pre-order",
                            priceInfo = "≈€6/day",
                            coverage = "nationwide 4G/5G",
                            device = "pocket router, up to 10 devices, ~8h battery",
                            tips = "Reserve online, collect at the airport counter.",
                            locations = listOf("Portugal"),
                            sources = listOf(SimSource(title = "Vodafone travel", url = "https://www.vodafone.pt", publisher = "Vodafone", asOf = "2026")),
                        ),
                    ),
                notes = "Pocket WiFi suits groups; one device covers several phones.",
            ),
        starlink =
            Starlink(
                available = true,
                service = "Roam",
                locations = listOf("Portugal"),
                notes = "Needs a dish + active subscription; best for remote/rural stays. Not a substitute for a local SIM in cities.",
                asOf = "2026",
                sources = listOf(SimSource(title = "Starlink availability map", url = "https://www.starlink.com/map", publisher = "Starlink", asOf = "2026")),
            ),
    )

private val previewTips =
    TipsData(
        tips =
            listOf(
                Tip(title = "Pickpockets on Tram 28", body = "Keep bags zipped and in front.", category = "Safety", severity = "warning"),
                Tip(title = "Tap water is safe", body = "Refill bottles freely.", category = "Health", severity = "info", sourceUrl = "https://example.org"),
            ),
    )

@Preview(name = "SIM and tips – light")
@Composable
private fun SimTipsLightPreview() =
    PreviewSurface(ThemeMode.LIGHT) {
        Column(verticalArrangement = Arrangement.spacedBy(TravelTheme.spacing.lg)) {
            SimBody(previewSim, { it is PlanItem.SimItem && it.plan.provider == "Airalo" }, {}, {})
            TipsBody(previewTips, { false }, {}, {})
        }
    }

@Preview(name = "SIM and tips – dark")
@Composable
private fun SimTipsDarkPreview() =
    PreviewSurface(ThemeMode.DARK) {
        Column(verticalArrangement = Arrangement.spacedBy(TravelTheme.spacing.lg)) {
            SimBody(previewSim, { false }, {}, {})
            TipsBody(previewTips, { true }, {}, {})
        }
    }
