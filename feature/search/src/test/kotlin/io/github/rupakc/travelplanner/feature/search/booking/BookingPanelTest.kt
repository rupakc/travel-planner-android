package io.github.rupakc.travelplanner.feature.search.booking

import android.app.Application
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.rupakc.travelplanner.core.common.AppError
import io.github.rupakc.travelplanner.core.designsystem.theme.TravelTheme
import io.github.rupakc.travelplanner.core.model.importlink.BookingFlight
import io.github.rupakc.travelplanner.core.model.importlink.BookingGround
import io.github.rupakc.travelplanner.core.model.importlink.BookingPreview
import io.github.rupakc.travelplanner.core.model.importlink.BookingStay
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(application = Application::class)
class BookingPanelTest {
    @get:Rule val compose = createComposeRule()

    private val events = mutableListOf<BookingEvent>()

    private fun show(state: BookingUiState) {
        compose.setContent {
            TravelTheme {
                Column(Modifier.verticalScroll(rememberScrollState())) { BookingPanel(state, { events += it }, {}) }
            }
        }
    }

    private val preview =
        BookingPreview(
            flights =
                listOf(
                    BookingFlight(
                        airline = "BA",
                        flightNumber = "BA117",
                        origin = "LHR",
                        destination = "JFK",
                        departAt = "2026-04-01T09:15",
                        priceAmount = 412.5,
                        priceCurrency = "GBP",
                        confirmation = "ABC123",
                    ),
                ),
            stays = listOf(BookingStay(name = "The Hotel", city = "New York", checkIn = "2026-04-01", checkOut = "2026-04-06")),
            ground = listOf(BookingGround(kind = "rail", detail = "Penn Station")),
        )

    @Test
    fun `submit is disabled until there is something to read`() {
        show(BookingUiState(active = true))
        compose.onNodeWithTag("booking_submit").assertIsNotEnabled()
    }

    @Test
    fun `typed text enables submit and sends the event`() {
        show(BookingUiState(active = true, text = "Booking ABC123"))
        compose.onNodeWithTag("booking_submit").assertIsEnabled().performClick()
        assertEquals(BookingEvent.Submit, events.single())
    }

    @Test
    fun `reading shows a cancel button`() {
        show(BookingUiState(active = true, busy = true, elapsedSeconds = 3))
        compose.onNodeWithTag("booking_progress").assertExists()
        compose.onNodeWithTag("booking_cancel").performClick()
        assertEquals(BookingEvent.Cancel, events.single())
    }

    @Test
    fun `the backend message is shown as is with its next steps`() {
        val error = bookingErrorView(AppError.Client(422, "We couldn't find any booking details.", code = "no_bookings"))
        show(BookingUiState(active = true, text = "hi", error = error))
        compose.onNodeWithText("We couldn't find any booking details.").assertExists()
        compose.onNodeWithText("Paste the text").assertExists()
        compose.onNodeWithText("Drop a screenshot").assertExists()
    }

    @Test
    fun `the review shows reservations as parsed and plans a trip around them`() {
        show(BookingUiState(active = true, preview = preview))
        compose.onNodeWithText("Your booking").assertExists()
        compose.onNodeWithText("LHR → JFK").assertExists()
        compose.onNodeWithText("Ref: ABC123").assertExists()
        compose.onNodeWithText("The Hotel").assertExists()
        compose.onNodeWithText("Train").assertExists()
        compose.onNodeWithTag("booking_plan_trip").performScrollTo().assertIsEnabled().performClick()
        assertEquals(BookingEvent.PlanTrip, events.single())
    }

    @Test
    fun `without a destination planning is disabled and says why`() {
        show(BookingUiState(active = true, preview = BookingPreview(ground = listOf(BookingGround(kind = "bus")))))
        compose.onNodeWithTag("booking_plan_trip").assertIsNotEnabled()
        compose.onNodeWithText("Add a destination to plan a trip.").assertExists()
    }

    @Test
    fun `start over is offered in the review`() {
        show(BookingUiState(active = true, preview = preview))
        compose.onNodeWithTag("booking_start_over").performScrollTo().performClick()
        assertEquals(BookingEvent.StartOver, events.single())
    }
}
