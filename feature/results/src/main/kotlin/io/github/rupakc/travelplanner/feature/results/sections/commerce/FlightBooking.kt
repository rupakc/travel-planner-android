package io.github.rupakc.travelplanner.feature.results.sections.commerce

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import io.github.rupakc.travelplanner.core.designsystem.component.TpTextButton
import io.github.rupakc.travelplanner.core.designsystem.theme.TravelTheme
import io.github.rupakc.travelplanner.core.model.section.BookingLink
import io.github.rupakc.travelplanner.core.model.section.Flight
import io.github.rupakc.travelplanner.core.model.section.FlightLeg
import io.github.rupakc.travelplanner.core.model.section.isHttpUrl
import io.github.rupakc.travelplanner.core.ui.rememberLinkOpener
import io.github.rupakc.travelplanner.feature.results.R
import java.net.URI

/**
 * Where a flight card's booking controls point (contract C2). [primaryUrl] is the route + dates
 * deep link "Book" opens (the flight's `booking_url`, else its first openable `booking_links` entry);
 * [primaryProvider] names that site ("Google Flights") when known; [compare] are the other
 * providers' deep links for the same search; [airlineUrl] is the airline's own site. Only
 * http(s) URLs ever reach the UI; nothing here is invented — names come from the API or the URL host.
 */
internal data class FlightBookingTargets(
    val primaryUrl: String?,
    val primaryProvider: String?,
    val compare: List<CompareLink>,
    val airlineUrl: String?,
)

/** One "Compare on …" link. */
internal data class CompareLink(val name: String, val url: String)

internal fun flightBookingTargets(flight: Flight): FlightBookingTargets {
    // (link, trimmed http(s) url) pairs, first occurrence of each URL wins.
    val links = flight.bookingLinks.mapNotNull { link -> link.url?.trim()?.takeIf(::isHttpUrl)?.let { link to it } }.distinctBy { it.second }
    val primary = flight.bookingUrl?.trim()?.takeIf(::isHttpUrl) ?: links.firstOrNull()?.second
    val primaryProvider = links.firstOrNull { it.second == primary }?.first?.let(::providerName) ?: providerFromUrl(primary)
    val compare =
        links
            .filter { it.second != primary }
            .mapNotNull { (link, url) -> providerName(link)?.let { CompareLink(it, url) } }
            .filter { it.name != primaryProvider }
            .distinctBy { it.name }
    return FlightBookingTargets(primary, primaryProvider, compare, flight.airlineUrl?.trim()?.takeIf(::isHttpUrl))
}

/** Display name of a booking link: the backend's label, else the known provider id, else the URL host. */
internal fun providerName(link: BookingLink): String? =
    link.label?.trim()?.takeIf(String::isNotEmpty)
        ?: KNOWN_PROVIDERS[link.provider?.trim()?.lowercase()]
        ?: providerFromUrl(link.url)

/** The flight-search site a URL belongs to, from its host (null when not a known provider). */
internal fun providerFromUrl(url: String?): String? {
    val trimmed = url?.trim()?.takeIf(::isHttpUrl) ?: return null
    val uri = runCatching { URI(trimmed) }.getOrNull() ?: return null
    val host = uri.host?.lowercase()?.removePrefix("www.") ?: return null
    val path = uri.path.orEmpty().lowercase()
    return when {
        host.startsWith("google.") && path.startsWith("/travel/flights") -> KNOWN_PROVIDERS["google_flights"]
        host.startsWith("flights.google.") -> KNOWN_PROVIDERS["google_flights"]
        host.contains("skyscanner.") -> KNOWN_PROVIDERS["skyscanner"]
        host.contains("kayak.") -> KNOWN_PROVIDERS["kayak"]
        else -> null
    }
}

/** Brand names of the contract's providers (not translated: they are proper names). */
private val KNOWN_PROVIDERS = mapOf("google_flights" to "Google Flights", "skyscanner" to "Skyscanner", "kayak" to "Kayak")

/** True when a leg carries anything worth showing (an empty `"return": {}` is not a return flight). */
internal fun FlightLeg.hasContent(): Boolean =
    listOf(airline, flightNumber, origin, destination, departureDate, departureTime, arrivalTime).any { !it.isNullOrBlank() } ||
        durationMinutes != null ||
        stops != null

/** The return leg to render, or null for one-way flights (never an empty return block). */
internal fun Flight.visibleReturnLeg(): FlightLeg? = returnLeg?.takeIf { tripType != "one_way" && it.hasContent() }

/** One-way when the backend says so or when there is no real return leg. */
internal val Flight.isOneWay: Boolean get() = tripType == "one_way" || visibleReturnLeg() == null

/** "via Google Flights" caption beside the Book button (nothing when the provider is unknown). */
@Composable
internal fun BookViaCaption(targets: FlightBookingTargets, modifier: Modifier = Modifier) {
    val provider = targets.primaryProvider ?: return
    if (targets.primaryUrl == null) return
    Text(
        stringResource(R.string.results_flight_book_via, provider),
        modifier.testTag("flight_book_provider"),
        style = TravelTheme.typography.labelSmall,
        color = TravelTheme.colors.onSurfaceVariant,
    )
}

/**
 * "Compare on Skyscanner · Kayak" plus "Airline website": each opens its deep link in a Custom Tab
 * (http/https only, via [rememberLinkOpener]). Wraps on narrow screens and large font scales.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun FlightCompareLinks(targets: FlightBookingTargets, flightName: String, modifier: Modifier = Modifier) {
    if (targets.compare.isEmpty() && targets.airlineUrl == null) return
    val open = rememberLinkOpener()
    FlowRow(
        modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(TravelTheme.spacing.xxs),
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        if (targets.compare.isNotEmpty()) {
            Text(
                stringResource(R.string.results_flight_compare_on),
                style = TravelTheme.typography.labelMedium,
                color = TravelTheme.colors.onSurfaceVariant,
            )
            targets.compare.forEachIndexed { i, link ->
                if (i > 0) Text("·", Modifier.clearAndSetSemantics { }, style = TravelTheme.typography.labelMedium, color = TravelTheme.colors.onSurfaceVariant)
                val a11y = stringResource(R.string.results_flight_compare_a11y, flightName, link.name)
                TpTextButton(
                    onClick = { open(link.url) },
                    tid = "results.flight_compare_link",
                    modifier = Modifier.testTag("flight_compare_link").semantics { contentDescription = a11y },
                ) {
                    Text(link.name, style = TravelTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                }
            }
        }
        targets.airlineUrl?.let { url ->
            val a11y = stringResource(R.string.results_flight_airline_site_a11y, flightName)
            TpTextButton(
                onClick = { open(url) },
                tid = "results.flight_airline_link",
                modifier = Modifier.testTag("flight_airline_link").semantics { contentDescription = a11y },
            ) {
                Text(stringResource(R.string.results_flight_airline_site), style = TravelTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}
