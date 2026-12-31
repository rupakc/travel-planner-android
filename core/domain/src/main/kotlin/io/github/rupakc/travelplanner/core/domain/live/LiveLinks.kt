package io.github.rupakc.travelplanner.core.domain.live

import java.net.URI
import java.net.URLEncoder
import java.util.Locale

/**
 * [uri] when it is an absolute http(s) link with a host, else null. Grounded answers are shown
 * as links only through this check (no `intent:`, `javascript:` or `file:` schemes).
 */
fun safeWebUri(uri: String?): String? {
    val text = uri?.trim()?.takeIf(String::isNotEmpty) ?: return null
    val parsed = runCatching { URI(text) }.getOrNull() ?: return null
    val scheme = parsed.scheme?.lowercase(Locale.ROOT)
    return text.takeIf { (scheme == "https" || scheme == "http") && !parsed.host.isNullOrBlank() }
}

/** A Google Search link for one "Searched for" query (the spec's Search Suggestions alternative). */
fun googleSearchUrl(query: String): String = "https://www.google.com/search?q=" + URLEncoder.encode(query.trim(), "UTF-8")

/**
 * A Google Maps directions deep link for a proposed transport route, or null when [origin]/[destination] are blank
 * (never a broken or guessed link). [mode] picks the travel mode — `car` → driving, everything else (train/bus/mixed)
 * → transit. [waypoints] are intermediate stops (blank ones dropped), joined by a literal pipe. This is navigation help
 * for the model's own route, not a data source — the same spirit as [googleSearchUrl].
 */
fun googleMapsDirectionsUrl(
    origin: String?,
    destination: String?,
    mode: String?,
    waypoints: List<String> = emptyList(),
): String? {
    val from = origin?.trim()?.takeIf(String::isNotEmpty) ?: return null
    val to = destination?.trim()?.takeIf(String::isNotEmpty) ?: return null
    val travelMode = if (mode?.trim()?.lowercase(Locale.ROOT) == "car") "driving" else "transit"

    fun enc(s: String) = URLEncoder.encode(s, "UTF-8")
    val stops = waypoints.mapNotNull { it.trim().takeIf(String::isNotEmpty) }
    val wp = if (stops.isEmpty()) "" else "&waypoints=" + stops.joinToString("|") { enc(it) }
    return "https://www.google.com/maps/dir/?api=1&origin=${enc(from)}&destination=${enc(to)}&travelmode=$travelMode$wp"
}
