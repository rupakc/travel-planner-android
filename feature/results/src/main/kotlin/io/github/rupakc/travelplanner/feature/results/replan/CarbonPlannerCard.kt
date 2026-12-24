package io.github.rupakc.travelplanner.feature.results.replan

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import io.github.rupakc.travelplanner.core.designsystem.component.TpButton
import io.github.rupakc.travelplanner.core.designsystem.component.TpButtonVariant
import io.github.rupakc.travelplanner.core.designsystem.component.TpCard
import io.github.rupakc.travelplanner.core.designsystem.component.TpCardSize
import io.github.rupakc.travelplanner.core.designsystem.component.TpSlider
import io.github.rupakc.travelplanner.core.designsystem.theme.TravelShape
import io.github.rupakc.travelplanner.core.designsystem.theme.TravelTheme
import io.github.rupakc.travelplanner.core.model.carbon.CarbonFootprint
import io.github.rupakc.travelplanner.core.ui.R as CoreUiR
import io.github.rupakc.travelplanner.core.ui.carbon.CarbonFormat
import io.github.rupakc.travelplanner.feature.results.R
import io.github.rupakc.travelplanner.feature.results.ReplanPatch
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

/** Test tags of the Carbon planner. */
object CarbonPlannerTags {
    const val CARD = "carbon_planner"
    const val DELTA = "carbon_planner_delta"
    const val REPLAN = "carbon_planner_replan"

    fun slider(key: String): String = "carbon_planner_slider_$key"
}

/**
 * Carbon planner (web #8), under a ready footprint card when `features.carbon_replan` is on: one slider per
 * category from its realistic floor (`targets_hint`, else 30 %) to today's estimate, a whole-trip slider, current vs
 * target with the live difference, and "Re-plan trip", which sends [ReplanPatch] (whole-trip and per-category kg
 * targets and a Carbon footprint dial never looser than [requestAppetite]). The choices survive rotation.
 */
@Composable
fun CarbonPlannerCard(
    footprint: CarbonFootprint,
    requestAppetite: Double?,
    onReplan: (ReplanPatch) -> Unit,
    modifier: Modifier = Modifier,
    embedded: Boolean = false,
    onStage: (ReplanPatch) -> Unit = {},
) {
    val rows = remember(footprint) { CarbonPlanner.rows(footprint) }
    if (rows.isEmpty()) return
    // Keyed by the footprint, so a new answer (another diet, a new search) starts again from today's figures.
    var chosen by rememberSaveable(footprint.totalKg, rows.size) { mutableStateOf(HashMap<String, Double>()) }
    // batch-4 #4: every slider move stages the current carbon patch so a Re-plan from any Studio section carries it,
    // even without pressing this card's own "Re-plan trip".
    // The dial follows the sliders. The answer's `suggested_appetite` belongs to the target the request carried (the
    // previous re-plan's, now that the request sends it for the target check), not to these sliders.
    val patchOf = { next: Map<String, Double> -> CarbonPlanner.patch(rows, next, requestAppetite) }
    val body: @Composable () -> Unit = {
        PlannerBody(
            rows,
            chosen,
            onChange = {
                chosen = HashMap(it)
                patchOf(it)?.let(onStage)
            },
            onReset = { chosen = HashMap() },
        ) {
            patchOf(chosen)?.let(onReplan)
        }
    }
    if (embedded) {
        Column(modifier.fillMaxWidth().testTag(CarbonPlannerTags.CARD)) { body() }
    } else {
        TpCard(modifier.fillMaxWidth().testTag(CarbonPlannerTags.CARD), size = TpCardSize.Large) {
            Column(Modifier.padding(TravelTheme.spacing.lg)) { body() }
        }
    }
}

@Composable
private fun PlannerBody(
    rows: List<CarbonPlanRow>,
    chosen: Map<String, Double>,
    onChange: (Map<String, Double>) -> Unit,
    onReset: () -> Unit,
    onReplan: () -> Unit,
) {
    val locale = LocalConfiguration.current.locales[0]
    val current = CarbonPlanner.currentTotal(rows)
    val target = CarbonPlanner.targetTotal(rows, chosen)
    Column(verticalArrangement = Arrangement.spacedBy(TravelTheme.spacing.sm)) {
        Text(
            stringResource(R.string.results_carbon_planner_title),
            style = TravelTheme.typography.titleMedium,
            modifier = Modifier.semantics { heading() },
        )
        Text(
            stringResource(R.string.results_carbon_planner_sub),
            style = TravelTheme.typography.bodySmall,
            color = TravelTheme.colors.onSurfaceVariant,
        )
        Summary(current, target, locale)
        TotalSlider(rows, target, locale, onChange)
        HorizontalDivider(color = TravelTheme.colors.outlineVariant)
        val targets = CarbonPlanner.targets(rows, chosen)
        rows.forEach { row ->
            CategorySlider(row, targets.getValue(row.key), locale) { kg -> onChange(chosen + (row.key to kg)) }
        }
        val canReplan = CarbonPlanner.canReplan(rows, chosen)
        Row(horizontalArrangement = Arrangement.spacedBy(TravelTheme.spacing.sm), verticalAlignment = Alignment.CenterVertically) {
            TpButton(
                text = stringResource(R.string.results_carbon_planner_replan),
                onClick = onReplan,
                enabled = canReplan,
                variant = TpButtonVariant.Primary,
                modifier = Modifier.weight(1f).testTag(CarbonPlannerTags.REPLAN),
                tid = "results.carbon_planner_replan",
            )
            TpButton(
                text = stringResource(R.string.results_carbon_planner_reset),
                onClick = onReset,
                enabled = chosen.isNotEmpty(),
                variant = TpButtonVariant.Text,
                tid = "results.carbon_planner_reset",
            )
        }
        Text(
            stringResource(if (canReplan) R.string.results_carbon_planner_replan_hint else R.string.results_carbon_planner_no_cut),
            style = TravelTheme.typography.labelSmall,
            color = TravelTheme.colors.onSurfaceVariant,
        )
    }
}

/** Current → target, and the live difference ("−42 kg (−18 %)"), announced politely as the sliders move. */
@Composable
private fun Summary(current: Double, target: Double, locale: Locale) {
    val diff = target - current
    val percent = if (current > 0) (diff / current * PERCENT).roundToInt() else 0
    val cutting = diff < -CarbonPlanner.EPSILON_KG
    val deltaText =
        if (cutting) {
            stringResource(R.string.results_carbon_planner_delta, CarbonFormat.kg1(abs(diff), locale), abs(percent).toString())
        } else {
            stringResource(R.string.results_carbon_planner_delta_none)
        }
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(TravelTheme.spacing.md),
        verticalArrangement = Arrangement.spacedBy(TravelTheme.spacing.xxs),
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        Figure(R.string.results_carbon_planner_current, CarbonFormat.kg0(current, locale))
        Figure(R.string.results_carbon_planner_target, CarbonFormat.kg0(target, locale))
        Surface(
            shape = TravelShape.Pill,
            color = if (cutting) TravelTheme.extendedColors.successContainer else TravelTheme.colors.surfaceVariant,
            contentColor = if (cutting) TravelTheme.extendedColors.onSuccessContainer else TravelTheme.colors.onSurfaceVariant,
            modifier = Modifier.testTag(CarbonPlannerTags.DELTA).semantics { liveRegion = LiveRegionMode.Polite },
        ) {
            Text(
                deltaText,
                style = TravelTheme.typography.labelLarge,
                modifier = Modifier.padding(horizontal = TravelTheme.spacing.sm, vertical = TravelTheme.spacing.xxs),
            )
        }
    }
}

@Composable
private fun Figure(
    @StringRes label: Int,
    kg: String,
) {
    Column {
        Text(stringResource(label), style = TravelTheme.typography.labelMedium, color = TravelTheme.colors.onSurfaceVariant)
        Text(stringResource(R.string.results_carbon_planner_kg, kg), style = TravelTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
    }
}

/** The whole-trip slider: moving it spreads the cut over the categories in proportion to their headroom. */
@Composable
private fun TotalSlider(rows: List<CarbonPlanRow>, target: Double, locale: Locale, onChange: (Map<String, Double>) -> Unit) {
    val floor = CarbonPlanner.floorTotal(rows)
    val current = CarbonPlanner.currentTotal(rows)
    if (current - floor <= CarbonPlanner.EPSILON_KG) return
    val label = stringResource(R.string.results_carbon_planner_total)
    val valueText = stringResource(R.string.results_carbon_planner_slider_value, label, CarbonFormat.kg0(target, locale))
    Column {
        Text(label, style = TravelTheme.typography.labelLarge)
        TpSlider(
            value = target.toFloat().coerceIn(floor.toFloat(), current.toFloat()),
            onValueChange = { onChange(CarbonPlanner.withTotal(rows, it.toDouble())) },
            valueRange = floor.toFloat()..current.toFloat(),
            modifier = Modifier.fillMaxWidth().testTag(CarbonPlannerTags.slider(TOTAL_KEY)).semantics { stateDescription = valueText },
            tid = "results.carbon_planner_total",
        )
        RangeText(floor, current, locale)
    }
}

@Composable
private fun CategorySlider(row: CarbonPlanRow, value: Double, locale: Locale, onChange: (Double) -> Unit) {
    val label = categoryLabel(row.key)
    Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(label, style = TravelTheme.typography.labelLarge, modifier = Modifier.weight(1f))
            Text(
                stringResource(R.string.results_carbon_planner_of, CarbonFormat.kg1(value, locale), CarbonFormat.kg1(row.currentKg, locale)),
                style = TravelTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
            )
        }
        if (row.adjustable) {
            val valueText = stringResource(R.string.results_carbon_planner_slider_value, label, CarbonFormat.kg1(value, locale))
            TpSlider(
                value = value.toFloat(),
                onValueChange = { onChange(row.clamp(it.toDouble())) },
                valueRange = row.floorKg.toFloat()..row.currentKg.toFloat(),
                modifier = Modifier.fillMaxWidth().testTag(CarbonPlannerTags.slider(row.key)).semantics { stateDescription = valueText },
                tid = "results.carbon_planner_slider",
            )
            RangeText(row.floorKg, row.currentKg, locale, estimated = !row.fromHint)
        } else {
            Text(
                stringResource(
                    if (row.noteCode == NOTE_HOTEL_AVERAGE) R.string.results_carbon_planner_hotel_average else R.string.results_carbon_planner_fixed,
                ),
                style = TravelTheme.typography.bodySmall,
                color = TravelTheme.colors.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun RangeText(floor: Double, current: Double, locale: Locale, estimated: Boolean = false) {
    Text(
        stringResource(
            if (estimated) R.string.results_carbon_planner_range_rough else R.string.results_carbon_planner_range,
            CarbonFormat.kg1(floor, locale),
            CarbonFormat.kg1(current, locale),
        ),
        style = TravelTheme.typography.labelSmall,
        color = TravelTheme.colors.onSurfaceVariant,
    )
}

@Composable
private fun categoryLabel(key: String): String =
    when (key) {
        "flights" -> stringResource(CoreUiR.string.carbon_cat_flights)
        "stays" -> stringResource(CoreUiR.string.carbon_cat_stays)
        "ground" -> stringResource(CoreUiR.string.carbon_cat_ground)
        "food" -> stringResource(CoreUiR.string.carbon_cat_food)
        "activities" -> stringResource(CoreUiR.string.carbon_cat_activities)
        else -> key
    }

private const val PERCENT = 100
private const val TOTAL_KEY = "total"
private const val NOTE_HOTEL_AVERAGE = "hotel_country_average"
