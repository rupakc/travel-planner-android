package io.github.rupakc.travelplanner.core.model.search

import io.github.rupakc.travelplanner.core.model.section.ConfidenceData
import io.github.rupakc.travelplanner.core.model.section.DataSource
import io.github.rupakc.travelplanner.core.model.section.PricingAdvisorData
import io.github.rupakc.travelplanner.core.model.section.SectionData
import io.github.rupakc.travelplanner.core.model.section.SectionId
import io.github.rupakc.travelplanner.core.model.section.SectionStatus
import kotlinx.serialization.json.JsonObject

/** Latest good result for one section plus its raw JSON (for plan snapshots / chat `search_results`). */
data class SectionResult(val id: SectionId, val data: SectionData, val raw: JsonObject, val source: DataSource?)

enum class StreamPhase { IDLE, STREAMING, DONE, INTERRUPTED, FAILED, CANCELLED }

/**
 * One step of the itinerary review loop: [phase] is `revising` (the plan is being rewritten to fix [high] high
 * findings), `checking` (the rewritten plan is being audited) or `fallback` (a last rule-based fix is being
 * checked), in revision [round] of at most [maxRounds].
 */
data class ReviewProgress(val phase: String, val round: Int? = null, val maxRounds: Int? = null, val high: Int? = null)

/**
 * The folded state of one `/api/search` run (web ResultsPage rules, api-contract §3.2):
 * replace-by-type, keep the previous good result when an AI event is an error,
 * statuses loading/waiting → enhancing/done, everything `done` at stream end.
 */
data class SearchResultsState(
    val request: TravelSearchRequest? = null,
    val sections: Map<SectionId, SectionResult> = emptyMap(),
    val statuses: Map<SectionId, SectionStatus> = initialStatuses(),
    val confidence: ConfidenceData? = null,
    val pricingAdvisor: PricingAdvisorData? = null,
    val phase: StreamPhase = StreamPhase.IDLE,
    /** Set when [phase] is FAILED (HTTP error before streaming, e.g. 429 detail). */
    val error: io.github.rupakc.travelplanner.core.common.AppError? = null,
    /** Number of automatic retries used (web: one retry when the stream ends without `done`). */
    val retries: Int = 0,
    /**
     * What the itinerary review is doing right now (the stream's `agent_status` for `stress_test`); null before
     * its first round, once the health check has arrived or the stream ended, and on an older backend.
     */
    val reviewProgress: ReviewProgress? = null,
    /**
     * Pre-fetched Layover Details (Layover Details v2, the `layover_details` stream event), keyed by
     * `(airport_code, bucket)`, so opening a layover's sheet is instant. Null on an older backend or a search
     * that had no layovers; then the sheet falls back to `POST /api/layover/details`.
     */
    val layoverPrefetch: LayoverDetailsBatch? = null,
) {
    /** The pre-fetched [LayoverDetails] for one airport + duration bucket, or null on a miss (the sheet then fetches on demand). */
    fun layoverDetails(airportCode: String?, bucket: String): LayoverDetails? = layoverPrefetch?.lookup(airportCode, bucket)

    /**
     * True when this search runs the flights agent (web `wantsFlights`): the default, or any mode set including
     * `flight`. A ground-only search (trains/buses/car) suppresses the Flights section — it is not expected, not
     * counted in progress, and not rendered; the Transport section takes its place.
     */
    val wantsFlights: Boolean get() = TravelSearchRequest.wantsFlights(request?.transportModes)

    /** Core sections expected for this search: all of [SectionId.CORE], minus Flights on a ground-only search. */
    val expectedCore: List<SectionId> get() = SectionId.CORE.filterNot { it == SectionId.FLIGHTS && !wantsFlights }

    /** Ready sections among [expectedCore] (an optional section never moves the progress count). */
    val readyCount: Int
        get() = statuses.count { (id, s) -> id in expectedCore && (s == SectionStatus.DONE || s == SectionStatus.ENHANCING) }

    inline fun <reified T : SectionData> section(id: SectionId): T? = sections[id]?.data as? T

    /** Sections as `{"flights":{…},…}` (the chat `search_results` / plan draft `search_data` shape), reusing each raw object. */
    fun sectionsJson(): JsonObject = JsonObject(sections.values.associate { it.id.wire to it.raw })

    companion object {
        /** Every [SectionId.CORE] section; an optional section gets its status from its first event. */
        fun initialStatuses(): Map<SectionId, SectionStatus> =
            SectionId.CORE.associateWith { if (it.phaseOne) SectionStatus.LOADING else SectionStatus.WAITING }
    }
}
