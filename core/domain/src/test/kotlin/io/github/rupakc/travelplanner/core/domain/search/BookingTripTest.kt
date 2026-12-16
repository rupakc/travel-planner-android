package io.github.rupakc.travelplanner.core.domain.search

import io.github.rupakc.travelplanner.core.model.importlink.BookingFlight
import io.github.rupakc.travelplanner.core.model.importlink.BookingPreview
import io.github.rupakc.travelplanner.core.model.importlink.BookingStay
import org.junit.Assert.assertEquals
import org.junit.Test

/** Port of frontend/src/utils/bookingTrip.test.js. */
class BookingTripTest {
    @Test
    fun `bookingDate takes the date part and ignores junk`() {
        assertEquals("2026-04-01", bookingDate("2026-04-01T09:15"))
        assertEquals("2026-04-01", bookingDate("2026-04-01"))
        assertEquals("", bookingDate("next Tuesday"))
        assertEquals("", bookingDate(null))
    }

    @Test
    fun `round trip flights give origin destination and both dates`() {
        val trip =
            tripFromBooking(
                BookingPreview(
                    flights =
                        listOf(
                            BookingFlight(origin = "LHR", destination = "JFK", departAt = "2026-04-01T09:15"),
                            BookingFlight(origin = "JFK", destination = "LHR", departAt = "2026-04-08T18:00"),
                        ),
                ),
            )
        assertEquals(BookingTrip("LHR", "JFK", "2026-04-01", "2026-04-08"), trip)
    }

    @Test
    fun `a one way flight leaves the return open`() {
        val trip = tripFromBooking(BookingPreview(flights = listOf(BookingFlight(origin = "LHR", destination = "JFK", departAt = "2026-04-01"))))
        assertEquals("", trip.returnDate)
        assertEquals("JFK", trip.destination)
    }

    @Test
    fun `a second flight on the same day is not a return`() {
        val trip =
            tripFromBooking(
                BookingPreview(
                    flights =
                        listOf(
                            BookingFlight(origin = "LHR", destination = "FRA", departAt = "2026-04-01T07:00"),
                            BookingFlight(origin = "FRA", destination = "JFK", departAt = "2026-04-01T11:00"),
                        ),
                ),
            )
        assertEquals("", trip.returnDate)
    }

    @Test
    fun `stays fill destination and dates when there are no flights`() {
        val trip = tripFromBooking(BookingPreview(stays = listOf(BookingStay(city = "New York", checkIn = "2026-04-01", checkOut = "2026-04-05"))))
        assertEquals(BookingTrip("", "New York", "2026-04-01", "2026-04-05"), trip)
    }

    @Test
    fun `flights win and the last stay fills an open return`() {
        val trip =
            tripFromBooking(
                BookingPreview(
                    flights = listOf(BookingFlight(origin = "LHR", destination = "JFK", departAt = "2026-04-01")),
                    stays = listOf(BookingStay(city = "New York", checkIn = "2026-04-01", checkOut = "2026-04-06")),
                ),
            )
        assertEquals("JFK", trip.destination)
        assertEquals("2026-04-06", trip.returnDate)
    }

    @Test
    fun `an empty preview gives nothing and cannot be planned`() {
        val trip = tripFromBooking(BookingPreview())
        assertEquals(BookingTrip("", "", "", ""), trip)
        assertEquals(false, trip.canPlan)
    }

    @Test
    fun `applying a trip keeps the form's own values where the booking is silent`() {
        val form = SearchForm(origin = "NYC", destination = "Paris", departureDate = "2026-06-01", returnDate = "2026-06-08", nationality = "American")
        val applied = BookingTrip("LHR", "", "2026-04-01", "").applyTo(form)
        assertEquals("LHR", applied.origin)
        assertEquals("Paris", applied.destination)
        assertEquals("2026-04-01", applied.departureDate)
        assertEquals("2026-06-08", applied.returnDate)
        assertEquals("American", applied.nationality)
    }
}
