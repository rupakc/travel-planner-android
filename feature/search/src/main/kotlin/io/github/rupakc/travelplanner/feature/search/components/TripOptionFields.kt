package io.github.rupakc.travelplanner.feature.search.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import io.github.rupakc.travelplanner.core.designsystem.component.TpChip
import io.github.rupakc.travelplanner.core.designsystem.component.TpSlider
import io.github.rupakc.travelplanner.core.designsystem.component.emojiFreeLabel
import io.github.rupakc.travelplanner.core.designsystem.component.tpSelectable
import io.github.rupakc.travelplanner.core.designsystem.theme.TravelShape
import io.github.rupakc.travelplanner.core.designsystem.theme.TravelTheme
import io.github.rupakc.travelplanner.core.domain.search.CarbonAppetiteBand
import io.github.rupakc.travelplanner.core.domain.search.carbonAppetiteBand
import io.github.rupakc.travelplanner.core.domain.search.normalizeTripType
import io.github.rupakc.travelplanner.core.domain.search.toggle
import io.github.rupakc.travelplanner.core.model.search.TravelSearchRequest
import io.github.rupakc.travelplanner.feature.search.R

/**
 * Web `TripTypeToggle`: "Round trip / One way" (`trip_type`) as a two-option segmented radio group. Each option is a
 * 48 dp radio (role + selected state for TalkBack, "1 of 2" from the selectable group); the chosen one lifts onto
 * a surface pill. Labels wrap at large font scales instead of truncating.
 */
@Composable
internal fun TripTypeSelector(value: String, onChange: (String) -> Unit, modifier: Modifier = Modifier) {
    val current = normalizeTripType(value)
    val groupLabel = stringResource(R.string.search_trip_type_label)
    val options =
        listOf(
            TravelSearchRequest.TRIP_ROUND to R.string.search_trip_round,
            TravelSearchRequest.TRIP_ONE_WAY to R.string.search_trip_one_way,
        )
    Row(
        modifier
            .fillMaxWidth()
            .clip(TravelShape.LargeCard)
            .background(TravelTheme.colors.surfaceVariant)
            .padding(TravelTheme.spacing.xs)
            .semantics { contentDescription = groupLabel }
            .selectableGroup()
            .testTag("search_trip_type"),
        horizontalArrangement = Arrangement.spacedBy(TravelTheme.spacing.xs),
    ) {
        options.forEach { (id, res) ->
            val selected = current == id
            val background by animateColorAsState(
                if (selected) TravelTheme.colors.surface else TravelTheme.colors.surfaceVariant,
                label = "tripTypeBackground",
            )
            Row(
                Modifier
                    .weight(1f)
                    .defaultMinSize(minHeight = TravelTheme.spacing.minTouchTarget)
                    .clip(TravelShape.LargeCard)
                    .background(background)
                    .tpSelectable(
                        tid = if (id == TravelSearchRequest.TRIP_ONE_WAY) "search.trip_type_one_way" else "search.trip_type_round_trip",
                        selected = selected,
                        role = Role.RadioButton,
                    ) { onChange(id) }
                    .padding(horizontal = TravelTheme.spacing.sm)
                    .testTag("search_trip_type_$id"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
            ) {
                RadioButton(selected = selected, onClick = null)
                Text(
                    stringResource(res),
                    style = TravelTheme.typography.labelLarge,
                    color = if (selected) TravelTheme.colors.onSurface else TravelTheme.colors.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}

/** The pickable transport mode → its chip label. */
private fun transportModeLabelRes(mode: String): Int =
    when (mode) {
        TravelSearchRequest.MODE_FLIGHT -> R.string.search_transport_flight
        TravelSearchRequest.MODE_TRAIN -> R.string.search_transport_train
        TravelSearchRequest.MODE_BUS -> R.string.search_transport_bus
        else -> R.string.search_transport_car
    }

/**
 * Web `TransportModePicker`: the "ways to get there" chips (flight/train/bus/car, no default). Multi-select; an empty
 * selection is today's flights-only search. The caller shows this only when `features.multimodal_transport` is on.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun TransportModePicker(selected: List<String>, onChange: (List<String>) -> Unit, modifier: Modifier = Modifier) {
    Column(modifier.testTag("search_transport_picker"), verticalArrangement = Arrangement.spacedBy(TravelTheme.spacing.sm)) {
        FieldGroupLabel(stringResource(R.string.search_transport_label))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(TravelTheme.spacing.sm)) {
            TravelSearchRequest.TRANSPORT_MODES.forEach { mode ->
                TpChip(
                    label = stringResource(transportModeLabelRes(mode)),
                    selected = mode in selected,
                    onClick = { onChange(selected.toggle(mode)) },
                    tid = "search.transport_$mode",
                )
            }
        }
    }
}

/** Helper line under the dates in one-way mode: the second date is when the stay ends, no return flight. */
@Composable
internal fun OneWayTripEndHelp(modifier: Modifier = Modifier) {
    Text(
        stringResource(R.string.search_trip_ends_help),
        style = TravelTheme.typography.bodySmall,
        color = TravelTheme.colors.onSurfaceVariant,
        modifier = modifier.semantics { liveRegion = LiveRegionMode.Polite }.testTag("search_trip_ends_help"),
    )
}

/**
 * Web "🌱 Carbon footprint" dial (`carbon_appetite`), modelled on [SerendipityDial]: 0–1 in 0.05 steps, the live
 * band label (Low-carbon · Balanced · Flexible), a one-line explainer that follows the band, and the end labels.
 */
@Composable
internal fun CarbonAppetiteDial(value: Double, onChange: (Double) -> Unit, modifier: Modifier = Modifier) {
    val band = carbonAppetiteBand(value)
    val bandLabel =
        stringResource(
            when (band) {
                CarbonAppetiteBand.LOW -> R.string.search_carbon_low
                CarbonAppetiteBand.BALANCED -> R.string.search_carbon_balanced
                CarbonAppetiteBand.FLEXIBLE -> R.string.search_carbon_flexible
            },
        )
    val explainer =
        stringResource(
            when (band) {
                CarbonAppetiteBand.LOW -> R.string.search_carbon_explainer_low
                CarbonAppetiteBand.BALANCED -> R.string.search_carbon_explainer_balanced
                CarbonAppetiteBand.FLEXIBLE -> R.string.search_carbon_explainer_flexible
            },
        )
    val dialLabel = stringResource(R.string.search_carbon_aria)
    Column(modifier) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            FieldGroupLabel(stringResource(R.string.search_carbon_label), Modifier.weight(1f))
            Text(bandLabel, style = TravelTheme.typography.labelLarge, color = TravelTheme.colors.primary)
        }
        TpSlider(
            value = value.toFloat(),
            onValueChange = { onChange(Math.round(it * CARBON_STEPS_PER_UNIT) / CARBON_STEPS_PER_UNIT) },
            steps = CARBON_SLIDER_STEPS,
            modifier =
                Modifier
                    .semantics {
                        contentDescription = dialLabel
                        stateDescription = emojiFreeLabel(bandLabel)
                    }.testTag("search_carbon_slider"),
            tid = "search.carbon_appetite_slider",
        )
        Row {
            Text(stringResource(R.string.search_carbon_start), style = TravelTheme.typography.labelSmall, color = TravelTheme.colors.onSurfaceVariant)
            Spacer(Modifier.weight(1f))
            Text(stringResource(R.string.search_carbon_end), style = TravelTheme.typography.labelSmall, color = TravelTheme.colors.onSurfaceVariant)
        }
        Text(
            explainer,
            style = TravelTheme.typography.bodySmall,
            color = TravelTheme.colors.onSurfaceVariant,
            modifier = Modifier.fillMaxWidth().padding(top = TravelTheme.spacing.xs).testTag("search_carbon_explainer"),
        )
    }
}

/** 0.05 steps → 19 intermediate stops (same as the Discovery style dial). */
private const val CARBON_SLIDER_STEPS = 19
private const val CARBON_STEPS_PER_UNIT = 20.0
