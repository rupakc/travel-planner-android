package io.github.rupakc.travelplanner.core.data

import io.github.rupakc.travelplanner.core.common.AppError
import io.github.rupakc.travelplanner.core.common.AppResult
import io.github.rupakc.travelplanner.core.data.impl.ImportRepositoryImpl
import io.github.rupakc.travelplanner.core.model.importlink.ImportRequest
import io.github.rupakc.travelplanner.core.testing.TestAppDispatchers
import io.github.rupakc.travelplanner.core.testing.TestNetwork
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** `POST /api/import/booking` against a MockWebServer. */
class ImportRepositoryBookingTest {
    private val server = MockWebServer().apply { start() }
    private val repo = ImportRepositoryImpl(TestNetwork(server.url("/").toString(), dispatchers = TestAppDispatchers(Dispatchers.IO)).api())

    @After fun tearDown() = server.close()

    private fun respond(code: Int, body: String) =
        server.enqueue(MockResponse.Builder().code(code).addHeader("Content-Type", "application/json").body(body).build())

    @Test
    fun `posts the link-import request and decodes reservations`() =
        runTest(timeout = 10.seconds) {
            respond(
                200,
                """{"flights":[{"airline":"BA","flight_number":"BA117","origin":"LHR","destination":"JFK","depart_at":"2026-04-01T09:15",
                    "price_amount":"412.50","price_currency":"GBP","confirmation":"ABC123"}],
                    "stays":[{"name":"The Hotel","city":"New York","check_in":"2026-04-01","check_out":"2026-04-06"}],
                    "ground":[{"kind":"rail","provider":"Amtrak"}],"source":{"kind":"text"}}""",
            )
            val preview = (repo.extractBooking(ImportRequest(text = "Your booking")) as AppResult.Success).value
            assertEquals("BA117", preview.flights.single().flightNumber)
            assertEquals(412.5, preview.flights.single().priceAmount!!, 0.0)
            assertEquals("New York", preview.stays.single().city)
            assertEquals("rail", preview.ground.single().kind)
            val req = server.takeRequest()
            assertEquals("POST", req.method)
            assertEquals("/api/import/booking", req.target)
            assertTrue(req.body!!.utf8().contains("\"text\":\"Your booking\""))
        }

    @Test
    fun `no_bookings keeps the backend code and text`() =
        runTest(timeout = 10.seconds) {
            respond(422, """{"detail":{"code":"no_bookings","message":"We couldn't find any booking details."}}""")
            val error = (repo.extractBooking(ImportRequest(text = "hi")) as AppResult.Failure).error
            assertTrue(error is AppError.Client)
            assertEquals("no_bookings", (error as AppError.Client).code)
        }
}
