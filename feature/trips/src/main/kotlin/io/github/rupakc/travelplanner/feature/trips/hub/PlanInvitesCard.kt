package io.github.rupakc.travelplanner.feature.trips.hub

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import io.github.rupakc.travelplanner.core.designsystem.component.TpButton
import io.github.rupakc.travelplanner.core.designsystem.component.TpButtonVariant
import io.github.rupakc.travelplanner.core.designsystem.component.TpCard
import io.github.rupakc.travelplanner.core.designsystem.component.TpCardSize
import io.github.rupakc.travelplanner.core.designsystem.theme.TravelTheme
import io.github.rupakc.travelplanner.core.model.plan.Collaborator
import io.github.rupakc.travelplanner.core.model.plan.PlanInvite
import io.github.rupakc.travelplanner.feature.trips.R

/** Plans other people asked the user to co-edit, each with Accept and Decline. Draws nothing without any. */
@Composable
internal fun PlanInvitesCard(state: PlanInvitesUiState, onAnswer: (PlanInvite, Boolean) -> Unit, modifier: Modifier = Modifier) {
    if (!state.isVisible) return
    TpCard(modifier.fillMaxWidth().testTag("plan_invites"), size = TpCardSize.Item, selected = true) {
        Column(Modifier.padding(TravelTheme.spacing.md), verticalArrangement = Arrangement.spacedBy(TravelTheme.spacing.sm)) {
            Text(
                stringResource(R.string.trips_invites_title),
                style = TravelTheme.typography.titleMedium,
                modifier = Modifier.semantics { heading() },
            )
            state.invites.forEach { invite ->
                val text = if (invite.role == Collaborator.ROLE_VIEWER) R.string.trips_invites_text_view else R.string.trips_invites_text
                Text(stringResource(text, invite.invitedBy, invite.planName), style = TravelTheme.typography.bodyMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(TravelTheme.spacing.sm)) {
                    TpButton(
                        stringResource(R.string.trips_invites_accept),
                        { onAnswer(invite, true) },
                        enabled = !state.busy,
                        modifier = Modifier.testTag("invite_accept_${invite.planId}"),
                        tid = "plan.invite_accept",
                    )
                    TpButton(
                        stringResource(R.string.trips_invites_decline),
                        { onAnswer(invite, false) },
                        variant = TpButtonVariant.Secondary,
                        enabled = !state.busy,
                        modifier = Modifier.testTag("invite_decline_${invite.planId}"),
                        tid = "plan.invite_decline",
                    )
                }
            }
            if (state.failed) {
                Text(
                    stringResource(R.string.trips_invites_failed),
                    style = TravelTheme.typography.bodySmall,
                    color = TravelTheme.colors.error,
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Assertive },
                )
            }
        }
    }
}
