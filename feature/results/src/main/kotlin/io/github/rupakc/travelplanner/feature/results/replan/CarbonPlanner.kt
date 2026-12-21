package io.github.rupakc.travelplanner.feature.results.replan

import io.github.rupakc.travelplanner.core.domain.carbon.CarbonView
import io.github.rupakc.travelplanner.core.model.carbon.CarbonFootprint
import io.github.rupakc.travelplanner.feature.results.ReplanPatch
import kotlin.math.roundToLong

/**
 * One slider of the Carbon planner. [key] is the footprint category (`flights`, `stays`, `ground`, `food`,
 * `activities`), [targetKey] the search request's `carbon_targets` key (`ground` → `transport`). The slider runs from
 * [floorKg] (the realistic floor: every published lever at once, or 30 % of today without a hint) to [currentKg].
 */
data class CarbonPlanRow(
    val key: String,
    val targetKey: String,
    val currentKg: Double,
    val floorKg: Double,
    /** From the server's `targets_hint` (true) or the 30 %–100 % fallback (false). */
    val fromHint: Boolean,
    /** The hint's `note_code`, e.g. `hotel_country_average` (hotel factors are country averages: no lever). */
    val noteCode: String? = null,
) {
    /** False when there is no lower-carbon lever to count (e.g. hotels: DESNZ factors are country averages). */
    val adjustable: Boolean get() = currentKg - floorKg > CarbonPlanner.EPSILON_KG

    /** [kg] kept inside this row's range. */
    fun clamp(kg: Double): Double = if (kg.isFinite()) kg.coerceIn(floorKg, currentKg) else currentKg
}

/**
 * Pure rules of the Carbon planner (web Carbon planner, #8): per-category ranges, the total, the live delta, the
 * Carbon footprint dial for a re-plan, and the [ReplanPatch] it sends. Whole-trip kg CO2e; every number is an estimate.
 */
object CarbonPlanner {
    /** Below this many kg a difference is noise (rounding of the server's 0.1 kg values). */
    const val EPSILON_KG = 0.05

    /** Floor of a category without a server hint: 30 % of today. */
    const val FALLBACK_FLOOR_SHARE = 0.3

    /** Cutting this share of the footprint moves the dial from flexible (1.0) to low (0.0) (backend `APPETITE_FULL_CUT`). */
    const val APPETITE_FULL_CUT = 0.45

    /** The dial when nothing is known about the request (the search default). */
    const val DEFAULT_APPETITE = 0.5

    private const val HUNDREDTHS = 100.0
    private const val TENTHS = 10.0

    private val TARGET_KEY = mapOf("flights" to "flights", "stays" to "stays", "ground" to "transport", "food" to "food", "activities" to "activities")

    /** The planner's rows in the backend's fixed category order, only categories with something counted (> 0 kg). */
    fun rows(footprint: CarbonFootprint): List<CarbonPlanRow> {
        val hints = footprint.targetsHint?.categories.orEmpty().filter { it.key != null }.associateBy { it.key }
        val counted = footprint.categories.associateBy { it.key }
        return CarbonView.CATEGORY_KEYS.mapNotNull { key ->
            val hint = hints[key]
            val hintCurrent = hint?.currentKg?.takeIf { it.isFinite() && it > 0 }
            val current = hintCurrent ?: counted[key]?.kg?.takeIf { it.isFinite() && it > 0 } ?: return@mapNotNull null
            val hintFloor = hint?.floorKg?.takeIf { hintCurrent != null && it.isFinite() && it >= 0 }
            CarbonPlanRow(
                key = key,
                targetKey = hint?.targetKey?.takeIf { it.isNotBlank() } ?: TARGET_KEY.getValue(key),
                currentKg = current,
                floorKg = (hintFloor ?: (current * FALLBACK_FLOOR_SHARE)).coerceAtMost(current),
                fromHint = hintFloor != null,
                noteCode = hint?.noteCode?.takeIf { it.isNotBlank() },
            )
        }
    }

    /** Each row's target: the user's value (clamped to its range) or today's figure. */
    fun targets(rows: List<CarbonPlanRow>, chosen: Map<String, Double>): Map<String, Double> =
        rows.associate { row -> row.key to (chosen[row.key]?.let(row::clamp) ?: row.currentKg) }

    fun currentTotal(rows: List<CarbonPlanRow>): Double = rows.sumOf { it.currentKg }

    fun floorTotal(rows: List<CarbonPlanRow>): Double = rows.sumOf { it.floorKg }

    fun targetTotal(rows: List<CarbonPlanRow>, chosen: Map<String, Double>): Double = targets(rows, chosen).values.sum()

    /**
     * Moves the whole-trip slider to [total]: every adjustable row gives up the same share of its own headroom
     * (current − floor), so the realistic floors are never crossed and the split stays proportional.
     */
    fun withTotal(rows: List<CarbonPlanRow>, total: Double): Map<String, Double> {
        val current = currentTotal(rows)
        val headroom = current - floorTotal(rows)
        if (headroom <= EPSILON_KG || !total.isFinite()) return rows.associate { it.key to it.currentKg }
        val share = ((current - total) / headroom).coerceIn(0.0, 1.0)
        return rows.associate { row -> row.key to row.currentKg - (row.currentKg - row.floorKg) * share }
    }

    /** The cut asked for, 0..1 (0 = none). */
    fun reduction(current: Double, target: Double): Double =
        if (current <= 0 || !current.isFinite() || !target.isFinite()) 0.0 else (1 - target / current).coerceIn(0.0, 1.0)

    /**
     * The Carbon footprint dial for the re-plan (same rule as the web and the backend's `suggested_appetite`):
     * the server's [suggested] value when it sent one, else `clamp(1 − cut / 0.45, 0, 1)`; never looser than the
     * dial the traveller already chose ([requestAppetite]), so a carbon re-plan only ever tightens the preference.
     */
    fun appetite(current: Double, target: Double, requestAppetite: Double?, suggested: Double? = null): Double {
        val fromCut =
            suggested?.takeIf { it.isFinite() }?.coerceIn(0.0, 1.0)
                ?: (1 - reduction(current, target) / APPETITE_FULL_CUT).coerceIn(0.0, 1.0)
        val mine = requestAppetite?.takeIf { it.isFinite() }?.coerceIn(0.0, 1.0) ?: DEFAULT_APPETITE
        return (minOf(fromCut, mine) * HUNDREDTHS).roundToLong() / HUNDREDTHS
    }

    /** True when the targets ask for a real cut (a re-plan without one would change nothing). */
    fun canReplan(rows: List<CarbonPlanRow>, chosen: Map<String, Double>): Boolean =
        rows.isNotEmpty() && currentTotal(rows) - targetTotal(rows, chosen) > EPSILON_KG

    /** The re-plan request: whole-trip target, per-category targets (request keys) and the dial; null without a cut. */
    fun patch(
        rows: List<CarbonPlanRow>,
        chosen: Map<String, Double>,
        requestAppetite: Double?,
        suggestedAppetite: Double? = null,
    ): ReplanPatch? {
        if (!canReplan(rows, chosen)) return null
        val targets = targets(rows, chosen)
        val total = targets.values.sum()
        return ReplanPatch(
            carbonTargetKg = tenths(total),
            carbonTargets = rows.associate { row -> row.targetKey to tenths(targets.getValue(row.key)) },
            carbonAppetite = appetite(currentTotal(rows), total, requestAppetite, suggestedAppetite),
        )
    }

    private fun tenths(kg: Double): Double = (kg * TENTHS).roundToLong() / TENTHS
}
