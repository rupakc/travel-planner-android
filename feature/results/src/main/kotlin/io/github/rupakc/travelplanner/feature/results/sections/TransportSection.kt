package io.github.rupakc.travelplanner.feature.results.sections

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import io.github.rupakc.travelplanner.core.model.section.TransportData
import io.github.rupakc.travelplanner.feature.results.sections.info.TransportJourneyBody

/**
 * "How to get there" section (web TransportSection): per-leg journey options, station hints and notes. Read-only in
 * this phase, so it takes no [SectionActions] — adding an option to My Plan arrives with the transport plan item.
 */
@Composable
internal fun TransportSectionContent(data: TransportData, modifier: Modifier = Modifier) {
    TransportJourneyBody(data, modifier)
}
