package io.github.rupakc.travelplanner.core.model.importlink

import io.github.rupakc.travelplanner.core.model.json.LenientDouble
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * `BookingPreview` (`schemas/booking_import.py`): what `POST /api/import/booking` read from a booking
 * confirmation. The request is the link-import [ImportRequest]. No personal data is modelled.
 */
@Serializable
data class BookingPreview(
    val flights: List<BookingFlight> = emptyList(),
    val stays: List<BookingStay> = emptyList(),
    val ground: List<BookingGround> = emptyList(),
    val source: ImportPreviewSource = ImportPreviewSource(),
) {
    val isEmpty: Boolean get() = flights.isEmpty() && stays.isEmpty() && ground.isEmpty()
}

@Serializable
data class BookingFlight(
    val airline: String? = null,
    @SerialName("flight_number") val flightNumber: String? = null,
    val origin: String? = null,
    val destination: String? = null,
    @SerialName("depart_at") val departAt: String? = null,
    @SerialName("arrive_at") val arriveAt: String? = null,
    val cabin: String? = null,
    val confirmation: String? = null,
    @SerialName("price_amount") val priceAmount: LenientDouble = null,
    @SerialName("price_currency") val priceCurrency: String? = null,
    val confidence: LenientDouble = null,
)

@Serializable
data class BookingStay(
    val name: String? = null,
    val city: String? = null,
    val address: String? = null,
    @SerialName("check_in") val checkIn: String? = null,
    @SerialName("check_out") val checkOut: String? = null,
    val room: String? = null,
    val confirmation: String? = null,
    @SerialName("price_amount") val priceAmount: LenientDouble = null,
    @SerialName("price_currency") val priceCurrency: String? = null,
    val confidence: LenientDouble = null,
)

/** [kind] is one of car, rail, bus, ferry, transfer, other (the backend folds anything else into other). */
@Serializable
data class BookingGround(
    val kind: String = "other",
    val provider: String? = null,
    val detail: String? = null,
    @SerialName("start_at") val startAt: String? = null,
    @SerialName("end_at") val endAt: String? = null,
    val confirmation: String? = null,
    @SerialName("price_amount") val priceAmount: LenientDouble = null,
    @SerialName("price_currency") val priceCurrency: String? = null,
    val confidence: LenientDouble = null,
)
