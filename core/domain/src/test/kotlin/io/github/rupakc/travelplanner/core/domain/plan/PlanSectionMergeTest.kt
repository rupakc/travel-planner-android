package io.github.rupakc.travelplanner.core.domain.plan

import io.github.rupakc.travelplanner.core.domain.results.obj
import io.github.rupakc.travelplanner.core.domain.results.selectionsOf
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Port of the web's `frontend/src/utils/collab.test.js` (conflict-safe section merge), same cases. */
class PlanSectionMergeTest {
    @Test
    fun `changedSections returns only differing sections and maps a removed one to null`() {
        val base = obj("""{"a":{"x":1},"b":[1,2],"c":"keep"}""")
        val current = obj("""{"a":{"x":2},"c":"keep","d":"new"}""")
        val patch = PlanSectionMerge.changedSections(base, current)
        assertEquals(setOf("a", "b", "d"), patch.keys)
        assertEquals(JsonNull, patch["b"]) // present in base, gone from current → clear it
        assertEquals(JsonPrimitive("new"), patch["d"])
    }

    @Test
    fun `changedSections is empty when nothing changed`() {
        val same = obj("""{"a":1,"b":[1]}""")
        assertTrue(PlanSectionMerge.changedSections(same, same).isEmpty())
    }

    @Test
    fun `isDirty reflects a section-level difference`() {
        val base = selectionsOf("""{"mine":"a"}""")
        assertFalse(PlanSectionMerge.isDirty(base, selectionsOf("""{"mine":"a"}""")))
        assertTrue(PlanSectionMerge.isDirty(base, selectionsOf("""{"mine":"b"}""")))
    }

    @Test
    fun `rebase keeps the server's other sections and re-applies my edited sections`() {
        val base = selectionsOf("""{"shared":"v1","mine":"a"}""")
        val mine = selectionsOf("""{"shared":"v1","mine":"b"}""") // I changed only "mine"
        val server = selectionsOf("""{"shared":"v2","mine":"a"}""") // someone else changed "shared"

        val rebased = PlanSectionMerge.rebase(server, base, mine)

        assertEquals(setOf("mine"), rebased.patch.keys) // only my change is sent
        assertEquals(JsonPrimitive("v2"), rebased.selections.extras["shared"]) // server's newer value kept
        assertEquals(JsonPrimitive("b"), rebased.selections.extras["mine"]) // my edit wins in my section
    }
}
