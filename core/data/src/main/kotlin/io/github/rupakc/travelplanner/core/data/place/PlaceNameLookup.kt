package io.github.rupakc.travelplanner.core.data.place

import io.github.rupakc.travelplanner.core.common.AppResult
import io.github.rupakc.travelplanner.core.data.repository.SearchRepository
import io.github.rupakc.travelplanner.core.domain.place.airportCodesIn
import io.github.rupakc.travelplanner.core.domain.place.cityForCode
import io.github.rupakc.travelplanner.core.domain.place.placeName
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.update

/**
 * The one airport-code → city lookup for every screen (web `useAirportCities`): the search form stores "LIS",
 * screens show "Lisbon". Codes are resolved in one batch call (`GET /api/airports/resolve`, batch-4 #6) with a
 * per-code fallback to `GET /api/airports/search` (older backends have no resolve route); both read the backend's
 * local airport data (no paid calls). The cities found are kept for the process. A code the lookup cannot name
 * stays a code (display with [io.github.rupakc.travelplanner.core.domain.place.placeName]); a miss is asked again.
 */
@Singleton
class PlaceNameLookup
    @Inject
    constructor(
        private val search: SearchRepository,
    ) {
        private val known = MutableStateFlow<Map<String, String>>(emptyMap())

        /** Set once the batch resolve route 404s, so we don't keep calling it before each per-code fallback. */
        @Volatile private var batchUnavailable = false

        /** Every code → city found so far. */
        val names: StateFlow<Map<String, String>> = known.asStateFlow()

        /** Looks up the airport codes among [places] not known yet; returns code → city for the codes in [places] that have one. */
        suspend fun resolve(places: Iterable<String?>): Map<String, String> {
            val codes = airportCodesIn(places)
            var unknown = codes.filterNot { it in known.value }
            if (unknown.isEmpty()) return known.value.filterKeys { it in codes }
            if (!batchUnavailable) {
                when (val batch = search.resolveAirports(unknown)) {
                    is AppResult.Success -> {
                        val found = unknown.mapNotNull { code -> batch.value[code]?.city?.trim()?.takeIf(String::isNotEmpty)?.let { code to it } }
                        if (found.isNotEmpty()) known.update { it + found }
                    }

                    is AppResult.Failure -> {
                        batchUnavailable = true
                    }
                }
            }
            // Anything the batch could not name (older backend, batch miss) falls back to the per-code search.
            unknown = unknown.filterNot { it in known.value }
            unknown.forEach { code ->
                val rows = (search.airports(code, LOOKUP_LIMIT) as? AppResult.Success)?.value.orEmpty()
                cityForCode(code, rows)?.let { city -> known.update { it + (code to city) } }
            }
            return known.value.filterKeys { it in codes }
        }

        /** [place] as shown: its city when it is a known airport code, else [place] itself. */
        suspend fun displayName(place: String): String = placeName(place, resolve(listOf(place)))

        /**
         * Code → city for the codes among [places]: the names already known at once, then (when the lookup finds
         * more) the fuller map. Completes after the lookup, so a screen can `flatMapLatest` over its data.
         */
        fun namesFor(places: Iterable<String?>): Flow<Map<String, String>> =
            flow {
                val codes = airportCodesIn(places)
                val first = known.value.filterKeys { it in codes }
                emit(first)
                if (codes.any { it !in first }) {
                    val found = resolve(codes)
                    if (found != first) emit(found)
                }
            }

        private companion object {
            const val LOOKUP_LIMIT = 5
        }
    }
