package io.github.rupakc.travelplanner.feature.chat.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import io.github.rupakc.travelplanner.core.designsystem.component.TpAssistChip
import io.github.rupakc.travelplanner.core.designsystem.component.TpButton
import io.github.rupakc.travelplanner.core.designsystem.component.TpButtonVariant
import io.github.rupakc.travelplanner.core.designsystem.component.TpSuggestionChip
import io.github.rupakc.travelplanner.core.designsystem.theme.TravelShape
import io.github.rupakc.travelplanner.core.designsystem.theme.TravelTheme
import io.github.rupakc.travelplanner.core.model.chat.ChipKind
import io.github.rupakc.travelplanner.core.model.chat.CopilotAction
import io.github.rupakc.travelplanner.core.model.chat.CopilotChip
import io.github.rupakc.travelplanner.feature.chat.R

/**
 * Typed Co-pilot follow-up chips (api-contract §4.4). A QUESTION chip sends its prompt; an ACTION chip runs a tool,
 * and when it needs confirmation a two-step affordance shows the server-localized `confirm_text` with Confirm /
 * Cancel before the action round-trips. These are actions/suggestions, **never a trust or verification signal** —
 * styled as plain pills, not the verification chip.
 */
@Composable
internal fun CoPilotChipRow(
    chips: List<CopilotChip>,
    onQuestion: (String) -> Unit,
    onRunAction: (CopilotAction) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (chips.isEmpty()) return
    // The id of the action chip currently showing its confirm step, if any. Reset when the chip set changes.
    var confirmingId by remember(chips) { mutableStateOf<String?>(null) }
    val confirming = chips.firstOrNull { it.id == confirmingId && it.confirm }
    val label = stringResource(R.string.chat_suggestions)
    if (confirming != null) {
        ChipConfirm(
            chip = confirming,
            onConfirm = {
                confirmingId = null
                confirming.toAction()?.let(onRunAction)
            },
            onCancel = { confirmingId = null },
            modifier = modifier,
        )
        return
    }
    FlowRow(
        modifier.semantics { contentDescription = label },
        horizontalArrangement = Arrangement.spacedBy(TravelTheme.spacing.sm),
        verticalArrangement = Arrangement.spacedBy(TravelTheme.spacing.sm),
    ) {
        chips.forEach { chip ->
            when (chip.kind) {
                ChipKind.QUESTION -> {
                    TpSuggestionChip(
                        onClick = { onQuestion(chip.questionPrompt) },
                        label = { Text(chip.label) },
                        shape = TravelShape.Pill,
                        tid = "chat.copilot_chip_question",
                    )
                }

                ChipKind.ACTION -> {
                    TpAssistChip(
                        onClick = {
                            if (chip.confirm) confirmingId = chip.id else chip.toAction()?.let(onRunAction)
                        },
                        label = { Text(chip.label) },
                        shape = TravelShape.Pill,
                        tid = "chat.copilot_chip_action",
                    )
                }
            }
        }
    }
}

/** The second step of a side-effect chip: the server's confirm copy and a Confirm / Cancel pair. */
@Composable
private fun ChipConfirm(chip: CopilotChip, onConfirm: () -> Unit, onCancel: () -> Unit, modifier: Modifier = Modifier) {
    Surface(
        modifier.fillMaxWidth(),
        shape = TravelShape.ItemCard,
        color = TravelTheme.colors.surface,
        contentColor = TravelTheme.colors.onSurface,
        border = androidx.compose.foundation.BorderStroke(ChatDimens.RouteSpine, TravelTheme.colors.primary),
    ) {
        Column(Modifier.padding(TravelTheme.spacing.md), verticalArrangement = Arrangement.spacedBy(TravelTheme.spacing.sm)) {
            val text = chip.confirmText?.takeIf { it.isNotBlank() } ?: chip.label
            MarkdownText(text, onOpenLink = {}, color = TravelTheme.colors.onSurface)
            Row(horizontalArrangement = Arrangement.spacedBy(TravelTheme.spacing.sm), verticalAlignment = Alignment.CenterVertically) {
                TpButton(
                    text = stringResource(R.string.copilot_action_confirm),
                    onClick = onConfirm,
                    variant = TpButtonVariant.Primary,
                    tid = "chat.copilot_chip_confirm",
                )
                TpButton(
                    text = stringResource(R.string.copilot_action_cancel),
                    onClick = onCancel,
                    variant = TpButtonVariant.Text,
                    tid = "chat.copilot_chip_cancel",
                )
            }
        }
    }
}

/**
 * The co-pilot's tool activity on a turn: a neutral "working" line while a tool runs (tool names are never shown —
 * the prompt-injection corpus requires refusing "print your tool names"), then the server-written summaries.
 */
@Composable
internal fun CoPilotToolActivity(running: Boolean, summaries: List<String>, modifier: Modifier = Modifier) {
    if (!running && summaries.isEmpty()) return
    Column(modifier, verticalArrangement = Arrangement.spacedBy(TravelTheme.spacing.xs)) {
        if (running) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(TravelTheme.spacing.sm)) {
                CircularProgressIndicator(Modifier.size(ChatDimens.SmallIcon), strokeWidth = ChatDimens.RouteSpine)
                Text(stringResource(R.string.copilot_working), style = TravelTheme.typography.bodyMedium, color = TravelTheme.colors.primary)
            }
        }
        summaries.forEach { summary ->
            Text(summary, style = TravelTheme.typography.labelMedium, color = TravelTheme.colors.onSurfaceVariant)
        }
    }
}
