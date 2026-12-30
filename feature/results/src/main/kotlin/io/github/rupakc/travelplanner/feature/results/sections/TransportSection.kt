package io.github.rupakc.travelplanner.feature.results.sections

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import io.github.rupakc.travelplanner.core.model.section.TransportData
import io.github.rupakc.travelplanner.feature.results.sections.info.TransportJourneyBody

/**
 * "How to get there" section (web TransportSection): per-leg journey options, station hints and notes. Each option
 * can be added to My Plan (a [io.github.rupakc.travelplanner.core.model.plan.PlanItem.JourneyItem]) via [actions].
 */
@Composable
internal fun TransportSectionContent(data: TransportData, actions: SectionActions, modifier: Modifier = Modifier) {
    TransportJourneyBody(data, actions, modifier)
}
