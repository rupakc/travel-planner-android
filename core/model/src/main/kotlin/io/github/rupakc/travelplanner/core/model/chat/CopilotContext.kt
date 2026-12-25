package io.github.rupakc.travelplanner.core.model.chat

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject

/**
 * Trip Co-pilot v2 additive request objects (api-contract §4.4). All fields are optional and either nullable or
 * defaulted, so an old backend that ignores them — and a build that leaves them unset — behaves exactly as before
 * ([TravelJson] omits nulls on encode). The server bounds and trims everything here and stays authoritative; these
 * are hints only. Nothing here is ever an instruction to the model (prompt-injection rule): it is reference DATA.
 */
@Serializable
data class PageContext(
    /** Stable page id, NEVER a URL (enum in §4.4: results, chat, trip, trips, search, home, nearby, …). */
    val route: String,
    /** The section in view/expanded (a §3.2 section wire id), or null. */
    @SerialName("active_section") val activeSection: String? = null,
    /** "drawer" (docked co-pilot) or "fullscreen" (the full chat page). */
    val surface: String? = null,
    /** Compact echo of the request that produced the results on screen; null when there is none. */
    @SerialName("search_criteria") val searchCriteria: SearchCriteria? = null,
    /** The trip being viewed, when on a trip screen; null otherwise. */
    val trip: TripContext? = null,
    /** Sign-in hints; the server re-checks the token and stays authoritative. */
    val auth: AuthContext? = null,
) {
    companion object {
        const val ROUTE_RESULTS = "results"
        const val ROUTE_CHAT = "chat"
        const val ROUTE_SEARCH = "search"
        const val ROUTE_TRIP = "trip"
        const val ROUTE_NEARBY = "nearby"
        const val SURFACE_DRAWER = "drawer"
        const val SURFACE_FULLSCREEN = "fullscreen"
    }
}

/** A one-line echo of the search request behind the results on screen (api-contract §4.4). */
@Serializable
data class SearchCriteria(
    val origin: String? = null,
    val destination: String? = null,
    val destinations: List<String>? = null,
    @SerialName("departure_date") val departureDate: String? = null,
    @SerialName("return_date") val returnDate: String? = null,
    @SerialName("num_travelers") val numTravelers: Int? = null,
    val adults: Int? = null,
    val children: Int? = null,
    val seniors: Int? = null,
    val infants: Int? = null,
    @SerialName("budget_usd") val budgetUsd: Double? = null,
    val interests: List<String> = emptyList(),
    val nationality: String? = null,
    @SerialName("trip_type") val tripType: String? = null,
    val pace: String? = null,
    @SerialName("carbon_appetite") val carbonAppetite: Double? = null,
)

/** The trip being viewed (api-contract §4.4). */
@Serializable
data class TripContext(
    val id: Long? = null,
    val phase: String? = null,
    val title: String? = null,
    @SerialName("start_date") val startDate: String? = null,
    @SerialName("end_date") val endDate: String? = null,
)

/** Sign-in hints (server authoritative). */
@Serializable
data class AuthContext(
    @SerialName("signed_in") val signedIn: Boolean? = null,
    @SerialName("can_ai") val canAi: Boolean? = null,
)

/** What THIS client can render (api-contract §4.4); absent on the wire ⇒ the server assumes v1. */
@Serializable
data class ClientCapabilities(
    /** Can render `tool_proposed` / `tool_result`. */
    val tools: Boolean = false,
    /** Can render `confirm_required` and round-trip an `action`. */
    val confirm: Boolean = false,
    /** Can render typed `chips` events. */
    @SerialName("chips_v2") val chipsV2: Boolean = false,
) {
    companion object {
        /** This Android build renders all three. */
        val SUPPORTED = ClientCapabilities(tools = true, confirm = true, chipsV2 = true)
    }
}

/**
 * Present ONLY when the user tapped an ACTION / confirm chip (api-contract §4.4): it echoes the exact
 * `tool`/`args`/`confirm_token` the server proposed. A read-only tool carries no [confirmToken].
 */
@Serializable
data class CopilotAction(
    val tool: String,
    val args: JsonObject,
    /** The opaque token from the matching `confirm_required` event; null for a read-only tool. */
    @SerialName("confirm_token") val confirmToken: String? = null,
)
