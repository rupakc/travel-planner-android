package io.github.rupakc.travelplanner.core.model.plan

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * Body of `POST /api/plan-name` (batch-4 #7): a catchy, engaging auto plan name from the trip, with NO airport
 * codes. [destination] (and [destinations] for multi-city) are city names, never IATA codes — the client resolves
 * codes first. Blank/empty optional fields are omitted by the JSON encoder's defaults.
 */
@Serializable
data class PlanNameRequest(
    val destination: String? = null,
    val destinations: List<String>? = null,
    val interests: List<String> = emptyList(),
    @SerialName("departure_date") val departureDate: String? = null,
    @SerialName("return_date") val returnDate: String? = null,
    @SerialName("trip_type") val tripType: String? = null,
)

/** Response of `POST /api/plan-name`: `{ "name": "<catchy, ≤60 chars, no IATA codes>" }`. */
@Serializable
data class PlanNameResponse(
    val name: String? = null,
)
