package io.github.rupakc.travelplanner.feature.nearby

import androidx.compose.runtime.Immutable
import io.github.rupakc.travelplanner.core.domain.live.safeWebUri
import io.github.rupakc.travelplanner.core.model.nearby.NearbyPlace
import io.github.rupakc.travelplanner.core.model.nearby.NearbyResponse
import io.github.rupakc.travelplanner.core.model.nearby.NearbySectionIds
import io.github.rupakc.travelplanner.core.model.trips.Phase
import io.github.rupakc.travelplanner.core.model.trips.PutPlaceRequest
import io.github.rupakc.travelplanner.core.model.trips.Trip
import kotlin.math.roundToInt
import kotlin.math.roundToLong

/** Which switch surfaced an item (web `bucket`): mix mode tags each item personalized or gem. */
object NearbyBuckets {
    const val POPULAR = "popular"
    const val PERSONALIZED = "personalized"
    const val GEM = "gem"
}

/** A real Google review quote shown in the detail sheet; [text] is non-blank. */
@Immutable
data class NearbyReviewUi(val text: String, val author: String?, val whenText: String?)

/**
 * One place card. [mapsUri] is already checked (http/https only) or null. Every enrichment field
 * ([rating], [reviewCount], [priceLevel], [distanceM], [openNow], [address], [hours], [website],
 * [primaryType], [description], [reviews]) is present only when the backend sent it — never invented.
 */
@Immutable
data class NearbyCard(
    val key: String,
    val name: String,
    val summary: String?,
    val mapsUri: String?,
    /** True for a Google Maps grounded item (it has a place id or Maps link): never saved into a trip (web ruling R41). */
    val grounded: Boolean = false,
    val bucket: String? = null,
    val description: String? = null,
    val rating: Double? = null,
    val reviewCount: Int? = null,
    val priceLevel: Int? = null,
    val distanceM: Int? = null,
    val openNow: Boolean? = null,
    val address: String? = null,
    val hours: List<String> = emptyList(),
    val website: String? = null,
    val primaryType: String? = null,
    val reviews: List<NearbyReviewUi> = emptyList(),
)

/** A distance for a pill: metres under ~950 m (rounded to 10 m), else kilometres (1 decimal). Null when absent. */
@Immutable
data class NearbyDistance(val meters: Boolean, val value: Double)

/** Mirrors the web `nearbyDistance`: under ~950 m reads in metres (to 10 m), above that in km (1 decimal). */
fun nearbyDistance(meters: Int?): NearbyDistance? {
    if (meters == null || meters < 0) return null
    if (meters < DIST_KM_THRESHOLD_M) return NearbyDistance(meters = true, value = (meters / 10.0).roundToInt() * 10.0)
    return NearbyDistance(meters = false, value = (meters / 100.0).roundToInt() / 10.0)
}

/** A price level 1..4 as a `$` symbol string; null outside that (0 = "Free" is the caller's job, via i18n). */
fun priceSymbol(level: Int?): String? = if (level != null && level in 1..PRICE_MAX) "$".repeat(level) else null

private const val DIST_KM_THRESHOLD_M = 950
private const val PRICE_MAX = 4

/** One of the four sections, always present (maybe empty) and always in see/eat/shop/stay order. */
@Immutable
data class NearbySectionUi(val id: String, val cards: List<NearbyCard>)

/**
 * The four sections from a v2 answer: unknown section ids are ignored, a missing section is empty,
 * nameless items are dropped, and a place appears once (same `place_id` or same Maps link), in the
 * first section that lists it (see, eat, shop, stay order). Text is kept exactly as the server sent it.
 */
internal fun sectionsOf(response: NearbyResponse): List<NearbySectionUi> {
    val seenPlaces = mutableSetOf<String>()
    val seenKeys = mutableSetOf<String>()
    return NearbySectionIds.ALL.map { id ->
        val items = response.sections.filter { it.id == id }.flatMap { it.items }
        val cards =
            items.mapIndexedNotNull { i, item ->
                val name = item.name?.trim()?.takeIf(String::isNotEmpty) ?: return@mapIndexedNotNull null
                val mapsUri = safeWebUri(item.mapsUri)
                // A place is known by its place_id and by its Maps link; either one seen before = a duplicate.
                val ids = listOfNotNull(item.placeId?.trim()?.takeIf(String::isNotEmpty)?.let { "p:$it" }, mapsUri?.let { "u:$it" })
                if (ids.any { it in seenPlaces }) return@mapIndexedNotNull null
                seenPlaces += ids
                val identity = ids.firstOrNull()
                val base = "$id-" + (identity ?: "$i-$name")
                val key = if (seenKeys.add(base)) base else "$base-$i".also { seenKeys += it }
                NearbyCard(
                    key = key,
                    name = name,
                    summary = item.summary?.takeIf(String::isNotBlank),
                    mapsUri = mapsUri ?: safeWebUri(item.googleMapsUri),
                    grounded = !item.placeId.isNullOrBlank() || !item.mapsUri.isNullOrBlank(),
                    bucket = item.bucket?.trim()?.takeIf(String::isNotEmpty),
                    description = item.description?.takeIf(String::isNotBlank),
                    rating = item.rating?.takeIf { it > 0 },
                    reviewCount = item.reviewCount?.takeIf { it > 0 },
                    priceLevel = item.priceLevel?.takeIf { it in 0..PRICE_MAX },
                    distanceM = item.distanceM?.takeIf { it >= 0 },
                    openNow = item.openNow,
                    address = item.address?.takeIf(String::isNotBlank),
                    hours = item.hours.filter(String::isNotBlank),
                    website = safeWebUri(item.website),
                    primaryType = item.primaryType?.takeIf(String::isNotBlank),
                    reviews =
                        item.reviewQuotes.mapNotNull { q ->
                            q.text?.trim()?.takeIf(String::isNotEmpty)?.let {
                                NearbyReviewUi(it, q.author?.takeIf(String::isNotBlank), q.whenText?.takeIf(String::isNotBlank))
                            }
                        },
                )
            }
        NearbySectionUi(id, cards)
    }
}

/** "Kyoto, Japan" / "Portland, Maine, United States": region only when it adds something. */
internal fun placeLabel(place: NearbyPlace): String =
    listOfNotNull(place.name, place.region?.takeIf { it.isNotBlank() && it != place.name }, place.country)
        .filter(String::isNotBlank)
        .joinToString(", ")

/** Fallback Maps search when the item's link can't be opened: the name near the resolved place (`geo:` URI). */
internal fun mapsQuery(name: String, place: NearbyPlace?): String = listOfNotNull(name, place?.let(::placeLabel)).filter(String::isNotBlank).joinToString(", ")

/** A trip an "I'm here" can be recorded on. */
@Immutable
data class HereTrip(val id: Long, val title: String)

/** "I'm here": recording a nearby item as a visited place of a trip (kind `nearby`). */
object ImHere {
    const val MAX_NAME = 120
    const val KIND = "nearby"
    private const val COORD_SCALE = 1000.0

    /** Shown only for a non-grounded item, and only when the user has a trip to put it on. */
    fun available(card: NearbyCard, trips: List<HereTrip>): Boolean = !card.grounded && trips.isNotEmpty()

    fun name(raw: String): String = raw.trim().take(MAX_NAME)

    /** ~100 m, like the Near me request. */
    fun round(value: Double): Double = (value * COORD_SCALE).roundToLong() / COORD_SCALE

    /** The trips to record on: the one on the road when exactly one, else null (the user picks among [pickable]). */
    fun autoTrip(trips: List<Trip>): HereTrip? =
        trips.filter { it.phase == Phase.ON_THE_ROAD }.singleOrNull()?.let { HereTrip(it.id, it.title) }

    /** Every trip with a known phase, on-the-road ones first. */
    fun pickable(trips: List<Trip>): List<HereTrip> =
        trips.filter { it.phase != null }.sortedBy { if (it.phase == Phase.ON_THE_ROAD) 0 else 1 }.map { HereTrip(it.id, it.title) }

    /** Coordinates of the item when it has any (v2 items never do), else the rounded device location. */
    fun request(card: NearbyCard, day: String, deviceLat: Double?, deviceLng: Double?): PutPlaceRequest =
        PutPlaceRequest(
            name = name(card.name),
            kind = KIND,
            visited = true,
            day = day,
            lat = deviceLat?.let(::round),
            lng = deviceLng?.let(::round),
        )
}
