package io.github.rupakc.travelplanner.feature.search.components

import io.github.rupakc.travelplanner.core.model.reference.Airport

/**
 * Pure mapping for the From/To/stop field over `GET /api/airports/search` (web `AirportSearch` parity).
 *
 * A row is either a selectable **city/town** (`include=places`, [Airport.kind] == "city") or an **airport**.
 * Picking a city stores the typed town string so every content section searches the city, while its mapped
 * airport feeds only flights/transport; picking an airport stores the IATA code exactly as before.
 */

/** True when this row is a selectable city/town, not an airport. */
internal fun Airport.isCityRow(): Boolean = kind == "city"

/** A city row's display/emit string: "Hoi An, Vietnam" (or just the town when the country is unknown). */
internal fun airportCityValue(a: Airport): String =
    if (a.country.isNullOrBlank()) a.name.orEmpty() else "${a.name.orEmpty()}, ${a.country}"

/**
 * What a pick stores in the field: a **city** row emits the town string (content searches the typed city);
 * an **airport** row emits its IATA code (falling back to its city) exactly as before.
 */
internal fun airportFieldValue(a: Airport): String =
    if (a.isCityRow()) airportCityValue(a) else a.iataCode.orEmpty().ifBlank { a.city.orEmpty() }

/** What the field shows after a pick: the city string, or the familiar "IATA — City, Country". */
internal fun airportFieldDisplay(a: Airport): String =
    if (a.isCityRow()) {
        airportCityValue(a)
    } else {
        listOfNotNull(a.iataCode, listOfNotNull(a.city, a.country).joinToString(", ").ifBlank { null }).joinToString(" — ")
    }

/** A stable list key: a city row keys on its GeoNames id (same-named towns never collide); an airport on its code. */
internal fun airportRowKey(a: Airport): String =
    if (a.isCityRow()) "city:${a.id ?: "${a.name}:${a.countryCode.orEmpty()}"}" else a.iataCode ?: a.name.orEmpty()
