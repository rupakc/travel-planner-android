package io.github.rupakc.travelplanner.feature.trips.hub

import app.cash.turbine.test
import io.github.rupakc.travelplanner.core.common.AppError
import io.github.rupakc.travelplanner.core.model.plan.PlanInvite
import io.github.rupakc.travelplanner.core.testing.MainDispatcherRule
import io.github.rupakc.travelplanner.core.testing.fake.FakePlansRepository
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class PlanInvitesViewModelTest {
    @get:Rule val main = MainDispatcherRule()

    private val lisbon = PlanInvite(7, "Lisbon in spring", "alice")
    private val rome = PlanInvite(9, "Rome", "bob")
    private val plans = FakePlansRepository().apply { waitingInvites = listOf(lisbon, rome) }

    private fun vm() = PlanInvitesViewModel(plans).apply { load() }

    @Test
    fun `accepting joins the plan, drops the invitation and says so`() =
        runTest {
            val vm = vm()
            assertEquals(listOf(lisbon, rome), vm.state.value.invites)
            vm.accepted.test {
                vm.answer(lisbon, accept = true)
                assertEquals(lisbon, awaitItem())
            }
            assertEquals(listOf(rome), vm.state.value.invites)
            assertEquals(listOf(7L to true), plans.answeredInvites)
        }

    @Test
    fun `declining shares nothing`() =
        runTest {
            val vm = vm()
            vm.accepted.test {
                vm.answer(rome, accept = false)
                expectNoEvents()
            }
            assertEquals(listOf(9L to false), plans.answeredInvites)
            assertEquals(listOf(lisbon), vm.state.value.invites)
        }

    @Test
    fun `a withdrawn invitation goes away with a message, another failure keeps it`() {
        val vm = vm()
        plans.failNext = AppError.Network()
        vm.answer(lisbon, accept = true)
        assertTrue(vm.state.value.failed)
        assertEquals(2, vm.state.value.invites.size)
        plans.failNext = AppError.NotFound("No invitation")
        vm.answer(lisbon, accept = true)
        assertTrue(vm.state.value.failed)
        assertEquals(listOf(rome), vm.state.value.invites)
    }

    @Test
    fun `an older backend shows nothing`() {
        plans.failNext = AppError.NotFound("Not Found")
        assertFalse(vm().state.value.isVisible)
    }
}
