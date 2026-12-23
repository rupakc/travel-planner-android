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
import androidx.compose.material.icons.filled.Lock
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

/** Item domain, mirroring web ItemVerifiedBadge `kind` — drives the flight-only live-fare tier and the flight note. */
enum class ItemVerificationKind { Flight, Hotel, Activity, Place, Event }

/** The single positive signal shown for an item, strongest first (web `itemSignal`). */
enum class ItemVerificationSignal { Official, Verified, Live, Found }

/**
 * Pick the one positive signal to show for an item, or null for none — the positive-only rule
 * (verified-badges, web `itemSignal`). Priority, strongest first:
 *  - **verified** — two different websites confirm it ([ItemVerification.isVerified]);
 *  - **live** — a flight with a live fare ([kind] == [ItemVerificationKind.Flight] and [liveFare]);
 *  - **found** — the listing was found online ([linkVerified]) and no source contradicts it.
 * [ItemVerificationSignal.Official] is never returned: a page on a government host is one website.
 * `partial` / `unverified` / `conflict` / `pending` and absent/malformed payloads render nothing, so cards stay
 * calm and absence never reads as "bad".
 */
fun itemSignalOf(
    verification: ItemVerification?,
    kind: ItemVerificationKind,
    liveFare: Boolean,
    linkVerified: Boolean,
): ItemVerificationSignal? {
    if (verification?.isVerified == true) return ItemVerificationSignal.Verified
    if (kind == ItemVerificationKind.Flight && liveFare) return ItemVerificationSignal.Live
    if (linkVerified && verification?.levelKind != VerificationLevel.CONFLICT) return ItemVerificationSignal.Found
    return null
}

/** The chip label for a positive [signal]. */
@StringRes
fun itemSignalLabelRes(signal: ItemVerificationSignal): Int =
    when (signal) {
        ItemVerificationSignal.Official -> R.string.item_verify_status_official
        ItemVerificationSignal.Verified -> R.string.item_verify_verified
        ItemVerificationSignal.Live -> R.string.item_verify_live
        ItemVerificationSignal.Found -> R.string.item_verify_found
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

/**
 * The honest notes shown above the checks for a positive [signal] (web ItemVerifiedBadge), in order. A verified
 * flight says its price is live only when it has a [liveFare]; otherwise the price is an estimate.
 */
fun itemSignalNotes(signal: ItemVerificationSignal, kind: ItemVerificationKind, liveFare: Boolean = false): List<Int> =
    buildList {
        if (signal == ItemVerificationSignal.Official) add(R.string.item_verify_official_note)
        if (signal == ItemVerificationSignal.Live) add(R.string.item_verify_live_note)
        if (signal == ItemVerificationSignal.Found) add(R.string.item_verify_found_note)
        val checked = signal == ItemVerificationSignal.Official || signal == ItemVerificationSignal.Verified
        if (checked && kind == ItemVerificationKind.Flight) {
            add(if (liveFare) R.string.item_verify_flight_note_live else R.string.item_verify_flight_note)
        }
        if (checked) add(R.string.item_verify_independent_note)
    }

/** http(s) evidence links only (never `javascript:`, `intent:` or relative paths). */
internal fun safeEvidenceUrl(url: String?): String? =
    url?.trim()?.takeIf { it.startsWith("https://", ignoreCase = true) || it.startsWith("http://", ignoreCase = true) }

/** Whether the signal shows the verifier breakdown + the "N of M checks passed" count (web `realChecks`). */
private fun ItemVerificationSignal.hasChecks(): Boolean = this == ItemVerificationSignal.Official || this == ItemVerificationSignal.Verified

@Composable
private fun signalLook(signal: ItemVerificationSignal): Pair<ImageVector, Color> =
    when (signal) {
        // Core-icon-only: a landmark/bolt glyph is unavailable, so official reads with a distinct teal/info tone
        // and the rest stay success-green; the label carries the exact meaning.
        ItemVerificationSignal.Official -> {
            Icons.Filled.Lock to TravelTheme.extendedColors.info
        }

        ItemVerificationSignal.Verified, ItemVerificationSignal.Live, ItemVerificationSignal.Found -> {
            Icons.Filled.CheckCircle to TravelTheme.extendedColors.success
        }
    }

/**
 * Positive-only per-item trust chip (verified-badges) in the same visual language as the section-level
 * [io.github.rupakc.travelplanner.core.ui.VerificationChip]: "Verified" / "Live fare" / "Found online".
 * It mounts **only** when the item carries a genuine positive signal (web `itemSignal`); `partial`, `unverified`,
 * `conflict`, `pending` and absent payloads render nothing, so result cards stay calm and older-backend cards are
 * unchanged. Tapping opens a sheet with the honest notes and, for official/verified, every independent verifier
 * (pass / fail / note, detail and an http(s) "Source" link opened in a Custom Tab).
 *
 * [subject] names the item for TalkBack; [kind] is the item's domain (flights alone take the live-fare tier);
 * [liveFare] and [linkVerified] are the item's positive flags read by the cards.
 */
@Composable
fun ItemVerificationBadge(
    verification: ItemVerification?,
    kind: ItemVerificationKind,
    modifier: Modifier = Modifier,
    subject: String? = null,
    liveFare: Boolean = false,
    linkVerified: Boolean = false,
) {
    val signal = itemSignalOf(verification, kind, liveFare, linkVerified) ?: return
    var open by remember { mutableStateOf(false) }
    val label = stringResource(itemSignalLabelRes(signal))
    val checks = if (signal.hasChecks()) verification else null
    val total = checks?.totalCount ?: 0
    val count = if (checks != null && total > 0) stringResource(R.string.item_verify_count, checks.passedCount, total) else null
    val a11y = listOfNotNull(subject?.takeIf(String::isNotBlank), label, count, stringResource(R.string.item_verify_show_how)).joinToString(", ")
    val (icon, tint) = signalLook(signal)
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
    if (open) ItemVerificationSheet(signal, kind, checks, count, liveFare, onDismiss = { open = false })
}

/** The "How we checked this" sheet: notes, then (for official/verified) one row per verifier. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ItemVerificationSheet(
    signal: ItemVerificationSignal,
    kind: ItemVerificationKind,
    verification: ItemVerification?,
    count: String?,
    liveFare: Boolean = false,
    onDismiss: () -> Unit,
) {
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
                val (icon, tint) = signalLook(signal)
                Icon(icon, contentDescription = null, tint = tint)
                Text(stringResource(itemSignalLabelRes(signal)), style = TravelTheme.typography.titleSmall)
            }
            itemSignalNotes(signal, kind, liveFare).forEach {
                Text(stringResource(it), style = TravelTheme.typography.bodyMedium, color = TravelTheme.colors.onSurfaceVariant)
            }
            verification?.verifiers.orEmpty().forEachIndexed { i, verifier ->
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
