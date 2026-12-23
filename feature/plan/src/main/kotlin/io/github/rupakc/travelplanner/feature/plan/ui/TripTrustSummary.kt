package io.github.rupakc.travelplanner.feature.plan.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.rupakc.travelplanner.core.designsystem.component.TpCard
import io.github.rupakc.travelplanner.core.designsystem.theme.TravelTheme
import io.github.rupakc.travelplanner.core.domain.plan.PlanTrust
import io.github.rupakc.travelplanner.feature.plan.R

private val BarHeight = 10.dp
private val TrustIcon = 14.dp

/**
 * Trip-level trust rollup for the My Plan drawer and the plan detail view (web `TripTrustSummary`). Reads the
 * verification already carried by the selected items ([PlanTrust]) — nothing is fetched or invented — and states
 * how much of the plan is independently confirmed, how many prices are estimates, and whether visa / emergency
 * facts come from official sources. Renders nothing when no verifiable items are selected (same convention as the
 * cost card). (The web keeps a note-free "plain" variant for its printed plan; Android has no print/PDF surface,
 * so only the full card exists here.)
 */
@Composable
internal fun TripTrustSummary(trust: PlanTrust, modifier: Modifier = Modifier) {
    if (trust.total == 0) return
    val fraction = (trust.confirmed.toFloat() / trust.total).coerceIn(0f, 1f)
    val confirmed = stringResource(R.string.plan_trust_confirmed, trust.confirmed, trust.total)
    TpCard(modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(TravelTheme.spacing.xs)) {
            Icon(Icons.Filled.CheckCircle, contentDescription = null, tint = TravelTheme.extendedColors.success, modifier = Modifier.size(TrustIcon))
            Text(
                stringResource(R.string.plan_trust_heading),
                style = TravelTheme.typography.labelLarge,
                color = TravelTheme.colors.onSurfaceVariant,
                modifier = Modifier.semantics { heading() },
            )
        }
        Spacer(Modifier.height(TravelTheme.spacing.sm))
        // Confirmed / total bar; the bar itself is one described-as-text region for TalkBack.
        Box(
            Modifier
                .fillMaxWidth()
                .height(BarHeight)
                .clip(CircleShape)
                .background(TravelTheme.colors.surfaceVariant)
                .clearAndSetSemantics { contentDescription = confirmed },
        ) {
            Box(
                Modifier
                    .fillMaxWidth(fraction)
                    .fillMaxHeight()
                    .clip(CircleShape)
                    .background(TravelTheme.extendedColors.success),
            )
        }
        Spacer(Modifier.height(TravelTheme.spacing.sm))
        Text(confirmed, style = TravelTheme.typography.labelLarge)
        if (trust.live > 0) {
            TrustLine(Icons.Filled.CheckCircle, TravelTheme.extendedColors.success, pluralStringResource(R.plurals.plan_trust_live, trust.live, trust.live))
        }
        if (trust.officialFacts.visaAndEmergency) {
            TrustLine(Icons.Filled.Lock, TravelTheme.extendedColors.info, stringResource(R.string.plan_trust_official_facts))
        }
        if (trust.estimatedPrices > 0) {
            TrustLine(
                Icons.Filled.Info,
                TravelTheme.colors.onSurfaceVariant,
                pluralStringResource(R.plurals.plan_trust_estimates, trust.estimatedPrices, trust.estimatedPrices),
            )
        }
        Spacer(Modifier.height(TravelTheme.spacing.xs))
        Text(stringResource(R.string.plan_trust_note), style = TravelTheme.typography.bodySmall, color = TravelTheme.colors.onSurfaceVariant)
    }
}

/** One trust fact: a tinted leading icon (decorative) and its line of text. */
@Composable
private fun TrustLine(icon: ImageVector, tint: Color, text: String) {
    Spacer(Modifier.height(TravelTheme.spacing.xxs))
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(TravelTheme.spacing.xs)) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(TrustIcon))
        Text(text, style = TravelTheme.typography.bodySmall, color = tint)
    }
}
