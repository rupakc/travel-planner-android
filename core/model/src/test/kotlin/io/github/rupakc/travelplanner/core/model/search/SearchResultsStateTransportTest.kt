package io.github.rupakc.travelplanner.core.model.search

import io.github.rupakc.travelplanner.core.model.section.SectionId
import io.github.rupakc.travelplanner.core.model.section.SectionStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Ground-only searches suppress the Flights section (web `wantsFlights`): not expected, not counted in progress. */
class SearchResultsStateTransportTest {
    private fun request(modes: List<String>?) =
        TravelSearchRequest(origin = "Paris", destination = "Lyon", departureDate = "2027-04-01", nationality = "French", transportModes = modes)

    @Test
    fun `a default search wants flights and expects every core section`() {
        val state = SearchResultsState(request = request(null))
        assertTrue(state.wantsFlights)
        assertTrue(SectionId.FLIGHTS in state.expectedCore)
        assertEquals(SectionId.CORE.size, state.expectedCore.size)
    }

    @Test
    fun `a flights-inclusive mode set still wants flights`() {
        assertTrue(SearchResultsState(request = request(listOf("flight", "train"))).wantsFlights)
    }

    @Test
    fun `a ground-only search drops flights from the expected core`() {
        val state = SearchResultsState(request = request(listOf("train", "bus")))
        assertFalse(state.wantsFlights)
        assertFalse(SectionId.FLIGHTS in state.expectedCore)
        assertEquals(SectionId.CORE.size - 1, state.expectedCore.size)
    }

    @Test
    fun `a ground-only search never counts a stuck flights slot in progress`() {
        // Flights never arrives on a ground-only search, so it sits in its initial LOADING state forever.
        val state = SearchResultsState(request = request(listOf("train")))
        val before = state.readyCount
        val withFlightsDone = state.copy(statuses = state.statuses + (SectionId.FLIGHTS to SectionStatus.DONE))
        assertEquals("a suppressed Flights slot must not move the progress count", before, withFlightsDone.readyCount)
    }

    @Test
    fun `a default search counts a done flights slot in progress`() {
        val state = SearchResultsState(request = request(null))
        val before = state.readyCount
        val withFlightsDone = state.copy(statuses = state.statuses + (SectionId.FLIGHTS to SectionStatus.DONE))
        assertEquals(before + 1, withFlightsDone.readyCount)
    }
}
