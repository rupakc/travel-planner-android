package io.github.rupakc.travelplanner.feature.results.sections

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import io.github.rupakc.travelplanner.core.model.section.WeatherData
import io.github.rupakc.travelplanner.feature.results.sections.info.WeatherBody

/**
 * Weather: one full-width, column-aligned row per day (day · icon · conditions · low–high range ·
 * rain · wind; two lines on compact widths or large font scales), poor days tinted and marked,
 * multi-city groups, the climate-estimate note and the poor-weather alert (web WeatherForecast).
 */
@Suppress("UnusedParameter") // read-only section: no plan actions
@Composable
internal fun WeatherSectionContent(data: WeatherData, actions: SectionActions, modifier: Modifier = Modifier) {
    WeatherBody(data, modifier)
}
