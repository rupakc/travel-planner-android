package io.github.rupakc.travelplanner.core.model.search

import io.github.rupakc.travelplanner.core.model.json.LenientBoolean
import io.github.rupakc.travelplanner.core.model.json.LenientDouble
import io.github.rupakc.travelplanner.core.model.json.LenientInt
import io.github.rupakc.travelplanner.core.model.json.LenientStringList
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject

/** `POST /api/discover` body ("Surprise me"). */
@Serializable
data class DiscoveryRequest(
    val origin: String,
    @SerialName("departure_date") val departureDate: String,
    val nationality: String,
    @SerialName("budget_usd") val budgetUsd: Double? = null,
    @SerialName("return_date") val returnDate: String? = null,
    val interests: List<String> = emptyList(),
    val adults: Int = 1,
    val children: Int = 0,
    val seniors: Int = 0,
    val infants: Int = 0,
    /** Selected ways to get there (any of flight/train/bus/car); null/empty = flights. Omitted on the wire when null. */
    @SerialName("transport_modes") val transportModes: List<String>? = null,
)

/** `POST /api/discover` response (keys from `.agents/discovery.md` + `discovery_agent.py`). */
@Serializable
data class DiscoveryResponse(val destinations: List<DiscoveredDestination> = emptyList())

@Serializable
data class DiscoveredDestination(
    val city: String? = null,
    val country: String? = null,
    /** Rough AI estimate — always label as an estimate. */
    @SerialName("estimated_cost_usd_low") val estimatedCostUsdLow: LenientDouble = null,
    @SerialName("estimated_cost_usd_high") val estimatedCostUsdHigh: LenientDouble = null,
    @SerialName("visa_type") val visaType: String? = null,
    /** false → the UI shows an amber "Verify" badge. */
    @SerialName("visa_verified") val visaVerified: LenientBoolean = null,
    @SerialName("weather_emoji") val weatherEmoji: String? = null,
    @SerialName("weather_description") val weatherDescription: String? = null,
    @SerialName("flight_duration_hours") val flightDurationHours: LenientDouble = null,
    @SerialName("flight_duration_label") val flightDurationLabel: String? = null,
    @SerialName("match_reasons") val matchReasons: LenientStringList = emptyList(),
    val highlights: LenientStringList = emptyList(),
    /**
     * `party` when the cost range is the whole trip for all travellers together, flights included
     * (set by the backend, never the model); absent on an older backend.
     */
    @SerialName("cost_covers") val costCovers: String? = null,
    /** How many travellers the cost range is for; only meaningful with [costCovers] `party`. */
    @SerialName("cost_travelers") val costTravelers: LenientInt = null,
) {
    /**
     * The party the cost range may be said to cover, or null when nothing may be said: the backend must say `party`
     * (an older one does not) and its count must be the party the request was sent for ([askedFor]), so a count the
     * traveller did not enter is never stated.
     */
    fun partyCovered(askedFor: Int?): Int? = costTravelers?.takeIf { costCovers == "party" && it >= 1 && it == askedFor }
}

/** `POST /api/compare/destination` response (`services/compare.py::summarize_destination`). */
@Serializable
data class CompareSummary(
    val destination: String? = null,
    val label: String? = null,
    val flight: CompareFlight? = null,
    val hotel: CompareHotel? = null,
    val weather: CompareWeather? = null,
    val visa: CompareVisa? = null,
    val ease: CompareEase? = null,
    @SerialName("daily_cost_usd") val dailyCostUsd: LenientDouble = null,
    val estimate: CompareEstimate? = null,
    /** Pieces that failed: subset of flights, hotels, weather, visa. */
    val missing: List<String> = emptyList(),
)

@Serializable
data class CompareFlight(
    @SerialName("price_usd") val priceUsd: LenientDouble = null,
    /** `party` when [priceUsd] is a live fare for all travellers together, `person` otherwise; absent on an older backend. */
    @SerialName("price_covers") val priceCovers: String? = null,
    /** The fare per person whatever its source, for comparing columns; absent on an older backend. */
    @SerialName("per_person_usd") val perPersonUsd: LenientDouble = null,
    val stops: LenientInt = null,
    @SerialName("duration_minutes") val durationMinutes: LenientInt = null,
    val airline: String? = null,
    val source: String? = null,
)

@Serializable
data class CompareHotel(
    @SerialName("typical_nightly_usd") val typicalNightlyUsd: LenientDouble = null,
    @SerialName("cheapest_good_nightly_usd") val cheapestGoodNightlyUsd: LenientDouble = null,
    val count: LenientInt = null,
)

@Serializable
data class CompareWeather(
    @SerialName("avg_high_c") val avgHighC: LenientDouble = null,
    @SerialName("avg_low_c") val avgLowC: LenientDouble = null,
    @SerialName("poor_days") val poorDays: LenientInt = null,
    @SerialName("total_days") val totalDays: LenientInt = null,
    val source: String? = null,
)

@Serializable
data class CompareVisa(
    @SerialName("visa_type") val visaType: String? = null,
    @SerialName("max_stay_days") val maxStayDays: LenientInt = null,
    @SerialName("fee_usd") val feeUsd: LenientDouble = null,
    @SerialName("processing_time") val processingTime: String? = null,
    val verified: LenientBoolean = null,
)

@Serializable
data class CompareEase(
    val total: LenientInt = null,
    val grade: String? = null,
    val safety: LenientInt = null,
    val english: LenientInt = null,
    val infrastructure: LenientInt = null,
    @SerialName("visa_ease") val visaEase: LenientInt = null,
)

@Serializable
data class CompareEstimate(
    @SerialName("total_usd") val totalUsd: LenientDouble = null,
    @SerialName("flight_usd") val flightUsd: LenientDouble = null,
    @SerialName("stay_usd") val stayUsd: LenientDouble = null,
    @SerialName("daily_usd") val dailyUsd: LenientDouble = null,
    @SerialName("included_in_daily") val includedInDaily: LenientBoolean = null,
    val nights: LenientInt = null,
    val partial: LenientBoolean = null,
    /** over | under | null: the whole party's cost ([partyTotalUsd]) against the budget. By this estimate only, never a fact. */
    @SerialName("budget_status") val budgetStatus: String? = null,
    /** Travellers the estimate was multiplied by for the budget check; absent on an older backend. */
    val travelers: LenientInt = null,
    /** [totalUsd] for all [travelers] together: the amount the budget was compared with; absent on an older backend. */
    @SerialName("party_total_usd") val partyTotalUsd: LenientDouble = null,
)

/** `POST /api/flights/fare-calendar` response. */
@Serializable
data class FareCalendar(
    val dates: List<FareCalendarDate> = emptyList(),
    val currency: String? = null,
    val source: String? = null,
)

@Serializable
data class FareCalendarDate(
    @SerialName("departure_date") val departureDate: String? = null,
    @SerialName("return_date") val returnDate: String? = null,
    @SerialName("cheapest_usd") val cheapestUsd: LenientDouble = null,
    @SerialName("is_selected") val isSelected: LenientBoolean = null,
)

/** `POST /api/layover` body. */
@Serializable
data class LayoverRequest(
    val city: String,
    @SerialName("duration_hours") val durationHours: Double,
    val nationality: String,
    val airport: String? = null,
    @SerialName("arrival_time") val arrivalTime: String? = null,
    val interests: List<String> = emptyList(),
)

/** `POST /api/layover` response (keys from `.agents/layover.md`; UNVERIFIED at runtime). */
@Serializable
data class LayoverPlan(
    @SerialName("feasible_to_exit") val feasibleToExit: LenientBoolean = null,
    @SerialName("transit_visa") val transitVisa: TransitVisa? = null,
    @SerialName("usable_city_hours") val usableCityHours: LenientDouble = null,
    @SerialName("buffer_advice") val bufferAdvice: String? = null,
    @SerialName("verdict_summary") val verdictSummary: String? = null,
    val plan: List<LayoverStep> = emptyList(),
    @SerialName("airside_alternative") val airsideAlternative: String? = null,
    val notes: LenientStringList = emptyList(),
    val error: String? = null,
)

@Serializable
data class TransitVisa(val required: LenientBoolean = null, val notes: String? = null)

/**
 * `POST /api/layover/details` body (frozen contract, 2026-12-25). The client derives these from the flight's existing
 * layover object and sends only what it has; every field but [airportCode] is optional. Locale is added to the body by
 * [io.github.rupakc.travelplanner.core.network.AiLocaleInterceptor], so it is not carried here.
 */
@Serializable
data class LayoverDetailsRequest(
    @SerialName("airport_code") val airportCode: String,
    @SerialName("airport_name") val airportName: String? = null,
    val city: String? = null,
    val country: String? = null,
    @SerialName("arrival_terminal") val arrivalTerminal: String? = null,
    @SerialName("departure_terminal") val departureTerminal: String? = null,
    @SerialName("layover_minutes") val layoverMinutes: Int? = null,
    val airline: String? = null,
)

/**
 * `POST /api/layover/details` response (frozen contract, Layover Details v3.1 2026-12-26). Every field is
 * additive/optional so an older client ignores unknown keys and a newer client tolerates a backend that omits them.
 * A failure comes back as [error] + [errorCode] like other single-agent routes (spend-cap → `ai_limit`); the UI then
 * shows an honest "couldn't load details" state.
 *
 * v3.1 keeps the v3 shape but changes where the section content comes from: each [LayoverSection] is a list of
 * airport-specific [items][LayoverItem] written from the layover agent's own knowledge (independently reviewed, NO web
 * scrape), so an AI-knowledge item carries NO [LayoverItem.source] and NO "Official"/"Verified" marker — it is covered
 * by the sheet's AI-generated disclaimer. Only the [transit] object stays genuinely sourced (visa-agent / crawler
 * transit-and-entry rules: feasibility + rules + per-rule sources, rendered prominently). Response [sources] therefore
 * holds only the transit/visa sources. The backend omits any section it genuinely returns empty (hide-empty safety
 * net); the client renders only what arrives. No generic filler copy exists anywhere in the contract or the UI.
 */
@Serializable
data class LayoverDetails(
    val airport: LayoverAirport? = null,
    @SerialName("layover_minutes") val layoverMinutes: LenientInt = null,
    /** Airport-specific sections (AI-knowledge items, v3.1); the backend omits any it genuinely returns empty. */
    val sections: List<LayoverSection> = emptyList(),
    /** The visa-agent + crawler transit/entry rules for this airport's country + the traveller (v3; absent on an older backend). */
    val transit: LayoverTransit? = null,
    /** Response-level sources — transit/visa only in v3.1 (AI-knowledge items carry none); [LayoverTransitRule.source] indexes into this list. */
    val sources: List<LayoverSource> = emptyList(),
    /** Personalized mini-itinerary (additive; absent on an older backend). "Add to Plan" derives its stored entry from this. */
    val plan: LayoverDetailsPlan? = null,
    val error: String? = null,
    @SerialName("error_code") val errorCode: String? = null,
)

@Serializable
data class LayoverAirport(
    val code: String? = null,
    val name: String? = null,
    val city: String? = null,
    val country: String? = null,
)

/**
 * One block of airport-specific layover guidance (v3.1). [key] is one of
 * `terminal_transfer|transit|shopping_dining|lounges|amenities|accessibility|good_to_know`. The section carries a
 * list of AI-knowledge [items] (no source); a section the backend genuinely returns empty is omitted and never
 * rendered. No `body`/`grounded` generic text and NEVER a trust/verification badge (owner's rule).
 */
@Serializable
data class LayoverSection(
    val key: String? = null,
    val title: String? = null,
    val items: List<LayoverItem> = emptyList(),
    /** Optional section-level sources (unused by AI-knowledge sections in v3.1; retained for backward compatibility). */
    val sources: List<LayoverSource> = emptyList(),
)

/**
 * One airport-specific item inside a [LayoverSection] (v3.1): a named shop/restaurant/lounge/amenity/feature with
 * where/how to access it, a one-line detail, and — when the agent genuinely knows them — its hours and cost. In v3.1
 * these come from the layover agent's own (independently reviewed) knowledge, so [source] is ABSENT (null): an
 * AI-knowledge item renders WITHOUT a source link and WITHOUT any "Official"/"Verified" marker, covered by the sheet's
 * AI-generated disclaimer. [source] remains optional for backward compatibility (a legacy/transit-style index into
 * [LayoverDetails.sources] still resolves). Hours/cost are shown only when present (never invented).
 */
@Serializable
data class LayoverItem(
    val name: String? = null,
    val location: String? = null,
    val detail: String? = null,
    val hours: String? = null,
    val cost: String? = null,
    val source: LenientInt = null,
)

/**
 * The v3 `transit` object: authoritative entry/exit/transit rules for the layover airport's country and the
 * request's traveller, from the existing visa agent + the crawler's `official_entry`. [canLeaveAirport] is derived
 * server-side from the rules + the layover duration, and is null when truly undeterminable (no generic note is
 * emitted then). Each [rules] entry cites a source by index into [sources]; a source with `official:true` renders a
 * small textual "Official" marker (NOT a badge/chip). Absent on an older backend.
 */
@Serializable
data class LayoverTransit(
    @SerialName("can_leave_airport") val canLeaveAirport: LenientBoolean = null,
    val nationality: String? = null,
    val rules: List<LayoverTransitRule> = emptyList(),
    val sources: List<LayoverSource> = emptyList(),
)

/** One transit/entry rule; [source] indexes into [LayoverTransit.sources]. */
@Serializable
data class LayoverTransitRule(
    val text: String? = null,
    val source: LenientInt = null,
)

/**
 * A source behind a sourced item/rule; shown as a tappable http/https link in the modal and in My Plan. [official] is
 * true when the fact comes from the authority's own record (visa agent / crawler `official_entry`); it drives the
 * small textual "Official" marker on transit rules and is NEVER serialized into the stored `selections.layovers`
 * entry (which keeps only `{title,url,publisher,as_of}`, byte-identical cross-platform).
 */
@Serializable
data class LayoverSource(
    val title: String? = null,
    val url: String? = null,
    val publisher: String? = null,
    @SerialName("as_of") val asOf: String? = null,
    val official: LenientBoolean = null,
)

/**
 * The additive `plan` object of [LayoverDetails] (frozen contract): a personalized, duration-aware mini layover
 * itinerary that SELECTS, ORDERS and PHRASES the airport-specific [sections][LayoverDetails.sections] + the user's
 * taste/interests/duration. It invents no new facts — it is planning/suggestion, shown without a badge and without
 * any generic filler wording. Absent on an older backend (an older client ignores it and still shows the
 * sections).
 */
@Serializable
data class LayoverDetailsPlan(
    val headline: String? = null,
    @SerialName("duration_bucket") val durationBucket: String? = null,
    val steps: List<LayoverPlanStep> = emptyList(),
    /** Echo of the user's interests that shaped the plan (not a claim). */
    @SerialName("personalized_for") val personalizedFor: LenientStringList = emptyList(),
    /**
     * v1 superset fields the backend ALWAYS populates (with server-side fallbacks), in addition to the display fields
     * above, and present on an older backend too. These — NOT the display fields — are exactly what "Add to Plan"
     * stores in `selections.layovers`, byte-identical cross-platform and to v1/v2.
     */
    val title: String? = null,
    val summary: String? = null,
    val bullets: LenientStringList = emptyList(),
)

/** One ordered step of the [LayoverDetailsPlan] mini-itinerary. [tie] names the airport-specific section it draws on, or null. */
@Serializable
data class LayoverPlanStep(
    val title: String? = null,
    val detail: String? = null,
    val tie: String? = null,
)

/**
 * Payload of the `layover_details` SSE event on `POST /api/search` (Layover Details v2, frozen contract): pre-fetched
 * [LayoverDetails] for every distinct `(airport_code, bucket)` across all flight layovers (outbound + return + every
 * multi-city leg), so opening the sheet reads already-loaded data with no network call (SLA < 2 s). Streamed after
 * flights are known and cached with the 30-min search cache; re-streamed when enrichment adds more. Only the buckets
 * actually present in the results are included.
 */
@Serializable
data class LayoverDetailsBatch(val airports: List<LayoverAirportDetails> = emptyList()) {
    /** The pre-fetched details for one airport + duration bucket, or null on a miss (then the client falls back). */
    fun lookup(airportCode: String?, bucket: String): LayoverDetails? {
        val code = airportCode?.trim()?.takeIf(String::isNotEmpty) ?: return null
        return airports.firstOrNull { it.airportCode.equals(code, ignoreCase = true) }?.buckets?.get(bucket)
    }

    /**
     * Fold a re-streamed batch into this one (enrichment adds more): an airport in [next] replaces its buckets
     * by key (new wins), airports only in the old batch are kept, order is old-first then any new airports.
     */
    fun mergeWith(next: LayoverDetailsBatch): LayoverDetailsBatch {
        if (airports.isEmpty()) return next
        if (next.airports.isEmpty()) return this

        fun key(a: LayoverAirportDetails) = a.airportCode?.trim()?.uppercase().orEmpty()
        val byKey = LinkedHashMap<String, LayoverAirportDetails>()
        airports.forEach { byKey[key(it)] = it }
        next.airports.forEach { incoming ->
            val k = key(incoming)
            val existing = byKey[k]
            byKey[k] =
                existing?.copy(
                    buckets = existing.buckets + incoming.buckets,
                    city = incoming.city ?: existing.city,
                    country =
                        incoming.country ?: existing.country,
                )
                    ?: incoming
        }
        return LayoverDetailsBatch(byKey.values.toList())
    }
}

/** One airport's pre-fetched Layover Details, keyed by duration bucket (short | medium | long | extended). */
@Serializable
data class LayoverAirportDetails(
    @SerialName("airport_code") val airportCode: String? = null,
    val city: String? = null,
    val country: String? = null,
    val buckets: Map<String, LayoverDetails> = emptyMap(),
)

/**
 * Duration-aware layover buckets (frozen contract, hours half-open): short `[0,3)`, medium `[3,6)`, long `[6,12)`,
 * extended `[12,∞)`. The client picks the bucket from the layover's own `duration_hours`; an unknown duration falls
 * to the most conservative (airside-only) [SHORT] bucket.
 */
object LayoverBuckets {
    const val SHORT = "short"
    const val MEDIUM = "medium"
    const val LONG = "long"
    const val EXTENDED = "extended"

    private const val MEDIUM_FROM = 3.0
    private const val LONG_FROM = 6.0
    private const val EXTENDED_FROM = 12.0

    fun of(durationHours: Double?): String =
        when {
            durationHours == null || durationHours < MEDIUM_FROM -> SHORT
            durationHours < LONG_FROM -> MEDIUM
            durationHours < EXTENDED_FROM -> LONG
            else -> EXTENDED
        }
}

@Serializable
data class LayoverStep(
    @SerialName("time_slot") val timeSlot: String? = null,
    val activity: String? = null,
    @SerialName("cost_usd") val costUsd: LenientDouble = null,
)

/**
 * `POST /api/stress-test` body: a [TravelSearchRequest] plus `itinerary` (required,
 * `{days:[…]}`) and optional `flights`, `visa`, `weather` section objects.
 * Built as JSON by the repository (see `StressTestPayload.toJson`).
 */
data class StressTestPayload(
    val request: TravelSearchRequest,
    val itinerary: JsonObject,
    val flights: JsonObject? = null,
    val visa: JsonObject? = null,
    val weather: JsonObject? = null,
    /** Hotel prices only (`{results: [{name, price_per_night_usd, total_price_usd}]}`), for the server's budget check. */
    val hotels: JsonObject? = null,
)
