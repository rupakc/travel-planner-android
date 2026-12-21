package io.github.rupakc.travelplanner.feature.results

import io.github.rupakc.travelplanner.core.model.search.SelectedOptimization
import io.github.rupakc.travelplanner.core.model.search.TravelSearchRequest
import kotlin.math.roundToLong

/**
 * What a results tool asks a re-plan to change (web `handleReplanWith(patch)`): the Carbon planner sends the carbon
 * fields, Trip Optimization sends [optimizations], the Budget planner sends [budgetUsd]. Null fields keep the
 * request's current value. Batch-4 #4 accumulates one such patch per Studio section into a single page-level
 * pending patch ([merge]) so any Re-plan button sends the union of every pending edit, not just its own section's.
 *
 * - [carbonTargetKg]: whole-trip CO2e target in kg (`carbon_target_kg`).
 * - [carbonTargets]: per-category kg targets keyed `flights`, `stays`, `transport`, `activities`, `food` (`carbon_targets`).
 * - [carbonAppetite]: the Carbon footprint dial 0 (minimise) .. 1 (flexible) (`carbon_appetite`).
 * - [optimizations]: the Trip Optimization suggestions the traveller selected (`optimizations`, at most 12).
 * - [budgetUsd]: the Budget planner's new total (`budget_usd`).
 */
data class ReplanPatch(
    val carbonTargetKg: Double? = null,
    val carbonTargets: Map<String, Double>? = null,
    val carbonAppetite: Double? = null,
    val optimizations: List<SelectedOptimization>? = null,
    val budgetUsd: Double? = null,
) {
    /**
     * This patch with [other]'s non-null fields layered on top (batch-4 #4): [other] is the fresher edit and wins
     * where both set a field, while every field only one of them set is kept, so a Re-plan carries the union of
     * all pending Studio edits.
     */
    fun merge(other: ReplanPatch): ReplanPatch =
        ReplanPatch(
            carbonTargetKg = other.carbonTargetKg ?: carbonTargetKg,
            carbonTargets = other.carbonTargets ?: carbonTargets,
            carbonAppetite = other.carbonAppetite ?: carbonAppetite,
            optimizations = other.optimizations ?: optimizations,
            budgetUsd = other.budgetUsd ?: budgetUsd,
        )
}

/** Pure application of a [ReplanPatch] onto the search on screen (unit-tested; the ViewModel only re-runs it). */
object Replans {
    /** The backend keeps at most this many `optimizations`. */
    const val MAX_OPTIMIZATIONS = 12

    /** Keys the backend reads in `carbon_targets` (anything else is dropped here, as there). */
    val CARBON_TARGET_KEYS: Set<String> = setOf("flights", "stays", "transport", "activities", "food")

    private const val TENTHS = 10.0

    /**
     * [request] with [patch] applied, or null when the patch carries nothing usable (no re-run then).
     * Carbon fields apply only when [carbonAllowed] (`features.carbon_replan`), optimizations only when
     * [optimizationsAllowed] (`features.optimization_replan`); an older backend would ignore them anyway.
     * Unusable values (not finite, negative, blank ids or titles, unknown target keys) are dropped, never guessed;
     * kg are rounded to 0.1, the dial is clamped to 0..1, optimizations are de-duplicated by id and capped at
     * [MAX_OPTIMIZATIONS]. A re-plan replaces the previous selection of the same kind and keeps the other kind.
     */
    fun apply(
        request: TravelSearchRequest,
        patch: ReplanPatch,
        carbonAllowed: Boolean = true,
        optimizationsAllowed: Boolean = true,
    ): TravelSearchRequest? {
        var next = request
        var used = false
        if (carbonAllowed) {
            patch.carbonTargetKg?.takeIf { it.isFinite() && it >= 0 }?.let {
                next = next.copy(carbonTargetKg = tenths(it))
                used = true
            }
            cleanTargets(patch.carbonTargets)?.let {
                next = next.copy(carbonTargets = it)
                used = true
            }
            patch.carbonAppetite?.takeIf { it.isFinite() }?.let {
                next = next.copy(carbonAppetite = it.coerceIn(0.0, 1.0))
                used = true
            }
        }
        if (optimizationsAllowed) {
            cleanOptimizations(patch.optimizations)?.let {
                next = next.copy(optimizations = it)
                used = true
            }
        }
        patch.budgetUsd?.takeIf { it.isFinite() && it > 0 }?.let {
            next = next.copy(budgetUsd = it)
            used = true
        }
        return next.takeIf { used }
    }

    private fun cleanTargets(targets: Map<String, Double>?): Map<String, Double>? =
        targets
            ?.filter { (key, kg) -> key in CARBON_TARGET_KEYS && kg.isFinite() && kg >= 0 }
            ?.mapValues { (_, kg) -> tenths(kg) }
            ?.takeIf { it.isNotEmpty() }

    private fun cleanOptimizations(list: List<SelectedOptimization>?): List<SelectedOptimization>? =
        list
            ?.filter { it.id.isNotBlank() && it.title.isNotBlank() }
            ?.distinctBy { it.id }
            ?.take(MAX_OPTIMIZATIONS)
            ?.takeIf { it.isNotEmpty() }

    private fun tenths(kg: Double): Double = (kg * TENTHS).roundToLong() / TENTHS
}
