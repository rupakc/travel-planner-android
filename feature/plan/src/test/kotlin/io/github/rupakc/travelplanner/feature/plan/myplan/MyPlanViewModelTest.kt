package io.github.rupakc.travelplanner.feature.plan.myplan

import app.cash.turbine.test
import io.github.rupakc.travelplanner.core.common.AppError
import io.github.rupakc.travelplanner.core.data.place.PlaceNameLookup
import io.github.rupakc.travelplanner.core.domain.carbon.CarbonCardState
import io.github.rupakc.travelplanner.core.domain.carbon.CarbonDiet
import io.github.rupakc.travelplanner.core.domain.plan.BudgetStatus
import io.github.rupakc.travelplanner.core.model.carbon.CarbonFootprint
import io.github.rupakc.travelplanner.core.model.plan.PlanItem
import io.github.rupakc.travelplanner.core.model.reference.Airport
import io.github.rupakc.travelplanner.core.model.search.TravelSearchRequest
import io.github.rupakc.travelplanner.core.model.section.Activity
import io.github.rupakc.travelplanner.core.model.section.Hotel
import io.github.rupakc.travelplanner.core.testing.MainDispatcherRule
import io.github.rupakc.travelplanner.core.testing.TestAppDispatchers
import io.github.rupakc.travelplanner.core.testing.fake.FakeCurrentPlanStore
import io.github.rupakc.travelplanner.core.testing.fake.FakePlansRepository
import io.github.rupakc.travelplanner.core.testing.fake.FakeSearchRepository
import io.github.rupakc.travelplanner.feature.plan.FixedClock
import io.github.rupakc.travelplanner.feature.plan.export.ExportRequest
import io.github.rupakc.travelplanner.feature.plan.model.PlanCategory
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class MyPlanViewModelTest {
    @get:Rule val main = MainDispatcherRule()

    private val repo = FakePlansRepository()
    private val store = FakeCurrentPlanStore(repo)
    private val request =
        TravelSearchRequest(
            origin = "NYC",
            destination = "Tokyo",
            departureDate = "2027-04-01",
            returnDate = "2027-04-05",
            interests = listOf("food"),
            nationality = "American",
            budgetUsd = 3000.0,
        )

    private val search = FakeSearchRepository()
    private val fakes = io.github.rupakc.travelplanner.core.testing.fake.FakePlanJourney()

    private val carbon = io.github.rupakc.travelplanner.core.testing.fake.FakeCarbonRepository()

    private val planNames = io.github.rupakc.travelplanner.core.testing.fake.FakePlanNameRepository()

    private fun viewModel() =
        MyPlanViewModel(store, FixedClock(), TestAppDispatchers(main.testDispatcher), PlaceNameLookup(search), fakes.journey, carbon, planNames)

    @Test
    fun `the generated name uses the city of an airport code`() =
        runTest {
            search.airports = listOf(Airport(iataCode = "LIS", city = "Lisbon"))
            store.attachSearch(request.copy(destination = "LIS"), null)
            viewModel().state.test {
                val c = expectMostRecentItem().content!!
                assertTrue(c.name, c.name.contains("Lisbon"))
                assertFalse(c.name, c.name.contains("LIS "))
                assertEquals("Lisbon", c.destination)
            }
        }

    private fun seed() {
        store.attachSearch(request, null)
        store.toggle(PlanItem.HotelItem(Hotel(name = "Park Hyatt", pricePerNightUsd = 500.0)))
        store.toggle(PlanItem.ActivityItem(Activity(name = "Sushi", priceUsd = 80.0)))
    }

    @Test
    fun `empty draft is empty with the default name`() =
        runTest {
            viewModel().state.test {
                val c = expectMostRecentItem().content!!
                assertTrue(c.isEmpty)
                assertEquals("My Trip Plan", c.name)
            }
        }

    @Test
    fun `groups, cost and budget status from the draft with an auto name`() =
        runTest {
            seed()
            viewModel().state.test {
                val c = expectMostRecentItem().content!!
                assertEquals(listOf(PlanCategory.HOTEL, PlanCategory.ACTIVITIES), c.groups.map { it.category })
                assertEquals(2080.0, c.totalUsd, 0.0)
                // under the budget, on AI-written prices
                assertEquals(BudgetStatus(over = false, amount = 920, byEstimates = true), c.budgetStatus)
                assertTrue(c.name, c.name.startsWith("The ") && c.name.contains(" Tokyo "))
                assertTrue(c.dirty)
            }
        }

    @Test
    fun `remove then undo restores the item`() =
        runTest {
            seed()
            val vm = viewModel()
            vm.state.test {
                val entry = expectMostRecentItem().content!!.groups.first { it.category == PlanCategory.ACTIVITIES }.entries.single()
                vm.onEvent(MyPlanEvent.Remove(entry.removal!!, entry.title))
                val s = expectMostRecentItem()
                assertEquals(MyPlanMessage.Removed("Sushi"), s.message)
                assertFalse(s.content!!.groups.any { it.category == PlanCategory.ACTIVITIES })
                vm.onEvent(MyPlanEvent.UndoRemove)
                assertTrue(expectMostRecentItem().content!!.groups.any { it.category == PlanCategory.ACTIVITIES })
            }
        }

    @Test
    fun `save creates then updates`() =
        runTest {
            seed()
            val vm = viewModel()
            vm.state.test {
                expectMostRecentItem()
                vm.onEvent(MyPlanEvent.NameChanged("Japan"))
                vm.onEvent(MyPlanEvent.Save)
                assertEquals(MyPlanMessage.Saved, expectMostRecentItem().message)
                vm.onEvent(MyPlanEvent.MessageShown)
                vm.onEvent(MyPlanEvent.Save)
                assertEquals(MyPlanMessage.Updated, expectMostRecentItem().message)
            }
            assertEquals(listOf("Japan"), repo.plans.first().map { it.name })
        }

    @Test
    fun `save as new keeps the old plan and creates another`() =
        runTest {
            seed()
            val vm = viewModel()
            vm.state.test {
                expectMostRecentItem()
                vm.onEvent(MyPlanEvent.Save)
                expectMostRecentItem()
                vm.onEvent(MyPlanEvent.SaveAsNew)
                assertEquals(MyPlanMessage.Saved, expectMostRecentItem().message)
            }
            assertEquals(2, repo.plans.first().size)
            assertEquals(2L, store.draft.value.planId)
        }

    @Test
    fun `save failures map to the web messages`() =
        runTest {
            seed()
            val vm = viewModel()
            vm.state.test {
                expectMostRecentItem()
                repo.failNext = AppError.Unauthorized()
                vm.onEvent(MyPlanEvent.Save)
                assertEquals(MyPlanMessage.LoginToSave, expectMostRecentItem().message)
                repo.failNext = AppError.Server(500, "Database busy")
                vm.onEvent(MyPlanEvent.Save)
                assertEquals(MyPlanMessage.SaveFailed(AppError.Server(500, "Database busy")), expectMostRecentItem().message)
            }
        }

    @Test
    fun `new plan asks first when there are unsaved changes`() =
        runTest {
            seed()
            val vm = viewModel()
            vm.state.test {
                expectMostRecentItem()
                vm.onEvent(MyPlanEvent.NewPlan)
                assertTrue(expectMostRecentItem().confirmNewPlan)
                vm.onEvent(MyPlanEvent.ConfirmNewPlan)
                val s = expectMostRecentItem()
                assertFalse(s.confirmNewPlan)
                assertTrue(s.content!!.isEmpty)
            }
        }

    @Test
    fun `export without anything datable says so, with a hotel it emits ics`() =
        runTest {
            val vm = viewModel()
            vm.state.test {
                expectMostRecentItem()
                vm.onEvent(MyPlanEvent.ExportCalendar)
                assertEquals(MyPlanMessage.NothingToExport, expectMostRecentItem().message)
            }
            seed()
            vm.exportRequests.test {
                vm.onEvent(MyPlanEvent.ExportCalendar)
                assertTrue((awaitItem() as ExportRequest.Ics).content.contains("DTSTART;VALUE=DATE:20270401"))
            }
        }

    @Test
    fun `a plan with only notes is not empty`() =
        runTest {
            store.setSelections(io.github.rupakc.travelplanner.core.model.plan.PlanSelections(itineraryNotes = mapOf("1-morning" to "Bring cash")))
            viewModel().state.test {
                assertFalse(expectMostRecentItem().content!!.isEmpty)
            }
        }

    @Test
    fun `the completeness meter shows with trips on and reports once`() =
        runTest(timeout = 30.seconds) {
            seed()
            val vm = viewModel()
            vm.state.test {
                val content = expectMostRecentItem().content!!
                assertEquals(true, content.completeness != null)
                cancelAndIgnoreRemainingEvents()
            }
            assertEquals(1, fakes.telemetry.events.count { it.first == "completeness_view" })
        }

    @Test
    fun `no meter and no snapshot when trips are off`() =
        runTest(timeout = 30.seconds) {
            fakes.flags.flags = io.github.rupakc.travelplanner.core.domain.server.JourneyFlags(trips = false)
            seed()
            store.attachSearch(request, kotlinx.serialization.json.buildJsonObject { put("forex", kotlinx.serialization.json.buildJsonObject {}) })
            val vm = viewModel()
            vm.state.test {
                assertEquals(null, expectMostRecentItem().content!!.completeness)
                vm.onEvent(MyPlanEvent.Save)
                expectMostRecentItem()
            }
            assertTrue(fakes.packs.snapshots.isEmpty())
        }

    @Test
    fun `a save sends the snapshot of the streamed sections`() =
        runTest(timeout = 30.seconds) {
            seed()
            store.attachSearch(
                request,
                kotlinx.serialization.json.buildJsonObject {
                    put("forex", kotlinx.serialization.json.buildJsonObject {})
                    put("hotels", kotlinx.serialization.json.buildJsonObject {})
                },
            )
            val vm = viewModel()
            vm.state.test {
                expectMostRecentItem()
                vm.onEvent(MyPlanEvent.Save)
                expectMostRecentItem()
            }
            assertEquals(setOf("forex"), fakes.packs.snapshots.single().second.keys)
        }

    @Test
    fun `carbon card stays hidden and silent with the feature off`() =
        runTest {
            seed()
            viewModel().state.test {
                main.testDispatcher.scheduler.advanceUntilIdle()
                assertEquals(CarbonCardState.Hidden(), expectMostRecentItem().carbon)
            }
            assertTrue(carbon.requests.isEmpty())
        }

    @Test
    fun `carbon card waits for a flight or hotel, then sends the trimmed selections`() =
        runTest {
            carbon.enabled = true
            store.attachSearch(request, null)
            store.toggle(PlanItem.ActivityItem(Activity(name = "Sushi", priceUsd = 80.0)))
            val vm = viewModel()
            vm.state.test {
                main.testDispatcher.scheduler.advanceUntilIdle()
                assertEquals(CarbonCardState.Hidden(), expectMostRecentItem().carbon)
                assertTrue(carbon.requests.isEmpty())
                store.toggle(PlanItem.HotelItem(Hotel(name = "Park Hyatt", pricePerNightUsd = 500.0)))
                main.testDispatcher.scheduler.advanceUntilIdle()
                assertTrue(expectMostRecentItem().carbon is CarbonCardState.Ready)
            }
            val body = carbon.requests.last()
            val selections = body["selections"]!!.jsonObject
            assertEquals("Park Hyatt", selections["hotel"]!!.jsonObject["name"]!!.jsonPrimitive.content)
            assertEquals("Sushi", selections["activities"]!!.jsonArray.single().jsonObject["name"]!!.jsonPrimitive.content)
            assertEquals("Tokyo", body["search"]!!.jsonObject["destination"]!!.jsonPrimitive.content)
            assertEquals("mixed", body["diet"]!!.jsonPrimitive.content)
        }

    @Test
    fun `coming back to My Plan keeps the footprint without asking again`() =
        runTest {
            carbon.enabled = true
            carbon.result = io.github.rupakc.travelplanner.core.common.AppResult.Success(CarbonFootprint(totalKg = 5.0))
            store.attachSearch(request, null)
            store.toggle(PlanItem.HotelItem(Hotel(name = "Park Hyatt", pricePerNightUsd = 500.0)))
            val vm = viewModel()
            vm.state.test {
                main.testDispatcher.scheduler.advanceUntilIdle()
                assertTrue(expectMostRecentItem().carbon is CarbonCardState.Ready)
            }
            // Past the screen's stop timeout: the UI state restarts, the card flow does not.
            main.testDispatcher.scheduler.advanceTimeBy(60_000)
            vm.state.test {
                main.testDispatcher.scheduler.advanceUntilIdle()
                assertTrue(expectMostRecentItem().carbon is CarbonCardState.Ready)
            }
            assertEquals(1, carbon.requests.size)
        }

    @Test
    fun `carbon diet choice is sent and retry asks again`() =
        runTest {
            carbon.enabled = true
            carbon.result = io.github.rupakc.travelplanner.core.common.AppResult.Failure(AppError.Server(500, null))
            seed()
            val vm = viewModel()
            vm.state.test {
                main.testDispatcher.scheduler.advanceUntilIdle()
                assertTrue(expectMostRecentItem().carbon is CarbonCardState.Failed)
                carbon.result = io.github.rupakc.travelplanner.core.common.AppResult.Success(CarbonFootprint(totalKg = 5.0))
                vm.onEvent(MyPlanEvent.CarbonRetry)
                main.testDispatcher.scheduler.advanceUntilIdle()
                assertTrue(expectMostRecentItem().carbon is CarbonCardState.Ready)
                vm.onEvent(MyPlanEvent.CarbonDiet(CarbonDiet.VEGAN))
                main.testDispatcher.scheduler.advanceUntilIdle()
                assertEquals(CarbonDiet.VEGAN, expectMostRecentItem().carbon.diet)
            }
            assertEquals("vegan", carbon.requests.last()["diet"]!!.jsonPrimitive.content)
        }
}
