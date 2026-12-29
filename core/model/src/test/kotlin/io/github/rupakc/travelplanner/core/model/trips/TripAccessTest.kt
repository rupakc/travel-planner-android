package io.github.rupakc.travelplanner.core.model.trips

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The caller's role on a shared trip drives what the trip screen lets them do. */
class TripAccessTest {
    private fun trip(access: String?) = Trip(id = 1, access = access)

    @Test
    fun `a trip with no access field is the caller's own (older backend)`() {
        val t = trip(null)
        assertTrue(t.isOwner)
        assertFalse(t.isShared)
        assertFalse(t.isViewOnly)
    }

    @Test
    fun `owner access is owned, not shared`() {
        val t = trip("owner")
        assertTrue(t.isOwner)
        assertFalse(t.isShared)
        assertFalse(t.isViewOnly)
    }

    @Test
    fun `editor access is shared and editable`() {
        val t = trip("editor")
        assertFalse(t.isOwner)
        assertTrue(t.isShared)
        assertFalse(t.isViewOnly)
    }

    @Test
    fun `viewer access is shared and read-only`() {
        val t = trip("viewer")
        assertFalse(t.isOwner)
        assertTrue(t.isShared)
        assertTrue(t.isViewOnly)
    }
}
