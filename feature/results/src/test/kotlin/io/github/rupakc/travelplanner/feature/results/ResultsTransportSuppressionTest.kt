package io.github.rupakc.travelplanner.feature.results

import io.github.rupakc.travelplanner.core.common.AppClock
import io.github.rupakc.travelplanner.core.data.impl.SearchResultsReducer
import io.github.rupakc.travelplanner.core.model.plan.PlanDraft
import io.github.rupakc.travelplanner.core.model.search.SearchResultsState
import io.github.rupakc.travelplanner.core.model.search.StreamPhase
import io.github.rupakc.travelplanner.core.model.search.TravelSearchRequest
import io.github.rupakc.travelplanner.core.model.search.searchKey
import io.github.rupakc.travelplanner.core.model.section.SectionId
import io.github.rupakc.travelplanner.core.model.stream.EventDecoder
import io.github.rupakc.travelplanner.feature.results.sections.ResultsSection
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The Transport section is listed only with journey legs; a ground-only search suppresses the Flights card entirely. */
class ResultsTransportSuppressionTest {
    private val clock =
        object : AppClock {
            override fun now(): Instant = LocalDate.parse("2026-11-05").atStartOfDay().toInstant(ZoneOffset.UTC)

            override fun zone(): ZoneId = ZoneOffset.UTC
        }

    private fun request(modes: List<String>?) =
        TravelSearchRequest(origin = "Paris", destination = "Lyon", departureDate = "2027-04-01", nationality = "French", transportModes = modes)

    private fun build(state: SearchResultsState, req: TravelSearchRequest) =
        ResultsStateBuilder().build(
            SourcedResults(state, ResultsSource.LIVE),
            PlanDraft(searchRequest = req),
            LocalState(key = req.searchKey()),
            null,
            null,
            clock.today(),
        )

    private fun stateWithTransport(req: TravelSearchRequest, transportJson: String): SearchResultsState {
        val event = EventDecoder.decodeSearch("""{"type":"transport","source":"ai","data":$transportJson}""")!!
        return SearchResultsReducer.reduce(SearchResultsState(request = req, phase = StreamPhase.STREAMING), event)
    }

    @Test
    fun `transport with a journey leg is listed`() {
        val req = request(listOf("train"))
        val json = """{"legs":[{"from":"Paris","to":"Lyon","options":[{"mode":"train","summary":"TGV","duration":"2h"}]}]}"""
        val built = build(stateWithTransport(req, json), req)
        assertTrue(built.sections.any { it.section == ResultsSection.Transport })
    }

    @Test
    fun `transport with no legs is not listed`() {
        val req = request(listOf("train"))
        val built = build(stateWithTransport(req, """{"modes":["train"],"legs":[]}"""), req)
        assertFalse(built.sections.any { it.section == ResultsSection.Transport })
    }

    @Test
    fun `a ground-only search suppresses the flights card and shrinks the progress total`() {
        val req = request(listOf("train", "bus"))
        val built = build(SearchResultsState(request = req, phase = StreamPhase.STREAMING), req)
        assertFalse("no Flights card on a ground-only search", built.sections.any { it.section == ResultsSection.Flights })
        assertEquals(SectionId.CORE.size - 1, built.totalSections)
    }

    @Test
    fun `a default search keeps the flights card and the full progress total`() {
        val req = request(null)
        val built = build(SearchResultsState(request = req, phase = StreamPhase.STREAMING), req)
        assertTrue("Flights card present on a default search", built.sections.any { it.section == ResultsSection.Flights })
        assertEquals(SectionId.CORE.size, built.totalSections)
    }
}
