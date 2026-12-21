package io.github.rupakc.travelplanner.core.domain.server

import io.github.rupakc.travelplanner.core.model.config.ClientConfigDto
import io.github.rupakc.travelplanner.core.model.json.TravelJson
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** `features.optimization_replan` gates Trip Optimization's "Re-plan with N selected". */
class OptimizationReplanFlagTest {
    private fun flags(json: String) = JourneyFlags(TravelJson.decodeFromString(ClientConfigDto.serializer(), json))

    @Test
    fun `on only when the backend says so`() {
        assertTrue(flags("""{"features":{"optimization_replan":true}}""").optimizationReplan)
        assertFalse(flags("""{"features":{"optimization_replan":false}}""").optimizationReplan)
        assertFalse(flags("""{"features":{"accounts":true}}""").optimizationReplan)
        assertFalse(JourneyFlags(null).optimizationReplan)
        assertFalse(JourneyFlags.OFF.optimizationReplan)
    }
}
