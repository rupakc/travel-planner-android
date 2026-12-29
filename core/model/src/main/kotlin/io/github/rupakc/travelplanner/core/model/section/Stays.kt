package io.github.rupakc.travelplanner.core.model.section

import io.github.rupakc.travelplanner.core.model.json.EmptyJsonObject
import io.github.rupakc.travelplanner.core.model.json.LenientBoolean
import io.github.rupakc.travelplanner.core.model.json.LenientDouble
import io.github.rupakc.travelplanner.core.model.json.LenientInt
import io.github.rupakc.travelplanner.core.model.json.LenientString
import io.github.rupakc.travelplanner.core.model.json.LenientStringList
import io.github.rupakc.travelplanner.core.model.json.RawBacked
import io.github.rupakc.travelplanner.core.model.json.RawBackedListSerializer
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.Transient
import kotlinx.serialization.json.JsonObject

/** §3.4.3 hotels (luxury → budget tiers; multi-city adds [Hotel.city]). */
@Serializable
data class HotelsData(
    @Serializable(with = HotelListSerializer::class) val results: List<Hotel> = emptyList(),
    /** Multi-city stops that came back empty (server-side `coverage.py`); see [GastronomyData.missingCities]. */
    @SerialName("missing_cities") val missingCities: LenientStringList = emptyList(),
    override val error: String? = null,
    override val verification: Verification? = null,
) : SectionData

@Serializable
data class Hotel(
    val name: String? = null,
    @SerialName("star_rating") val starRating: LenientDouble = null,
    @SerialName("price_per_night_usd") val pricePerNightUsd: LenientDouble = null,
    @SerialName("total_price_usd") val totalPriceUsd: LenientDouble = null,
    val location: String? = null,
    val amenities: LenientStringList = emptyList(),
    @SerialName("why_pick") val whyPick: String? = null,
    val neighborhood: String? = null,
    @SerialName("booking_url") val bookingUrl: String? = null,
    @SerialName("review_score") val reviewScore: LenientDouble = null,
    val source: String? = null,
    @SerialName("source_snippet") val sourceSnippet: String? = null,
    @SerialName("link_verified") val linkVerified: LenientBoolean = null,
    val city: String? = null,
    /**
     * Multi-city: the index in the request's `destinations` of the city this hotel is in, written by the server
     * (the app keeps stops as airport codes, which [city] cannot be matched to). Null on a one-city trip, for a
     * hotel in none of the trip's cities, and on an older backend.
     */
    @SerialName("stop_index") val stopIndex: LenientInt = null,
    /** Real image (C5); absent → clients draw a labelled illustration. */
    @Serializable(with = LenientItemImageSerializer::class) val image: ItemImage? = null,
    @Transient override val raw: JsonObject = EmptyJsonObject,
) : RawBacked<Hotel> {
    override fun withRaw(raw: JsonObject): Hotel = copy(raw = raw)
}

object HotelListSerializer : RawBackedListSerializer<Hotel>(Hotel.serializer())

/** §3.4.4 activities (15–20, relevance [Activity.similarityScore] 0..1). */
@Serializable
data class ActivitiesData(
    @Serializable(with = ActivityListSerializer::class) val results: List<Activity> = emptyList(),
    /** Multi-city stops that came back empty (server-side `coverage.py`); see [GastronomyData.missingCities]. */
    @SerialName("missing_cities") val missingCities: LenientStringList = emptyList(),
    override val error: String? = null,
    override val verification: Verification? = null,
) : SectionData

@Serializable
data class Activity(
    val name: String? = null,
    val description: String? = null,
    /** food|history|adventure|culture|nature|shopping|nightlife|wellness|art|sport|family|general */
    val category: String? = null,
    @SerialName("duration_hours") val durationHours: LenientDouble = null,
    @SerialName("price_usd") val priceUsd: LenientDouble = null,
    val location: String? = null,
    /** getyourguide|viator|klook|tripadvisor|tiqets|musement|web */
    val source: String? = null,
    @SerialName("similarity_score") val similarityScore: LenientDouble = null,
    val rating: LenientDouble = null,
    @SerialName("review_count") val reviewCount: LenientInt = null,
    @SerialName("accessibility_features") val accessibilityFeatures: LenientStringList = emptyList(),
    @SerialName("family_friendly") val familyFriendly: LenientBoolean = null,
    @SerialName("age_suitability") val ageSuitability: LenientString = null,
    @SerialName("hidden_gem") val hiddenGem: LenientBoolean = null,
    /** True for a day trip reachable from the destination; powers the web↔Android "Day trip" pill. Absent on older backends. */
    @SerialName("day_trip") val dayTrip: LenientBoolean = null,
    /** True when that day trip is in a different country; powers the "International day trip" pill and implies [dayTrip]. Absent on older backends. */
    @SerialName("cross_border") val crossBorder: LenientBoolean = null,
    @SerialName("booking_url") val bookingUrl: String? = null,
    val city: String? = null,
    /** Detail-sheet extras (additive; old backends omit them). */
    val highlights: LenientStringList = emptyList(),
    val duration: String? = null,
    @SerialName("best_time") val bestTime: String? = null,
    @SerialName("whats_included") val whatsIncluded: LenientStringList = emptyList(),
    /** Link-import extra (shape UNVERIFIED beyond truthiness). */
    @SerialName("from_link") val fromLink: LenientBoolean = null,
    /** Real image (C5); absent → clients draw a labelled illustration. */
    @Serializable(with = LenientItemImageSerializer::class) val image: ItemImage? = null,
    /** Per-item verification (C3); absent on older backends. */
    @Serializable(with = LenientItemVerificationSerializer::class) val verification: ItemVerification? = null,
    @Transient override val raw: JsonObject = EmptyJsonObject,
) : RawBacked<Activity> {
    override fun withRaw(raw: JsonObject): Activity = copy(raw = raw)
}

object ActivityListSerializer : RawBackedListSerializer<Activity>(Activity.serializer())

/** §3.4.5 places to see. */
@Serializable
data class PlacesData(
    @Serializable(with = PlaceListSerializer::class) val results: List<PlaceToSee> = emptyList(),
    /** Multi-city stops that came back empty (server-side `coverage.py`); see [GastronomyData.missingCities]. */
    @SerialName("missing_cities") val missingCities: LenientStringList = emptyList(),
    override val error: String? = null,
    override val verification: Verification? = null,
) : SectionData

@Serializable
data class PlaceToSee(
    val name: String? = null,
    val category: String? = null,
    val description: String? = null,
    val neighbourhood: String? = null,
    val address: String? = null,
    val rating: LenientDouble = null,
    @SerialName("review_count") val reviewCount: LenientInt = null,
    @SerialName("visit_duration_hours") val visitDurationHours: LenientDouble = null,
    @SerialName("best_time_to_visit") val bestTimeToVisit: LenientString = null,
    /** 0 = free, null = unknown. */
    @SerialName("admission_fee_usd") val admissionFeeUsd: LenientDouble = null,
    val highlights: LenientStringList = emptyList(),
    @SerialName("why_visit") val whyVisit: String? = null,
    @SerialName("visit_duration") val visitDuration: String? = null,
    @SerialName("best_time") val bestTime: String? = null,
    @SerialName("info_url") val infoUrl: String? = null,
    val source: String? = null,
    @SerialName("accessibility_features") val accessibilityFeatures: LenientStringList = emptyList(),
    @SerialName("wheelchair_accessible") val wheelchairAccessible: LenientBoolean = null,
    @SerialName("family_friendly") val familyFriendly: LenientBoolean = null,
    @SerialName("hidden_gem") val hiddenGem: LenientBoolean = null,
    /** True for a day trip reachable from the destination; powers the web↔Android "Day trip" pill. Absent on older backends. */
    @SerialName("day_trip") val dayTrip: LenientBoolean = null,
    /** True when that day trip is in a different country; powers the "International day trip" pill and implies [dayTrip]. Absent on older backends. */
    @SerialName("cross_border") val crossBorder: LenientBoolean = null,
    /** Real image (C5); absent → clients draw a labelled illustration. */
    @Serializable(with = LenientItemImageSerializer::class) val image: ItemImage? = null,
    /** Per-item verification (C3); absent on older backends. */
    @Serializable(with = LenientItemVerificationSerializer::class) val verification: ItemVerification? = null,
    @Transient override val raw: JsonObject = EmptyJsonObject,
) : RawBacked<PlaceToSee> {
    override fun withRaw(raw: JsonObject): PlaceToSee = copy(raw = raw)
}

object PlaceListSerializer : RawBackedListSerializer<PlaceToSee>(PlaceToSee.serializer())

/** Shopping Avenue (web Shopping Avenue): markets/shops/districts to shop at, and things to buy. */
@Serializable
data class ShoppingData(
    @Serializable(with = ShoppingListSerializer::class) val results: List<ShoppingPlace> = emptyList(),
    /** Multi-city stops that came back empty (server-side `coverage.py`); see [GastronomyData.missingCities]. */
    @SerialName("missing_cities") val missingCities: LenientStringList = emptyList(),
    override val error: String? = null,
    override val verification: Verification? = null,
) : SectionData

/**
 * One Shopping Avenue line item. [kind] discriminates a `spot` (a place to shop: market, district, store —
 * [thingsToBuy], [neighbourhood], [address], [openingHours]) from an `item` (a thing to buy: souvenir, local
 * craft, gift — [whereToBuy]). [priceNote] is an estimate string shown as-is (never a number). [rating] and
 * [reviewCount] are always null on the wire (no rating pill is ever shown). [mapsUrl] is a Google Maps link
 * (spots), [infoUrl] a learn-more link. [localImpact] marks places that support local/indigenous communities.
 */
@Serializable
data class ShoppingPlace(
    /** "spot" (a place to shop) or "item" (a thing to buy). */
    val kind: String? = null,
    val name: String? = null,
    val category: String? = null,
    val description: String? = null,
    val neighbourhood: String? = null,
    val address: String? = null,
    /** Spots: what to buy there. */
    @SerialName("things_to_buy") val thingsToBuy: LenientStringList = emptyList(),
    /** Items: where to find it. */
    @SerialName("where_to_buy") val whereToBuy: LenientStringList = emptyList(),
    val highlights: LenientStringList = emptyList(),
    @SerialName("why_visit") val whyVisit: String? = null,
    /** An estimate string, e.g. "~$10–30 per item (estimate)"; rendered verbatim, never parsed into a number. */
    @SerialName("price_note") val priceNote: LenientString = null,
    @SerialName("opening_hours") val openingHours: LenientString = null,
    @SerialName("best_time") val bestTime: String? = null,
    @SerialName("local_impact") val localImpact: LenientBoolean = null,
    @SerialName("local_impact_note") val localImpactNote: String? = null,
    @SerialName("hidden_gem") val hiddenGem: LenientBoolean = null,
    @SerialName("family_friendly") val familyFriendly: LenientBoolean = null,
    @SerialName("wheelchair_accessible") val wheelchairAccessible: LenientBoolean = null,
    @SerialName("accessibility_features") val accessibilityFeatures: LenientStringList = emptyList(),
    @SerialName("info_url") val infoUrl: String? = null,
    @SerialName("maps_url") val mapsUrl: String? = null,
    val source: String? = null,
    /** Always null on the wire (never render a rating). */
    val rating: LenientDouble = null,
    /** Always null on the wire (never render a review count). */
    @SerialName("review_count") val reviewCount: LenientInt = null,
    /** Real image (C5); absent → clients draw a labelled illustration. */
    @Serializable(with = LenientItemImageSerializer::class) val image: ItemImage? = null,
    /** Per-item verification (C3); absent on older backends. */
    @Serializable(with = LenientItemVerificationSerializer::class) val verification: ItemVerification? = null,
    @Transient override val raw: JsonObject = EmptyJsonObject,
) : RawBacked<ShoppingPlace> {
    override fun withRaw(raw: JsonObject): ShoppingPlace = copy(raw = raw)
}

object ShoppingListSerializer : RawBackedListSerializer<ShoppingPlace>(ShoppingPlace.serializer())

/** §3.4.6 free walking tours (crawler). */
@Serializable
data class WalkingToursData(
    @Serializable(with = WalkingTourListSerializer::class) val results: List<WalkingTour> = emptyList(),
    /** Per-provider crawl status; element keys beyond `status` UNVERIFIED. */
    val sources: List<JsonObject> = emptyList(),
    /** Multi-city stops that came back empty (server-side `coverage.py`); see [GastronomyData.missingCities]. */
    @SerialName("missing_cities") val missingCities: LenientStringList = emptyList(),
    override val error: String? = null,
    override val verification: Verification? = null,
) : SectionData

@Serializable
data class WalkingTour(
    val id: String? = null,
    val name: String? = null,
    val provider: String? = null,
    @SerialName("provider_key") val providerKey: String? = null,
    val url: String? = null,
    @SerialName("image_url") val imageUrl: String? = null,
    val description: String? = null,
    val rating: LenientDouble = null,
    @SerialName("review_count") val reviewCount: LenientInt = null,
    val duration: LenientString = null,
    @SerialName("price_note") val priceNote: LenientString = null,
    val city: String? = null,
    val reason: String? = null,
    val highlights: LenientStringList = emptyList(),
    @SerialName("meeting_point") val meetingPoint: String? = null,
    val languages: LenientStringList = emptyList(),
    @SerialName("top_pick") val topPick: LenientBoolean = null,
    /** Full cleaned detail-page text (C4) when the crawler has it; [description] is the complete provider text. */
    val about: LenientString = null,
    /** True when the provider's own text ([about], else [description]) reached the backend cut off (shown to its last full sentence). */
    @SerialName("about_truncated") val aboutTruncated: LenientBoolean = null,
    /** A fuller text the model wrote from this record for a cut-off provider text. Never the provider's words: always labelled as AI. */
    @SerialName("about_ai") val aboutAi: LenientString = null,
    @Transient override val raw: JsonObject = EmptyJsonObject,
) : RawBacked<WalkingTour> {
    override fun withRaw(raw: JsonObject): WalkingTour = copy(raw = raw)
}

object WalkingTourListSerializer : RawBackedListSerializer<WalkingTour>(WalkingTour.serializer())

/** §3.4.7 events ("What's On"). */
@Serializable
data class EventsData(
    @Serializable(with = TravelEventListSerializer::class) val results: List<TravelEvent> = emptyList(),
    /** Multi-city stops that came back empty (server-side `coverage.py`); see [GastronomyData.missingCities]. */
    @SerialName("missing_cities") val missingCities: LenientStringList = emptyList(),
    override val error: String? = null,
    override val verification: Verification? = null,
) : SectionData

@Serializable
data class TravelEvent(
    val name: String? = null,
    /** festival|music|exhibition|sports|market|seasonal|holiday|other */
    val category: String? = null,
    val description: String? = null,
    @SerialName("start_date") val startDate: String? = null,
    @SerialName("end_date") val endDate: String? = null,
    /** confirmed_annual | typical_season */
    @SerialName("date_certainty") val dateCertainty: String? = null,
    val location: String? = null,
    val venue: String? = null,
    val url: String? = null,
    /**
     * A real page the verifier found for an event the model gave no [url] (backend writes it only from a passing
     * `web_search` check: http(s), never a search URL). Additive; absent on older backends. Clients prefer [url],
     * then [sourceUrl], and otherwise offer a labelled "Find online" web search.
     */
    @SerialName("source_url") val sourceUrl: String? = null,
    /** "Free" | "$30-80" | "Varies" — free text, never parsed into a number. */
    val price: LenientString = null,
    /** highlight | consider */
    val impact: String? = null,
    @SerialName("interest_match") val interestMatch: LenientStringList = emptyList(),
    /** Real image (C5); absent → clients draw a labelled illustration. */
    @Serializable(with = LenientItemImageSerializer::class) val image: ItemImage? = null,
    /** Per-item verification (C3); absent on older backends. */
    @Serializable(with = LenientItemVerificationSerializer::class) val verification: ItemVerification? = null,
    /** Detail-modal text (C4): 3–6 sentences, more than [description]; absent on older backends. */
    val about: LenientString = null,
    @Transient override val raw: JsonObject = EmptyJsonObject,
) : RawBacked<TravelEvent> {
    override fun withRaw(raw: JsonObject): TravelEvent = copy(raw = raw)
}

object TravelEventListSerializer : RawBackedListSerializer<TravelEvent>(TravelEvent.serializer())
