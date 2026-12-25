package io.github.rupakc.travelplanner.feature.results

import androidx.lifecycle.SavedStateHandle
import app.cash.turbine.test
import io.github.rupakc.travelplanner.core.common.AppClock
import io.github.rupakc.travelplanner.core.data.place.PlaceNameLookup
import io.github.rupakc.travelplanner.core.domain.carbon.CarbonCardState
import io.github.rupakc.travelplanner.core.model.health.Health
import io.github.rupakc.travelplanner.core.model.search.SelectedOptimization
import io.github.rupakc.travelplanner.core.model.search.TravelSearchRequest
import io.github.rupakc.travelplanner.core.model.settings.Session
import io.github.rupakc.travelplanner.core.testing.MainDispatcherRule
import io.github.rupakc.travelplanner.core.testing.TestAppDispatchers
import io.github.rupakc.travelplanner.core.testing.fake.FakeAuthRepository
import io.github.rupakc.travelplanner.core.testing.fake.FakeCarbonRepository
import io.github.rupakc.travelplanner.core.testing.fake.FakeCurrentPlanStore
import io.github.rupakc.travelplanner.core.testing.fake.FakeFareCalendarRepository
import io.github.rupakc.travelplanner.core.testing.fake.FakeFareWatchesRepository
import io.github.rupakc.travelplanner.core.testing.fake.FakeFeatureVisibility
import io.github.rupakc.travelplanner.core.testing.fake.FakeHealthRepository
import io.github.rupakc.travelplanner.core.testing.fake.FakeJourneyFlagsRepository
import io.github.rupakc.travelplanner.core.testing.fake.FakePlanJourney
import io.github.rupakc.travelplanner.core.testing.fake.FakePriceWatchesRepository
import io.github.rupakc.travelplanner.core.testing.fake.FakeQuickWatch
import io.github.rupakc.travelplanner.core.testing.fake.FakeSearchLauncher
import io.github.rupakc.travelplanner.core.testing.fake.FakeSearchRepository
import io.github.rupakc.travelplanner.core.testing.fake.TestUser
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/** Generic re-plan ([ResultsEvent.Replan]): Carbon planner targets and Trip Optimization picks re-run the search. */
@OptIn(ExperimentalCoroutinesApi::class)
class ResultsReplanTest {
    @get:Rule val main = MainDispatcherRule(UnconfinedTestDispatcher())

    private val request =
        TravelSearchRequest(origin = "NYC", destination = "Tokyo", departureDate = "2026-12-01", returnDate = "2026-12-08", nationality = "American")

    private val clock =
        object : AppClock {
            override fun now(): Instant = LocalDate.parse("2026-11-05").atStartOfDay().toInstant(ZoneOffset.UTC)

            override fun zone(): ZoneId = ZoneOffset.UTC
        }

    private val search = FakeSearchRepository()
    private val plan = FakeCurrentPlanStore()
    private val carbon = FakeCarbonRepository()

    private fun vm() =
        ResultsViewModel(
            search = search,
            searchLauncher = FakeSearchLauncher(plan, search),
            plan = plan,
            health = FakeHealthRepository(Health(status = "ok")),
            fareCalendar = FakeFareCalendarRepository(),
            fareWatches = FakeFareWatchesRepository(),
            priceWatches = FakePriceWatchesRepository(),
            featureVisibility = FakeFeatureVisibility(),
            auth = FakeAuthRepository(Session("t", TestUser)),
            clock = clock,
            dispatchers = TestAppDispatchers(main.testDispatcher),
            savedState = SavedStateHandle(),
            placeNames = PlaceNameLookup(search),
            journey = FakePlanJourney().journey,
            quickWatcher = FakeQuickWatch().watcher,
            carbon = carbon,
            journeyFlags = FakeJourneyFlagsRepository(),
        )

    private val carbonPatch =
        ReplanPatch(carbonTargetKg = 812.0, carbonTargets = mapOf("flights" to 600.0, "transport" to 12.0), carbonAppetite = 0.3)

    @Test
    fun `carbon re-plan reruns the search with the targets when the flag is on`() =
        runTest(timeout = 30.seconds) {
            carbon.enabled = true
            carbon.replan = true
            val vm = vm()
            vm.state.test {
                search.start(request)
                main.testDispatcher.scheduler.advanceUntilIdle()
                val ready = expectMostRecentItem()
                assertTrue(ready.carbon is CarbonCardState.Ready)
                assertTrue(ready.carbonReplan)
                val before = search.started.size
                vm.onEvent(ResultsEvent.Replan(carbonPatch))
                assertEquals(before + 1, search.started.size)
                val next = search.started.last()
                assertEquals(812.0, next.carbonTargetKg!!, 0.0)
                assertEquals(mapOf("flights" to 600.0, "transport" to 12.0), next.carbonTargets)
                assertEquals(0.3, next.carbonAppetite, 0.0)
                assertEquals("Tokyo", next.destination)
                cancelAndIgnoreRemainingEvents()
            }
        }

    @Test
    fun `carbon re-plan does nothing while carbon_replan is off`() =
        runTest(timeout = 30.seconds) {
            carbon.enabled = true
            val vm = vm()
            vm.state.test {
                search.start(request)
                main.testDispatcher.scheduler.advanceUntilIdle()
                assertFalse(expectMostRecentItem().carbonReplan)
                val before = search.started.size
                vm.onEvent(ResultsEvent.Replan(carbonPatch))
                assertEquals(before, search.started.size)
                cancelAndIgnoreRemainingEvents()
            }
        }

    @Test
    fun `optimization re-plan reruns the search with the selected suggestions`() =
        runTest(timeout = 30.seconds) {
            val vm = vm()
            vm.state.test {
                search.start(request)
                main.testDispatcher.scheduler.advanceUntilIdle()
                val picks = listOf(SelectedOptimization(id = "pace-2", title = "Lighter day 2", detail = "Move the museum to day 3", category = "pacing"))
                vm.onEvent(ResultsEvent.Replan(ReplanPatch(optimizations = picks)))
                assertEquals(picks, search.started.last().optimizations)
                assertEquals(request.carbonAppetite, search.started.last().carbonAppetite, 0.0)
                cancelAndIgnoreRemainingEvents()
            }
        }
}
