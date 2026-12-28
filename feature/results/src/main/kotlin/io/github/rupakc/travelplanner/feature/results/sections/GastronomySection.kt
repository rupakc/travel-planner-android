package io.github.rupakc.travelplanner.feature.results.sections

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import io.github.rupakc.travelplanner.core.model.section.GastronomyData
import io.github.rupakc.travelplanner.feature.results.sections.info.GastronomyBody

/**
 * Gastronomy: dining and food exploration — restaurants and eateries grouped by kind (fine dining, local and
 * international chains, street food), a Michelin / world-renowned highlight when there is one, street-food
 * markets, must-try local dishes, and food-ordering apps. Each eatery card carries cuisine/diet/calorie/carbon/
 * price pills, rating, a trust badge, "View details" (detail sheet) and Add (web GastronomySection).
 */
@Composable
internal fun GastronomySectionContent(data: GastronomyData, actions: SectionActions, modifier: Modifier = Modifier) {
    GastronomyBody(data, actions::isSelected, actions::onToggle, actions::onOpenLink, modifier)
}
