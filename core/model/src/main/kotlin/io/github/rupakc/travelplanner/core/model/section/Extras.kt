package io.github.rupakc.travelplanner.core.model.section

import io.github.rupakc.travelplanner.core.model.json.LenientDouble
import io.github.rupakc.travelplanner.core.model.json.LenientInt
import io.github.rupakc.travelplanner.core.model.json.LenientString
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * §3.4.17 Travel Ease grade (`confidence` event; not a section tile). green ≥ 71, amber ≥ 41.
 *
 * The top-level [total]/[grade]/[destination]/[subScores] always describe the view to show first:
 * the single destination, or the cumulative [overall] for a multi-city trip. The additive fields
 * ([destinations], [overall], [methodology], [unknownDestinations]) arrive from newer backends only
 * and default to empty/null, so an older backend that omits them keeps the single-destination view.
 */
@Serializable
data class ConfidenceData(
    val total: LenientInt = null,
    /** green | amber | red */
    val grade: String? = null,
    val destination: String? = null,
    /** Keys: visa_ease, safety, english_friendliness, cost_vs_budget, tourist_infrastructure. */
    @SerialName("sub_scores") val subScores: Map<String, ConfidenceSubScore> = emptyMap(),
    /** Per-destination breakdown (newer backends; multi-city shows the cumulative + each of these). */
    val destinations: List<ConfidenceDestination> = emptyList(),
    /** Cumulative score across resolved destinations (newer backends). */
    val overall: ConfidenceOverall? = null,
    /** How the score is computed — summary, formula and grade thresholds (newer backends). */
    val methodology: ConfidenceMethodology? = null,
    /** Requested destinations we could not rate (newer backends). */
    @SerialName("unknown_destinations") val unknownDestinations: List<String> = emptyList(),
    val error: String? = null,
)

@Serializable
data class ConfidenceSubScore(
    val score: LenientInt = null,
    val max: LenientInt = null,
    val label: String? = null,
    val note: String? = null,
    /** Share of the total this factor carries, 0..1 (newer backends; null → omit the "% of score" chip). */
    val weight: LenientDouble = null,
    /** Actionable, deterministic tip (newer backends; may be null even when present). */
    val tip: String? = null,
    /** Rationale for the factor's weight (newer backends). */
    val why: String? = null,
)

/** One rated destination inside [ConfidenceData.destinations]. */
@Serializable
data class ConfidenceDestination(
    val destination: String? = null,
    val known: Boolean = true,
    val total: LenientInt = null,
    /** green | amber | red */
    val grade: String? = null,
    @SerialName("sub_scores") val subScores: Map<String, ConfidenceSubScore> = emptyMap(),
)

/** Cumulative Travel Ease across every resolved destination. */
@Serializable
data class ConfidenceOverall(
    val total: LenientInt = null,
    /** green | amber | red */
    val grade: String? = null,
)

/** Explanation of how the Travel Ease score is computed. */
@Serializable
data class ConfidenceMethodology(
    val summary: String? = null,
    val formula: String? = null,
    val weights: Map<String, LenientDouble> = emptyMap(),
    /** grade → human threshold text, keyed green/amber/red. */
    val grades: Map<String, String> = emptyMap(),
)

/** §3.4.18 pricing advisor (banner inside Flights; may never arrive). */
@Serializable
data class PricingAdvisorData(
    val route: String? = null,
    @SerialName("current_avg_price_usd") val currentAvgPriceUsd: LenientDouble = null,
    @SerialName("price_status") val priceStatus: String? = null,
    @SerialName("price_status_label") val priceStatusLabel: String? = null,
    /** "wait" | … */
    val recommendation: String? = null,
    @SerialName("recommendation_detail") val recommendationDetail: String? = null,
    @SerialName("optimal_booking_window") val optimalBookingWindow: LenientString = null,
    @SerialName("trend_data") val trendData: List<PriceTrendPoint> = emptyList(),
    val confidence: LenientString = null,
    val disclaimer: String? = null,
    val error: String? = null,
)

@Serializable
data class PriceTrendPoint(
    @SerialName("days_before") val daysBefore: LenientInt = null,
    @SerialName("relative_price") val relativePrice: LenientDouble = null,
)
