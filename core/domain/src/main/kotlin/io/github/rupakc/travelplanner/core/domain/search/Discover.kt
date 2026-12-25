package io.github.rupakc.travelplanner.core.domain.search

import io.github.rupakc.travelplanner.core.common.AppError
import io.github.rupakc.travelplanner.core.common.AppResult
import io.github.rupakc.travelplanner.core.model.search.DiscoveredDestination
import io.github.rupakc.travelplanner.core.model.search.DiscoveryRequest
import io.github.rupakc.travelplanner.core.model.search.TravelSearchRequest
import java.util.Locale

/** Web Surprise-me button rule: enabled only with an origin and a nationality. */
fun canDiscover(form: SearchForm): Boolean = form.origin.isNotBlank() && form.nationality.isNotBlank()

/** Everyone the discover form says is travelling; 0 when it has nobody. A Surprise me card may speak only for this party. */
fun discoverParty(form: SearchForm): Int =
    with(form.travellers) { adults.coerceAtLeast(0) + children.coerceAtLeast(0) + seniors.coerceAtLeast(0) + infants.coerceAtLeast(0) }

private const val UNPROCESSABLE = 422

/**
 * Sends [request] through [call]. A backend from before a party without adults was accepted answers a seniors-only
 * party with a raw validation error (422 "Input should be greater than or equal to 1"): then it is asked once more with
 * one adult. That answer's traveller count differs from the party sent, so no card states a party for it
 * ([io.github.rupakc.travelplanner.core.model.search.DiscoveredDestination.partyCovered]).
 */
suspend fun <T> discoverForParty(request: DiscoveryRequest, call: suspend (DiscoveryRequest) -> AppResult<T>): AppResult<T> {
    val first = call(request)
    val refused = ((first as? AppResult.Failure)?.error as? AppError.Client)?.status == UNPROCESSABLE
    return if (refused && request.adults < 1) call(request.copy(adults = 1)) else first
}

/** Web `handleDiscover` body from the discover form. */
fun toDiscoveryRequest(form: SearchForm, locale: Locale): DiscoveryRequest =
    DiscoveryRequest(
        origin = form.origin.trim(),
        departureDate = form.departureDate,
        nationality = form.nationality.trim(),
        budgetUsd = parseBudget(form.budgetUsd, locale),
        returnDate = form.returnDate.ifBlank { null },
        interests = form.interests,
        // The real party: the backend accepts a party without adults (two seniors). Only a form with nobody
        // at all sends one adult, and then no card states a party ([discoverParty] is 0).
        adults = if (discoverParty(form) < 1) 1 else form.travellers.adults.coerceAtLeast(0),
        children = form.travellers.children,
        seniors = form.travellers.seniors,
        infants = form.travellers.infants,
    )

/**
 * Web DestinationCard "Plan this trip": the known form takes the pick ("City, Country") plus the
 * discover form's origin, dates, nationality, budget and interests; everything else stays.
 */
fun applyDiscoveredDestination(known: SearchForm, discover: SearchForm, pick: DiscoveredDestination): SearchForm =
    known.copy(
        destination = listOfNotNull(pick.city?.ifBlank { null }, pick.country?.ifBlank { null }).joinToString(", "),
        origin = discover.origin,
        departureDate = discover.departureDate,
        returnDate = discover.returnDate,
        nationality = discover.nationality,
        budgetUsd = discover.budgetUsd,
        interests = discover.interests,
        // Surprise me has no trip type: no end date there meant one way.
        tripType = if (discover.returnDate.isBlank()) TravelSearchRequest.TRIP_ONE_WAY else known.tripType,
    )

/** Web visa badge kinds on a DestinationCard. */
enum class VisaBadge { VISA_FREE, ON_ARRIVAL, E_VISA, REQUIRED, VERIFY }

fun visaBadge(visaType: String?): VisaBadge =
    when (visaType) {
        "visa-free" -> VisaBadge.VISA_FREE
        "visa-on-arrival" -> VisaBadge.ON_ARRIVAL
        "e-visa" -> VisaBadge.E_VISA
        "required" -> VisaBadge.REQUIRED
        else -> VisaBadge.VERIFY
    }
