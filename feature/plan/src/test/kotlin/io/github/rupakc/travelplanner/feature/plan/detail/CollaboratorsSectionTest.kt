package io.github.rupakc.travelplanner.feature.plan.detail

import android.app.Application
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.rupakc.travelplanner.core.common.AppError
import io.github.rupakc.travelplanner.core.designsystem.theme.TravelTheme
import io.github.rupakc.travelplanner.core.model.plan.Collaborator
import io.github.rupakc.travelplanner.core.model.settings.ThemeMode
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(application = Application::class)
class CollaboratorsSectionTest {
    @get:Rule val compose = createComposeRule()

    private val events = mutableListOf<CollaboratorsEvent>()

    private fun show(state: CollaboratorsUiState, dark: Boolean = false) {
        compose.setContent {
            TravelTheme(themeMode = if (dark) ThemeMode.DARK else ThemeMode.LIGHT) {
                CollaboratorsSection(state, onEvent = { events += it })
            }
        }
    }

    private val team = listOf(Collaborator("bob"), Collaborator("carol"))

    private fun ready(me: String, owner: String = "alice", input: String = "") =
        CollaboratorsUiState(status = CollabStatus.Ready, owner = owner, me = me, collaborators = team, input = input)

    @Test
    fun `the owner sees the list, an invite field and a labelled 48 dp remove button per person`() {
        show(ready(me = "alice"))
        compose.onNodeWithText("Collaborators").assertExists()
        compose.onNodeWithText("bob").assertExists()
        compose.onNodeWithText("carol").assertExists()
        compose.onNodeWithTag("collab_input").assertExists()
        compose.onNodeWithTag("collab_invite").assertIsNotEnabled()
        compose.onNodeWithContentDescription("Remove collaborator bob").assertHeightIsAtLeast(48.dp).performClick()
        assertEquals(CollaboratorsEvent.Remove("bob"), events.single())
        compose.onNodeWithTag("collaborator_leave").assertDoesNotExist()
    }

    @Test
    fun `typing enables Invite and both send their events`() {
        show(ready(me = "alice", input = "dave"))
        compose.onNodeWithTag("collab_invite").assertIsEnabled().performClick()
        assertEquals(CollaboratorsEvent.Invite, events.single())
    }

    @Test
    fun `typing in the field reports the text`() {
        show(ready(me = "alice"))
        compose.onNodeWithTag("collab_input").performTextInput("dave")
        assertEquals(CollaboratorsEvent.InputChanged("dave"), events.last())
    }

    @Test
    fun `a collaborator sees the list and a Leave button only on their own row, and no invite field`() {
        show(ready(me = "bob"))
        compose.onNodeWithText("bob").assertExists()
        compose.onNodeWithText("carol").assertExists()
        compose.onNodeWithTag("collab_input").assertDoesNotExist()
        compose.onNodeWithTag("collab_invite").assertDoesNotExist()
        compose.onNodeWithContentDescription("Remove collaborator carol").assertDoesNotExist()
        compose.onNodeWithText("Leave this plan").assertHeightIsAtLeast(48.dp).performClick()
        assertEquals(CollaboratorsEvent.Remove("bob"), events.single())
    }

    @Test
    fun `an older backend hides the whole section`() {
        show(CollaboratorsUiState(status = CollabStatus.Hidden))
        compose.onNodeWithTag("collaborators").assertDoesNotExist()
    }

    @Test
    fun `an empty list says so`() {
        show(CollaboratorsUiState(status = CollabStatus.Ready, owner = "alice", me = "alice"))
        compose.onNodeWithText("Just you so far. Invite someone to edit together.").assertExists()
    }

    @Test
    fun `a failed load offers retry`() {
        show(CollaboratorsUiState(status = CollabStatus.Failed(AppError.Network())))
        compose.onNodeWithText("Couldn't load collaborators.").assertExists()
        compose.onNodeWithTag("collab_retry").performClick()
        assertEquals(CollaboratorsEvent.Retry, events.single())
    }

    @Test
    fun `the backend's invite message is shown as is, and the app's line when there is none`() {
        show(ready(me = "alice").copy(problem = CollabProblem(CollabProblemKind.INVITE, "A plan can have at most 10 collaborators")), dark = true)
        compose.onNodeWithText("A plan can have at most 10 collaborators").assertExists()
    }

    @Test
    fun `without a backend message the app's own line is used`() {
        show(ready(me = "alice").copy(problem = CollabProblem(CollabProblemKind.REMOVE, null)))
        compose.onNodeWithText("Couldn't remove that person.").assertExists()
    }

    @Test
    fun `loading shows the title and a loading line`() {
        show(CollaboratorsUiState())
        compose.onNodeWithText("Loading…").assertExists()
    }

    @Test
    fun `someone who has not accepted yet is marked and can be withdrawn`() {
        show(ready(me = "alice").copy(collaborators = listOf(Collaborator("bob", status = Collaborator.STATUS_PENDING), Collaborator("carol"))))
        compose.onNodeWithText("Invited").assertExists()
        compose.onNodeWithContentDescription("Withdraw invitation: bob").performClick()
        assertEquals(CollaboratorsEvent.Remove("bob"), events.single())
        compose.onNodeWithContentDescription("Remove collaborator carol").assertExists()
    }

    @Test
    fun `the owner chooses what each person can do`() {
        show(ready(me = "alice").copy(collaborators = listOf(Collaborator("bob", Collaborator.ROLE_VIEWER))))
        compose.onNodeWithContentDescription("What bob can do").assertExists()
        compose.onNodeWithTag("collaborator_role_bob_viewer").assertIsSelected()
        compose.onNodeWithTag("collaborator_role_bob_editor").performClick()
        compose.onNodeWithTag("collab_invite_role_viewer").performClick()
        assertEquals(listOf(CollaboratorsEvent.ChangeRole("bob", false), CollaboratorsEvent.InviteRoleChanged(true)), events)
    }

    @Test
    fun `a collaborator sees who can only view, and a replaced link is announced`() {
        show(ready(me = "bob").copy(collaborators = listOf(Collaborator("bob"), Collaborator("carol", Collaborator.ROLE_VIEWER)), linkReplaced = true))
        compose.onNodeWithText("Can view").assertExists()
        compose.onNodeWithText("Can edit").assertDoesNotExist()
        compose.onNodeWithTag("collab_link_replaced").assertExists()
    }
}
