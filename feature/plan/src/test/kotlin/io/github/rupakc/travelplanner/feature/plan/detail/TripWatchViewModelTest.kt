package io.github.rupakc.travelplanner.feature.plan.detail

import io.github.rupakc.travelplanner.core.common.AppClock
import io.github.rupakc.travelplanner.core.common.AppResult
import io.github.rupakc.travelplanner.core.data.alerts.PlanWatchOffers
import io.github.rupakc.travelplanner.core.data.place.PlaceNameLookup
import io.github.rupakc.travelplanner.core.domain.alerts.QuickWatchOutcome
import io.github.rupakc.travelplanner.core.domain.plan.computePlanCost
import io.github.rupakc.travelplanner.core.model.alerts.PriceWatchKinds
import io.github.rupakc.travelplanner.core.model.alerts.QuickWatchResponse
import io.github.rupakc.travelplanner.core.model.health.Health
import io.github.rupakc.travelplanner.core.model.json.TravelJson
import io.github.rupakc.travelplanner.core.model.plan.Plan
import io.github.rupakc.travelplanner.core.model.plan.PlanSelections
import io.github.rupakc.travelplanner.core.model.search.TravelSearchRequest
import io.github.rupakc.travelplanner.core.model.section.Activity
import io.github.rupakc.travelplanner.core.model.section.Flight
import io.github.rupakc.travelplanner.core.model.section.Hotel
import io.github.rupakc.travelplanner.core.model.settings.Session
import io.github.rupakc.travelplanner.core.testing.MainDispatcherRule
import io.github.rupakc.travelplanner.core.testing.fake.FakeAuthRepository
import io.github.rupakc.travelplanner.core.testing.fake.FakeHealthRepository
import io.github.rupakc.travelplanner.core.testing.fake.FakePriceWatchesRepository
import io.github.rupakc.travelplanner.core.testing.fake.FakeQuickWatch
import io.github.rupakc.travelplanner.core.testing.fake.FakeSearchRepository
import io.github.rupakc.travelplanner.core.testing.fake.TestUser
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/** Wiring item 4: trip detail hosts Team G's PriceWatchSheet for "Watch whole trip". */
class TripWatchViewModelTest {
    @get:Rule val main = MainDispatcherRule()

    private val clock =
        object : AppClock {
            override fun now(): Instant = LocalDate.parse("2026-11-05").atStartOfDay().toInstant(ZoneOffset.UTC)

            override fun zone(): ZoneId = ZoneOffset.UTC
        }
    private val upcoming =
        Plan(
            id = 7,
            name = "Tokyo",
            searchData = JsonObject(emptyMap()),
        ).let {
            it.copy(
                searchData =
                    io.github.rupakc.travelplanner.core.model.json.TravelJson.encodeToJsonElement(
                        TravelSearchRequest.serializer(),
                        TravelSearchRequest(origin = "NYC", destination = "Tokyo", departureDate = "2026-12-01", nationality = "American"),
                    ) as JsonObject,
            )
        }

    private fun vm(health: Health = Health(fareWatchAvailable = true), quick: FakeQuickWatch = FakeQuickWatch()) =
        TripWatchViewModel(
            FakePriceWatchesRepository(),
            FakeHealthRepository(health),
            FakeAuthRepository(Session("t", TestUser)),
            clock,
            quick.watcher,
            PlanWatchOffers(quick.watcher, quick.alerts, quick.telemetry),
            PlaceNameLookup(FakeSearchRepository()),
        )

    @Test
    fun `with one-tap on the button watches the whole trip at once instead of opening the sheet`() =
        runTest {
            val quick = FakeQuickWatch.on()
            quick.alerts.quickWatchResult =
                AppResult.Success(QuickWatchResponse("trip", JsonObject(mapOf("id" to JsonPrimitive(3))), existing = false))
            val vm = vm(quick = quick)
            vm.open(upcoming)
            assertNull(vm.sheet.value)
            val sent = quick.alerts.quickWatchCalls.single()
            assertEquals("trip", sent.kind)
            assertEquals("trip", sent.surface)
            assertEquals(7L, sent.planId)
            assertEquals(QuickWatchOutcome.Added("trip", 3), vm.outcomeFlow.first())
        }

    @Test
    fun `an upcoming saved trip opens the trip price-watch sheet with the plan id`() =
        runTest {
            val vm = vm()
            assertTrue(vm.canWatch(upcoming))
            vm.open(upcoming)
            val state = vm.sheet.value!!.state.value
            assertEquals(PriceWatchKinds.TRIP, state.kind)
            assertEquals("7", state.spec["plan_id"]?.jsonPrimitive?.content)
            vm.dismiss()
            assertNull(vm.sheet.value)
        }

    @Test
    fun `the sheet counts the plan exactly as My Plan does`() =
        runTest {
            // 3 travellers (2 adults and an infant), 4 nights, 2 rooms: flight 450 × 3 = 1,350; hotel 110 × 4 × 2 = 880;
            // activity 30 × 3 = 90; "Sumo morning" has no price and is not counted.
            val search =
                TravelSearchRequest(
                    origin = "NYC",
                    destination = "Tokyo",
                    departureDate = "2026-12-01",
                    returnDate = "2026-12-05",
                    nationality = "American",
                    numTravelers = 3,
                    adults = 2,
                    infants = 1,
                )
            val plan =
                upcoming.copy(
                    searchData = TravelJson.encodeToJsonElement(TravelSearchRequest.serializer(), search) as JsonObject,
                    selections =
                        PlanSelections(
                            flight = Flight(priceUsd = 450.0),
                            hotel = Hotel(name = "Park Hotel", pricePerNightUsd = 110.0),
                            activities = listOf(Activity(name = "Tea ceremony", priceUsd = 30.0), Activity(name = "Sumo morning")),
                        ),
                )
            val vm = vm()
            vm.open(plan)
            val preview = vm.sheet.value!!.state.value.preview
            assertEquals(2320.0, preview.planTotal!!, 0.0)
            assertEquals(computePlanCost(plan.selections, plan.searchData), preview.cost!!.total, 0.0)
            assertEquals(listOf(1350.0, 880.0, 90.0), preview.parts.map { it.amount })
            assertEquals(listOf("Sumo morning"), preview.cost!!.unknown.map { it.label })
        }

    @Test
    fun `no live prices or a past trip hides the action`() =
        runTest {
            assertFalse(vm(Health(fareWatchAvailable = false)).canWatch(upcoming))
            val past = upcoming.copy(searchData = JsonObject(upcoming.searchData + ("departure_date" to JsonPrimitive("2026-10-01"))))
            assertFalse(vm().canWatch(past))
        }
}
