package io.github.rupakc.travelplanner.core.domain.chat

import io.github.rupakc.travelplanner.core.model.chat.AuthContext
import io.github.rupakc.travelplanner.core.model.chat.ClientCapabilities
import io.github.rupakc.travelplanner.core.model.chat.PageContext
import io.github.rupakc.travelplanner.core.model.chat.SearchCriteria
import io.github.rupakc.travelplanner.core.model.search.TravelSearchRequest

/**
 * Builds the additive Trip Co-pilot v2 request context (api-contract §4.4) shared by the docked co-pilot and the full
 * chat, so both clients send the same shapes. Pure and total: everything is a hint the server bounds and may ignore;
 * nothing here changes the meaning of the existing request fields, and an old backend ignores all of it.
 */
object CopilotRequestContext {
    /** This Android build renders tool progress, confirmations and typed chips. */
    val CAPABILITIES: ClientCapabilities = ClientCapabilities.SUPPORTED

    /** A compact echo of the search request behind the results on screen, or null when there is none. */
    fun searchCriteria(request: TravelSearchRequest?): SearchCriteria? =
        request?.let { r ->
            SearchCriteria(
                origin = r.origin,
                destination = r.destination,
                destinations = r.destinations?.takeIf { it.isNotEmpty() },
                departureDate = r.departureDate,
                returnDate = r.returnDate?.takeIf(String::isNotBlank),
                numTravelers = r.numTravelers,
                adults = r.adults,
                children = r.children,
                seniors = r.seniors,
                infants = r.infants,
                budgetUsd = r.budgetUsd,
                interests = r.interests,
                nationality = r.nationality.takeIf(String::isNotBlank),
                tripType = r.tripType,
                pace = r.pace,
                carbonAppetite = r.carbonAppetite,
            )
        }

    /**
     * The page context for a co-pilot surface. [activeSection] is the section wire id in view (or null), [auth] the
     * sign-in hints (the server re-checks the token). Returns a minimal object when nothing is known — still valid.
     */
    fun pageContext(
        route: String,
        surface: String,
        request: TravelSearchRequest?,
        activeSection: String? = null,
        auth: AuthContext? = null,
    ): PageContext =
        PageContext(
            route = route,
            activeSection = activeSection,
            surface = surface,
            searchCriteria = searchCriteria(request),
            auth = auth,
        )
}
