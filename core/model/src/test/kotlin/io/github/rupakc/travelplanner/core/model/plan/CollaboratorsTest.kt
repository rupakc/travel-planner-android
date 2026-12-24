package io.github.rupakc.travelplanner.core.model.plan

import io.github.rupakc.travelplanner.core.model.json.TravelJson
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CollaboratorsTest {
    @Test
    fun `the list answer decodes owner and collaborators`() {
        val parsed =
            TravelJson.decodeFromString(
                PlanCollaborators.serializer(),
                """{"owner":"alice","collaborators":[{"username":"bob","role":"editor","invited_by":"alice","created_at":"2026-12-16 10:00:00"}]}""",
            )
        assertEquals("alice", parsed.owner)
        assertEquals(Collaborator("bob", "editor", "alice", "2026-12-16 10:00:00"), parsed.collaborators.single())
    }

    @Test
    fun `missing fields fall back and unknown ones are ignored`() {
        val parsed = TravelJson.decodeFromString(PlanCollaborators.serializer(), """{"collaborators":[{"username":"bob","extra":1}]}""")
        assertNull(parsed.owner)
        assertEquals(Collaborator.ROLE_EDITOR, parsed.collaborators.single().role)
        assertNull(parsed.collaborators.single().invitedBy)
    }

    @Test
    fun `the invite body is just the username`() {
        assertEquals("""{"username":"bob"}""", TravelJson.encodeToString(AddCollaboratorRequest.serializer(), AddCollaboratorRequest("bob")))
    }

    @Test
    fun `invitations decode and only a pending collaborator is pending`() {
        val invites = TravelJson.decodeFromString(PlanInvites.serializer(), """{"invites":[{"plan_id":7,"plan_name":"Rome","invited_by":"alice"}]}""")
        assertEquals(PlanInvite(7, "Rome", "alice"), invites.invites.single())
        assertEquals(listOf(true, false, false), listOf("pending", "accepted", null).map { Collaborator("bob", status = it).isPending })
    }
}
