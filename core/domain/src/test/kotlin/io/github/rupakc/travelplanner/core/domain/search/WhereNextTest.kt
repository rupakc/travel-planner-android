package io.github.rupakc.travelplanner.core.domain.search

import io.github.rupakc.travelplanner.core.common.AppError
import io.github.rupakc.travelplanner.core.common.AppResult
import io.github.rupakc.travelplanner.core.model.preferences.Preferences
import io.github.rupakc.travelplanner.core.model.search.DiscoveredDestination
import io.github.rupakc.travelplanner.core.model.search.TravelSearchRequest
import java.time.LocalDate
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WhereNextTest {
    private val today = LocalDate.parse("2027-04-10")
    private val trip =
        TravelSearchRequest(
            origin = "JFK",
            destination = "Lisbon, Portugal",
            departureDate = "2027-03-01",
            nationality = "American",
            interests = listOf("food"),
        )

    @Test fun `the request takes the trip's origin, nationality and interests with dates ahead and the trip's length`() {
        val r = whereNextRequest(trip, Preferences(nationality = "French"), 10, today)!!
        assertEquals("JFK", r.origin)
        assertEquals("American", r.nationality)
        assertEquals(listOf("food"), r.interests)
        assertEquals("2027-05-25", r.departureDate)
        assertEquals("2027-06-04", r.returnDate)
    }

    @Test fun `preferences fill what the trip lacks, and no origin or nationality means no request`() {
        val bare = trip.copy(origin = "", nationality = "", interests = emptyList())
        val r = whereNextRequest(bare, Preferences(nationality = "French", currentResidence = "Paris", interests = listOf("art")), null, today)!!
        assertEquals("Paris", r.origin)
        assertEquals("French", r.nationality)
        assertEquals(listOf("art"), r.interests)
        assertEquals("2027-06-01", r.returnDate)
        assertNull(whereNextRequest(bare, Preferences(), null, today))
        assertNull(whereNextRequest(null, null, null, today))
    }

    @Test fun `picks drop the places just visited and stop at five`() {
        val all = listOf("Lisbon", "Porto", "Rome", "Oslo", "Kyoto", "Lima", "Cusco").map { DiscoveredDestination(city = it, country = "X") }
        assertEquals(listOf("Porto", "Rome", "Oslo", "Kyoto", "Lima"), whereNextPicks(all, listOf("Lisbon, Portugal")).map { it.city })
        assertEquals("Porto, Portugal", DiscoveredDestination(city = "Porto", country = "Portugal").searchText())
    }

    @Test fun `the request speaks for the real party, also one without adults`() {
        // two seniors and no adult used to be sent as 1 adult + 2 seniors: the answer was then for "3 travellers"
        val seniors = trip.copy(adults = 0, seniors = 2)
        val r = whereNextRequest(seniors, null, null, today)!!
        assertEquals(listOf(0, 0, 2, 0), listOf(r.adults, r.children, r.seniors, r.infants))
        assertEquals(2, whereNextParty(seniors, null))
        // nobody at all: one adult is sent, and no party may be stated (0)
        val nobody = trip.copy(adults = 0)
        assertEquals(1, whereNextRequest(nobody, null, null, today)!!.adults)
        assertEquals(0, whereNextParty(nobody, null))
        assertEquals(1, whereNextParty(trip, null))
    }

    @Test fun `a backend that still refuses a party without adults is asked once more with one adult`() =
        runTest {
            val seniors = whereNextRequest(trip.copy(adults = 0, seniors = 2), null, null, today)!!
            val sent = mutableListOf<Int>()
            val refusing: suspend (io.github.rupakc.travelplanner.core.model.search.DiscoveryRequest) -> AppResult<String> = { r ->
                sent += r.adults
                if (r.adults < 1) AppResult.Failure(AppError.Client(422, "Input should be greater than or equal to 1")) else AppResult.Success("ok")
            }
            // the raw validation error used to reach the screen
            assertEquals(AppResult.Success("ok"), discoverForParty(seniors, refusing))
            assertEquals(listOf(0, 1), sent)
            // a backend that accepts the party is asked once
            sent.clear()
            assertEquals(AppResult.Success("ok"), discoverForParty(seniors) { r -> AppResult.Success("ok").also { sent += r.adults } })
            assertEquals(listOf(0), sent)
            // any other failure, or a party with an adult, is not retried
            sent.clear()
            val down: suspend (io.github.rupakc.travelplanner.core.model.search.DiscoveryRequest) -> AppResult<String> = { r ->
                sent += r.adults
                AppResult.Failure(AppError.Server(503, "down"))
            }
            assertTrue(discoverForParty(seniors, down) is AppResult.Failure)
            assertTrue(discoverForParty(seniors.copy(adults = 2), refusing) is AppResult.Success)
            assertEquals(listOf(0, 2), sent)
        }
}
