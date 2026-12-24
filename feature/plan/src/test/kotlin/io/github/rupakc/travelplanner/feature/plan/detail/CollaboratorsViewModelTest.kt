package io.github.rupakc.travelplanner.feature.plan.detail

import app.cash.turbine.test
import io.github.rupakc.travelplanner.core.common.AppError
import io.github.rupakc.travelplanner.core.model.plan.Collaborator
import io.github.rupakc.travelplanner.core.model.settings.Session
import io.github.rupakc.travelplanner.core.testing.MainDispatcherRule
import io.github.rupakc.travelplanner.core.testing.fake.FakeAuthRepository
import io.github.rupakc.travelplanner.core.testing.fake.FakePlansRepository
import io.github.rupakc.travelplanner.core.testing.fake.TestUser
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class CollaboratorsViewModelTest {
    @get:Rule val main = MainDispatcherRule()

    private val plans = FakePlansRepository()
    private val auth = FakeAuthRepository(Session("token", TestUser))

    private fun vm() = CollaboratorsViewModel(plans, auth)

    private fun asBob() {
        auth.sessionFlow.value = Session("token", TestUser.copy(username = "bob"))
    }

    @Test
    fun `the owner sees the list and can invite`() =
        runTest {
            plans.collaboratorsByPlan[7] = listOf(Collaborator("bob", invitedBy = "alice"))
            val vm = vm()
            vm.load(7)
            val state = vm.state.value
            assertEquals(CollabStatus.Ready, state.status)
            assertEquals(listOf("bob"), state.collaborators.map { it.username })
            assertTrue(state.isOwner)
            assertTrue(state.canRemove("bob"))
        }

    @Test
    fun `a collaborator sees the list and may only remove themselves`() =
        runTest {
            asBob()
            plans.collaboratorsByPlan[7] = listOf(Collaborator("bob"), Collaborator("carol"))
            val vm = vm()
            vm.load(7)
            val state = vm.state.value
            assertFalse(state.isOwner)
            assertTrue(state.canRemove("bob"))
            assertFalse(state.canRemove("carol"))
        }

    @Test
    fun `a 404 means an older backend and hides the section`() =
        runTest {
            plans.failNext = AppError.NotFound("Not Found")
            val vm = vm()
            vm.load(7)
            assertEquals(CollabStatus.Hidden, vm.state.value.status)
        }

    @Test
    fun `another failure offers retry`() =
        runTest {
            plans.failNext = AppError.Network()
            val vm = vm()
            vm.load(7)
            assertTrue(vm.state.value.status is CollabStatus.Failed)
            vm.onEvent(CollaboratorsEvent.Retry)
            assertEquals(CollabStatus.Ready, vm.state.value.status)
        }

    @Test
    fun `an invite sends the trimmed username, clears the field and shows the new collaborator`() =
        runTest {
            val vm = vm()
            vm.load(7)
            vm.onEvent(CollaboratorsEvent.InputChanged("  bob "))
            vm.onEvent(CollaboratorsEvent.Invite)
            val state = vm.state.value
            assertEquals("", state.input)
            assertEquals(listOf("bob"), state.collaborators.map { it.username })
            assertNull(state.problem)
            assertFalse(state.busy)
        }

    @Test
    fun `a blank invite does nothing`() =
        runTest {
            val vm = vm()
            vm.load(7)
            vm.onEvent(CollaboratorsEvent.InputChanged("   "))
            vm.onEvent(CollaboratorsEvent.Invite)
            assertTrue(plans.collaboratorsByPlan[7].isNullOrEmpty())
        }

    @Test
    fun `a rejected invite shows the backend message and keeps what was typed`() =
        runTest {
            val vm = vm()
            vm.load(7)
            vm.onEvent(CollaboratorsEvent.InputChanged("nobody"))
            plans.failNext = AppError.NotFound("No active user with that username")
            vm.onEvent(CollaboratorsEvent.Invite)
            val state = vm.state.value
            assertEquals("nobody", state.input)
            assertEquals(CollabProblem(CollabProblemKind.INVITE, "No active user with that username"), state.problem)
            // The section stays: a 404 on an invite is a user problem, not an older backend.
            assertEquals(CollabStatus.Ready, state.status)
        }

    @Test
    fun `the owner removes a collaborator`() =
        runTest {
            plans.collaboratorsByPlan[7] = listOf(Collaborator("bob"), Collaborator("carol"))
            val vm = vm()
            vm.load(7)
            vm.onEvent(CollaboratorsEvent.Remove("bob"))
            assertEquals(listOf("carol"), vm.state.value.collaborators.map { it.username })
            assertEquals(listOf(7L to "bob"), plans.removedCollaborators)
        }

    @Test
    fun `a collaborator who leaves is told to close the plan`() =
        runTest {
            asBob()
            plans.collaboratorsByPlan[7] = listOf(Collaborator("bob"))
            val vm = vm()
            vm.load(7)
            vm.effect.test {
                vm.onEvent(CollaboratorsEvent.Remove("bob"))
                assertEquals(CollaboratorsEffect.Left, awaitItem())
            }
            assertEquals(listOf(7L to "bob"), plans.removedCollaborators)
        }

    @Test
    fun `a failed removal shows a problem and keeps the list`() =
        runTest {
            plans.collaboratorsByPlan[7] = listOf(Collaborator("bob"))
            val vm = vm()
            vm.load(7)
            plans.failNext = AppError.Server(500, "boom")
            vm.onEvent(CollaboratorsEvent.Remove("bob"))
            assertEquals(CollabProblemKind.REMOVE, vm.state.value.problem?.kind)
            assertEquals(listOf("bob"), vm.state.value.collaborators.map { it.username })
        }

    @Test
    fun `loading another plan resets the section`() =
        runTest {
            plans.collaboratorsByPlan[7] = listOf(Collaborator("bob"))
            plans.collaboratorsByPlan[8] = listOf(Collaborator("carol"))
            val vm = vm()
            vm.load(7)
            vm.onEvent(CollaboratorsEvent.InputChanged("dave"))
            vm.load(8)
            assertEquals(listOf("carol"), vm.state.value.collaborators.map { it.username })
            assertEquals("", vm.state.value.input)
        }

    @Test
    fun `the owner invites to view and changes what someone can do`() =
        runTest {
            val vm = vm()
            vm.load(7)
            vm.onEvent(CollaboratorsEvent.InviteRoleChanged(viewOnly = true))
            vm.onEvent(CollaboratorsEvent.InputChanged("bob"))
            vm.onEvent(CollaboratorsEvent.Invite)
            assertEquals(listOf(true), vm.state.value.collaborators.map { it.isViewer })
            vm.onEvent(CollaboratorsEvent.ChangeRole("bob", viewOnly = false))
            assertEquals(listOf(false), vm.state.value.collaborators.map { it.isViewer })
            plans.failNext = AppError.Network()
            vm.onEvent(CollaboratorsEvent.ChangeRole("bob", viewOnly = true))
            assertEquals(CollabProblemKind.ROLE, vm.state.value.problem?.kind)
            assertEquals(listOf(false), vm.state.value.collaborators.map { it.isViewer })
        }

    @Test
    fun `removing someone says when the public link was replaced`() =
        runTest {
            plans.collaboratorsByPlan[7] = listOf(Collaborator("bob"), Collaborator("carol"))
            plans.replacesShareLink = true
            val vm = vm()
            vm.load(7)
            vm.onEvent(CollaboratorsEvent.Remove("bob"))
            assertTrue(vm.state.value.linkReplaced)
            plans.replacesShareLink = false
            vm.onEvent(CollaboratorsEvent.Remove("carol"))
            assertFalse(vm.state.value.linkReplaced)
        }
}
