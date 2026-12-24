package io.github.rupakc.travelplanner.feature.plan.detail

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import io.github.rupakc.travelplanner.core.designsystem.component.SkeletonList
import io.github.rupakc.travelplanner.core.designsystem.component.TpButton
import io.github.rupakc.travelplanner.core.designsystem.component.TpButtonVariant
import io.github.rupakc.travelplanner.core.designsystem.component.TpCard
import io.github.rupakc.travelplanner.core.designsystem.component.TpChip
import io.github.rupakc.travelplanner.core.designsystem.component.TpIconButton
import io.github.rupakc.travelplanner.core.designsystem.component.TpOutlinedTextField
import io.github.rupakc.travelplanner.core.designsystem.theme.TravelShape
import io.github.rupakc.travelplanner.core.designsystem.theme.TravelTheme
import io.github.rupakc.travelplanner.feature.plan.R

/**
 * People on a saved plan (web `PlanCollaborators`). The owner sees an invite field and, per collaborator, what they
 * can do and a remove button; a collaborator sees the list and a "Leave this plan" button on their own row. Draws nothing while
 * [CollabStatus.Hidden] (an older backend without collaboration).
 */
@Composable
internal fun CollaboratorsSection(state: CollaboratorsUiState, onEvent: (CollaboratorsEvent) -> Unit, modifier: Modifier = Modifier) {
    if (state.status == CollabStatus.Hidden) return
    TpCard(modifier = modifier.fillMaxWidth().testTag("collaborators")) {
        Column(verticalArrangement = Arrangement.spacedBy(TravelTheme.spacing.sm)) {
            Text(
                stringResource(R.string.plan_collab_title),
                style = TravelTheme.typography.titleMedium,
                modifier = Modifier.semantics { heading() },
            )
            when (val status = state.status) {
                CollabStatus.Loading -> {
                    SkeletonList(lines = 2)
                    Text(
                        stringResource(R.string.plan_collab_loading),
                        style = TravelTheme.typography.bodySmall,
                        color = TravelTheme.colors.onSurfaceVariant,
                        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                    )
                }

                is CollabStatus.Failed -> {
                    FailedRow(status, onRetry = { onEvent(CollaboratorsEvent.Retry) })
                }

                else -> {
                    CollaboratorList(state, onEvent)
                }
            }
        }
    }
}

@Composable
private fun FailedRow(status: CollabStatus.Failed, onRetry: () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(TravelTheme.spacing.sm)) {
        Text(
            status.error.message ?: stringResource(R.string.plan_collab_load_failed),
            style = TravelTheme.typography.bodyMedium,
            color = TravelTheme.colors.error,
            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
        )
        TpButton(stringResource(R.string.plan_collab_retry), onRetry, variant = TpButtonVariant.Secondary, modifier = Modifier.testTag("collab_retry"))
    }
}

@Composable
private fun CollaboratorList(state: CollaboratorsUiState, onEvent: (CollaboratorsEvent) -> Unit) {
    if (state.collaborators.isEmpty()) {
        Text(stringResource(R.string.plan_collab_none), style = TravelTheme.typography.bodyMedium, color = TravelTheme.colors.onSurfaceVariant)
    }
    state.collaborators.forEach { collaborator ->
        val name = collaborator.username
        Row(
            Modifier.fillMaxWidth().testTag("collaborator_$name"),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(TravelTheme.spacing.sm),
        ) {
            Column(Modifier.weight(1f)) {
                Text(name, style = TravelTheme.typography.bodyLarge)
                if (collaborator.isPending) {
                    Text(
                        stringResource(R.string.plan_collab_pending),
                        style = TravelTheme.typography.bodySmall,
                        color = TravelTheme.colors.onSurfaceVariant,
                    )
                }
                if (state.isOwner) {
                    RoleChips(
                        label = stringResource(R.string.plan_collab_role_for, name),
                        viewOnly = collaborator.isViewer,
                        enabled = !state.busy,
                        tag = "collaborator_role_$name",
                        onChange = { onEvent(CollaboratorsEvent.ChangeRole(name, it)) },
                    )
                } else if (collaborator.isViewer) {
                    Text(
                        stringResource(R.string.plan_collab_role_viewer),
                        style = TravelTheme.typography.bodySmall,
                        color = TravelTheme.colors.onSurfaceVariant,
                    )
                }
            }
            if (state.canRemove(name)) {
                if (state.isOwner) {
                    TpIconButton(
                        onClick = { onEvent(CollaboratorsEvent.Remove(name)) },
                        enabled = !state.busy,
                        modifier = Modifier.size(TravelTheme.spacing.minTouchTarget).testTag("collaborator_remove_$name"),
                        tid = "plan.collaborator_remove",
                    ) {
                        Icon(
                            Icons.Filled.Close,
                            contentDescription =
                                stringResource(if (collaborator.isPending) R.string.plan_collab_withdraw_a11y else R.string.plan_collab_remove_a11y, name),
                        )
                    }
                } else {
                    TpButton(
                        stringResource(R.string.plan_collab_leave),
                        { onEvent(CollaboratorsEvent.Remove(name)) },
                        variant = TpButtonVariant.Secondary,
                        enabled = !state.busy,
                        modifier = Modifier.testTag("collaborator_leave"),
                        tid = "plan.collaborator_leave",
                    )
                }
            }
        }
    }
    if (state.isOwner) InviteRow(state, onEvent)
    if (state.linkReplaced) {
        Text(
            stringResource(R.string.plan_collab_link_replaced),
            style = TravelTheme.typography.bodySmall,
            color = TravelTheme.colors.onSurfaceVariant,
            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }.testTag("collab_link_replaced"),
        )
    }
    state.problem?.let { problem ->
        val fallback =
            stringResource(
                when (problem.kind) {
                    CollabProblemKind.INVITE -> R.string.plan_collab_invite_failed
                    CollabProblemKind.REMOVE -> R.string.plan_collab_remove_failed
                    CollabProblemKind.ROLE -> R.string.plan_collab_role_failed
                },
            )
        Text(
            problem.message ?: fallback,
            style = TravelTheme.typography.bodySmall,
            color = TravelTheme.colors.error,
            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Assertive }.testTag("collab_problem"),
        )
    }
}

/** "Can edit" / "Can view"; [label] says whose choice it is to a screen reader. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RoleChips(label: String, viewOnly: Boolean, enabled: Boolean, tag: String, onChange: (Boolean) -> Unit) {
    FlowRow(
        Modifier.selectableGroup().semantics { contentDescription = label }.testTag(tag),
        horizontalArrangement = Arrangement.spacedBy(TravelTheme.spacing.sm),
    ) {
        listOf(false to R.string.plan_collab_role_editor, true to R.string.plan_collab_role_viewer).forEach { (viewer, text) ->
            TpChip(
                stringResource(text),
                selected = viewOnly == viewer,
                onClick = { onChange(viewer) },
                enabled = enabled,
                modifier = Modifier.testTag("${tag}_${if (viewer) "viewer" else "editor"}"),
                tid = "plan.collaborator_role",
            )
        }
    }
}

@Composable
private fun InviteRow(state: CollaboratorsUiState, onEvent: (CollaboratorsEvent) -> Unit) {
    RoleChips(
        label = stringResource(R.string.plan_collab_role_label),
        viewOnly = state.inviteViewer,
        enabled = !state.busy,
        tag = "collab_invite_role",
        onChange = { onEvent(CollaboratorsEvent.InviteRoleChanged(it)) },
    )
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(TravelTheme.spacing.sm)) {
        TpOutlinedTextField(
            value = state.input,
            onValueChange = { onEvent(CollaboratorsEvent.InputChanged(it)) },
            modifier = Modifier.weight(1f).testTag("collab_input"),
            label = { Text(stringResource(R.string.plan_collab_invite_placeholder)) },
            singleLine = true,
            enabled = !state.busy,
            isError = state.problem?.kind == CollabProblemKind.INVITE,
            shape = TravelShape.Input,
            tid = "plan.collaborator_input",
        )
        TpButton(
            stringResource(R.string.plan_collab_invite),
            { onEvent(CollaboratorsEvent.Invite) },
            enabled = state.input.isNotBlank() && !state.busy,
            loading = state.busy,
            modifier = Modifier.testTag("collab_invite"),
            tid = "plan.collaborator_invite",
        )
    }
}
