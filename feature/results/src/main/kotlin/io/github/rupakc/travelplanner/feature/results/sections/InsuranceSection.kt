package io.github.rupakc.travelplanner.feature.results.sections

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import io.github.rupakc.travelplanner.core.model.section.InsuranceData
import io.github.rupakc.travelplanner.feature.results.sections.info.InsuranceBody

/**
 * Destination-specific travel insurance, ranked best-first by personalization; a list selection in My Plan
 * (each plan can be added), with provider links and a thorough View details sheet (web InsuranceSection).
 */
@Composable
internal fun InsuranceSectionContent(data: InsuranceData, actions: SectionActions, modifier: Modifier = Modifier) {
    InsuranceBody(data, actions::isSelected, actions::onToggle, actions::onOpenLink, modifier)
}
