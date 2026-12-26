package io.github.rupakc.travelplanner.feature.results.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import io.github.rupakc.travelplanner.core.designsystem.component.LoadingIndicator
import io.github.rupakc.travelplanner.core.designsystem.component.TpButton
import io.github.rupakc.travelplanner.core.designsystem.component.TpButtonVariant
import io.github.rupakc.travelplanner.core.designsystem.component.TpTextButton
import io.github.rupakc.travelplanner.core.designsystem.component.readsWithoutEmoji
import io.github.rupakc.travelplanner.core.designsystem.theme.TravelTheme
import io.github.rupakc.travelplanner.core.model.plan.LayoverPick
import io.github.rupakc.travelplanner.core.model.plan.PlanItem
import io.github.rupakc.travelplanner.core.model.search.LayoverDetails
import io.github.rupakc.travelplanner.core.model.search.LayoverDetailsPlan
import io.github.rupakc.travelplanner.core.model.search.LayoverItem
import io.github.rupakc.travelplanner.core.model.search.LayoverSection
import io.github.rupakc.travelplanner.core.model.search.LayoverSource
import io.github.rupakc.travelplanner.core.model.search.LayoverTransit
import io.github.rupakc.travelplanner.core.ui.AddToPlanButton
import io.github.rupakc.travelplanner.core.ui.BookingLinkButton
import io.github.rupakc.travelplanner.feature.results.LayoverDetailsUi
import io.github.rupakc.travelplanner.feature.results.LayoverRef
import io.github.rupakc.travelplanner.feature.results.LoadStatus
import io.github.rupakc.travelplanner.feature.results.R
import io.github.rupakc.travelplanner.feature.results.sections.SectionActions
import io.github.rupakc.travelplanner.feature.results.sections.formatHours

/** Section keys in the order the modal lists them (unknown keys fall to the end, keeping their incoming order). */
private val SECTION_ORDER =
    listOf("terminal_transfer", "transit", "shopping_dining", "lounges", "amenities", "accessibility", "good_to_know")

/**
 * The "Layover Details" modal (owner's feature, frozen contract v3.1 2026-12-26): airport-specific guidance on
 * transit/entry rules, terminal transfers, dining, lounges, amenities, accessibility and good-to-know facts for one
 * layover, with Close and Add to Plan. In v3.1 the section content is written from the layover agent's own
 * (independently reviewed) knowledge — NO web scrape — so AI-knowledge items render WITHOUT a source link and WITHOUT
 * any "Official"/"Verified" marker, covered by the clearly-shown AI-generated disclaimer. Only the `transit` block
 * (visa-agent + crawler entry rules) stays genuinely sourced and is rendered prominently with its per-rule source
 * links and a small textual "Official" marker — NEVER a trust/verification badge. There is no generic filler copy: a
 * section the backend genuinely returns empty is omitted and never shown. Sources are tappable http/https links via
 * the shared Custom Tab pattern. Add to Plan stores the `plan` object's v1 fields plus the sources and a dedupe key in
 * `selections.layovers` (byte-identical cross-platform).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun LayoverDetailsSheet(
    ui: LayoverDetailsUi,
    actions: SectionActions,
    onRetry: (LayoverRef) -> Unit,
    onDismiss: () -> Unit,
) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = TravelTheme.spacing.gutter)
                .padding(bottom = TravelTheme.spacing.xl)
                .navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(TravelTheme.spacing.md),
        ) {
            LayoverDetailsHeader(ui)
            when (ui.status) {
                LoadStatus.IDLE, LoadStatus.LOADING -> {
                    LoadingIndicator(label = stringResource(R.string.results_layover_details_loading))
                }

                LoadStatus.ERROR -> {
                    Text(
                        ui.error?.message ?: stringResource(R.string.results_layover_details_error),
                        color = TravelTheme.colors.error,
                        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                    )
                    LayoverDetailsFooter(pick = null, actions = actions, onRetry = { onRetry(ui.ref) }, onDismiss = onDismiss)
                }

                LoadStatus.DONE -> {
                    val details = ui.details
                    if (details == null || details.error != null) {
                        Text(
                            details?.error ?: stringResource(R.string.results_layover_details_error),
                            color = TravelTheme.colors.error,
                            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                        )
                        LayoverDetailsFooter(pick = null, actions = actions, onRetry = { onRetry(ui.ref) }, onDismiss = onDismiss)
                    } else {
                        LayoverDetailsBody(details)
                        LayoverDetailsFooter(pick = pickOf(details, ui.ref), actions = actions, onRetry = null, onDismiss = onDismiss)
                    }
                }
            }
        }
    }
}

@Composable
private fun LayoverDetailsHeader(ui: LayoverDetailsUi) {
    val airport = ui.details?.airport
    val place = airport?.city ?: ui.ref.city ?: airport?.code ?: ui.ref.airportCode
    val hours = ui.ref.durationHours?.let(::formatHours)
    val subtitle =
        if (hours != null) {
            stringResource(R.string.results_layover_details_subtitle_hours, hours, place)
        } else {
            place
        }
    Column(verticalArrangement = Arrangement.spacedBy(TravelTheme.spacing.xs)) {
        val title = stringResource(R.string.results_layover_details_title)
        Text(title, style = TravelTheme.typography.titleLarge, modifier = Modifier.semantics { heading() }.readsWithoutEmoji(title))
        Text(subtitle, style = TravelTheme.typography.bodyMedium, color = TravelTheme.colors.onSurfaceVariant)
    }
}

@Composable
private fun LayoverDetailsBody(details: LayoverDetails) {
    val sections = details.sections.filter { it.items.any(LayoverItem::hasContent) }
    val hasContent =
        details.transit.hasContent() || sections.isNotEmpty() || details.sources.isNotEmpty() || details.plan.hasContent()
    Column(
        Modifier.semantics { liveRegion = LiveRegionMode.Polite },
        verticalArrangement = Arrangement.spacedBy(TravelTheme.spacing.md),
    ) {
        if (!hasContent) {
            // Honest, neutral empty state — NEVER a generic-guidance phrase.
            Text(
                stringResource(R.string.results_layover_details_empty),
                style = TravelTheme.typography.bodyMedium,
                color = TravelTheme.colors.onSurfaceVariant,
            )
            return@Column
        }
        // v3: transit/entry rules first (feasibility — can you even leave), then the personalized mini-itinerary,
        // then the airport-specific, sourced sections.
        details.transit?.takeIf { it.hasContent() }?.let { LayoverTransitView(it) }
        details.plan?.takeIf { it.hasContent() }?.let { LayoverPlanView(it) }
        val ordered = sections.sortedBy { s -> SECTION_ORDER.indexOf(s.key).takeIf { it >= 0 } ?: SECTION_ORDER.size }
        ordered.forEach { section -> LayoverSectionView(section, details.sources) }
        if (details.sources.isNotEmpty()) {
            HorizontalDivider(color = TravelTheme.colors.outlineVariant)
            LayoverSources(details.sources)
        }
        // AI-generated disclaimer: covers the whole modal's non-transit content (the AI-knowledge sections and the
        // mini-plan). Transit/entry rules above stay genuinely sourced. Always shown once content is rendered.
        LayoverDetailsDisclaimer()
    }
}

/** The clearly-shown AI-generated disclaimer (v3.1): the airport sections come from AI knowledge and may be wrong. */
@Composable
private fun LayoverDetailsDisclaimer() {
    val text = stringResource(R.string.results_layover_details_disclaimer)
    Text(
        text,
        style = TravelTheme.typography.labelMedium,
        color = TravelTheme.colors.onSurfaceVariant,
        modifier = Modifier.readsWithoutEmoji(text),
    )
}

private fun LayoverItem.hasContent(): Boolean =
    !name.isNullOrBlank() || !location.isNullOrBlank() || !detail.isNullOrBlank() || !hours.isNullOrBlank() || !cost.isNullOrBlank()

/** True when the plan has anything worth rendering (headline, steps or interests echo). */
private fun LayoverDetailsPlan?.hasContent(): Boolean =
    this != null &&
        (
            !headline.isNullOrBlank() ||
                steps.any { !it.title.isNullOrBlank() || !it.detail.isNullOrBlank() } ||
                personalizedFor.any(String::isNotBlank)
        )

/** True when the transit block has a feasibility verdict or at least one rule to show. */
private fun LayoverTransit?.hasContent(): Boolean =
    this != null && (canLeaveAirport != null || rules.any { !it.text.isNullOrBlank() })

/**
 * The visa-agent + crawler transit/entry rules, rendered prominently: feasibility (can you leave the airport), the
 * traveller it is scoped to, and each rule with its source link and a small textual "Official" marker when the source
 * is the authority's own record. NO badge/chip, no generic text.
 */
@Composable
private fun LayoverTransitView(transit: LayoverTransit) {
    Column(verticalArrangement = Arrangement.spacedBy(TravelTheme.spacing.sm)) {
        val title = stringResource(R.string.results_layover_details_transit_title)
        Text(title, style = TravelTheme.typography.titleSmall, modifier = Modifier.semantics { heading() }.readsWithoutEmoji(title))
        transit.nationality?.takeIf(String::isNotBlank)?.let {
            Text(
                stringResource(R.string.results_layover_details_transit_for, it),
                style = TravelTheme.typography.labelMedium,
                color = TravelTheme.colors.onSurfaceVariant,
            )
        }
        when (transit.canLeaveAirport) {
            true -> {
                Text(stringResource(R.string.results_layover_details_can_leave), style = TravelTheme.typography.bodyMedium)
            }

            false -> {
                Text(stringResource(R.string.results_layover_details_stay_airside), style = TravelTheme.typography.bodyMedium)
            }

            null -> {
                Unit
            } // undeterminable — emit nothing (never a generic note)
        }
        transit.rules.filter { !it.text.isNullOrBlank() }.forEach { rule ->
            Column(verticalArrangement = Arrangement.spacedBy(TravelTheme.spacing.xs)) {
                Text("• ${rule.text}", style = TravelTheme.typography.bodyMedium)
                sourceAt(rule.source, transit.sources, transit.sources)?.let { LayoverSourceLink(it) }
            }
        }
    }
}

/**
 * The personalized, duration-aware mini-itinerary: headline, the ordered steps and an echo of the interests that
 * shaped it. Planning/suggestion only — NO badge and no generic filler wording.
 */
@Composable
private fun LayoverPlanView(plan: LayoverDetailsPlan) {
    Column(verticalArrangement = Arrangement.spacedBy(TravelTheme.spacing.sm)) {
        plan.headline?.takeIf(String::isNotBlank)?.let {
            Text(it, style = TravelTheme.typography.titleSmall, modifier = Modifier.semantics { heading() }.readsWithoutEmoji(it))
        }
        val steps = plan.steps.filter { !it.title.isNullOrBlank() || !it.detail.isNullOrBlank() }
        if (steps.isNotEmpty()) {
            val planLabel = stringResource(R.string.results_layover_plan)
            Text(planLabel, style = TravelTheme.typography.titleSmall, modifier = Modifier.readsWithoutEmoji(planLabel))
            steps.forEachIndexed { index, step -> LayoverPlanStepView(index + 1, step.title, step.detail) }
        }
        val interests = plan.personalizedFor.filter(String::isNotBlank)
        if (interests.isNotEmpty()) {
            Text(
                stringResource(R.string.results_layover_details_personalized, interests.joinToString(", ")),
                style = TravelTheme.typography.labelMedium,
                color = TravelTheme.colors.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun LayoverPlanStepView(number: Int, title: String?, detail: String?) {
    Column(verticalArrangement = Arrangement.spacedBy(TravelTheme.spacing.xs)) {
        title?.takeIf(String::isNotBlank)?.let {
            Text("$number. $it", style = TravelTheme.typography.bodyMedium, modifier = Modifier.readsWithoutEmoji("$number. $it"))
        }
        detail?.takeIf(String::isNotBlank)?.let {
            Text(it, style = TravelTheme.typography.bodySmall, color = TravelTheme.colors.onSurfaceVariant)
        }
    }
}

/**
 * One airport-specific section as a titled, interactive (expandable) list of sourced items. Starts expanded so the
 * content is visible; tapping the header collapses/expands it. NEVER a trust/verification badge.
 */
@Composable
private fun LayoverSectionView(section: LayoverSection, responseSources: List<LayoverSource>) {
    val title = section.title?.takeIf(String::isNotBlank)
    val items = section.items.filter(LayoverItem::hasContent)
    if (title == null && items.isEmpty()) return
    var expanded by rememberSaveable(section.key, title) { mutableStateOf(true) }
    Column(verticalArrangement = Arrangement.spacedBy(TravelTheme.spacing.sm)) {
        if (title != null) {
            val stateText =
                stringResource(if (expanded) R.string.results_layover_details_section_expanded else R.string.results_layover_details_section_collapsed)
            TpTextButton(
                onClick = { expanded = !expanded },
                tid = "results.layover_details_section",
                modifier = Modifier.fillMaxWidth().semantics { stateDescription = stateText },
            ) {
                Text(
                    title,
                    style = TravelTheme.typography.titleSmall,
                    color = TravelTheme.colors.onSurface,
                    modifier = Modifier.weight(1f).semantics { heading() }.readsWithoutEmoji(title),
                )
                Icon(
                    if (expanded) Icons.Filled.KeyboardArrowUp else Icons.Filled.KeyboardArrowDown,
                    contentDescription = null,
                    tint = TravelTheme.colors.onSurfaceVariant,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
        if (expanded) {
            items.forEach { item -> LayoverItemView(item, section.sources, responseSources) }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LayoverItemView(item: LayoverItem, sectionSources: List<LayoverSource>, responseSources: List<LayoverSource>) {
    Column(verticalArrangement = Arrangement.spacedBy(TravelTheme.spacing.xs)) {
        item.name?.takeIf(String::isNotBlank)?.let {
            Text(it, style = TravelTheme.typography.bodyMedium, color = TravelTheme.colors.onSurface, modifier = Modifier.readsWithoutEmoji(it))
        }
        item.location?.takeIf(String::isNotBlank)?.let {
            Text(it, style = TravelTheme.typography.bodySmall, color = TravelTheme.colors.onSurfaceVariant)
        }
        item.detail?.takeIf(String::isNotBlank)?.let {
            Text(it, style = TravelTheme.typography.bodySmall)
        }
        // Hours + cost appear only when present (never invented).
        val meta = listOfNotNull(item.hours?.takeIf(String::isNotBlank), item.cost?.takeIf(String::isNotBlank))
        if (meta.isNotEmpty()) {
            Text(meta.joinToString(" · "), style = TravelTheme.typography.labelMedium, color = TravelTheme.colors.onSurfaceVariant)
        }
        // v3.1: AI-knowledge items carry no [source], so nothing renders here — no link, no "Official" marker.
        // A legacy/transit-style source index still resolves for backward compatibility.
        sourceAt(item.source, responseSources, sectionSources)?.let { LayoverSourceLink(it) }
    }
}

/** Resolve a 0-based source index into [primary] (response-level), falling back to [fallback] (section-level). */
private fun sourceAt(index: Int?, primary: List<LayoverSource>, fallback: List<LayoverSource>): LayoverSource? {
    val i = index ?: return null
    primary.getOrNull(i)?.let { return it }
    return fallback.getOrNull(i)
}

/**
 * One source rendered as a tappable http/https link, with a small textual "Official" marker when the source is the
 * authority's own record. [showOfficial] is false for the response-level catalogue at the foot of the sheet (where
 * the marker would be redundant), true for transit rules and item sources.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LayoverSourceLink(source: LayoverSource, showOfficial: Boolean = true) {
    val url = source.url?.trim()
    val label = listOfNotNull(source.title, source.publisher).firstOrNull()?.takeIf(String::isNotBlank)
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(TravelTheme.spacing.xs),
        verticalArrangement = Arrangement.spacedBy(TravelTheme.spacing.xs),
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        if (showOfficial && source.official == true) {
            Text(
                stringResource(R.string.results_layover_details_official),
                style = TravelTheme.typography.labelMedium,
                color = TravelTheme.colors.onSurfaceVariant,
            )
        }
        if (url != null && (url.startsWith("https://", true) || url.startsWith("http://", true))) {
            BookingLinkButton(
                url = url,
                providerName = label,
                variant = TpButtonVariant.Text,
                accessibilityLabel = stringResource(R.string.results_layover_details_source_a11y, label ?: url),
            )
        } else if (label != null) {
            Text(label, style = TravelTheme.typography.bodySmall, color = TravelTheme.colors.onSurfaceVariant)
        }
    }
}

@Composable
private fun LayoverSources(sources: List<LayoverSource>) {
    Column(verticalArrangement = Arrangement.spacedBy(TravelTheme.spacing.xs)) {
        Text(stringResource(R.string.results_layover_details_sources), style = TravelTheme.typography.titleSmall)
        sources.forEach { source -> LayoverSourceLink(source, showOfficial = false) }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LayoverDetailsFooter(
    pick: LayoverPick?,
    actions: SectionActions,
    onRetry: (() -> Unit)?,
    onDismiss: () -> Unit,
) {
    FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(TravelTheme.spacing.sm),
        verticalArrangement = Arrangement.spacedBy(TravelTheme.spacing.sm),
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        if (pick != null) {
            val item = PlanItem.LayoverItem(pick)
            AddToPlanButton(
                selected = actions.isSelected(item),
                itemName = pick.title ?: stringResource(R.string.results_layover_details_title),
                onToggle = { actions.onToggle(item) },
                tid = "results.layover_details_add_to_plan",
            )
        }
        onRetry?.let {
            TpButton(
                text = stringResource(R.string.results_retry),
                onClick = it,
                variant = TpButtonVariant.Secondary,
                tid = "results.layover_details_retry",
            )
        }
        TpButton(
            text = stringResource(R.string.detail_close),
            onClick = onDismiss,
            variant = TpButtonVariant.Text,
            tid = "results.layover_details_close",
        )
    }
}

/**
 * Builds the [LayoverPick] that Add to Plan stores — the v1 canonical shape (`airport_code`, `leg_key`, `title`,
 * `summary`, `bullets`, `sources`), byte-identical cross-platform and to v1/v2. The backend `plan` always populates
 * the v1 fields [LayoverDetailsPlan.title]/[LayoverDetailsPlan.summary]/[LayoverDetailsPlan.bullets] (with server-side
 * fallbacks), present on an older backend too, so the stored entry is built from THOSE — never from the display fields
 * (headline/steps). The response sources are stored as `{title,url,publisher,as_of}`; the v3 [LayoverSource.official]
 * flag is stripped so the stored entry stays byte-identical to the web and to v2.
 */
internal fun pickOf(details: LayoverDetails, ref: LayoverRef): LayoverPick {
    val plan = details.plan
    return LayoverPick(
        // The pill's own airport code first (web stores ctx.airport), so the dedupe key matches web byte-for-byte.
        airportCode = ref.airportCode ?: details.airport?.code,
        legKey = ref.legKey,
        title = plan?.title,
        summary = plan?.summary,
        bullets = plan?.bullets.orEmpty(),
        sources = details.sources.map { it.copy(official = null) },
    )
}
