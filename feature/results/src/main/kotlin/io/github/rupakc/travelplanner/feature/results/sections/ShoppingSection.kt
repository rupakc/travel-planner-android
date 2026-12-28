package io.github.rupakc.travelplanner.feature.results.sections

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import io.github.rupakc.travelplanner.core.model.section.ShoppingData
import io.github.rupakc.travelplanner.feature.results.sections.info.ShoppingBody

/**
 * Shopping Avenue: markets, districts and stores to shop at, and things worth buying — each with a
 * category, price note, local-impact flag, badges, "View details" (detail sheet) and Add (web ShoppingAvenueSection).
 */
@Composable
internal fun ShoppingSectionContent(data: ShoppingData, actions: SectionActions, modifier: Modifier = Modifier) {
    ShoppingBody(data, actions::isSelected, actions::onToggle, actions::onOpenLink, modifier)
}
