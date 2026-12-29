package io.github.rupakc.travelplanner.feature.results.sections.info

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Info
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import io.github.rupakc.travelplanner.feature.results.R

/**
 * A subtle, honest info note shown at the top of a per-city list section when the backend reports (via the
 * additive `missing_cities` field, server-side `coverage.py`) that one or more requested stops came back with
 * zero items — e.g. "No results found for Singapore" on a Berlin → Singapore → Fiji trip whose Singapore stop
 * was empty. Parity with the web coverage note.
 *
 * It renders nothing when [cities] is empty (single-city trips, nothing missing, or an older backend), so every
 * section can call it unconditionally. Styled as a non-error [Tone.Info] [Callout] (muted info container, a small
 * info icon, wrapping text) — deliberately NOT an error/red style and NOT a verification chip, so an empty stop
 * reads as "we looked and found nothing here", never as a failure.
 */
@Composable
internal fun MissingCitiesNote(cities: List<String>, modifier: Modifier = Modifier) {
    val shown = cities.map { it.trim() }.filter { it.isNotEmpty() }
    if (shown.isEmpty()) return
    Callout(
        text = stringResource(R.string.results_missing_cities, shown.joinToString(", ")),
        modifier = modifier,
        tone = Tone.Info,
        icon = Icons.Filled.Info,
    )
}
