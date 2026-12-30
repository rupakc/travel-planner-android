package io.github.rupakc.travelplanner.core.model.reference

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * `GET /api/airports/search` element. Two row kinds: the default/legacy **airport**
 * row (an `iata_code`), and the opt-in (`include=places`) **city** row — the town the
 * traveller typed (e.g. Hoi An), with its region name and nearest mapped airports, so
 * the city itself is selectable and drives content search while its airport feeds only
 * flights/transport. The city fields default to empty, so an older backend's rows (no
 * `kind`) decode exactly as before.
 */
@Serializable
data class Airport(
    @SerialName("iata_code") val iataCode: String? = null,
    val name: String? = null,
    val city: String? = null,
    val country: String? = null,
    @SerialName("country_code") val countryCode: String? = null,
    /** Row discriminator: `"airport"` (default/legacy) or `"city"` (include=places). Null on older backends. */
    val kind: String? = null,
    /** A city row's GeoNames id — a stable key so two same-named towns never collide; null for airport rows. */
    val id: Int? = null,
    /** A city row's region (state/province) name; null for airport rows. */
    val admin1: String? = null,
    /** A city row's nearest mapped airport codes (nearest first); empty for airport rows. */
    val airports: List<String> = emptyList(),
)

/**
 * One entry of `GET /api/airports/resolve?codes=NYC,TYO` (batch-4 #6): the real city/country for an airport
 * code, so screens show "New York" instead of "NYC". Unknown codes are omitted from the response map.
 */
@Serializable
data class AirportResolveEntry(
    val code: String? = null,
    val city: String? = null,
    val country: String? = null,
    @SerialName("country_code") val countryCode: String? = null,
)

/** `GET /api/nationalities/search` element. */
@Serializable
data class Nationality(
    val nationality: String? = null,
    val country: String? = null,
    @SerialName("country_code") val countryCode: String? = null,
)
