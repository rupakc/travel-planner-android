package io.github.rupakc.travelplanner.feature.results.sections

import androidx.annotation.PluralsRes
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import io.github.rupakc.travelplanner.core.designsystem.component.TpButton
import io.github.rupakc.travelplanner.core.designsystem.component.TpButtonVariant
import io.github.rupakc.travelplanner.core.designsystem.theme.TravelTheme
import io.github.rupakc.travelplanner.core.model.section.SectionId
import io.github.rupakc.travelplanner.core.ui.format.localPrice
import io.github.rupakc.travelplanner.feature.results.OverBudgetNote
import io.github.rupakc.travelplanner.feature.results.R

/**
 * Results within the budget (web `WithinBudget`): one plain sentence saying how many items of [section] cost the
 * party more than the whole trip budget and are left out of the list, with a text button to show them (and to
 * hide them again). When not one item fits, the sentence says so and the cheapest few stay. Never a badge.
 */
@Composable
internal fun OverBudgetSentence(section: SectionId, note: OverBudgetNote, onShow: (Boolean) -> Unit, modifier: Modifier = Modifier) {
    val budget = localPrice(note.budgetUsd)
    val sentence =
        when {
            note.allOver && note.hidden > 0 -> stringResource(R.string.results_within_budget_none_fits_cheapest, budget)
            note.allOver -> stringResource(R.string.results_within_budget_none_fits, budget)
            note.hidden > 0 -> pluralStringResource(hiddenSentence(section), note.hidden, note.hidden, budget)
            else -> pluralStringResource(shownSentence(section), note.over, note.over, budget)
        }
    Column(modifier.fillMaxWidth().testTag("over_budget_${section.name}")) {
        Text(
            sentence,
            style = TravelTheme.typography.bodySmall,
            color = TravelTheme.colors.onSurfaceVariant,
            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
        )
        // Nothing to toggle when not one item fits and every one is already on screen
        if (note.hidden > 0 || note.revealed) {
            TpButton(
                text =
                    stringResource(
                        when {
                            note.revealed -> R.string.results_within_budget_hide
                            note.allOver -> R.string.results_within_budget_show_all
                            else -> R.string.results_within_budget_show
                        },
                    ),
                onClick = { onShow(!note.revealed) },
                variant = TpButtonVariant.Text,
                tid = if (note.revealed) "results.over_budget_hide" else "results.over_budget_show",
            )
        }
    }
}

@PluralsRes
private fun hiddenSentence(section: SectionId): Int =
    when (section) {
        SectionId.FLIGHTS -> R.plurals.results_within_budget_hidden_flights
        SectionId.ACTIVITIES -> R.plurals.results_within_budget_hidden_activities
        SectionId.PLACES_TO_SEE -> R.plurals.results_within_budget_hidden_places
        SectionId.EVENTS -> R.plurals.results_within_budget_hidden_events
        else -> R.plurals.results_within_budget_hidden_hotels
    }

@PluralsRes
private fun shownSentence(section: SectionId): Int =
    when (section) {
        SectionId.FLIGHTS -> R.plurals.results_within_budget_shown_flights
        SectionId.ACTIVITIES -> R.plurals.results_within_budget_shown_activities
        SectionId.PLACES_TO_SEE -> R.plurals.results_within_budget_shown_places
        SectionId.EVENTS -> R.plurals.results_within_budget_shown_events
        else -> R.plurals.results_within_budget_shown_hotels
    }
