package io.github.rupakc.travelplanner.core.model.plan

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** `GET /api/plans/{id}/collaborators`: the plan's [owner] (full access) and the invited co-editors. */
@Serializable
data class PlanCollaborators(
    val owner: String? = null,
    val collaborators: List<Collaborator> = emptyList(),
)

/** One person on a plan; `role` is `editor` or `viewer`. */
@Serializable
data class Collaborator(
    val username: String,
    val role: String = ROLE_EDITOR,
    @SerialName("invited_by") val invitedBy: String? = null,
    @SerialName("created_at") val createdAt: String? = null,
    /** `pending` until the invited person accepts; older backends omit it (everyone listed is in). */
    val status: String? = null,
) {
    val isPending: Boolean get() = status == STATUS_PENDING
    val isViewer: Boolean get() = role == ROLE_VIEWER

    companion object {
        const val ROLE_EDITOR = "editor"
        const val ROLE_VIEWER = "viewer"
        const val STATUS_PENDING = "pending"
    }
}

/** `GET /api/plan-invites`: plans other people asked the signed-in user to co-edit. */
@Serializable
data class PlanInvites(val invites: List<PlanInvite> = emptyList())

/** One invitation; the plan is shared only once it is accepted. */
@Serializable
data class PlanInvite(
    @SerialName("plan_id") val planId: Long,
    @SerialName("plan_name") val planName: String = "",
    @SerialName("invited_by") val invitedBy: String = "",
    @SerialName("created_at") val createdAt: String? = null,
    val role: String = Collaborator.ROLE_EDITOR,
)

/** `POST /api/plans/{id}/collaborators` body; owner only, at most 10 per plan. */
@Serializable
data class AddCollaboratorRequest(val username: String, val role: String = Collaborator.ROLE_EDITOR)

/** `PUT /api/plans/{id}/collaborators/{username}` body; owner only. */
@Serializable
data class CollaboratorRoleRequest(val role: String)

/** `DELETE` answer; [shareLinkReplaced] = the plan had a public link, and its old address no longer works. */
@Serializable
data class RemoveCollaboratorResponse(
    @SerialName("share_link_replaced") val shareLinkReplaced: Boolean = false,
)
