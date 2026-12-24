package io.github.rupakc.travelplanner.core.ui.carbon

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import io.github.rupakc.travelplanner.core.designsystem.theme.TravelShape
import io.github.rupakc.travelplanner.core.designsystem.theme.TravelTheme
import io.github.rupakc.travelplanner.core.domain.carbon.CarbonDiet
import io.github.rupakc.travelplanner.core.model.carbon.CarbonCheckLever
import io.github.rupakc.travelplanner.core.model.carbon.CarbonTargetCheck
import io.github.rupakc.travelplanner.core.model.carbon.CarbonTargetState
import io.github.rupakc.travelplanner.core.ui.R
import kotlin.math.max
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/*
 * Did the re-planned trip meet its carbon targets? As sentences (web `utils/carbonTargetCheck.js`).
 * The server sends states, kilograms and lever codes; the words are ours. "Met" is always said as
 * "by our estimates". Nothing here is a badge.
 */

@StringRes
private fun leverRes(code: String?): Int? =
    when (code) {
        "economy_cabin" -> R.string.ui_carbon_lever_economy_cabin
        "nonstop" -> R.string.ui_carbon_lever_nonstop
        "rail" -> R.string.ui_carbon_lever_rail
        "share_rooms" -> R.string.ui_carbon_lever_share_rooms
        "public_transport" -> R.string.ui_carbon_lever_public_transport
        "walk_cycle" -> R.string.ui_carbon_lever_walk_cycle
        "intercity_rail" -> R.string.ui_carbon_lever_intercity_rail
        "skip_motorised" -> R.string.ui_carbon_lever_skip_motorised
        else -> null
    }

private fun dietOf(params: JsonObject?): CarbonDiet? {
    val wire = (params?.get("diet") as? JsonPrimitive)?.takeIf { it.isString }?.content ?: return null
    return CarbonDiet.entries.firstOrNull { it.wire == wire }
}

/** A lever's name in the app language from its code; the server's English label for a code we do not know. */
@Composable
internal fun leverName(code: String?, params: JsonObject?, fallback: String?): String {
    if (code == "diet") {
        val diet = dietOf(params) ?: return fallback.orEmpty()
        return stringResource(R.string.ui_carbon_lever_diet, dietLabel(diet))
    }
    return leverRes(code)?.let { stringResource(it) } ?: fallback.orEmpty()
}

@Composable
private fun leverName(lever: CarbonCheckLever): String {
    if (lever.code == "all" && lever.levers.isNotEmpty()) {
        val names = lever.levers.map { leverName(it.code, it.params, null) }.filter(String::isNotEmpty)
        if (names.isNotEmpty()) return names.joinToString(" + ")
    }
    return leverName(lever.code, lever.params, lever.label)
}

/** Whole kilograms of an overshoot, never "0 kg over" for a miss under half a kilogram. */
private fun overKg(state: CarbonTargetState): Double = max(1.0, state.overKg ?: 0.0)

/** The verdict sentences: [strong] for met/missed targets, [notes] for the rest; [missed] when any target was missed. */
private class CheckLines(val strong: List<String>, val notes: List<String>, val missed: Boolean)

/** Whether the total and each category target were met. */
@Composable
private fun verdictLines(check: CarbonTargetCheck, kg: (Double?) -> String): CheckLines {
    val strong = mutableListOf<String>()
    val notes = mutableListOf<String>()
    val total = check.total?.takeIf { it.targetKg != null }
    when (total?.state) {
        null -> {
            Unit
        }

        CarbonTargetState.MET -> {
            strong += stringResource(R.string.ui_carbon_check_met, kg(total.targetKg), kg(total.actualKg))
        }

        CarbonTargetState.MISSED -> {
            strong += stringResource(R.string.ui_carbon_check_missed, kg(total.targetKg), kg(total.actualKg), kg(overKg(total)))
        }

        else -> {
            notes += stringResource(R.string.ui_carbon_check_cannot_tell, kg(total.targetKg))
        }
    }
    val missedCategories = check.categories.filter { it.state == CarbonTargetState.MISSED && it.targetKg != null }
    missedCategories.forEach { c ->
        strong += stringResource(R.string.ui_carbon_check_cat_missed, categoryLabel(c.key), kg(c.actualKg), kg(overKg(c)), kg(c.targetKg))
    }
    return CheckLines(strong, notes, missed = total?.state == CarbonTargetState.MISSED || missedCategories.isNotEmpty())
}

/** The smallest change that would reach a missed target (or that none can), and what the figure leaves out. */
@Composable
private fun followUpNotes(check: CarbonTargetCheck, missed: Boolean, kg: (Double?) -> String): List<String> {
    val notes = mutableListOf<String>()
    val levers = check.levers.orEmpty()
    if (missed && check.reachable == false) {
        check.floorKg?.let { notes += stringResource(R.string.ui_carbon_check_unreachable, kg(it)) }
    } else if (missed && levers.isNotEmpty()) {
        val items =
            levers.mapNotNull { lever ->
                val name = leverName(lever).takeIf(String::isNotEmpty) ?: return@mapNotNull null
                val saving = lever.savingKg ?: return@mapNotNull null
                stringResource(R.string.ui_carbon_check_lever_item, name, kg(saving))
            }
        if (items.isNotEmpty()) notes += stringResource(R.string.ui_carbon_check_levers, items.joinToString("; "))
    }
    if (check.leftOut.isNotEmpty()) notes += stringResource(R.string.ui_carbon_check_left_out)
    if (check.flightMethods.size > 1) notes += stringResource(R.string.ui_carbon_check_mixed_flights)
    return notes
}

/**
 * The verdict under the footprint: nothing without a target; else whether the total and each category target
 * were met, the smallest change that would reach a missed one (or that none can), and what the figure leaves out.
 */
@Composable
internal fun CarbonTargetCheckView(check: CarbonTargetCheck?, modifier: Modifier = Modifier) {
    check ?: return
    val locale = currentCarbonLocale()
    val kg: (Double?) -> String = { CarbonFormat.kg0(it ?: 0.0, locale) }
    val lines = verdictLines(check, kg)
    if (lines.strong.isEmpty() && lines.notes.isEmpty()) return
    val strong = lines.strong
    val notes = lines.notes + followUpNotes(check, lines.missed, kg)

    Surface(
        modifier.padding(top = TravelTheme.spacing.sm).fillMaxWidth().testTag("carbon_target_check").semantics { liveRegion = LiveRegionMode.Polite },
        shape = TravelShape.ItemCard,
        color = TravelTheme.colors.surfaceVariant,
        contentColor = TravelTheme.colors.onSurfaceVariant,
    ) {
        Column(
            Modifier.padding(horizontal = TravelTheme.spacing.sm, vertical = TravelTheme.spacing.xs),
            verticalArrangement = Arrangement.spacedBy(TravelTheme.spacing.xxs),
        ) {
            strong.forEach { Text(it, style = TravelTheme.typography.bodySmall, fontWeight = FontWeight.Medium, color = TravelTheme.colors.onSurface) }
            notes.forEach { Text(it, style = TravelTheme.typography.bodySmall) }
        }
    }
}
