package io.github.rupakc.travelplanner.core.model.plan

import io.github.rupakc.travelplanner.core.model.json.EmptyJsonObject
import io.github.rupakc.travelplanner.core.model.json.LenientBoolean
import io.github.rupakc.travelplanner.core.model.json.LenientInt
import io.github.rupakc.travelplanner.core.model.json.TravelJson
import io.github.rupakc.travelplanner.core.model.search.ImportSource
import io.github.rupakc.travelplanner.core.model.search.TravelSearchRequest
import io.github.rupakc.travelplanner.core.model.share.ShareCardSnapshot
import io.github.rupakc.travelplanner.core.model.share.ShareOptions
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject

/**
 * A saved plan (api-contract §2.5). [searchData] is kept as raw JSON because the
 * web may store keys the app does not model; [searchRequest] decodes it.
 * Timestamps are SQLite UTC strings "YYYY-MM-DD HH:MM:SS".
 */
@Serializable
data class Plan(
    val id: Long,
    val username: String? = null,
    val name: String = "",
    @SerialName("search_data") val searchData: JsonObject = EmptyJsonObject,
    val selections: PlanSelections = PlanSelections(),
    @SerialName("created_at") val createdAt: String? = null,
    @SerialName("updated_at") val updatedAt: String? = null,
    @SerialName("share_token") val shareToken: String? = null,
    /** What the signed-in user may do: `owner`, `editor` or `viewer`; null on an older backend. */
    val access: String? = null,
    /** Monotonic edit counter for conflict-safe saves; 1 (or absent) on an older backend. */
    val version: LenientInt = null,
    /** Who made the last edit and when; null on an older backend or a never-edited plan. */
    @SerialName("last_edited_by") val lastEditedBy: String? = null,
    @SerialName("last_edited_at") val lastEditedAt: String? = null,
    /** Per-section `{by, at, version}` attribution, kept raw; empty on an older backend. */
    @SerialName("section_meta") val sectionMeta: JsonObject = EmptyJsonObject,
) {
    /** The plan's version for optimistic concurrency; 1 when the backend sent none. */
    val versionOrOne: Int get() = version ?: 1

    /** Only the owner shares, deletes and invites. */
    val isOwner: Boolean get() = access == null || access == ACCESS_OWNER

    /** Shared to view only: changes are saved as a copy. */
    val isViewOnly: Boolean get() = access == ACCESS_VIEWER

    val searchRequest: TravelSearchRequest?
        get() = runCatching { TravelJson.decodeFromJsonElement(TravelSearchRequest.serializer(), searchData) }.getOrNull()

    companion object {
        const val ACCESS_OWNER = "owner"
        const val ACCESS_VIEWER = "viewer"
    }
}

/** `POST /api/plans` body (all required). */
@Serializable
data class CreatePlanRequest(
    val name: String,
    @SerialName("search_data") val searchData: JsonObject,
    val selections: PlanSelections,
)

/**
 * `PUT /api/plans/{id}` body; `search_data` is immutable after create. Either send the whole
 * [selections] blob (legacy / older backend), or a [sections] patch — a shallow top-level merge, so two
 * people editing different sections never collide — with the [baseVersion] it was based on. A stale
 * [baseVersion] writes nothing and the backend answers `409` with the current plan to rebase onto.
 */
@Serializable
data class UpdatePlanRequest(
    val name: String? = null,
    val selections: PlanSelections? = null,
    val sections: JsonObject? = null,
    @SerialName("base_version") val baseVersion: Int? = null,
)

@Serializable
data class ShareTokenResponse(
    @SerialName("share_token") val shareToken: String,
)

/** `{"success":true}` responses. */
@Serializable
data class SuccessResponse(val success: LenientBoolean = null)

/** `GET /api/share/{token}` (public; personal fields stripped). */
@Serializable
data class SharedPlan(
    val name: String = "",
    @SerialName("created_at") val createdAt: String? = null,
    @SerialName("updated_at") val updatedAt: String? = null,
    @SerialName("search_data") val searchData: SharedSearchData = SharedSearchData(),
    val selections: PlanSelections = PlanSelections(),
    /** Phase 4 tokens only (absent on a legacy plan token): `plan`, `recap`, `savings` or a kind this app does not know. */
    val kind: String? = null,
    val options: ShareOptions? = null,
    /** Only with the sharer's `show_name`. */
    @SerialName("owner_name") val ownerName: String? = null,
    /** Recap and savings shares. */
    val card: ShareCardSnapshot? = null,
)

@Serializable
data class SharedSearchData(
    val origin: String? = null,
    val destination: String? = null,
    val destinations: List<String>? = null,
    /** Nights asked per city, aligned with [destinations]; sent only with exact dates, as whole numbers or null (absent on an older backend). */
    @SerialName("destination_nights") val destinationNights: List<Int?>? = null,
    @SerialName("departure_date") val departureDate: String? = null,
    @SerialName("return_date") val returnDate: String? = null,
    val interests: List<String> = emptyList(),
    @SerialName("num_travelers") val numTravelers: LenientInt = null,
    val adults: LenientInt = null,
    val children: LenientInt = null,
    val seniors: LenientInt = null,
    val infants: LenientInt = null,
    val pace: String? = null,
    @SerialName("import_source") val importSource: ImportSource? = null,
)
