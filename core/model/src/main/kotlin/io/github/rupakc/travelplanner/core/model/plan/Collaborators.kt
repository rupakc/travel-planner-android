package io.github.rupakc.travelplanner.core.model.plan

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** `GET /api/plans/{id}/collaborators`: the plan's [owner] (full access) and the invited co-editors. */
@Serializable
data class PlanCollaborators(
    val owner: String? = null,
    val collaborators: List<Collaborator> = emptyList(),
)

/** One co-editor (`role` is `editor` in v1). */
@Serializable
data class Collaborator(
    val username: String,
    val role: String = ROLE_EDITOR,
    @SerialName("invited_by") val invitedBy: String? = null,
    @SerialName("created_at") val createdAt: String? = null,
) {
    companion object {
        const val ROLE_EDITOR = "editor"
    }
}

/** `POST /api/plans/{id}/collaborators` body; owner only, at most 10 per plan. */
@Serializable
data class AddCollaboratorRequest(val username: String)
