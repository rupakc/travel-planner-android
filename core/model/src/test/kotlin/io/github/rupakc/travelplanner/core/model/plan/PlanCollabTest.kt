package io.github.rupakc.travelplanner.core.model.plan

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The plan live-event decoder and vote shapes mirror the backend wire (`services/plan_live.py`, `plan_votes_db.py`). */
class PlanCollabTest {
    @Test
    fun `decodes hello with viewer objects and version`() {
        val ev = PlanLiveEvent.decode("""{"type":"hello","version":4,"viewers":[{"username":"alice","role":"editor","editing":true}]}""")
        val hello = ev as PlanLiveEvent.Hello
        assertEquals(4, hello.version)
        assertEquals("alice", hello.viewers.single().username)
        assertTrue(hello.viewers.single().editing)
    }

    @Test
    fun `decodes presence with multiple viewers`() {
        val ev = PlanLiveEvent.decode("""{"type":"presence","viewers":[{"username":"a"},{"username":"b","role":"viewer"}]}""")
        assertEquals(listOf("a", "b"), (ev as PlanLiveEvent.Presence).viewers.map { it.username })
    }

    @Test
    fun `decodes plan_updated with the changed section list`() {
        val ev = PlanLiveEvent.decode("""{"type":"plan_updated","version":7,"by":"bob","sections":["hotel","activities"]}""")
        val up = ev as PlanLiveEvent.PlanUpdated
        assertEquals(7, up.version)
        assertEquals("bob", up.by)
        assertEquals(listOf("hotel", "activities"), up.sections)
    }

    @Test
    fun `decodes votes_updated`() {
        assertEquals("carol", (PlanLiveEvent.decode("""{"type":"votes_updated","by":"carol"}""") as PlanLiveEvent.VotesUpdated).by)
    }

    @Test
    fun `an unknown type is Unknown and malformed JSON is null`() {
        assertEquals(PlanLiveEvent.Unknown, PlanLiveEvent.decode("""{"type":"future_thing"}"""))
        assertNull(PlanLiveEvent.decode("not json"))
        assertNull(PlanLiveEvent.decode("""[1,2,3]"""))
    }

    @Test
    fun `talliesByKey indexes per item kind and key`() {
        val votes =
            PlanVotes(
                tallies = listOf(VoteTally(itemKind = "activity", itemKey = "Sushi", up = 2, down = 1, score = 1)),
                mine = mapOf("activity:Sushi" to 1),
            )
        assertEquals(1, votes.talliesByKey.getValue("activity:Sushi").score)
        assertEquals(1, votes.mine["activity:Sushi"])
    }
}
