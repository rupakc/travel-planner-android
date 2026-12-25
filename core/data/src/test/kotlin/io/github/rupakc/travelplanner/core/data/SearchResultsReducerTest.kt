package io.github.rupakc.travelplanner.core.data

import io.github.rupakc.travelplanner.core.data.impl.SearchResultsReducer
import io.github.rupakc.travelplanner.core.model.search.ReviewProgress
import io.github.rupakc.travelplanner.core.model.search.SearchResultsState
import io.github.rupakc.travelplanner.core.model.search.StreamPhase
import io.github.rupakc.travelplanner.core.model.section.DataSource
import io.github.rupakc.travelplanner.core.model.section.PlaceFactsData
import io.github.rupakc.travelplanner.core.model.section.SectionId
import io.github.rupakc.travelplanner.core.model.section.SectionStatus
import io.github.rupakc.travelplanner.core.model.section.VisaData
import io.github.rupakc.travelplanner.core.model.stream.EventDecoder
import io.github.rupakc.travelplanner.core.model.stream.SearchEvent
import io.github.rupakc.travelplanner.core.testing.Fixtures
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test

class SearchResultsReducerTest {
    private fun event(json: String) = EventDecoder.decodeSearch(json)!!

    private val static = event("""{"type":"visa","data":{"requirement":{"visa_type":"visa-free"}},"source":"static"}""")
    private val ai = event("""{"type":"visa","data":{"requirement":{"visa_type":"e-visa"}},"source":"ai"}""")
    private val aiError = event("""{"type":"visa","data":{"error":"timed out"},"source":"ai"}""")

    private fun SearchResultsState.visa() = (sections[SectionId.VISA]?.data as VisaData).requirement?.visaType

    @Test
    fun `an AI error after static data keeps the static data`() {
        val s = listOf(static, aiError).fold(SearchResultsState(), SearchResultsReducer::reduce)
        assertEquals("visa-free", s.visa())
        assertEquals(DataSource.STATIC, s.sections[SectionId.VISA]?.source)
    }

    @Test
    fun `static data replayed on the retry does not replace AI data`() {
        val s = listOf(static, ai, static).fold(SearchResultsState(), SearchResultsReducer::reduce)
        assertEquals("e-visa", s.visa())
        assertEquals(SectionStatus.DONE, s.statuses[SectionId.VISA])
    }

    // ---- Place facts (optional `facts` section, web docs/Place-Facts.md) ----

    private val facts = Fixtures.searchEvents(Fixtures.SEARCH_FACTS).filterIsInstance<SearchEvent.Section>().filter { it.id == SectionId.PLACE_FACTS }
    private val crawlerFacts = facts.first { it.source == DataSource.CRAWLER }
    private val aiFacts = facts.first { it.source == DataSource.AI }

    private fun SearchResultsState.factCount() =
        (sections[SectionId.PLACE_FACTS]?.data as? PlaceFactsData)?.places?.sumOf { p -> p.groups.values.sumOf { it.size } }

    @Test
    fun `place facts have no status until they arrive and never count as progress`() {
        val start = SearchResultsState()
        assertNull(start.statuses[SectionId.PLACE_FACTS])
        assertFalse(SectionId.PLACE_FACTS in start.statuses)
        val s = SearchResultsReducer.reduce(start, crawlerFacts)
        assertEquals(SectionStatus.ENHANCING, s.statuses[SectionId.PLACE_FACTS])
        assertEquals(0, s.readyCount)
        assertEquals(DataSource.CRAWLER, s.sections[SectionId.PLACE_FACTS]?.source)
    }

    @Test
    fun `crawler facts enhance, then the AI pass finishes them`() {
        val s = listOf(crawlerFacts, aiFacts).fold(SearchResultsState(), SearchResultsReducer::reduce)
        assertEquals(SectionStatus.DONE, s.statuses[SectionId.PLACE_FACTS])
        assertEquals(DataSource.AI, s.sections[SectionId.PLACE_FACTS]?.source)
        assertEquals(4, s.factCount())
    }

    @Test
    fun `crawler facts replayed on the retry never replace AI facts, an AI error never replaces facts`() {
        val error = event("""{"type":"facts","data":{"error":"no_facts","error_code":"no_facts"},"source":"ai"}""")
        val s = listOf(crawlerFacts, aiFacts, crawlerFacts, error).fold(SearchResultsState(), SearchResultsReducer::reduce)
        assertEquals(DataSource.AI, s.sections[SectionId.PLACE_FACTS]?.source)
        assertEquals(4, s.factCount())
        assertEquals(SectionStatus.DONE, s.statuses[SectionId.PLACE_FACTS])
    }

    @Test
    fun `crawler-only facts are done at the stream end, a stream without facts has no facts status`() {
        val crawlerOnly = SearchResultsReducer.reduce(SearchResultsReducer.reduce(SearchResultsState(), crawlerFacts), SearchEvent.Done)
        assertEquals(SectionStatus.DONE, crawlerOnly.statuses[SectionId.PLACE_FACTS])
        assertEquals(StreamPhase.DONE, crawlerOnly.phase)
        val none = SearchResultsReducer.reduce(SearchResultsState(), SearchEvent.Done)
        assertFalse(SectionId.PLACE_FACTS in none.statuses)
        assertEquals(SectionId.CORE.size, none.readyCount)
    }

    @Test
    fun `the facts fixture folds with the agent status ignored`() {
        val s = Fixtures.searchEvents(Fixtures.SEARCH_FACTS).fold(SearchResultsState(), SearchResultsReducer::reduce)
        assertEquals(SectionStatus.DONE, s.statuses[SectionId.PLACE_FACTS])
        assertEquals(setOf(SectionId.TIPS, SectionId.PLACE_FACTS), s.sections.keys)
    }

    private val audit = event("""{"type":"stress_test","data":{"findings":[],"mitigated":[],"resolved":true},"source":"ai"}""")

    private fun review(extra: String) = event("""{"type":"agent_status","agent":"stress_test","status":"searching"$extra}""")

    @Test
    fun `the itinerary review reports each round until the health check arrives`() {
        val started = SearchResultsReducer.reduce(SearchResultsState(), review(""))
        assertEquals(SectionStatus.LOADING, started.statuses[SectionId.STRESS_TEST])
        assertNull(started.reviewProgress)

        val revising = SearchResultsReducer.reduce(started, review(""","phase":"revising","round":3,"max_rounds":5,"high":2"""))
        assertEquals(ReviewProgress("revising", round = 3, maxRounds = 5, high = 2), revising.reviewProgress)
        // a bare "searching" (an older backend's only event) never wipes the step already known
        assertEquals(revising.reviewProgress, SearchResultsReducer.reduce(revising, review("")).reviewProgress)

        val checking = SearchResultsReducer.reduce(revising, review(""","phase":"checking","round":3,"max_rounds":5,"high":2"""))
        assertEquals("checking", checking.reviewProgress?.phase)

        val done = SearchResultsReducer.reduce(checking, audit)
        assertNull(done.reviewProgress)
        assertEquals(SectionStatus.DONE, done.statuses[SectionId.STRESS_TEST])
    }

    @Test
    fun `review progress belongs to the health check alone and ends with the stream`() {
        val revising = SearchResultsReducer.reduce(SearchResultsState(), review(""","phase":"revising","round":1,"max_rounds":5,"high":1"""))
        // another agent's status, and another section's arrival, leave it alone
        val other = event("""{"type":"agent_status","agent":"flights","status":"searching","phase":"revising","round":9}""")
        assertEquals(revising.reviewProgress, SearchResultsReducer.reduce(revising, other).reviewProgress)
        assertEquals(revising.reviewProgress, SearchResultsReducer.reduce(revising, ai).reviewProgress)
        assertNull(SearchResultsReducer.reduce(revising, SearchEvent.Done).reviewProgress)
        assertNull(SearchResultsReducer.finish(revising, StreamPhase.INTERRUPTED).reviewProgress)
    }

    @Test
    fun `the layover_details event is folded into the state and re-streams merge`() {
        val first =
            event(
                """{"type":"layover_details","data":{"airports":[
                   {"airport_code":"ICN","city":"Seoul","buckets":{"medium":{"overview":"old","plan":{"headline":"4h"}}}}]}}""",
            )
        val s1 = SearchResultsReducer.reduce(SearchResultsState(), first)
        assertEquals("4h", s1.layoverDetails("ICN", "medium")?.plan?.headline)

        // Enrichment re-streams more buckets/airports: the new batch merges in (new wins, old kept).
        val next =
            event(
                """{"type":"layover_details","data":{"airports":[
                   {"airport_code":"ICN","buckets":{"long":{"overview":"8h","plan":{"headline":"8h"}}}},
                   {"airport_code":"HND","buckets":{"short":{"overview":"90m"}}}]}}""",
            )
        val s2 = SearchResultsReducer.reduce(s1, next)
        assertEquals("4h", s2.layoverDetails("ICN", "medium")?.plan?.headline)
        assertEquals("8h", s2.layoverDetails("ICN", "long")?.plan?.headline)
        assertEquals("90m", s2.layoverDetails("HND", "short")?.overview)
    }
}
