package io.github.rupakc.travelplanner.feature.results.navigation

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CoPilotAskerTest {
    @Test
    fun `no asker without the flag or without a handler`() {
        assertNull(coPilotAsker(available = false, onAsk = {}))
        assertNull(coPilotAsker(available = true, onAsk = null))
        assertNull(coPilotAsker(available = false, onAsk = null))
    }

    @Test
    fun `with both it forwards the prompt`() {
        val asked = mutableListOf<String>()
        coPilotAsker(available = true, onAsk = { asked += it })!!.ask("Swap it")
        assertEquals(listOf("Swap it"), asked)
    }
}
