package io.github.rupakc.travelplanner.core.ui.verification

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.rupakc.travelplanner.core.designsystem.component.TpAssistChip
import io.github.rupakc.travelplanner.core.designsystem.component.TpButton
import io.github.rupakc.travelplanner.core.designsystem.component.TpButtonVariant
import io.github.rupakc.travelplanner.core.designsystem.theme.TravelShape
import io.github.rupakc.travelplanner.core.designsystem.theme.TravelTheme
import io.github.rupakc.travelplanner.core.model.section.ItemVerification
import io.github.rupakc.travelplanner.core.model.section.ItemVerifier
import io.github.rupakc.travelplanner.core.model.section.VerificationLevel
import io.github.rupakc.travelplanner.core.ui.R
import io.github.rupakc.travelplanner.core.ui.rememberLinkOpener

/** What the item is, so the sheet can say honestly what was checked (web ItemVerifiedBadge `kind`). */
enum class ItemVerificationKind { Item, Flight, FlightLiveFare, EmergencyNumber }

/** The chip label for [verification]: "Checking…" while pending, else the localized status. */
@StringRes
fun itemVerificationLabelRes(verification: ItemVerification): Int =
    if (verification.pending == true) {
        R.string.item_verify_checking
    } else {
        when (verification.levelKind) {
            VerificationLevel.VERIFIED -> R.string.item_verify_verified
            VerificationLevel.PARTIAL -> R.string.item_verify_partial
            VerificationLevel.CONFLICT -> R.string.item_verify_conflict
            VerificationLevel.UNVERIFIED, null -> R.string.item_verify_unverified
        }
    }

/** The localized name of a verifier [id] (`link`, `web_search`, …); unknown ids get the generic "Check". */
@StringRes
fun itemVerifierLabelRes(id: String?): Int =
    when (id) {
        "link" -> R.string.item_verify_v_link
        "web_search" -> R.string.item_verify_v_web_search
        "ai_crosscheck" -> R.string.item_verify_v_ai_crosscheck
        "reference" -> R.string.item_verify_v_reference
        "official_source" -> R.string.item_verify_v_official_source
        else -> R.string.item_verify_v_other
    }

/** The honest notes shown above the checks (web ItemVerifiedBadge), in order. */
fun itemVerificationNotes(verification: ItemVerification, kind: ItemVerificationKind): List<Int> =
    buildList {
        when (kind) {
            ItemVerificationKind.Flight -> add(R.string.item_verify_flight_note)
            ItemVerificationKind.FlightLiveFare -> add(R.string.item_verify_flight_note_live)
            ItemVerificationKind.EmergencyNumber -> add(R.string.item_verify_number_note)
            ItemVerificationKind.Item -> Unit
        }
        val pending = verification.pending == true
        val level = verification.levelKind ?: VerificationLevel.UNVERIFIED
        if (level == VerificationLevel.UNVERIFIED && !pending) add(R.string.item_verify_unverified_note)
        if (level == VerificationLevel.CONFLICT) add(R.string.item_verify_conflict_note)
        if (level != VerificationLevel.UNVERIFIED && !pending) add(R.string.item_verify_independent_note)
    }

/** http(s) evidence links only (never `javascript:`, `intent:` or relative paths). */
internal fun safeEvidenceUrl(url: String?): String? =
    url?.trim()?.takeIf { it.startsWith("https://", ignoreCase = true) || it.startsWith("http://", ignoreCase = true) }

@Composable
private fun statusLook(verification: ItemVerification): Pair<ImageVector, Color> {
    if (verification.pending == true) return Icons.Filled.Refresh to TravelTheme.extendedColors.warning
    return when (verification.levelKind) {
        VerificationLevel.VERIFIED -> Icons.Filled.CheckCircle to TravelTheme.extendedColors.success
        VerificationLevel.PARTIAL -> Icons.Filled.CheckCircle to TravelTheme.extendedColors.info
        VerificationLevel.CONFLICT -> Icons.Filled.Warning to TravelTheme.extendedColors.warning
        VerificationLevel.UNVERIFIED, null -> Icons.Filled.Info to TravelTheme.colors.onSurfaceVariant
    }
}

/**
 * Per-item trust chip (contract C3) in the same visual language as the section-level [io.github.rupakc.travelplanner.core.ui.VerificationChip]:
 * "Verified" / "Partly verified" / "Unverified" / "Check details" / "Checking…". Tapping opens a sheet listing every
 * independent verifier (pass / fail / note, detail and an http(s) "Source" link opened in a Custom Tab).
 * Renders nothing when [verification] is null or carries no known status (older backends: cards unchanged).
 *
 * [subject] names the item for TalkBack; [kind] adds the honest note on what was checked.
 */
@Composable
fun ItemVerificationBadge(
    verification: ItemVerification?,
    modifier: Modifier = Modifier,
    subject: String? = null,
    kind: ItemVerificationKind = ItemVerificationKind.Item,
) {
    if (verification == null || !verification.isRenderable) return
    var open by remember { mutableStateOf(false) }
    val label = stringResource(itemVerificationLabelRes(verification))
    val total = verification.totalCount
    val count = if (total > 0) stringResource(R.string.item_verify_count, verification.passedCount, total) else null
    val a11y = listOfNotNull(subject?.takeIf(String::isNotBlank), label, count, stringResource(R.string.item_verify_show_how)).joinToString(", ")
    val (icon, tint) = statusLook(verification)
    TpAssistChip(
        onClick = { open = true },
        label = { Text(label, style = TravelTheme.typography.labelSmall) },
        modifier =
            modifier.semantics {
                contentDescription = a11y
                role = Role.Button
            },
        shape = TravelShape.Pill,
        leadingIcon = { Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(AssistChipDefaults.IconSize)) },
        border = AssistChipDefaults.assistChipBorder(enabled = true, borderWidth = 1.dp),
        tid = "ui.item_verification_badge",
    )
    if (open) ItemVerificationSheet(verification, kind, count, onDismiss = { open = false })
}

/** The "How we checked this" sheet: notes, then one row per verifier. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ItemVerificationSheet(verification: ItemVerification, kind: ItemVerificationKind, count: String?, onDismiss: () -> Unit) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = TravelTheme.spacing.gutter)
                .padding(bottom = TravelTheme.spacing.xl)
                .navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(TravelTheme.spacing.md),
        ) {
            val title = listOfNotNull(stringResource(R.string.item_verify_title), count).joinToString(" · ")
            Text(title, style = TravelTheme.typography.titleLarge, modifier = Modifier.semantics { heading() })
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(TravelTheme.spacing.sm)) {
                val (icon, tint) = statusLook(verification)
                Icon(icon, contentDescription = null, tint = tint)
                Text(stringResource(itemVerificationLabelRes(verification)), style = TravelTheme.typography.titleSmall)
            }
            itemVerificationNotes(verification, kind).forEach {
                Text(stringResource(it), style = TravelTheme.typography.bodyMedium, color = TravelTheme.colors.onSurfaceVariant)
            }
            verification.verifiers.forEachIndexed { i, verifier ->
                if (i > 0) HorizontalDivider(color = TravelTheme.colors.outlineVariant)
                VerifierRow(verifier)
            }
            TpButton(
                text = stringResource(R.string.item_verify_close),
                onClick = onDismiss,
                variant = TpButtonVariant.Text,
                tid = "ui.item_verification_close",
            )
        }
    }
}

@Composable
private fun VerifierRow(verifier: ItemVerifier) {
    val (icon, statusRes, tint) =
        when (verifier.status) {
            "pass" -> Triple(Icons.Filled.CheckCircle, R.string.item_verify_check_pass, TravelTheme.extendedColors.success)
            "fail" -> Triple(Icons.Filled.Clear, R.string.item_verify_check_fail, TravelTheme.colors.error)
            else -> Triple(Icons.Filled.Info, R.string.item_verify_check_note, TravelTheme.colors.onSurfaceVariant)
        }
    val open = rememberLinkOpener()
    Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(TravelTheme.spacing.sm)) {
        Icon(icon, contentDescription = stringResource(statusRes), tint = tint)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(TravelTheme.spacing.xxs)) {
            Text(verifier.label?.takeIf(String::isNotBlank) ?: stringResource(itemVerifierLabelRes(verifier.id)), style = TravelTheme.typography.titleSmall)
            verifier.detail?.takeIf(String::isNotBlank)?.let { Text(it, style = TravelTheme.typography.bodySmall) }
            safeEvidenceUrl(verifier.url)?.let { url ->
                TpButton(
                    text = stringResource(R.string.item_verify_source),
                    onClick = { open(url) },
                    variant = TpButtonVariant.Text,
                    tid = "ui.item_verification_source",
                )
            }
        }
    }
}
