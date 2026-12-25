package io.github.rupakc.travelplanner.feature.results

import androidx.lifecycle.SavedStateHandle
import app.cash.turbine.test
import io.github.rupakc.travelplanner.core.common.AppClock
import io.github.rupakc.travelplanner.core.data.place.PlaceNameLookup
import io.github.rupakc.travelplanner.core.model.health.Health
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
import org.junit.Rule
import org.junit.Test

/** Budget planner "Re-plan trip": reruns the search with the adjusted total budget. */
@OptIn(ExperimentalCoroutinesApi::class)
class ResultsBudgetReplanTest {
    @get:Rule val main = MainDispatcherRule(UnconfinedTestDispatcher())

    private val request =
        TravelSearchRequest(
            origin = "NYC",
            destination = "Tokyo",
            departureDate = "2026-12-01",
            returnDate = "2026-12-08",
            nationality = "American",
            budgetUsd = 6000.0,
        )

    private val clock =
        object : AppClock {
            override fun now(): Instant = LocalDate.parse("2026-11-05").atStartOfDay().toInstant(ZoneOffset.UTC)

            override fun zone(): ZoneId = ZoneOffset.UTC
        }

    private val search = FakeSearchRepository()
    private val plan = FakeCurrentPlanStore()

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
            carbon = FakeCarbonRepository(),
            journeyFlags = FakeJourneyFlagsRepository(),
        )

    @Test
    fun `re-plan trip reruns the search with the adjusted budget`() =
        runTest(timeout = 30.seconds) {
            val vm = vm()
            vm.state.test {
                search.start(request)
                vm.onEvent(ResultsEvent.BudgetTotal(4000.0))
                assertEquals(4000.0, expectMostRecentItem().budget!!.allocation.total, 0.0)
                vm.onEvent(ResultsEvent.ReplanBudget)
                assertEquals(4000.0, search.started.last().budgetUsd!!, 0.0)
                assertEquals("Tokyo", search.started.last().destination)
                cancelAndIgnoreRemainingEvents()
            }
        }
}
