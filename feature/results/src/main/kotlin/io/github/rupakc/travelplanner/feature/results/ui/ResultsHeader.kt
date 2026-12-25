package io.github.rupakc.travelplanner.feature.results.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.rupakc.travelplanner.core.designsystem.component.TpButton
import io.github.rupakc.travelplanner.core.designsystem.component.TpButtonVariant
import io.github.rupakc.travelplanner.core.designsystem.component.TpChip
import io.github.rupakc.travelplanner.core.designsystem.component.TpIconButton
import io.github.rupakc.travelplanner.core.designsystem.component.TpOutlinedTextField
import io.github.rupakc.travelplanner.core.designsystem.component.TpTextButton
import io.github.rupakc.travelplanner.core.designsystem.component.rememberReduceMotion
import io.github.rupakc.travelplanner.core.designsystem.theme.TravelShape
import io.github.rupakc.travelplanner.core.designsystem.theme.TravelTheme
import io.github.rupakc.travelplanner.core.model.search.StreamPhase
import io.github.rupakc.travelplanner.core.model.search.TravelSearchRequest
import io.github.rupakc.travelplanner.core.model.section.ConfidenceData
import io.github.rupakc.travelplanner.core.model.section.ConfidenceDestination
import io.github.rupakc.travelplanner.core.model.section.ConfidenceMethodology
import io.github.rupakc.travelplanner.core.model.section.ConfidenceSubScore
import io.github.rupakc.travelplanner.core.model.section.SectionId
import io.github.rupakc.travelplanner.core.model.section.SectionStatus
import io.github.rupakc.travelplanner.core.ui.SectionStatusIndicator
import io.github.rupakc.travelplanner.core.ui.format.localPrice
import io.github.rupakc.travelplanner.core.ui.titleRes
import io.github.rupakc.travelplanner.core.ui.watch.currentLocale
import io.github.rupakc.travelplanner.feature.results.R
import io.github.rupakc.travelplanner.feature.results.ResultsUiState
import io.github.rupakc.travelplanner.feature.results.SectionUi
import io.github.rupakc.travelplanner.feature.results.sections.commerce.ChipRow
import io.github.rupakc.travelplanner.feature.results.sections.commerce.Pill
import io.github.rupakc.travelplanner.feature.results.sections.commerce.PillTone
import io.github.rupakc.travelplanner.feature.results.sections.commerce.formatDate
import io.github.rupakc.travelplanner.feature.results.sections.commerce.shortCity
import kotlin.math.roundToInt

private val SCORE_RING = 52.dp
private val SCORE_RING_SM = 40.dp
private val SCORE_BORDER = 2.dp
private const val GREEN_MIN = 71
private const val AMBER_MIN = 41
private const val BORDER_ALPHA = 0.4f
private const val TINT_ALPHA = 0.12f
private const val PERCENT = 100
private val GRADE_ORDER = listOf("green", "amber", "red")

/** [place]'s display name: the city for an airport code [names] knows ("LIS" → "Lisbon"), else the text itself. */
fun placeName(place: String, names: Map<String, String> = emptyMap()): String = shortCity(names[place.trim()] ?: place)

/** The final destination's display name: last multi-city stop, else the destination. */
fun TravelSearchRequest.destinationName(names: Map<String, String> = emptyMap()): String = placeName(destinations?.lastOrNull() ?: destination, names)

/**
 * Trip summary — the one bold moment of the screen: the destination set large in
 * Sora, the route and dates underneath, and the live progress of the stream.
 */
@Composable
internal fun TripSummary(state: ResultsUiState, modifier: Modifier = Modifier) {
    val request = state.request ?: return
    val total = SectionId.CORE.size
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(TravelTheme.spacing.xs)) {
        val names = state.placeNames
        Text(
            request.destinationName(names),
            style = TravelTheme.typography.displaySmall,
            fontWeight = FontWeight.Bold,
            color = TravelTheme.colors.primary,
            modifier = Modifier.semantics { heading() },
        )
        val stops = request.destinations?.takeIf { it.size > 1 }?.joinToString(" → ") { placeName(it, names) }
        Text(
            stringResource(R.string.results_route, placeName(request.origin, names), stops ?: request.destinationName(names)),
            style = TravelTheme.typography.titleMedium,
        )
        val travellers = request.numTravelers.coerceAtLeast(1)
        val locale = currentLocale()
        val dates = listOfNotNull(formatDate(request.departureDate, locale), formatDate(request.returnDate, locale)).joinToString(" – ")
        Text(
            listOfNotNull(
                dates,
                pluralStringResource(R.plurals.results_travellers, travellers, travellers),
                request.budgetUsd?.takeIf { it > 0 }?.let { stringResource(R.string.results_budget_label, localPrice(it)) },
            ).joinToString(" · "),
            style = TravelTheme.typography.bodyMedium,
            color = TravelTheme.colors.onSurfaceVariant,
        )
        if (state.isStreaming) {
            val progress = state.readyCount.toFloat() / total
            LinearProgressIndicator(
                progress = { progress },
                modifier = Modifier.fillMaxWidth().padding(top = TravelTheme.spacing.sm),
                color = TravelTheme.colors.primary,
                trackColor = TravelTheme.colors.surfaceVariant,
            )
        }
    }
}

/** Stream status: planning / ready / interrupted / failed / restored. */
@Composable
internal fun StreamBanner(state: ResultsUiState, onRetry: () -> Unit, onRunSaved: () -> Unit, modifier: Modifier = Modifier) {
    val total = SectionId.CORE.size
    val live = Modifier.semantics { liveRegion = LiveRegionMode.Polite }
    when {
        state.canRunSavedSearch -> {
            Banner(stringResource(R.string.results_saved_no_results), PillTone.Info, modifier) {
                TpButton(stringResource(R.string.results_run_search), onClick = onRunSaved, variant = TpButtonVariant.Tonal, tid = "results.results_run_search")
            }
        }

        state.fromSnapshot -> {
            Banner(stringResource(R.string.results_restored), PillTone.Neutral, modifier) {
                TpButton(stringResource(R.string.results_search_again), onClick = onRetry, variant = TpButtonVariant.Text, tid = "results.results_search_again")
            }
        }

        state.phase == StreamPhase.STREAMING -> {
            val name = state.request?.destinationName(state.placeNames).orEmpty()
            val sub =
                if (state.readyCount == 0) {
                    stringResource(R.string.results_planning_sub_start)
                } else {
                    stringResource(R.string.results_planning_sub_progress, state.readyCount, total)
                }
            Banner(stringResource(R.string.results_planning, name), PillTone.Info, modifier.then(live), sub)
        }

        // StreamPhase.DONE shows no inline banner: the "plan is ready" note is a one-shot toast fired at the
        // screen level (ResultsScreen), so scrolling the list never replays or flickers it (web parity).
        state.phase == StreamPhase.INTERRUPTED || state.phase == StreamPhase.CANCELLED -> {
            Banner(stringResource(R.string.results_interrupted), PillTone.Warning, modifier.then(live)) {
                TpButton(stringResource(R.string.results_retry), onClick = onRetry, variant = TpButtonVariant.Tonal, tid = "results.results_retry")
            }
        }

        state.phase == StreamPhase.FAILED -> {
            Banner(state.error?.message ?: stringResource(R.string.results_failed), PillTone.Warning, modifier.then(live)) {
                TpButton(stringResource(R.string.results_retry), onClick = onRetry, variant = TpButtonVariant.Tonal, tid = "results.results_retry_2")
            }
        }

        else -> {
            Unit
        }
    }
}

@Composable
private fun Banner(title: String, tone: PillTone, modifier: Modifier = Modifier, subtitle: String? = null, action: (@Composable () -> Unit)? = null) {
    val (container, content) =
        when (tone) {
            PillTone.Positive -> TravelTheme.extendedColors.successContainer to TravelTheme.extendedColors.onSuccessContainer
            PillTone.Warning -> TravelTheme.extendedColors.warningContainer to TravelTheme.extendedColors.onWarningContainer
            PillTone.Info -> TravelTheme.extendedColors.infoContainer to TravelTheme.extendedColors.info
            else -> TravelTheme.colors.surfaceVariant to TravelTheme.colors.onSurfaceVariant
        }
    Surface(modifier.fillMaxWidth(), shape = TravelShape.ItemCard, color = container, contentColor = content) {
        Row(Modifier.padding(TravelTheme.spacing.md), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(title, style = TravelTheme.typography.titleSmall)
                subtitle?.let { Text(it, style = TravelTheme.typography.bodySmall) }
            }
            action?.invoke()
        }
    }
}

/** Resolves the grade (green | amber | red), falling back to the Travel-Ease thresholds when the backend omits it. */
private fun gradeOf(total: Int, grade: String?): String =
    grade ?: if (total >= GREEN_MIN) {
        "green"
    } else if (total >= AMBER_MIN) {
        "amber"
    } else {
        "red"
    }

@Composable
private fun confidenceTone(grade: String): Color =
    when (grade) {
        "green" -> TravelTheme.extendedColors.success
        "red" -> TravelTheme.colors.error
        else -> TravelTheme.extendedColors.warning
    }

/** Human grade label ("Easy" / "Moderate" / "Challenging"), matching the web copy. */
@Composable
private fun gradeLabel(grade: String): String =
    stringResource(
        when (grade) {
            "green" -> R.string.results_ease_grade_green
            "red" -> R.string.results_ease_grade_red
            else -> R.string.results_ease_grade_amber
        },
    )

/** The score ring: the number inside a tinted circle. Decorative for TalkBack — the score is read from the a11y line. */
@Composable
private fun ScoreRing(total: Int, tone: Color, size: Dp = SCORE_RING, textStyle: TextStyle = TravelTheme.typography.titleLarge) {
    Box(Modifier.size(size).clearAndSetSemantics { }, contentAlignment = Alignment.Center) {
        Surface(Modifier.size(size), shape = CircleShape, border = BorderStroke(SCORE_BORDER, tone), color = TravelTheme.colors.surface) {}
        Text("$total", style = textStyle, fontWeight = FontWeight.Bold, color = tone)
    }
}

/** Grade badge next to the title (web uppercase pill). */
@Composable
private fun GradeBadge(grade: String) {
    val tone = if (grade == "green") PillTone.Positive else PillTone.Warning
    Pill(gradeLabel(grade), tone = tone)
}

/** Expanded factor row: label + weight share, a score bar, the personalised note, the "why" rationale and an actionable tip. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FactorDetail(sub: ConfidenceSubScore, tone: Color) {
    Column(verticalArrangement = Arrangement.spacedBy(TravelTheme.spacing.xxs)) {
        FlowRow(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(TravelTheme.spacing.xs),
            verticalArrangement = Arrangement.spacedBy(TravelTheme.spacing.xxs),
            itemVerticalAlignment = Alignment.CenterVertically,
        ) {
            Text(sub.label.orEmpty(), style = TravelTheme.typography.labelMedium)
            sub.weight?.let { Pill(stringResource(R.string.results_ease_weight_pct, (it * PERCENT).roundToInt()), tone = PillTone.Neutral) }
            Text(
                stringResource(R.string.results_ease_sub_score, sub.score ?: 0, sub.max ?: 0),
                style = TravelTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = tone,
            )
        }
        val max = (sub.max ?: 0).coerceAtLeast(1)
        LinearProgressIndicator(progress = { (sub.score ?: 0).toFloat() / max }, modifier = Modifier.fillMaxWidth(), color = tone)
        sub.note?.takeIf { it.isNotBlank() }?.let { Text(it, style = TravelTheme.typography.bodySmall, color = TravelTheme.colors.onSurfaceVariant) }
        sub.why?.takeIf { it.isNotBlank() }?.let {
            Text(it, style = TravelTheme.typography.labelSmall, fontStyle = FontStyle.Italic, color = TravelTheme.colors.onSurfaceVariant)
        }
        sub.tip?.takeIf { it.isNotBlank() }?.let { tip ->
            Surface(shape = TravelShape.Input, color = TravelTheme.extendedColors.infoContainer, contentColor = TravelTheme.extendedColors.info) {
                Text(
                    stringResource(R.string.results_ease_tip, tip),
                    style = TravelTheme.typography.labelSmall,
                    modifier = Modifier.padding(TravelTheme.spacing.sm),
                )
            }
        }
    }
}

/** "How this score works" — summary, formula and grade thresholds (feature-detected; omitted when absent). */
@Composable
private fun MethodologyBlock(methodology: ConfidenceMethodology) {
    Surface(Modifier.fillMaxWidth(), shape = TravelShape.ItemCard, color = TravelTheme.colors.surfaceVariant) {
        Column(Modifier.padding(TravelTheme.spacing.md), verticalArrangement = Arrangement.spacedBy(TravelTheme.spacing.xxs)) {
            Text(stringResource(R.string.results_ease_methodology), style = TravelTheme.typography.labelLarge, modifier = Modifier.semantics { heading() })
            methodology.summary?.takeIf {
                it.isNotBlank()
            }?.let { Text(it, style = TravelTheme.typography.bodySmall, color = TravelTheme.colors.onSurfaceVariant) }
            methodology.formula?.takeIf { it.isNotBlank() }?.let {
                Text(stringResource(R.string.results_ease_formula, it), style = TravelTheme.typography.labelSmall, color = TravelTheme.colors.onSurfaceVariant)
            }
            val grades = GRADE_ORDER.filter { !methodology.grades[it].isNullOrBlank() }
            if (grades.isNotEmpty()) {
                Text(stringResource(R.string.results_ease_thresholds), style = TravelTheme.typography.labelMedium)
                grades.forEach { g ->
                    Text(
                        stringResource(R.string.results_ease_threshold_line, gradeLabel(g), methodology.grades[g].orEmpty()),
                        style = TravelTheme.typography.labelSmall,
                        color = TravelTheme.colors.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

/** One destination's own score + factor breakdown inside the multi-destination view. */
@Composable
private fun PerDestinationCard(dest: ConfidenceDestination) {
    val total = dest.total ?: return
    val grade = gradeOf(total, dest.grade)
    val tone = confidenceTone(grade)
    Surface(
        Modifier.fillMaxWidth(),
        shape = TravelShape.ItemCard,
        border = BorderStroke(1.dp, tone.copy(alpha = BORDER_ALPHA)),
        color = tone.copy(alpha = TINT_ALPHA),
    ) {
        Column(Modifier.padding(TravelTheme.spacing.md), verticalArrangement = Arrangement.spacedBy(TravelTheme.spacing.sm)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(TravelTheme.spacing.sm)) {
                ScoreRing(total, tone, SCORE_RING_SM, TravelTheme.typography.titleSmall)
                Column(Modifier.weight(1f)) {
                    dest.destination?.let { Text(it, style = TravelTheme.typography.titleSmall, modifier = Modifier.semantics { heading() }) }
                    Text(
                        stringResource(R.string.results_ease_score_a11y, total),
                        style = TravelTheme.typography.labelSmall,
                        color = TravelTheme.colors.onSurfaceVariant,
                    )
                }
                GradeBadge(grade)
            }
            dest.subScores.values.forEach { FactorDetail(it, tone) }
        }
    }
}

/**
 * Travel Ease score (Phase-0 `confidence`): ring, grade, sub-score pills and expandable detail.
 * A single destination shows the single view; a multi-city trip (destinations > 1 with [overall])
 * shows the cumulative overall plus a per-destination breakdown. Every field beyond the original
 * total/grade/destination/sub_scores is feature-detected, so an older backend keeps the single view.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun TravelEaseBanner(data: ConfidenceData, modifier: Modifier = Modifier) {
    val total = data.total
    if (data.error != null || total == null) return
    var expanded by rememberSaveable { mutableStateOf(false) }
    val grade = gradeOf(total, data.grade)
    val tone = confidenceTone(grade)
    val subScores = data.subScores.values.toList()
    val isMulti = data.destinations.size > 1 && data.overall?.total != null
    val unknown = data.unknownDestinations.filter { it.isNotBlank() }
    Surface(
        modifier.fillMaxWidth(),
        shape = TravelShape.ItemCard,
        border = BorderStroke(1.dp, tone.copy(alpha = BORDER_ALPHA)),
        color = TravelTheme.colors.surface,
    ) {
        Column(Modifier.padding(TravelTheme.spacing.lg), verticalArrangement = Arrangement.spacedBy(TravelTheme.spacing.sm)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(TravelTheme.spacing.md)) {
                ScoreRing(total, tone)
                Column(Modifier.weight(1f)) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(TravelTheme.spacing.xs), itemVerticalAlignment = Alignment.CenterVertically) {
                        Text(
                            stringResource(if (isMulti) R.string.results_ease_overall else R.string.results_ease_title),
                            style = TravelTheme.typography.titleSmall,
                            modifier = Modifier.semantics { heading() },
                        )
                        GradeBadge(grade)
                    }
                    Text(
                        stringResource(R.string.results_ease_score_a11y, total),
                        style = TravelTheme.typography.labelSmall,
                        color = TravelTheme.colors.onSurfaceVariant,
                    )
                    data.destination?.let { Text(it, style = TravelTheme.typography.bodySmall, color = TravelTheme.colors.onSurfaceVariant) }
                }
                val stateText = stringResource(if (expanded) R.string.results_state_expanded else R.string.results_state_collapsed)
                TpTextButton(
                    onClick = { expanded = !expanded },
                    modifier = Modifier.semantics { stateDescription = stateText },
                    tid = "results.results_header_text_button",
                ) { Text(stringResource(if (expanded) R.string.results_less else R.string.results_details)) }
            }
            ChipRow {
                subScores.forEach { s -> Pill(stringResource(R.string.results_ease_sub, s.label.orEmpty(), s.score ?: 0, s.max ?: 0)) }
            }
            if (expanded) {
                data.methodology?.let { MethodologyBlock(it) }
                if (isMulti) {
                    Text(stringResource(R.string.results_ease_overall), style = TravelTheme.typography.labelLarge, modifier = Modifier.semantics { heading() })
                    subScores.forEach { FactorDetail(it, tone) }
                    Text(
                        stringResource(R.string.results_ease_per_destination),
                        style = TravelTheme.typography.labelLarge,
                        modifier =
                            Modifier.semantics {
                                heading()
                            },
                    )
                    data.destinations.forEach { PerDestinationCard(it) }
                } else {
                    subScores.forEach { FactorDetail(it, tone) }
                }
                if (unknown.isNotEmpty()) {
                    Text(
                        stringResource(R.string.results_ease_unknown, unknown.joinToString(", ")),
                        style = TravelTheme.typography.labelSmall,
                        fontStyle = FontStyle.Italic,
                        color = TravelTheme.colors.onSurfaceVariant,
                    )
                }
                // A second collapse control at the foot of the expanded panel, so a reader who has
                // scrolled to the end can hide the details without scrolling back up to the top toggle.
                TpTextButton(
                    onClick = { expanded = false },
                    modifier = Modifier.fillMaxWidth(),
                    tid = "results.results_header_hide_details",
                ) { Text(stringResource(R.string.results_hide_details)) }
            }
        }
    }
}

/** In-results search box ("easy to search and filter"): narrows cards across every section. */
@Composable
internal fun ResultsSearchField(query: String, hidden: Int, onQuery: (String) -> Unit, modifier: Modifier = Modifier) {
    // The filter runs off the main thread (ResultsViewModel combines on Dispatchers.default and republishes via
    // stateIn), so the `query` carried back in state trails each keystroke by a frame. A field bound straight to it
    // drops characters and fights the cursor — the "can't type in the search bar" bug. This field is the ONLY writer
    // of the query, so it holds the text locally for instant, smooth typing and forwards every change to [onQuery],
    // which drives the filtering. We seed from `query` and, after process death restores the text while the view
    // model's query has reset, re-apply it once so the visible filter matches what the box shows.
    var text by rememberSaveable { mutableStateOf(query) }
    LaunchedEffect(Unit) { if (text.isNotEmpty() && text != query) onQuery(text) }
    Column(modifier.fillMaxWidth()) {
        TpOutlinedTextField(
            value = text,
            onValueChange = {
                text = it
                onQuery(it)
            },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            shape = TravelShape.Input,
            label = { Text(stringResource(R.string.results_search_label)) },
            leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
            trailingIcon = {
                if (text.isNotEmpty()) {
                    TpIconButton(onClick = {
                        text = ""
                        onQuery("")
                    }, tid = "results.results_search_clear") { Icon(Icons.Filled.Clear, contentDescription = stringResource(R.string.results_search_clear)) }
                }
            },
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            tid = "results.results_search_label",
        )
        if (text.isNotBlank() && hidden > 0) {
            Text(
                pluralStringResource(R.plurals.results_search_hidden, hidden, hidden),
                style = TravelTheme.typography.labelSmall,
                color = TravelTheme.colors.onSurfaceVariant,
                modifier = Modifier.padding(top = TravelTheme.spacing.xs).semantics { liveRegion = LiveRegionMode.Polite },
            )
        }
    }
}

/**
 * Section quick-jump chips (web sticky AgentBadge strip). The chip of the [active] section is selected and
 * scrolled into view; TalkBack reads the row as a group of tabs ("Hotels, tab, selected; double-tap to jump to Hotels").
 */
@Composable
internal fun QuickJumpRow(
    sections: List<SectionUi>,
    active: SectionId?,
    onJump: (SectionId) -> Unit,
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(),
) {
    val rowState = rememberLazyListState()
    val reduceMotion = rememberReduceMotion()
    // Keyed on the ids, not the sections: those change with every streamed update and must not undo a sideways swipe.
    val ids = remember(sections) { sections.map { it.id } }
    // What the row last brought into view (active section + the chips then): it follows only a new active section
    // or a different set of chips (text filter), never a data/status update, so a sideways swipe stays put.
    val shown = remember { mutableStateOf<Pair<SectionId, List<SectionId>>?>(null) }
    LaunchedEffect(active, ids) {
        val i = ids.indexOf(active)
        if (active == null || i < 0) {
            shown.value = null
            return@LaunchedEffect
        }
        if (shown.value == (active to ids)) return@LaunchedEffect
        shown.value = active to ids
        val info = rowState.layoutInfo
        val chip = info.visibleItemsInfo.firstOrNull { it.index == i }
        val whole = chip != null && chip.offset >= info.viewportStartOffset && chip.offset + chip.size <= info.viewportEndOffset
        if (!whole) {
            // Keep the previous chip in sight so the row reads as a position, not a single chip.
            val target = (i - 1).coerceAtLeast(0)
            if (reduceMotion) rowState.scrollToItem(target) else rowState.animateScrollToItem(target)
        }
    }
    LazyRow(
        modifier = modifier.selectableGroup().testTag("results_jump_row"),
        state = rowState,
        contentPadding = contentPadding,
        horizontalArrangement = Arrangement.spacedBy(TravelTheme.spacing.xs),
    ) {
        items(sections, key = { it.id.name }, contentType = { "jump" }) { s ->
            val title = stringResource(s.id.titleRes())
            val jump = stringResource(R.string.results_jump_to, title)
            val enabled = s.status != SectionStatus.WAITING
            TpChip(
                label = title,
                selected = s.id == active,
                onClick = { onJump(s.id) },
                enabled = enabled,
                modifier =
                    Modifier.semantics {
                        contentDescription = title
                        role = Role.Tab
                        selected = s.id == active
                        if (enabled) {
                            onClick(label = jump) {
                                onJump(s.id)
                                true
                            }
                        }
                    },
                tid = "results.results_header_chip",
            )
        }
    }
}

/** Compact status row used in the expanded (list | detail) layout. */
@Composable
internal fun SectionNavRow(section: SectionUi, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Surface(
        onClick = onClick,
        modifier = modifier.fillMaxWidth().semantics { this.selected = selected },
        shape = TravelShape.ItemCard,
        color = if (selected) TravelTheme.colors.secondaryContainer else TravelTheme.colors.surface,
    ) {
        Row(
            Modifier.padding(horizontal = TravelTheme.spacing.md, vertical = TravelTheme.spacing.md),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.size(TravelTheme.spacing.accentBar, TravelTheme.spacing.xl).background(TravelTheme.sectionAccents[section.id].bar, TravelShape.Pill))
            Text(
                stringResource(section.id.titleRes()),
                style = TravelTheme.typography.titleSmall,
                modifier = Modifier.weight(1f).padding(start = TravelTheme.spacing.sm),
            )
            if (!section.relevant) Pill(stringResource(R.string.results_section_more), tone = PillTone.Neutral)
            SectionStatusIndicator(section.status)
        }
    }
}
