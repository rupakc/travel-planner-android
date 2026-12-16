package io.github.rupakc.travelplanner.feature.search.booking

import android.app.Application
import android.net.Uri
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.cash.turbine.test
import io.github.rupakc.travelplanner.core.common.AppError
import io.github.rupakc.travelplanner.core.common.AppResult
import io.github.rupakc.travelplanner.core.domain.search.BookingTrip
import io.github.rupakc.travelplanner.core.domain.search.ImportAction
import io.github.rupakc.travelplanner.core.model.importlink.BookingFlight
import io.github.rupakc.travelplanner.core.model.importlink.BookingPreview
import io.github.rupakc.travelplanner.core.model.importlink.BookingStay
import io.github.rupakc.travelplanner.core.testing.MainDispatcherRule
import io.github.rupakc.travelplanner.core.testing.fake.FakeImportRepository
import io.github.rupakc.travelplanner.feature.search.FakeScreenshotReader
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(application = Application::class)
class BookingViewModelTest {
    @get:Rule val main = MainDispatcherRule(StandardTestDispatcher())

    private val repo = FakeImportRepository()
    private val vm = BookingViewModel(repo, FakeScreenshotReader())

    private val preview =
        BookingPreview(
            flights = listOf(BookingFlight(origin = "LHR", destination = "JFK", departAt = "2026-04-01T09:15")),
            stays = listOf(BookingStay(city = "New York", checkIn = "2026-04-01", checkOut = "2026-04-06")),
        )

    @Test
    fun `nothing can be sent until there is text, a link or a screenshot`() =
        runTest(main.testDispatcher) {
            assertFalse(vm.state.value.canSubmit)
            vm.onEvent(BookingEvent.TextChanged("Your booking BA117"))
            assertTrue(vm.state.value.canSubmit)
            vm.onEvent(BookingEvent.TextChanged("x".repeat(20_001)))
            assertFalse(vm.state.value.canSubmit)
        }

    @Test
    fun `a link is sent as a url and text as text`() =
        runTest(main.testDispatcher) {
            repo.bookingResult = AppResult.Success(preview)
            vm.onEvent(BookingEvent.TextChanged("https://air.example/trip/ABC123"))
            vm.onEvent(BookingEvent.Submit)
            assertTrue(vm.state.value.busy)
            runCurrent()
            assertEquals("https://air.example/trip/ABC123", repo.bookingRequests.single().url)
            assertEquals(preview, vm.state.value.preview)
            assertFalse(vm.state.value.busy)

            vm.onEvent(BookingEvent.StartOver)
            assertNull(vm.state.value.preview)
            vm.onEvent(BookingEvent.TextChanged("Confirmation ABC123 London to New York"))
            vm.onEvent(BookingEvent.Submit)
            runCurrent()
            assertEquals("Confirmation ABC123 London to New York", repo.bookingRequests.last().text)
        }

    @Test
    fun `screenshots win over text and go as images`() =
        runTest(main.testDispatcher) {
            vm.onEvent(BookingEvent.AddShots(listOf(Uri.parse("content://shots/1"), Uri.parse("content://shots/2"))))
            runCurrent()
            assertEquals(2, vm.state.value.shots.size)
            repo.bookingResult = AppResult.Success(preview)
            vm.onEvent(BookingEvent.Submit)
            runCurrent()
            assertEquals(2, repo.bookingRequests.single().images?.size)
            assertNull(repo.bookingRequests.single().text)
        }

    @Test
    fun `no_bookings shows the backend text and offers text or screenshot`() =
        runTest(main.testDispatcher) {
            repo.bookingResult = AppResult.Failure(AppError.Client(422, "We couldn't find any booking details.", code = "no_bookings"))
            vm.onEvent(BookingEvent.TextChanged("hello"))
            vm.onEvent(BookingEvent.Submit)
            runCurrent()
            val error = vm.state.value.error!!
            assertEquals("We couldn't find any booking details.", error.message)
            assertEquals(listOf(ImportAction.TEXT, ImportAction.IMAGES), error.actions)
            assertNull(vm.state.value.preview)
        }

    @Test
    fun `a rate limit shows the backend message and Try again repeats the call`() =
        runTest(main.testDispatcher) {
            repo.bookingResult = AppResult.Failure(AppError.Client(502, "Our booking reader is busy right now.", code = "extract_failed"))
            vm.onEvent(BookingEvent.TextChanged("some booking text"))
            vm.onEvent(BookingEvent.Submit)
            runCurrent()
            assertEquals(listOf(ImportAction.RETRY), vm.state.value.error?.actions)
            repo.bookingResult = AppResult.Success(preview)
            vm.onEvent(BookingEvent.RunAction(ImportAction.RETRY))
            runCurrent()
            assertEquals(2, repo.bookingRequests.size)
            assertNull(vm.state.value.error)
        }

    @Test
    fun `plan trip hands the derived trip to the search form`() =
        runTest(main.testDispatcher) {
            repo.bookingResult = AppResult.Success(preview)
            vm.onEvent(BookingEvent.TextChanged("some booking text"))
            vm.onEvent(BookingEvent.Submit)
            runCurrent()
            assertEquals(BookingTrip("LHR", "JFK", "2026-04-01", "2026-04-06"), vm.state.value.trip)
            vm.effect.test {
                vm.onEvent(BookingEvent.PlanTrip)
                assertEquals(BookingEffect.PlanTrip(BookingTrip("LHR", "JFK", "2026-04-01", "2026-04-06")), awaitItem())
            }
        }

    @Test
    fun `plan trip does nothing without a destination`() =
        runTest(main.testDispatcher) {
            repo.bookingResult = AppResult.Success(BookingPreview(flights = listOf(BookingFlight(airline = "BA"))))
            vm.onEvent(BookingEvent.TextChanged("some booking text"))
            vm.onEvent(BookingEvent.Submit)
            runCurrent()
            vm.effect.test {
                vm.onEvent(BookingEvent.PlanTrip)
                expectNoEvents()
            }
        }

    @Test
    fun `cancel drops a late answer`() =
        runTest(main.testDispatcher) {
            repo.bookingResult = AppResult.Success(preview)
            vm.onEvent(BookingEvent.TextChanged("some booking text"))
            vm.onEvent(BookingEvent.Submit)
            vm.onEvent(BookingEvent.Cancel)
            runCurrent()
            assertFalse(vm.state.value.busy)
            assertNull(vm.state.value.preview)
        }
}
