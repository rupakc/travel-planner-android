package io.github.rupakc.travelplanner.feature.trips.hub

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.rupakc.travelplanner.core.common.AppError
import io.github.rupakc.travelplanner.core.common.AppResult
import io.github.rupakc.travelplanner.core.data.repository.PlansRepository
import io.github.rupakc.travelplanner.core.model.plan.PlanInvite
import javax.inject.Inject
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

@Immutable
data class PlanInvitesUiState(
    val invites: List<PlanInvite> = emptyList(),
    /** An answer is being sent: the buttons wait. */
    val busy: Boolean = false,
    val failed: Boolean = false,
) {
    val isVisible: Boolean get() = invites.isNotEmpty() || failed
}

/**
 * Invitations to co-edit other people's plans (web `PlanInvites`): nothing is shared until one is accepted. Without
 * any, on an older backend, or offline there is nothing to show.
 */
@HiltViewModel
class PlanInvitesViewModel
    @Inject
    constructor(private val plans: PlansRepository) : ViewModel() {
        private val _state = MutableStateFlow(PlanInvitesUiState())
        val state: StateFlow<PlanInvitesUiState> = _state.asStateFlow()

        private val _accepted = Channel<PlanInvite>(Channel.BUFFERED)

        /** Accepted invitations: the plan is now one of the user's trips. */
        val accepted: Flow<PlanInvite> = _accepted.receiveAsFlow()

        /** Called whenever the Trips tab comes to the foreground. */
        fun load() {
            if (_state.value.busy) return
            viewModelScope.launch {
                val result = plans.invites()
                if (result is AppResult.Success) _state.update { if (it.busy) it else it.copy(invites = result.value) }
            }
        }

        fun answer(invite: PlanInvite, accept: Boolean) {
            if (_state.value.busy) return
            _state.update { it.copy(busy = true, failed = false) }
            viewModelScope.launch {
                val result = plans.answerInvite(invite.planId, accept)
                // A 404: withdrawn, or already answered on another device
                val gone = result is AppResult.Success || (result as? AppResult.Failure)?.error is AppError.NotFound
                _state.update {
                    it.copy(
                        invites = if (gone) it.invites.filterNot { i -> i.planId == invite.planId } else it.invites,
                        busy = false,
                        failed = result is AppResult.Failure,
                    )
                }
                if (accept && result is AppResult.Success) _accepted.send(invite)
            }
        }
    }
