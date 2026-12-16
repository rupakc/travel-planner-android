package io.github.rupakc.travelplanner.core.model.contracts

import io.github.rupakc.travelplanner.core.model.config.ClientConfigDto
import io.github.rupakc.travelplanner.core.model.json.TravelJson
import io.github.rupakc.travelplanner.core.model.navigation.AppRoute
import io.github.rupakc.travelplanner.core.model.navigation.CheckEmailRoute
import io.github.rupakc.travelplanner.core.model.navigation.CoPilotRoute
import io.github.rupakc.travelplanner.core.model.navigation.ExpensesRoute
import io.github.rupakc.travelplanner.core.model.navigation.TripRoute
import io.github.rupakc.travelplanner.core.model.navigation.VerifyEmailRoute
import kotlinx.serialization.json.Json
import kotlinx.serialization.serializer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RoutesTest {
    private inline fun <reified T : AppRoute> roundTrip(route: T): T = Json.decodeFromString(serializer<T>(), Json.encodeToString(serializer<T>(), route))

    @Test
    fun `routes with arguments round-trip and optional arguments default to null`() {
        assertEquals(TripRoute(7, "prep"), roundTrip(TripRoute(7, "prep")))
        assertNull(roundTrip(TripRoute(7)).tab)
        assertEquals(CheckEmailRoute("a@b.c"), roundTrip(CheckEmailRoute("a@b.c")))
        assertNull(roundTrip(VerifyEmailRoute()).token)
        assertEquals(ExpensesRoute(3), roundTrip(ExpensesRoute(3)))
    }

    @Test
    fun `the co-pilot route round-trips`() {
        assertEquals(CoPilotRoute(), roundTrip(CoPilotRoute()))
        assertNull(roundTrip(CoPilotRoute()).seed)
        assertEquals(CoPilotRoute("Swap \"Time Out Market\" for something else"), roundTrip(CoPilotRoute("Swap \"Time Out Market\" for something else")))
    }

    @Test
    fun `features workspace_v2 parses and defaults to false`() {
        val on = TravelJson.decodeFromString(ClientConfigDto.serializer(), """{"features":{"workspace_v2":true}}""")
        assertTrue(on.features!!.workspaceV2)
        val absent = TravelJson.decodeFromString(ClientConfigDto.serializer(), """{"features":{"accounts":true}}""")
        assertFalse(absent.features!!.workspaceV2)
    }
}
