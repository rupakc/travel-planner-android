package io.github.rupakc.travelplanner.core.data.impl

import io.github.rupakc.travelplanner.core.model.search.ReviewProgress
import io.github.rupakc.travelplanner.core.model.search.SearchResultsState
import io.github.rupakc.travelplanner.core.model.search.SectionResult
import io.github.rupakc.travelplanner.core.model.search.StreamPhase
import io.github.rupakc.travelplanner.core.model.section.DataSource
import io.github.rupakc.travelplanner.core.model.section.SectionId
import io.github.rupakc.travelplanner.core.model.section.SectionStatus
import io.github.rupakc.travelplanner.core.model.stream.SearchEvent
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject

/** Pure fold of search events into [SearchResultsState] (web ResultsPage rules, api-contract §3.2). */
object SearchResultsReducer {
    fun reduce(state: SearchResultsState, event: SearchEvent): SearchResultsState =
        when (event) {
            is SearchEvent.Section -> {
                onSection(state, event).advanceDependents()
            }

            is SearchEvent.Confidence -> {
                state.copy(confidence = event.data)
            }

            is SearchEvent.PricingAdvisor -> {
                state.copy(pricingAdvisor = event.data)
            }

            is SearchEvent.AgentStatus -> {
                if (event.agent == SectionId.STRESS_TEST.wire && event.status == "searching") {
                    // The itinerary review names its step (phase, round); a bare "searching" keeps the last one.
                    val progress = event.phase?.takeIf { it.isNotBlank() }?.let { ReviewProgress(it, event.round, event.maxRounds, event.high) }
                    state.withStatus(SectionId.STRESS_TEST, SectionStatus.LOADING).copy(reviewProgress = progress ?: state.reviewProgress)
                } else {
                    state
                }
            }

            is SearchEvent.LayoverDetailsPrefetch -> {
                // Pre-fetched Layover Details; fold a re-streamed batch into the state (enrichment adds more).
                state.copy(layoverPrefetch = state.layoverPrefetch?.mergeWith(event.data) ?: event.data)
            }

            SearchEvent.Done -> {
                finish(state, StreamPhase.DONE)
            }

            is SearchEvent.Unknown -> {
                state
            }
        }

    /** Stream end: every section not done becomes done (web parity); an optional section that never arrived stays absent. */
    fun finish(state: SearchResultsState, phase: StreamPhase): SearchResultsState =
        state.copy(statuses = state.statuses.mapValues { SectionStatus.DONE }, phase = phase, reviewProgress = null)

    /** Sections as `{"flights":{…},…}` — the chat `search_results` / plan draft `search_data` shape. */
    fun sectionsJson(state: SearchResultsState): JsonObject = state.sectionsJson()

    private fun onSection(state: SearchResultsState, event: SearchEvent.Section): SearchResultsState {
        val existing = state.sections[event.id]
        val existingGoodAi = existing != null && existing.source == DataSource.AI && !existing.data.isError
        val phaseZero = event.source?.isPhaseZero == true
        val keepOld =
            // an AI error never replaces good data; Phase-0 static (or crawler facts) data replayed on the retry never replaces AI data (review M2)
            (event.data.isError && !phaseZero && existing != null && !existing.data.isError) ||
                (phaseZero && existingGoodAi)
        val sections =
            if (keepOld) {
                state.sections
            } else {
                state.sections +
                    (event.id to SectionResult(event.id, event.data, event.raw, event.source))
            }
        val current = state.statuses[event.id]
        val status =
            when {
                phaseZero && existingGoodAi -> SectionStatus.DONE

                // Crawler facts (Place facts Phase 0) show "Enhancing…" until the AI pass or the stream end, like static data.
                phaseZero && current != SectionStatus.DONE -> SectionStatus.ENHANCING

                phaseZero -> SectionStatus.DONE

                else -> SectionStatus.DONE
            }
        // The health check's arrival ends the review, whatever it says.
        val progress = if (event.id == SectionId.STRESS_TEST) null else state.reviewProgress
        return state.copy(sections = sections, reviewProgress = progress).withStatus(event.id, status)
    }

    private fun SearchResultsState.advanceDependents(): SearchResultsState {
        fun ready(id: SectionId) = statuses[id] == SectionStatus.DONE || statuses[id] == SectionStatus.ENHANCING
        var next = this
        if (statuses[SectionId.ITINERARY] == SectionStatus.WAITING && ready(SectionId.ACTIVITIES) && ready(SectionId.HOTELS)) {
            next = next.withStatus(SectionId.ITINERARY, SectionStatus.LOADING)
        }
        if (next.statuses[SectionId.STRESS_TEST] == SectionStatus.WAITING && next.statuses[SectionId.ITINERARY] == SectionStatus.DONE) {
            next = next.withStatus(SectionId.STRESS_TEST, SectionStatus.LOADING)
        }
        if (next.statuses[SectionId.PACKING_LIST] == SectionStatus.WAITING && ready(SectionId.ACTIVITIES) && ready(SectionId.WEATHER)) {
            next = next.withStatus(SectionId.PACKING_LIST, SectionStatus.LOADING)
        }
        return next
    }

    private fun SearchResultsState.withStatus(id: SectionId, status: SectionStatus) = copy(statuses = statuses + (id to status))
}
