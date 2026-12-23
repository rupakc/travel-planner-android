package io.github.rupakc.travelplanner.core.ui

import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Lock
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

/** The first `yyyy-MM-dd` of an ISO (or ISO-prefixed) date, or null when the value is not a date. */
private val ISO_DAY = Regex("""^\d{4}-\d{2}-\d{2}""")

/**
 * The verification label; an official section adds its date ("Official · as of <date>", web `VerificationBadge`).
 * Never a score: the old confidence number was not a measured probability.
 */
@Composable
fun verificationChipLabel(verification: Verification): String {
    val base = verificationLabel(verification)
    val suffix = if (verification.isOfficial) officialAsOfSuffix(verification) else null
    return if (suffix != null) "$base · $suffix" else base
}

/** The localized "as of <date>" suffix for an official section, or null when it carries no usable date. */
@Composable
private fun officialAsOfSuffix(verification: Verification): String? {
    val day = verification.asOf?.takeIf { ISO_DAY.containsMatchIn(it) }?.take(ISO_DAY_LENGTH) ?: return null
    return stringResource(R.string.verification_as_of, CarbonFormat.date(day, currentLocale()))
}

private const val ISO_DAY_LENGTH = 10

/**
 * Section-header verification chip (web VerificationBadge). **Positive-only:** it renders ONLY when the
 * section is `verified` or backed by an official source — `partial`, `unverified`,
 * `conflict` and the transient `pending` state render nothing, so a header stays calm and the absence of
 * a chip never reads as "bad" (parity with the web rule and the per-item chips). An official-source
 * section gets a distinct lock icon + info tone and the "Official · as of <date>" label. [onClick] opens
 * the details (summary + checks) — the popover is owned by the results feature.
 */
@Composable
fun VerificationChip(verification: Verification, modifier: Modifier = Modifier, onClick: () -> Unit = {}) {
    val official = verification.isOfficial
    val verified = verification.isVerified
    // Positive-only gate: nothing is shown unless the section is verified or official.
    if (!official && !verified) return
    val label = verificationChipLabel(verification)
    val (icon: ImageVector, tint) =
        if (official) {
            Icons.Filled.Lock to TravelTheme.extendedColors.info
        } else {
            Icons.Filled.CheckCircle to TravelTheme.extendedColors.success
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
