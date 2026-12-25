package io.github.rupakc.travelplanner.feature.results.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import io.github.rupakc.travelplanner.core.designsystem.component.LoadingIndicator
import io.github.rupakc.travelplanner.core.designsystem.component.TpButton
import io.github.rupakc.travelplanner.core.designsystem.component.TpButtonVariant
import io.github.rupakc.travelplanner.core.designsystem.component.readsWithoutEmoji
import io.github.rupakc.travelplanner.core.designsystem.theme.TravelTheme
import io.github.rupakc.travelplanner.core.model.plan.LayoverPick
import io.github.rupakc.travelplanner.core.model.plan.PlanItem
import io.github.rupakc.travelplanner.core.model.search.LayoverDetails
import io.github.rupakc.travelplanner.core.model.search.LayoverDetailsPlan
import io.github.rupakc.travelplanner.core.model.search.LayoverSection
import io.github.rupakc.travelplanner.core.model.search.LayoverSource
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
    listOf("transit_terminals", "regulations", "shopping_dining", "lounges", "amenities", "accessibility", "other")

/**
 * The "Layover Details" modal (owner's feature, frozen contract 2026-12-25): verified, sourced guidance on transit,
 * regulations, dining, lounges, amenities and accessibility for one layover, with Close and Add to Plan. A section
 * marked `grounded:false` is shown as general guidance with a plain note and NEVER a trust/verification badge. Sources
 * are tappable http/https links via the shared Custom Tab pattern. Add to Plan stores the `plan` object plus the
 * sources and a dedupe key in `selections.layovers`.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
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
    val hasContent =
        !details.overview.isNullOrBlank() ||
            details.sections.any { !it.title.isNullOrBlank() || !it.body.isNullOrBlank() || it.tips.any(String::isNotBlank) } ||
            details.sources.isNotEmpty() ||
            details.plan.hasContent()
    Column(
        Modifier.semantics { liveRegion = LiveRegionMode.Polite },
        verticalArrangement = Arrangement.spacedBy(TravelTheme.spacing.md),
    ) {
        if (!hasContent) {
            Text(
                stringResource(R.string.results_layover_details_empty),
                style = TravelTheme.typography.bodyMedium,
                color = TravelTheme.colors.onSurfaceVariant,
            )
            return@Column
        }
        details.overview?.takeIf(String::isNotBlank)?.let {
            Text(it, style = TravelTheme.typography.bodyMedium)
        }
        // v2: the personalized, duration-aware mini layover itinerary (planning/suggestion, no badge), before the facts.
        details.plan?.takeIf { it.hasContent() }?.let { LayoverPlanView(it) }
        val ordered = details.sections.sortedBy { s -> SECTION_ORDER.indexOf(s.key).takeIf { it >= 0 } ?: SECTION_ORDER.size }
        ordered.forEach { section -> LayoverSectionView(section) }
        if (details.sources.isNotEmpty()) {
            HorizontalDivider(color = TravelTheme.colors.outlineVariant)
            LayoverSources(details.sources)
        }
        details.disclaimer?.takeIf(String::isNotBlank)?.let {
            Text(it, style = TravelTheme.typography.bodySmall, color = TravelTheme.colors.onSurfaceVariant)
        }
    }
}

/** True when the plan has anything worth rendering (headline, feasibility note, steps or interests echo). */
private fun LayoverDetailsPlan?.hasContent(): Boolean =
    this != null &&
        (
            !headline.isNullOrBlank() || !leaveAirportNote.isNullOrBlank() || steps.any { !it.title.isNullOrBlank() || !it.detail.isNullOrBlank() } ||
                personalizedFor.any(String::isNotBlank)
        )

/**
 * The v2 mini-itinerary: headline, feasibility (can you leave the airport), the ordered steps and an echo of the
 * interests that shaped it. Honest "general guidance" when the plan does not rest on grounded sections. NO badge.
 */
@Composable
private fun LayoverPlanView(plan: LayoverDetailsPlan) {
    Column(verticalArrangement = Arrangement.spacedBy(TravelTheme.spacing.sm)) {
        plan.headline?.takeIf(String::isNotBlank)?.let {
            Text(it, style = TravelTheme.typography.titleSmall, modifier = Modifier.semantics { heading() }.readsWithoutEmoji(it))
        }
        plan.leaveAirportNote?.takeIf(String::isNotBlank)?.let {
            Text(it, style = TravelTheme.typography.bodyMedium)
        }
        // grounded:false (or absent) → general AI guidance: a plain honest note, NEVER a trust/verification badge.
        if (plan.grounded != true) {
            Text(
                stringResource(R.string.results_layover_details_general),
                style = TravelTheme.typography.labelMedium,
                color = TravelTheme.colors.onSurfaceVariant,
            )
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

@Composable
private fun LayoverSectionView(section: LayoverSection) {
    val title = section.title?.takeIf(String::isNotBlank)
    val body = section.body?.takeIf(String::isNotBlank)
    val tips = section.tips.filter(String::isNotBlank)
    if (title == null && body == null && tips.isEmpty()) return
    Column(verticalArrangement = Arrangement.spacedBy(TravelTheme.spacing.xs)) {
        title?.let { Text(it, style = TravelTheme.typography.titleSmall, modifier = Modifier.readsWithoutEmoji(it)) }
        // grounded:false (or absent) is general AI guidance: a plain honest note, NEVER a trust/verification badge.
        if (section.grounded != true) {
            Text(
                stringResource(R.string.results_layover_details_general),
                style = TravelTheme.typography.labelMedium,
                color = TravelTheme.colors.onSurfaceVariant,
            )
        }
        body?.let { Text(it, style = TravelTheme.typography.bodyMedium) }
        tips.forEach { Text("• $it", style = TravelTheme.typography.bodySmall, color = TravelTheme.colors.onSurfaceVariant) }
    }
}

@Composable
private fun LayoverSources(sources: List<LayoverSource>) {
    Column(verticalArrangement = Arrangement.spacedBy(TravelTheme.spacing.xs)) {
        Text(stringResource(R.string.results_layover_details_sources), style = TravelTheme.typography.titleSmall)
        sources.forEach { source ->
            val url = source.url?.trim()
            val label = listOfNotNull(source.title, source.publisher).firstOrNull()?.takeIf(String::isNotBlank)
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
 * Builds the [LayoverPick] that Add to Plan stores. The stored entry stays the v1 canonical shape
 * (`airport_code`, `leg_key`, `title`, `summary`, `bullets`, `sources`) — byte-identical cross-platform and to a
 * plan saved on the web — re-derived from the v2 response: [LayoverDetailsPlan.headline] → title,
 * [LayoverDetails.overview] → summary, each ordered step → a bullet (`title — detail`, or just the title).
 */
internal fun pickOf(details: LayoverDetails, ref: LayoverRef): LayoverPick {
    val plan = details.plan
    val bullets =
        plan?.steps.orEmpty().mapNotNull { step ->
            val title = step.title?.trim()?.takeIf(String::isNotEmpty) ?: return@mapNotNull null
            val detail = step.detail?.trim()?.takeIf(String::isNotEmpty)
            if (detail != null) "$title — $detail" else title
        }
    return LayoverPick(
        // The pill's own airport code first (web stores ctx.airport), so the dedupe key matches web byte-for-byte.
        airportCode = ref.airportCode ?: details.airport?.code,
        legKey = ref.legKey,
        title = plan?.headline?.trim()?.takeIf(String::isNotEmpty),
        summary = details.overview?.trim()?.takeIf(String::isNotEmpty),
        bullets = bullets,
        sources = details.sources,
    )
}
