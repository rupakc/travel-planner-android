package io.github.rupakc.travelplanner.feature.results.sections.info

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import io.github.rupakc.travelplanner.core.designsystem.component.TpButton
import io.github.rupakc.travelplanner.core.designsystem.component.TpButtonVariant
import io.github.rupakc.travelplanner.core.designsystem.component.TpCard
import io.github.rupakc.travelplanner.core.designsystem.component.TpCardSize
import io.github.rupakc.travelplanner.core.designsystem.component.TpCheckbox
import io.github.rupakc.travelplanner.core.designsystem.component.readsWithoutEmoji
import io.github.rupakc.travelplanner.core.designsystem.component.tpClickable
import io.github.rupakc.travelplanner.core.designsystem.component.tpToggleable
import io.github.rupakc.travelplanner.core.designsystem.theme.TravelTheme
import io.github.rupakc.travelplanner.core.model.search.ReviewProgress
import io.github.rupakc.travelplanner.core.model.search.SelectedOptimization
import io.github.rupakc.travelplanner.core.model.section.MitigatedFinding
import io.github.rupakc.travelplanner.core.model.section.StressFinding
import io.github.rupakc.travelplanner.core.model.section.StressTestData
import io.github.rupakc.travelplanner.core.model.settings.ThemeMode
import io.github.rupakc.travelplanner.feature.results.R

/** At most this many suggestions go into one re-plan (backend `MAX_OPTIMIZATIONS`). */
internal const val MAX_REPLAN_OPTIMIZATIONS = 12

/** Trip Optimization groups, in screen order (web TripOptimization). Unknown severities read as low. */
internal enum class OptimizationGroup(val heading: Int) {
    /** A high finding the itinerary loop could not fix (`unresolved: true`); any high left over lands here too. */
    UNRESOLVED(R.string.tripopt_group_unresolved),
    MEDIUM(R.string.tripopt_group_medium),
    LOW(R.string.tripopt_group_low),
}

/** One selectable suggestion; [key] is the finding's stable `id` (or a positional key on a malformed payload). */
internal data class OptimizationItem(val key: String, val finding: StressFinding, val group: OptimizationGroup) {
    /** The headline: the new backend's `title`, else the explanation. */
    val title: String? get() = listOf(finding.title, finding.issue, finding.detail, finding.suggestion).firstOrNull { !it.isNullOrBlank() }?.trim()

    /** The explanation under the headline, unless it only repeats it. */
    val detail: String? get() = (finding.detail ?: finding.issue)?.trim()?.takeIf { it.isNotEmpty() && it != title }

    /** What the re-plan sends for this suggestion: `{id, title, detail: suggestion ?: detail, category: category ?: severity}`. */
    fun toSelected(): SelectedOptimization? {
        val headline = title ?: return null
        return SelectedOptimization(
            id = finding.id?.takeIf { it.isNotBlank() } ?: key,
            title = headline,
            detail = finding.suggestion?.takeIf { it.isNotBlank() } ?: finding.detail?.takeIf { it.isNotBlank() } ?: finding.issue?.takeIf { it.isNotBlank() },
            category = finding.category?.takeIf { it.isNotBlank() } ?: finding.severity?.takeIf { it.isNotBlank() },
        )
    }
}

/**
 * The findings the new backend streams (medium/low, plus unresolved highs) as selectable items, grouped
 * UNRESOLVED → MEDIUM → LOW, stable within a group. Keys are unique even when ids repeat or are missing.
 */
internal fun optimizationItems(findings: List<StressFinding>): List<OptimizationItem> =
    keyedItems(findings).filterNot { it.finding.isAdvisory }.sortedBy { it.group.ordinal }

/**
 * The advisories among the findings, in the server's order: what only the traveller can act on. Never selectable
 * (a re-plan cannot change them) and never left out.
 */
internal fun advisoryItems(findings: List<StressFinding>): List<OptimizationItem> =
    keyedItems(findings).filter { it.finding.isAdvisory && it.title != null }

/** A high finding that no change to the itinerary fixes (`advisory: true`): a visa deadline, a storm season. */
internal val StressFinding.isAdvisory: Boolean get() = severity == "high" && advisory == true

private fun keyedItems(findings: List<StressFinding>): List<OptimizationItem> {
    val seen = HashSet<String>()
    return findings
        .mapIndexed { index, f ->
            val id = f.id?.trim()?.takeIf { it.isNotEmpty() } ?: "finding-${index + 1}"
            val key = if (seen.add(id)) id else "$id#${index + 1}".also { seen.add(it) }
            val group =
                when {
                    f.severity == "high" || f.unresolved == true -> OptimizationGroup.UNRESOLVED
                    f.severity == "medium" -> OptimizationGroup.MEDIUM
                    else -> OptimizationGroup.LOW
                }
            OptimizationItem(key, f, group)
        }
}

/** What the review loop is doing, as far as its last progress event says (web reviewProgressText). */
internal enum class ReviewStep { START, REVISING, CHECKING, FALLBACK }

/**
 * The sentence to show for [progress]: a numbered round needs a round and a cap above zero, and "fixing N high
 * risks" a count above zero; anything less (an older backend, a malformed event) is the general line.
 */
internal fun reviewStep(progress: ReviewProgress?): ReviewStep {
    val numbered = (progress?.round ?: 0) > 0 && (progress?.maxRounds ?: 0) > 0
    return when {
        progress?.phase == "fallback" -> ReviewStep.FALLBACK
        progress?.phase == "checking" && numbered -> ReviewStep.CHECKING
        progress?.phase == "revising" && numbered && (progress?.high ?: 0) > 0 -> ReviewStep.REVISING
        else -> ReviewStep.START
    }
}

/** Shown while the itinerary review runs: what it is doing, in plain words, announced politely. */
@Composable
internal fun ReviewProgressLine(progress: ReviewProgress?, modifier: Modifier = Modifier) {
    val round = progress?.round ?: 0
    val max = progress?.maxRounds ?: 0
    val high = progress?.high ?: 0
    val text =
        when (reviewStep(progress)) {
            ReviewStep.FALLBACK -> stringResource(R.string.tripopt_review_progress_fallback)
            ReviewStep.CHECKING -> stringResource(R.string.tripopt_review_progress_checking, round, max)
            ReviewStep.REVISING -> pluralStringResource(R.plurals.tripopt_review_progress_revising, high, round, max, high)
            ReviewStep.START -> stringResource(R.string.tripopt_review_progress_start)
        }
    Text(
        text,
        style = TravelTheme.typography.bodyMedium,
        color = TravelTheme.colors.onSurfaceVariant,
        modifier = modifier.testTag("review_progress").semantics { liveRegion = LiveRegionMode.Polite },
    )
}

/** Which rule-based change `mitigated[].fix` describes, when it carries all that its sentence needs; else null. */
internal fun fixKind(m: MitigatedFinding): String? {
    val fix = m.fix ?: return null
    if (fix.activity.isNullOrBlank() || fix.fromDay == null) return null
    return when (fix.code) {
        "removed" -> "removed"
        "moved" -> "moved".takeIf { fix.toDay != null }
        "swapped" -> "swapped".takeIf { fix.toDay != null && !fix.withActivity.isNullOrBlank() }
        else -> null
    }
}

/** What changed, in the reader's language for a rule-based fix and as the server wrote it otherwise. */
@Composable
private fun resolutionText(m: MitigatedFinding): String? {
    val fix = m.fix
    val activity = fix?.activity?.trim().orEmpty()
    val from = fix?.fromDay ?: 0
    val to = fix?.toDay ?: 0
    return when (fixKind(m)) {
        "removed" -> stringResource(R.string.tripopt_review_fix_removed, activity, from)
        "moved" -> stringResource(R.string.tripopt_review_fix_moved, activity, from, to)
        "swapped" -> stringResource(R.string.tripopt_review_fix_swapped, activity, from, fix?.withActivity?.trim().orEmpty(), to)
        else -> m.resolution?.takeIf { it.isNotBlank() }
    }
}

/** The selected suggestions in screen order, capped at [MAX_REPLAN_OPTIMIZATIONS]; items without any text are skipped. */
internal fun selectedOptimizations(items: List<OptimizationItem>, selected: Set<String>): List<SelectedOptimization> =
    items.filter { it.key in selected }.mapNotNull { it.toSelected() }.take(MAX_REPLAN_OPTIMIZATIONS)

/** "Select all": every item that can be sent, up to the cap. */
internal fun selectAllKeys(items: List<OptimizationItem>): Set<String> =
    items.filter { it.title != null }.take(MAX_REPLAN_OPTIMIZATIONS).mapTo(LinkedHashSet()) { it.key }

private val SelectionSaver = Saver<Set<String>, ArrayList<String>>(save = { ArrayList(it) }, restore = { it.toSet() })

/**
 * Trip Optimization on a backend with the adversarial itinerary loop (`stress_test.mitigated` present): only the
 * medium/low findings (+ unresolved highs, flagged), grouped by severity. With the review loop (`resolved` present)
 * a high finding is either an advisory (a sentence with what to do, see [advisoryItems]) or an open issue the
 * review could not fix (a plain sentence, listed first, still selectable): neither wears a "High" pill; while [replanEnabled]
 * (`features.optimization_replan`) each is selectable and "Re-plan with N selected" calls [onReplan] with the chosen
 * suggestions. The high-risk items the loop already fixed sit in a collapsed "Resolved automatically (N)" list.
 * The selection survives recomposition, scrolling away and rotation, and resets when the findings change.
 */
@Composable
internal fun TripOptimizationBody(
    data: StressTestData,
    replanEnabled: Boolean,
    onReplan: (List<SelectedOptimization>) -> Unit,
    modifier: Modifier = Modifier,
    onStage: (List<SelectedOptimization>) -> Unit = {},
) {
    val findings = localizedFindings(data.findings)
    val items = remember(findings) { optimizationItems(findings) }
    val advisories = remember(findings) { advisoryItems(findings) }
    // The review loop's own account of how it ended; null on an older backend, which keeps its look.
    val reviewed = data.resolved != null
    val openCount = if (data.resolved == false) items.count { it.group == OptimizationGroup.UNRESOLVED } else 0
    val scope = remember(items) { items.joinToString("|") { it.key } }
    var selected by rememberSaveable(scope, stateSaver = SelectionSaver) { mutableStateOf(emptySet<String>()) }
    // Only keys of the findings on screen count (a stale key can never be sent).
    val live = remember(items, selected) { selected.filterTo(LinkedHashSet()) { key -> items.any { it.key == key } } }
    // batch-4 #4: stage the current selection so a Re-plan from any Studio section carries it, even without
    // pressing "Re-plan with N selected" here. Only while re-plan is on (an older backend ignores optimizations).
    if (replanEnabled) {
        LaunchedEffect(live, items) { onStage(selectedOptimizations(items, live)) }
    }
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(TravelTheme.spacing.md)) {
        data.iterations?.takeIf { it >= 2 }?.let {
            MetaText(pluralStringResource(R.plurals.tripopt_iterations, it, it), color = TravelTheme.colors.primary)
        }
        if (openCount > 0) {
            Text(
                pluralStringResource(R.plurals.tripopt_review_open, openCount, openCount),
                style = TravelTheme.typography.bodyMedium,
                modifier = Modifier.testTag("review_open"),
            )
        }
        if (advisories.isNotEmpty()) AdvisoryNotes(advisories)
        if (items.isEmpty()) {
            // With an advisory on screen "no issues" would not be true: only the plan itself is clear.
            Text(
                stringResource(if (advisories.isNotEmpty()) R.string.tripopt_review_plan_clear else R.string.health_no_issues),
                style = TravelTheme.typography.bodyMedium,
                color = TravelTheme.colors.onSurfaceVariant,
            )
        } else {
            if (replanEnabled) SelectionHeader(items, live) { selected = it }
            OptimizationGroups(items, live, replanEnabled, reviewed) { key, on -> selected = if (on) live + key else live - key }
            if (replanEnabled) {
                val count = live.size
                TpButton(
                    pluralStringResource(R.plurals.tripopt_replan, count, count),
                    onClick = { selectedOptimizations(items, live).takeIf { it.isNotEmpty() }?.let(onReplan) },
                    enabled = count > 0,
                    leadingIcon = Icons.Filled.Refresh,
                    tid = "results.tripopt_replan",
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
        data.mitigated?.takeIf { it.isNotEmpty() }?.let { ResolvedList(it, scope) }
    }
}

/**
 * What only the traveller can act on: sentences with what to do. No severity pill, no card per item and nothing to
 * select, because a re-plan cannot change these.
 */
@Composable
private fun AdvisoryNotes(advisories: List<OptimizationItem>) {
    Column(Modifier.fillMaxWidth().testTag("review_advisories"), verticalArrangement = Arrangement.spacedBy(TravelTheme.spacing.sm)) {
        Text(
            stringResource(R.string.tripopt_review_advisory_title),
            style = TravelTheme.typography.titleSmall,
            modifier = Modifier.semantics { heading() },
        )
        Text(
            stringResource(R.string.tripopt_review_advisory_blurb),
            style = TravelTheme.typography.bodySmall,
            color = TravelTheme.colors.onSurfaceVariant,
        )
        advisories.forEach { item ->
            Column(verticalArrangement = Arrangement.spacedBy(TravelTheme.spacing.xxs)) {
                item.title?.let { Text(it, style = TravelTheme.typography.bodyMedium) }
                item.detail?.let { Text(it, style = TravelTheme.typography.bodySmall, color = TravelTheme.colors.onSurfaceVariant) }
                item.finding.suggestion?.trim()?.takeIf { it.isNotEmpty() && it != item.title }?.let {
                    Text(stringResource(R.string.tripopt_review_advisory_do, it), style = TravelTheme.typography.bodyMedium)
                }
            }
        }
    }
}

@Composable
private fun SelectionHeader(items: List<OptimizationItem>, selected: Set<String>, onSelect: (Set<String>) -> Unit) {
    Text(stringResource(R.string.tripopt_hint), style = TravelTheme.typography.bodyMedium, color = TravelTheme.colors.onSurfaceVariant)
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(TravelTheme.spacing.sm)) {
        Text(
            pluralStringResource(R.plurals.tripopt_selected_count, selected.size, selected.size),
            style = TravelTheme.typography.labelLarge,
            modifier = Modifier.weight(1f).semantics { liveRegion = LiveRegionMode.Polite },
        )
        val all = selectAllKeys(items)
        val allOn = selected.isNotEmpty() && selected.containsAll(all)
        TpButton(
            stringResource(if (allOn) R.string.tripopt_select_none else R.string.tripopt_select_all),
            onClick = { onSelect(if (allOn) emptySet() else all) },
            variant = TpButtonVariant.Text,
            tid = if (allOn) "results.tripopt_select_none" else "results.tripopt_select_all",
        )
    }
}

@Composable
private fun OptimizationGroups(
    items: List<OptimizationItem>,
    selected: Set<String>,
    selectable: Boolean,
    reviewed: Boolean,
    onToggle: (String, Boolean) -> Unit,
) {
    val full = selected.size >= MAX_REPLAN_OPTIMIZATIONS
    items.groupBy { it.group }.forEach { (group, inGroup) ->
        Column(verticalArrangement = Arrangement.spacedBy(TravelTheme.spacing.sm)) {
            Text(
                stringResource(group.heading),
                style = TravelTheme.typography.titleSmall,
                // With the review loop an open issue is said plainly, not painted as a danger (an older backend's keeps its look).
                color = if (group == OptimizationGroup.UNRESOLVED && !reviewed) TravelTheme.colors.error else TravelTheme.colors.onSurface,
                modifier = Modifier.semantics { heading() },
            )
            inGroup.forEach { item ->
                val checked = item.key in selected
                OptimizationCard(
                    item = item,
                    selectable = selectable && item.title != null,
                    checked = checked,
                    enabled = checked || !full,
                    reviewed = reviewed,
                    onToggle = { onToggle(item.key, it) },
                )
            }
        }
    }
}

@Composable
private fun OptimizationCard(
    item: OptimizationItem,
    selectable: Boolean,
    checked: Boolean,
    enabled: Boolean,
    reviewed: Boolean,
    onToggle: (Boolean) -> Unit,
) {
    val f = item.finding
    val toggle =
        if (selectable) {
            Modifier.tpToggleable(tid = "results.tripopt_select", value = checked, enabled = enabled, role = Role.Checkbox, onValueChange = onToggle)
        } else {
            Modifier
        }
    TpCard(Modifier.fillMaxWidth(), size = TpCardSize.Item, selected = selectable && checked) {
        Row(
            toggle.fillMaxWidth().defaultMinSize(minHeight = TravelTheme.spacing.minTouchTarget).padding(TravelTheme.spacing.sm),
            horizontalArrangement = Arrangement.spacedBy(TravelTheme.spacing.sm),
            verticalAlignment = Alignment.Top,
        ) {
            if (selectable) {
                // The whole row is the checkbox for TalkBack (role + title); the box itself stays tappable.
                TpCheckbox(
                    checked = checked,
                    onCheckedChange = onToggle,
                    enabled = enabled,
                    tid = "results.tripopt_select",
                    modifier = Modifier.clearAndSetSemantics {},
                )
            }
            Column(
                Modifier.weight(1f).padding(vertical = TravelTheme.spacing.xs).padding(start = if (selectable) 0.dp else TravelTheme.spacing.xs),
                verticalArrangement = Arrangement.spacedBy(TravelTheme.spacing.xs),
            ) {
                FindingMeta(item, reviewed)
                item.title?.let { Text(it, style = TravelTheme.typography.titleSmall) }
                item.detail?.let { Text(it, style = TravelTheme.typography.bodyMedium, color = TravelTheme.colors.onSurfaceVariant) }
                f.suggestion?.takeIf { it.isNotBlank() && it.trim() != item.title }?.let {
                    Text(stringResource(R.string.health_suggestion, it.trim()), style = TravelTheme.typography.bodyMedium, color = TravelTheme.colors.primary)
                }
            }
        }
    }
}

@Composable
private fun FindingMeta(item: OptimizationItem, reviewed: Boolean) {
    val f = item.finding
    val open = reviewed && item.group == OptimizationGroup.UNRESOLVED
    if (open) {
        // An open issue of the review loop: one plain sentence, no "High" pill.
        Text(stringResource(R.string.tripopt_review_open_note), style = TravelTheme.typography.bodySmall, color = TravelTheme.colors.onSurfaceVariant)
    }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(TravelTheme.spacing.sm), itemVerticalAlignment = Alignment.CenterVertically) {
        when (item.group) {
            OptimizationGroup.UNRESOLVED -> {
                if (!open) {
                    InfoPill(stringResource(R.string.health_high), tone = Tone.Danger)
                    InfoPill(stringResource(R.string.tripopt_unresolved), tone = Tone.Danger)
                }
            }

            OptimizationGroup.MEDIUM -> {
                InfoPill(stringResource(R.string.health_medium), tone = Tone.Warning)
            }

            OptimizationGroup.LOW -> {
                InfoPill(stringResource(R.string.health_low), tone = Tone.Info)
            }
        }
        f.category?.takeIf { it.isNotBlank() }?.let { MetaText("${healthCategoryEmoji(it)} $it") }
        f.dayNumber?.let { InfoPill(stringResource(R.string.health_day, it)) }
    }
}

/** "Resolved automatically (N)": collapsed by default; each high-risk item the loop fixed, with what changed. */
@Composable
private fun ResolvedList(mitigated: List<MitigatedFinding>, scope: String) {
    var open by rememberSaveable(scope) { mutableStateOf(false) }
    val state = stringResource(if (open) R.string.tripopt_expanded else R.string.tripopt_collapsed)
    Column(verticalArrangement = Arrangement.spacedBy(TravelTheme.spacing.xs)) {
        Row(
            Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = TravelTheme.spacing.minTouchTarget)
                .tpClickable(tid = "results.tripopt_resolved", role = Role.Button) { open = !open }
                .semantics {
                    heading()
                    stateDescription = state
                },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(TravelTheme.spacing.sm),
        ) {
            Icon(Icons.Filled.CheckCircle, contentDescription = null, tint = TravelTheme.extendedColors.success)
            Text(
                pluralStringResource(R.plurals.tripopt_resolved, mitigated.size, mitigated.size),
                style = TravelTheme.typography.titleSmall,
                modifier = Modifier.weight(1f),
            )
            Icon(if (open) Icons.Filled.KeyboardArrowUp else Icons.Filled.KeyboardArrowDown, contentDescription = null)
        }
        if (open) {
            MetaText(stringResource(R.string.tripopt_resolved_caption))
            mitigated.forEach { m ->
                Column(
                    Modifier.fillMaxWidth().padding(start = TravelTheme.spacing.xl, top = TravelTheme.spacing.xs),
                    verticalArrangement = Arrangement.spacedBy(TravelTheme.spacing.xxs),
                ) {
                    (m.title ?: m.id)?.takeIf { it.isNotBlank() }?.let {
                        val label = "✅ $it"
                        Text(label, style = TravelTheme.typography.bodyMedium, modifier = Modifier.readsWithoutEmoji(label))
                    }
                    resolutionText(m)?.let {
                        Text(it, style = TravelTheme.typography.bodySmall, color = TravelTheme.colors.onSurfaceVariant)
                    }
                }
            }
        }
    }
}

private val previewOptimization =
    StressTestData(
        overall = "amber",
        summary = "Two small frictions left after fixing a late-arrival clash.",
        score = 78,
        findings =
            listOf(
                StressFinding(
                    severity = "medium",
                    category = "pacing",
                    dayNumber = 2,
                    id = "pacing-museums-day-2",
                    title = "Three museums back to back",
                    detail = "Day 2 stacks three museums with no break.",
                    suggestion = "Move the Gulbenkian to Day 3 morning.",
                ),
                StressFinding(severity = "low", category = "budget", id = "budget-fado", title = "Fado dinner above the daily average"),
            ),
        mitigated = listOf(MitigatedFinding("timing-late-arrival-day-1", "Late arrival clashes with a 09:00 tour", "high", "Tour moved to Day 2")),
        iterations = 2,
    )

@Preview(name = "Trip Optimization – selectable")
@Composable
private fun TripOptimizationPreview() = PreviewSurface(ThemeMode.LIGHT) { TripOptimizationBody(previewOptimization, replanEnabled = true, onReplan = {}) }

@Preview(name = "Trip Optimization – dark, read-only")
@Composable
private fun TripOptimizationDarkPreview() = PreviewSurface(ThemeMode.DARK) { TripOptimizationBody(previewOptimization, replanEnabled = false, onReplan = {}) }
