package io.github.rupakc.travelplanner.feature.results.sections.info

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import io.github.rupakc.travelplanner.core.model.section.BudgetCheck
import io.github.rupakc.travelplanner.core.model.section.StressFinding
import io.github.rupakc.travelplanner.core.ui.format.localUsd
import io.github.rupakc.travelplanner.feature.results.R
import kotlin.math.roundToLong
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.doubleOrNull

/*
 * The Trip Health Check's rule-based budget check, as sentences (web `utils/budgetCheck.js`).
 * `budget_check` and the `over_budget` finding come from the server's money ledger: arithmetic, never an
 * agent's opinion. The server sends codes and figures; the words are ours, so they follow the app language.
 * An older backend sends neither, and nothing extra shows. Nothing here is a badge.
 */

private const val ENGINE = "engine"
private const val OVER_BUDGET = "over_budget"
private const val CLASHES = "clashes"

/** One sentence on how the plan stands against the budget, or null when there is nothing sound to say. */
@Composable
internal fun budgetCheckSentence(check: BudgetCheck?): String? {
    val limit = check?.limit?.takeIf { it.isFinite() } ?: return null
    val lo = check.lo?.takeIf { it.isFinite() }
    val hi = check.hi?.takeIf { it.isFinite() }
    val range = if (lo != null && hi != null && hi.roundToLong() != lo.roundToLong()) "${localUsd(lo)}–${localUsd(hi)}" else lo?.let { localUsd(it) }
    val budget = localUsd(limit)
    return when (check.verdict) {
        "cannot_tell" -> stringResource(R.string.results_budget_check_cannot_tell, budget)

        "within" -> range?.let { stringResource(R.string.results_budget_check_within, it, budget) }

        "depends" -> range?.let { stringResource(R.string.results_budget_check_depends, it, budget) }

        // "over" and "may be over" speak of the cheapest options: the low end
        "may_be_over" -> lo?.let { stringResource(R.string.results_budget_check_may_be_over, localUsd(it), budget) }

        "over" -> lo?.let { stringResource(R.string.results_budget_check_over, budget, localUsd(it)) }

        else -> null
    }
}

private fun number(params: JsonObject?, key: String): Double? =
    (params?.get(key) as? JsonPrimitive)?.takeIf { !it.isString }?.doubleOrNull?.takeIf { it.isFinite() }

/** The total and the limit of a rule-based over-budget finding, or null for any other finding. */
private fun overBudgetFigures(f: StressFinding): Pair<Double, Double>? {
    if (f.origin != ENGINE || f.code != OVER_BUDGET) return null
    val total = number(f.params, "total") ?: return null
    val limit = number(f.params, "limit") ?: return null
    return total to limit
}

/** Rule-based findings in the app language, written from their code and figures; agent findings pass through. */
@Composable
internal fun localizedFindings(findings: List<StressFinding>): List<StressFinding> =
    findings.map { f ->
        val (total, limit) = overBudgetFigures(f) ?: return@map f
        val sure = f.certainty == CLASHES
        val title = stringResource(if (sure) R.string.results_engine_over_budget_title_sure else R.string.results_engine_over_budget_title_maybe)
        val detail = stringResource(R.string.results_engine_over_budget_detail, localUsd(total), localUsd(limit))
        f.copy(title = title, detail = detail, issue = detail)
    }
