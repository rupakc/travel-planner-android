package io.github.rupakc.travelplanner.core.domain.server

import io.github.rupakc.travelplanner.core.model.config.ClientConfigDto
import io.github.rupakc.travelplanner.core.model.json.TravelJson
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** `features.spending_style`: the backend uses the saved spending style as a hint; the Search form says so only then. */
class SpendingStyleFlagTest {
    private fun flags(json: String) = JourneyFlags(TravelJson.decodeFromString(ClientConfigDto.serializer(), json))

    @Test
    fun `on only when the backend says so`() {
        assertTrue(flags("""{"features":{"spending_style":true}}""").spendingStyle)
        assertFalse(flags("""{"features":{"spending_style":false}}""").spendingStyle)
        assertFalse(flags("""{"features":{"trip_type":true,"carbon_appetite":true}}""").spendingStyle)
        assertFalse(JourneyFlags(null).spendingStyle)
        assertFalse(JourneyFlags.OFF.spendingStyle)
    }
}
