package io.github.rupakc.travelplanner.feature.results.ui

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import io.github.rupakc.travelplanner.core.designsystem.component.readsWithoutEmoji
import io.github.rupakc.travelplanner.core.designsystem.theme.TravelTheme
import io.github.rupakc.travelplanner.core.domain.search.CarbonAppetiteBand
import io.github.rupakc.travelplanner.core.domain.search.SerendipityStyle
import io.github.rupakc.travelplanner.core.domain.search.carbonAppetiteBand
import io.github.rupakc.travelplanner.core.domain.search.serendipityStyle
import io.github.rupakc.travelplanner.core.model.search.TravelSearchRequest
import io.github.rupakc.travelplanner.core.model.section.SectionId
import io.github.rupakc.travelplanner.core.ui.CollapsibleCard
import io.github.rupakc.travelplanner.core.ui.format.localPrice
import io.github.rupakc.travelplanner.core.ui.watch.currentLocale
import io.github.rupakc.travelplanner.feature.results.R
import io.github.rupakc.travelplanner.feature.results.sections.commerce.ChipRow
import io.github.rupakc.travelplanner.feature.results.sections.commerce.Pill
import io.github.rupakc.travelplanner.feature.results.sections.commerce.formatDate

/**
 * The Search Criteria recap card — web parity with the Results page's Search Criteria panel. A collapsible,
 * read-only summary of every field the search was run with, closed by default, grouped and chipped like the
 * search form. All labels mirror the form's copy; the airport codes resolve to city names through [placeNames].
 */
@Composable
internal fun SearchCriteriaCard(request: TravelSearchRequest, placeNames: Map<String, String>, modifier: Modifier = Modifier) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    CollapsibleCard(
        title = stringResource(R.string.results_criteria_title),
        expanded = expanded,
        onToggle = { expanded = !expanded },
        accent = TravelTheme.sectionAccents[SectionId.ITINERARY],
        modifier = modifier,
        tid = "results.search_criteria_toggle",
        showSectionFooter = true,
    ) {
        SearchCriteriaBody(request, placeNames)
    }
}

@Composable
private fun SearchCriteriaBody(request: TravelSearchRequest, names: Map<String, String>) {
    val locale = currentLocale()
    Column(verticalArrangement = Arrangement.spacedBy(TravelTheme.spacing.md)) {
        CriteriaGroup(stringResource(R.string.results_criteria_trip_type)) { Pill(tripTypeLabel(request.tripType)) }
        CriteriaGroup(stringResource(R.string.results_criteria_from)) { CriteriaValue(placeName(request.origin, names)) }
        CriteriaGroup(stringResource(R.string.results_criteria_to)) {
            if (request.isMultiCity) {
                ChipRow {
                    request.destinations.orEmpty().forEachIndexed { i, stop ->
                        Pill(stopLabel(stop, request.destinationNights?.getOrNull(i), names))
                    }
                }
            } else {
                CriteriaValue(request.destinationName(names))
            }
        }
        val dates = listOfNotNull(formatDate(request.departureDate, locale), formatDate(request.returnDate, locale)).joinToString(" – ")
        if (dates.isNotBlank()) CriteriaGroup(stringResource(R.string.detail_f_dates)) { CriteriaValue(dates) }
        TravellersGroup(request)
        request.budgetUsd?.takeIf { it > 0 }?.let { CriteriaGroup(stringResource(R.string.results_criteria_budget)) { CriteriaValue(localPrice(it)) } }
        CriteriaGroup(stringResource(R.string.results_criteria_nationality)) { CriteriaValue(request.nationality) }
        ChipGroup(R.string.results_criteria_permits, request.residencePermits) { Pill(it) }
        ChipGroup(R.string.results_criteria_visas, request.existingVisas) { Pill(it) }
        ChipGroup(R.string.results_criteria_interests, request.interests) { Pill(interestLabel(it)) }
        CriteriaGroup(stringResource(R.string.results_criteria_discovery_style)) { Pill(styleLabel(request.serendipity)) }
        CriteriaGroup(stringResource(R.string.results_criteria_carbon)) { Pill(carbonLabel(request.carbonAppetite)) }
        CriteriaGroup(stringResource(R.string.results_criteria_pace)) { Pill(paceLabel(request.pace)) }
        ChipGroup(R.string.results_criteria_accessibility, request.accessibilityNeeds) { Pill(accessLabel(it)) }
    }
}

/** A labelled field group: the field label over its value(s), spaced like the search form. */
@Composable
private fun CriteriaGroup(label: String, content: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(TravelTheme.spacing.xs)) {
        Text(
            label,
            style = TravelTheme.typography.labelMedium,
            color = TravelTheme.colors.onSurfaceVariant,
            modifier = Modifier.readsWithoutEmoji(label),
        )
        content()
    }
}

@Composable
private fun CriteriaValue(value: String) {
    Text(value, style = TravelTheme.typography.bodyMedium)
}

/** A field group whose value is a chip row; nothing is shown when [items] is empty (optional fields). */
@Composable
private fun ChipGroup(
    @StringRes labelRes: Int,
    items: List<String>,
    chip: @Composable (String) -> Unit,
) {
    if (items.isEmpty()) return
    CriteriaGroup(stringResource(labelRes)) { ChipRow { items.forEach { chip(it) } } }
}

@Composable
private fun TravellersGroup(request: TravelSearchRequest) {
    val total = request.numTravelers.coerceAtLeast(1)
    CriteriaGroup(stringResource(R.string.results_criteria_travelers)) {
        CriteriaValue(pluralStringResource(R.plurals.results_travellers, total, total))
        val breakdown =
            listOf(
                R.string.results_criteria_adults to request.adults,
                R.string.results_criteria_children to request.children,
                R.string.results_criteria_seniors to request.seniors,
                R.string.results_criteria_infants to request.infants,
            ).filter { it.second > 0 }
        if (breakdown.isNotEmpty()) {
            ChipRow { breakdown.forEach { (res, count) -> Pill(stringResource(R.string.results_criteria_count, stringResource(res), count)) } }
        }
    }
}

/** A multi-city stop as "City" or "City · N nights" (nights optional; blank means the backend splits them). */
@Composable
private fun stopLabel(stop: String, nights: Int?, names: Map<String, String>): String {
    val name = placeName(stop, names)
    return if (nights != null && nights > 0) name + " · " + pluralStringResource(R.plurals.results_criteria_nights, nights, nights) else name
}

@Composable
private fun tripTypeLabel(type: String): String =
    stringResource(if (type == TravelSearchRequest.TRIP_ONE_WAY) R.string.results_criteria_trip_one_way else R.string.results_criteria_trip_round)

@Composable
private fun paceLabel(pace: String): String =
    stringResource(
        when (pace) {
            TravelSearchRequest.PACE_RELAXED -> R.string.results_criteria_pace_relaxed
            TravelSearchRequest.PACE_PACKED -> R.string.results_criteria_pace_packed
            else -> R.string.results_criteria_pace_balanced
        },
    )

@Composable
private fun styleLabel(value: Double): String =
    stringResource(
        when (serendipityStyle(value)) {
            SerendipityStyle.CLASSICS -> R.string.results_criteria_style_classics
            SerendipityStyle.HIDDEN_GEMS -> R.string.results_criteria_style_gems
            SerendipityStyle.BALANCED -> R.string.results_criteria_style_balanced
        },
    )

@Composable
private fun carbonLabel(value: Double): String =
    stringResource(
        when (carbonAppetiteBand(value)) {
            CarbonAppetiteBand.LOW -> R.string.results_criteria_carbon_low
            CarbonAppetiteBand.FLEXIBLE -> R.string.results_criteria_carbon_flexible
            CarbonAppetiteBand.BALANCED -> R.string.results_criteria_carbon_balanced
        },
    )

// interestLabel(id) is reused from FilterSheets.kt (same package): identical id → results_interest_* mapping.

@Composable
private fun accessLabel(id: String): String {
    val res =
        when (id) {
            "wheelchair" -> R.string.results_criteria_access_wheelchair
            "visual_impairment" -> R.string.results_criteria_access_visual
            "hearing_impairment" -> R.string.results_criteria_access_hearing
            "cognitive_disability" -> R.string.results_criteria_access_cognitive
            else -> null
        }
    return res?.let { stringResource(it) } ?: id
}
