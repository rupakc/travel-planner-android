package io.github.rupakc.travelplanner.core.domain.server

import io.github.rupakc.travelplanner.core.model.config.AuthConfigDto
import io.github.rupakc.travelplanner.core.model.config.ClientConfigDto
import io.github.rupakc.travelplanner.core.model.config.FeaturesDto
import io.github.rupakc.travelplanner.core.model.json.TravelJson
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class JourneyFlagsTest {
    private val all =
        FeaturesDto(accounts = true, game = true, trips = true, journey = true, offlinePack = true)

    @Test
    fun `no config or an older backend is everything off`() {
        assertEquals(JourneyFlags.OFF, JourneyFlags(null))
        assertEquals(JourneyFlags.OFF, JourneyFlags(ClientConfigDto()))
        assertEquals(JourneyFlags.OFF, JourneyFlags(TravelJson.decodeFromString(ClientConfigDto.serializer(), """{"public_base_url":"https://x"}""")))
        assertEquals(JourneyFlags.OFF, JourneyFlags(ClientConfigDto(auth = AuthConfigDto(signupAvailable = true))))
    }

    @Test
    fun `all flags on`() {
        val flags =
            JourneyFlags(ClientConfigDto(features = all, auth = AuthConfigDto(signupAvailable = true, passwordResetAvailable = true)))
        assertTrue(flags.accounts && flags.game && flags.trips && flags.journey && flags.offlinePack)
        assertTrue(flags.signupAvailable && flags.resetAvailable)
    }

    @Test
    fun `journey needs trips and journey`() {
        assertFalse(JourneyFlags(ClientConfigDto(features = all.copy(trips = false))).journey)
        assertFalse(JourneyFlags(ClientConfigDto(features = all.copy(journey = false))).journey)
        assertTrue(JourneyFlags(ClientConfigDto(features = all.copy(journey = false))).trips)
    }

    @Test
    fun `offline pack off hides the feature`() {
        val flags = JourneyFlags(ClientConfigDto(features = all.copy(offlinePack = false)))
        assertFalse(flags.offlinePack)
        assertTrue(flags.journey)
    }

    @Test
    fun `sign-up and reset need accounts and the auth block`() {
        val auth = AuthConfigDto(signupAvailable = true, passwordResetAvailable = true)
        assertFalse(JourneyFlags(ClientConfigDto(features = all.copy(accounts = false), auth = auth)).signupAvailable)
        assertFalse(JourneyFlags(ClientConfigDto(features = all)).signupAvailable)
        assertFalse(JourneyFlags(ClientConfigDto(features = all, auth = AuthConfigDto(signupAvailable = true))).resetAvailable)
    }

    @Test
    fun `multimodal transport needs features multimodal_transport of at least 1`() {
        val on = TravelJson.decodeFromString(ClientConfigDto.serializer(), """{"features":{"multimodal_transport":1}}""")
        assertTrue(JourneyFlags(on).multimodalTransport)
        val off = TravelJson.decodeFromString(ClientConfigDto.serializer(), """{"features":{"multimodal_transport":0}}""")
        assertFalse(JourneyFlags(off).multimodalTransport)
        val absent = TravelJson.decodeFromString(ClientConfigDto.serializer(), """{"features":{"accounts":true}}""")
        assertFalse(JourneyFlags(absent).multimodalTransport)
    }

    @Test
    fun `sharing needs features sharing of at least 1`() {
        val on = TravelJson.decodeFromString(ClientConfigDto.serializer(), """{"features":{"accounts":true,"sharing":1}}""")
        assertTrue(JourneyFlags(on).sharing)
        val off = TravelJson.decodeFromString(ClientConfigDto.serializer(), """{"features":{"accounts":true,"sharing":0}}""")
        assertFalse(JourneyFlags(off).sharing)
        val absent = TravelJson.decodeFromString(ClientConfigDto.serializer(), """{"features":{"accounts":true}}""")
        assertFalse(JourneyFlags(absent).sharing)
    }

    @Test
    fun `social and play need their own flag of at least 1`() {
        val on = TravelJson.decodeFromString(ClientConfigDto.serializer(), """{"features":{"accounts":true,"social":1,"play":"1"}}""")
        assertTrue(JourneyFlags(on).social)
        assertTrue(JourneyFlags(on).play)
        val mixed = TravelJson.decodeFromString(ClientConfigDto.serializer(), """{"features":{"accounts":true,"social":0,"play":1}}""")
        assertFalse(JourneyFlags(mixed).social)
        assertTrue(JourneyFlags(mixed).play)
        val absent = TravelJson.decodeFromString(ClientConfigDto.serializer(), """{"features":{"accounts":true}}""")
        assertFalse(JourneyFlags(absent).social)
        assertFalse(JourneyFlags(absent).play)
    }

    @Test
    fun `item images need features item_images of at least 1`() {
        val on = TravelJson.decodeFromString(ClientConfigDto.serializer(), """{"features":{"accounts":true,"item_images":1}}""")
        assertTrue(JourneyFlags(on).itemImages)
        val off = TravelJson.decodeFromString(ClientConfigDto.serializer(), """{"features":{"accounts":true,"item_images":0}}""")
        assertFalse(JourneyFlags(off).itemImages)
        val absent = TravelJson.decodeFromString(ClientConfigDto.serializer(), """{"features":{"accounts":true}}""")
        assertFalse(JourneyFlags(absent).itemImages)
    }

    @Test
    fun `workspace v2 is on only when the backend says so`() {
        val on = TravelJson.decodeFromString(ClientConfigDto.serializer(), """{"features":{"accounts":true,"workspace_v2":true}}""")
        assertTrue(JourneyFlags(on).workspaceV2)
        val off = TravelJson.decodeFromString(ClientConfigDto.serializer(), """{"features":{"workspace_v2":false}}""")
        assertFalse(JourneyFlags(off).workspaceV2)
        val absent = TravelJson.decodeFromString(ClientConfigDto.serializer(), """{"features":{"accounts":true}}""")
        assertFalse(JourneyFlags(absent).workspaceV2)
    }

    @Test
    fun `layover details is on only when the backend says so`() {
        val on = TravelJson.decodeFromString(ClientConfigDto.serializer(), """{"features":{"accounts":true,"layover_details":true}}""")
        assertTrue(JourneyFlags(on).layoverDetails)
        val off = TravelJson.decodeFromString(ClientConfigDto.serializer(), """{"features":{"layover_details":false}}""")
        assertFalse(JourneyFlags(off).layoverDetails)
        val absent = TravelJson.decodeFromString(ClientConfigDto.serializer(), """{"features":{"accounts":true}}""")
        assertFalse(JourneyFlags(absent).layoverDetails)
    }
}
