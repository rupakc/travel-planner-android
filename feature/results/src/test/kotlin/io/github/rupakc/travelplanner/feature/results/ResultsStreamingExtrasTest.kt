package io.github.rupakc.travelplanner.feature.results

import io.github.rupakc.travelplanner.core.common.AppClock
import io.github.rupakc.travelplanner.core.data.impl.SearchResultsReducer
import io.github.rupakc.travelplanner.core.model.plan.PlanDraft
import io.github.rupakc.travelplanner.core.model.search.SearchResultsState
import io.github.rupakc.travelplanner.core.model.search.StreamPhase
import io.github.rupakc.travelplanner.core.model.search.TravelSearchRequest
import io.github.rupakc.travelplanner.core.model.search.searchKey
import io.github.rupakc.travelplanner.core.model.stream.SearchEvent
import io.github.rupakc.travelplanner.core.testing.Fixtures
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test

/**
 * Itinerary Studio incremental streaming: the Best Value package and Budget planner are built on every emission for
 * an active stream, not gated behind stream completion. Kept in its own class so [ResultsViewModelTest] stays small.
 */
class ResultsStreamingExtrasTest {
    private val request =
        TravelSearchRequest(
            origin = "NYC",
            destination = "Tokyo",
            departureDate = "2026-12-01",
            returnDate = "2026-12-08",
            nationality = "American",
            budgetUsd = 6000.0,
        )

    private val clock =
        object : AppClock {
            override fun now(): Instant = LocalDate.parse("2026-11-05").atStartOfDay().toInstant(ZoneOffset.UTC)

            override fun zone(): ZoneId = ZoneOffset.UTC
        }

    @Test
    fun `best value and budget are computed during streaming once inputs exist`() {
        // Fold the recorded sections WITHOUT the Done event, so the state is still STREAMING, then build the UI state.
        // The gates that used to null these until DONE are gone, so a package (flights + hotels present) and a budget
        // planner (budget set) are already available mid-stream.
        val sectionEvents = Fixtures.searchEvents(Fixtures.SEARCH_FULL).filterIsInstance<SearchEvent.Section>()
        val streaming =
            sectionEvents.fold(
                SearchResultsState(request = request, phase = StreamPhase.STREAMING),
                SearchResultsReducer::reduce,
            )
        assertEquals(StreamPhase.STREAMING, streaming.phase)
        val built =
            ResultsStateBuilder().build(
                SourcedResults(streaming, ResultsSource.LIVE),
                PlanDraft(searchRequest = request),
                LocalState(key = request.searchKey()),
                null,
                null,
                clock.today(),
            )
        assertNotNull(built.bestValue)
        assertNotNull(built.budget)
    }
}
