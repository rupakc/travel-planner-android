package io.github.rupakc.travelplanner.core.model.plan

import io.github.rupakc.travelplanner.core.model.json.TravelJson
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull

/** One person viewing a shared plan right now (`GET /api/plans/{id}/events` + `/presence`). */
@Serializable
data class PresenceViewer(
    val username: String,
    val role: String = Collaborator.ROLE_EDITOR,
    val editing: Boolean = false,
)

/** `POST /api/plans/{id}/presence` body — the heartbeat that keeps the caller present. */
@Serializable
data class PresenceRequest(val editing: Boolean = false)

/** `POST /api/plans/{id}/presence` reply. */
@Serializable
data class PresenceResponse(val viewers: List<PresenceViewer> = emptyList())

/** One item's vote counts (`GET /api/plans/{id}/votes` → `tallies[]`); never reveals who voted. */
@Serializable
data class VoteTally(
    @SerialName("item_kind") val itemKind: String = "",
    @SerialName("item_key") val itemKey: String = "",
    val label: String = "",
    val up: Int = 0,
    val down: Int = 0,
    val score: Int = 0,
) {
    val key: String get() = voteKey(itemKind, itemKey)
}

/** `GET`/`PUT /api/plans/{id}/votes` reply: per-item [tallies] and the caller's own [mine] votes (keyed `kind:key`). */
@Serializable
data class PlanVotes(
    val tallies: List<VoteTally> = emptyList(),
    val mine: Map<String, Int> = emptyMap(),
) {
    /** [tallies] as a map keyed `kind:key`, for O(1) lookup per item. */
    val talliesByKey: Map<String, VoteTally> get() = tallies.associateBy { it.key }
}

/** `PUT /api/plans/{id}/votes` body; [vote] is +1, -1 or 0 (clears). */
@Serializable
data class SetVoteRequest(
    @SerialName("item_kind") val itemKind: String,
    @SerialName("item_key") val itemKey: String,
    val vote: Int,
    val label: String? = null,
)

/** The map key an item's votes live under. */
fun voteKey(kind: String, key: String): String = "$kind:$key"

/** A live event from a shared plan's SSE stream. Unknown types are safe-ignored. */
sealed interface PlanLiveEvent {
    data class Hello(val version: Int?, val viewers: List<PresenceViewer>) : PlanLiveEvent

    data class Presence(val viewers: List<PresenceViewer>) : PlanLiveEvent

    data class PlanUpdated(val version: Int?, val by: String?, val sections: List<String>) : PlanLiveEvent

    data class VotesUpdated(val by: String?) : PlanLiveEvent

    data object Unknown : PlanLiveEvent

    companion object {
        /** Decodes one SSE `data:` payload. Malformed JSON → null (skip the line); unknown `type` → [Unknown]. */
        fun decode(payload: String, json: Json = TravelJson): PlanLiveEvent? {
            val obj = runCatching { json.parseToJsonElement(payload) }.getOrNull() as? JsonObject ?: return null
            return when (obj.str("type")) {
                "hello" -> Hello(obj.intOrNull("version"), obj.viewers(json))
                "presence" -> Presence(obj.viewers(json))
                "plan_updated" -> PlanUpdated(obj.intOrNull("version"), obj.str("by"), obj.sections())
                "votes_updated" -> VotesUpdated(obj.str("by"))
                else -> Unknown
            }
        }

        private fun JsonObject.str(key: String): String? = (this[key] as? JsonPrimitive)?.contentOrNull

        private fun JsonObject.intOrNull(key: String): Int? = (this[key] as? JsonPrimitive)?.intOrNull

        private fun JsonObject.viewers(json: Json): List<PresenceViewer> =
            runCatching {
                (this["viewers"] as? JsonArray)?.mapNotNull { el ->
                    runCatching { json.decodeFromJsonElement(PresenceViewer.serializer(), el) }.getOrNull()
                }.orEmpty()
            }.getOrDefault(emptyList())

        // JsonNull is a JsonPrimitive whose contentOrNull is null, so mapNotNull drops it.
        private fun JsonObject.sections(): List<String> =
            (this["sections"] as? JsonArray)?.mapNotNull { (it as? JsonPrimitive)?.contentOrNull }.orEmpty()
    }
}
