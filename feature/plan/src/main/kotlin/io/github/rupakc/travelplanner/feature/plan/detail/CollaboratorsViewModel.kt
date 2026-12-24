package io.github.rupakc.travelplanner.feature.plan.detail

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.rupakc.travelplanner.core.common.AppError
import io.github.rupakc.travelplanner.core.common.AppResult
import io.github.rupakc.travelplanner.core.data.repository.AuthRepository
import io.github.rupakc.travelplanner.core.data.repository.PlansRepository
import io.github.rupakc.travelplanner.core.model.plan.Collaborator
import javax.inject.Inject
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Where the collaborators section is. [Hidden] = the backend answered 404 (no collaboration): the section is not drawn. */
sealed interface CollabStatus {
    data object Loading : CollabStatus

    data object Hidden : CollabStatus

    data object Ready : CollabStatus

    data class Failed(val error: AppError) : CollabStatus
}

enum class CollabProblemKind { INVITE, REMOVE, ROLE }

/** An invite, removal or change that failed; [message] is the backend's text, null = use the app's own line for [kind]. */
@Immutable
data class CollabProblem(val kind: CollabProblemKind, val message: String?)

@Immutable
data class CollaboratorsUiState(
    val status: CollabStatus = CollabStatus.Loading,
    val owner: String? = null,
    val me: String? = null,
    val collaborators: List<Collaborator> = emptyList(),
    val input: String = "",
    /** The next invitation is to view only. */
    val inviteViewer: Boolean = false,
    /** The last removal replaced the plan's public link. */
    val linkReplaced: Boolean = false,
    val busy: Boolean = false,
    val problem: CollabProblem? = null,
) {
    /** The owner has full access: invites and removes anyone. */
    val isOwner: Boolean get() = owner != null && owner == me

    /** The owner may remove anyone; a collaborator only themselves (leave). */
    fun canRemove(username: String): Boolean = isOwner || (me != null && username == me)
}

sealed interface CollaboratorsEvent {
    data class InputChanged(val text: String) : CollaboratorsEvent

    data class InviteRoleChanged(val viewOnly: Boolean) : CollaboratorsEvent

    data object Invite : CollaboratorsEvent

    data class ChangeRole(val username: String, val viewOnly: Boolean) : CollaboratorsEvent

    data class Remove(val username: String) : CollaboratorsEvent

    data object Retry : CollaboratorsEvent
}

sealed interface CollaboratorsEffect {
    /** The signed-in collaborator left the plan: it is no longer theirs to view. */
    data object Left : CollaboratorsEffect
}

/**
 * People on a saved plan (web `PlanCollaborators`): the owner invites by username (≤ 10) to edit or view, and removes anyone,
 * a collaborator sees the list and can leave. A 404 on the list means an older backend and hides the section.
 */
@HiltViewModel
internal class CollaboratorsViewModel
    @Inject
    constructor(
        private val plans: PlansRepository,
        private val auth: AuthRepository,
    ) : ViewModel() {
        private val _state = MutableStateFlow(CollaboratorsUiState())
        val state: StateFlow<CollaboratorsUiState> = _state.asStateFlow()
        private val effects = Channel<CollaboratorsEffect>(Channel.BUFFERED)
        val effect: Flow<CollaboratorsEffect> = effects.receiveAsFlow()

        private var planId: Long? = null

        /** Loads plan [id]'s collaborators; the same id again is ignored, another id starts a fresh section. */
        fun load(id: Long) {
            if (planId == id) return
            planId = id
            _state.value = CollaboratorsUiState()
            fetch(id)
        }

        fun onEvent(event: CollaboratorsEvent) {
            val id = planId ?: return
            when (event) {
                is CollaboratorsEvent.InputChanged -> {
                    _state.update { it.copy(input = event.text) }
                }

                is CollaboratorsEvent.InviteRoleChanged -> {
                    _state.update { it.copy(inviteViewer = event.viewOnly) }
                }

                CollaboratorsEvent.Invite -> {
                    invite(id)
                }

                is CollaboratorsEvent.ChangeRole -> {
                    changeRole(id, event.username, event.viewOnly)
                }

                is CollaboratorsEvent.Remove -> {
                    remove(id, event.username)
                }

                CollaboratorsEvent.Retry -> {
                    _state.update { it.copy(status = CollabStatus.Loading) }
                    fetch(id)
                }
            }
        }

        private fun fetch(id: Long) {
            viewModelScope.launch {
                val me = auth.session.first()?.user?.username
                val result = plans.collaborators(id)
                if (planId != id) return@launch
                _state.update { s ->
                    when (result) {
                        is AppResult.Success -> {
                            s.copy(
                                status = CollabStatus.Ready,
                                owner = result.value.owner,
                                me = me,
                                collaborators = result.value.collaborators,
                                busy = false,
                            )
                        }

                        is AppResult.Failure -> {
                            s.copy(status = if (result.error is AppError.NotFound) CollabStatus.Hidden else CollabStatus.Failed(result.error), me = me)
                        }
                    }
                }
            }
        }

        private fun invite(id: Long) {
            val s = _state.value
            val username = s.input.trim()
            if (username.isEmpty() || s.busy || !s.isOwner) return
            _state.update { it.copy(busy = true, problem = null) }
            viewModelScope.launch {
                when (val result = plans.addCollaborator(id, username, s.inviteViewer)) {
                    is AppResult.Success -> {
                        _state.update { it.copy(input = "", busy = false) }
                        fetch(id)
                    }

                    is AppResult.Failure -> {
                        _state.update { it.copy(busy = false, problem = CollabProblem(CollabProblemKind.INVITE, result.error.message)) }
                    }
                }
            }
        }

        private fun changeRole(id: Long, username: String, viewOnly: Boolean) {
            val s = _state.value
            val current = s.collaborators.find { it.username == username } ?: return
            if (s.busy || !s.isOwner || current.isViewer == viewOnly) return
            _state.update { it.copy(busy = true, problem = null) }
            viewModelScope.launch {
                val result = plans.setCollaboratorRole(id, username, viewOnly)
                if (planId != id) return@launch
                _state.update { it.copy(busy = false) }
                when (result) {
                    is AppResult.Success -> fetch(id)
                    is AppResult.Failure -> _state.update { it.copy(problem = CollabProblem(CollabProblemKind.ROLE, null)) }
                }
            }
        }

        private fun remove(id: Long, username: String) {
            val s = _state.value
            if (s.busy || !s.canRemove(username)) return
            _state.update { it.copy(busy = true, problem = null) }
            viewModelScope.launch {
                when (val result = plans.removeCollaborator(id, username)) {
                    is AppResult.Success -> {
                        if (!s.isOwner && username == s.me) {
                            // Leaving: the plan drops out of the user's list, and the detail closes.
                            plans.refresh()
                            _state.update { it.copy(busy = false) }
                            effects.trySend(CollaboratorsEffect.Left)
                        } else {
                            _state.update { it.copy(busy = false, linkReplaced = result.value) }
                            fetch(id)
                        }
                    }

                    is AppResult.Failure -> {
                        _state.update { it.copy(busy = false, problem = CollabProblem(CollabProblemKind.REMOVE, result.error.message)) }
                    }
                }
            }
        }
    }
