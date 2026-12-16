package io.github.rupakc.travelplanner.core.domain.search

import io.github.rupakc.travelplanner.core.model.importlink.BookingPreview

/** Trip fields read from a booking; "" = could not be determined (web `tripFromBooking`). */
data class BookingTrip(val origin: String, val destination: String, val departureDate: String, val returnDate: String) {
    /** "Plan a trip around this" needs at least a destination. */
    val canPlan: Boolean get() = destination.isNotBlank()

    /** Web `handleBookingPlanTrip`: the booking's values over [form], which keeps its own where the booking is silent. */
    fun applyTo(form: SearchForm): SearchForm =
        form.copy(
            origin = origin.ifEmpty { form.origin },
            destination = destination.ifEmpty { form.destination },
            departureDate = departureDate.ifEmpty { form.departureDate },
            returnDate = returnDate.ifEmpty { form.returnDate },
        )
}

private val DATE_PART = Regex("""\d{4}-\d{2}-\d{2}""")

/** `2026-04-01T09:15` → `2026-04-01`; anything without a date → "" (web `bookingDate`). */
fun bookingDate(value: String?): String = value?.let { DATE_PART.find(it)?.value }.orEmpty()

/**
 * Port of web `tripFromBooking`: flights lead (first leg gives origin, destination and departure; the
 * last leg's departure is the return when it is on another day), stays fill whatever is still open.
 */
fun tripFromBooking(preview: BookingPreview): BookingTrip {
    var origin = ""
    var destination = ""
    var departure = ""
    var back = ""
    val flights = preview.flights
    if (flights.isNotEmpty()) {
        val first = flights.first()
        origin = first.origin.orEmpty().trim()
        destination = first.destination.orEmpty().trim()
        departure = bookingDate(first.departAt)
        if (flights.size > 1) {
            val last = bookingDate(flights.last().departAt)
            if (last.isNotEmpty() && last != departure) back = last
        }
    }
    val stays = preview.stays
    if (stays.isNotEmpty()) {
        if (destination.isEmpty()) destination = stays.first().city.orEmpty().trim()
        if (departure.isEmpty()) departure = bookingDate(stays.first().checkIn)
        if (back.isEmpty()) back = bookingDate(stays.last().checkOut)
    }
    return BookingTrip(origin, destination, departure, back)
}
