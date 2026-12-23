package io.github.rupakc.travelplanner.core.ui

import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.rupakc.travelplanner.core.designsystem.component.TpAssistChip
import io.github.rupakc.travelplanner.core.designsystem.theme.TravelShape
import io.github.rupakc.travelplanner.core.designsystem.theme.TravelTheme
import io.github.rupakc.travelplanner.core.model.section.Verification
import io.github.rupakc.travelplanner.core.model.section.VerificationLevel
import io.github.rupakc.travelplanner.core.ui.carbon.CarbonFormat
import io.github.rupakc.travelplanner.core.ui.watch.currentLocale
import java.text.NumberFormat

/**
 * The verification level in the app language ("Verificado"). The server `label` is English text for the
 * same level, so it is used only when the level is one this app doesn't know. An official-source section
 * (web `verification.authority === 'official'`) reads "Official" instead of the generic level.
 */
@Composable
fun verificationLabel(verification: Verification): String {
    val level = verification.levelKind
    val res =
        when {
            verification.pending == true -> R.string.verification_pending
            verification.isOfficial -> R.string.verification_official
            level == VerificationLevel.VERIFIED -> R.string.verification_verified
            level == VerificationLevel.PARTIAL -> R.string.verification_partial
            level == VerificationLevel.CONFLICT -> R.string.verification_conflict
            level == VerificationLevel.UNVERIFIED -> R.string.verification_unverified
            else -> null
        }
    return res?.let { stringResource(it) } ?: verification.label?.takeIf(String::isNotBlank) ?: stringResource(R.string.verification_unverified)
}

private const val CONFIDENCE_DP = 2

/** The first `yyyy-MM-dd` of an ISO (or ISO-prefixed) date, or null when the value is not a date. */
private val ISO_DAY = Regex("""^\d{4}-\d{2}-\d{2}""")

/**
 * The verification label, with extra context after a `·`:
 * - an official-source section shows "Official · as of <date>" (web `VerificationBadge`), the date localized;
 * - any other not-fully-verified section shows the confidence (batch-5 #3: "Partly verified · 0.72",
 *   "AI-generated · 0.20"), the number localized.
 * A pending, full-confidence (1.0), zero or missing value is shown plain.
 */
@Composable
fun verificationChipLabel(verification: Verification): String {
    val base = verificationLabel(verification)
    if (verification.pending == true) return base
    // An official section shows "as of <date>" and never a confidence number (web `VerificationBadge`).
    val suffix = if (verification.isOfficial) officialAsOfSuffix(verification) else confidenceSuffix(verification)
    return if (suffix != null) "$base · $suffix" else base
}

/** The localized "as of <date>" suffix for an official section, or null when it carries no usable date. */
@Composable
private fun officialAsOfSuffix(verification: Verification): String? {
    val day = verification.asOf?.takeIf { ISO_DAY.containsMatchIn(it) }?.take(ISO_DAY_LENGTH) ?: return null
    return stringResource(R.string.verification_as_of, CarbonFormat.date(day, currentLocale()))
}

/** The localized confidence number for a not-fully-verified section, or null when it is 1.0, zero or missing. */
@Composable
private fun confidenceSuffix(verification: Verification): String? {
    val fraction = verification.confidenceFraction
    if (fraction == null || fraction <= 0.0 || fraction >= 1.0) return null
    return NumberFormat.getNumberInstance(currentLocale()).apply {
        minimumFractionDigits = CONFIDENCE_DP
        maximumFractionDigits = CONFIDENCE_DP
    }.format(fraction)
}

private const val ISO_DAY_LENGTH = 10

/**
 * Section-header verification chip (web VerificationBadge) with a localized label per level
 * ([verificationLabel]). An official-source section gets a distinct icon + teal/info tone and the
 * "Official · as of <date>" label. [onClick] opens the details (summary + checks) — the popover is owned
 * by the results feature.
 */
@Composable
fun VerificationChip(verification: Verification, modifier: Modifier = Modifier, onClick: () -> Unit = {}) {
    // The chip shows in EVERY section header, for every level — this is how the traveller sees how
    // trustworthy a section is (and its confidence), so it is never hidden (batch-5 #3). An unknown
    // level is treated as unverified.
    val level = verification.levelKind ?: VerificationLevel.UNVERIFIED
    val label = verificationChipLabel(verification)
    val official = verification.pending != true && verification.isOfficial
    val (icon: ImageVector, tint) =
        when {
            official -> Icons.Filled.Lock to TravelTheme.extendedColors.info
            level == VerificationLevel.VERIFIED -> Icons.Filled.CheckCircle to TravelTheme.extendedColors.success
            level == VerificationLevel.PARTIAL -> Icons.Filled.CheckCircle to TravelTheme.extendedColors.info
            level == VerificationLevel.CONFLICT -> Icons.Filled.Warning to TravelTheme.extendedColors.warning
            else -> Icons.Filled.Info to TravelTheme.colors.onSurfaceVariant
        }
    TpAssistChip(
        onClick = onClick,
        label = { Text(label, style = TravelTheme.typography.labelSmall) },
        modifier = modifier,
        shape = TravelShape.Pill,
        leadingIcon = { Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(AssistChipDefaults.IconSize)) },
        border = AssistChipDefaults.assistChipBorder(enabled = true, borderWidth = 1.dp),
        tid = "ui.verification_chip_assist_chip",
    )
}
