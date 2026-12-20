package io.github.rupakc.travelplanner.core.domain.alerts

import io.github.rupakc.travelplanner.core.domain.server.JourneyFlags
import io.github.rupakc.travelplanner.core.model.alerts.AlertKind
import io.github.rupakc.travelplanner.core.model.config.AlertsConfigDto
import io.github.rupakc.travelplanner.core.model.config.ClientConfigDto
import io.github.rupakc.travelplanner.core.model.config.FeaturesDto
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AlertsFlagsTest {
    private fun flags(f: FeaturesDto?) = AlertsFlags(ClientConfigDto(features = f))

    @Test
    fun `missing config or features is everything off`() {
        assertEquals(AlertsFlags.OFF, AlertsFlags(null))
        assertEquals(AlertsFlags.OFF, flags(null))
        assertFalse(flags(FeaturesDto()).v2Available)
    }

    @Test
    fun `v2 needs price_alerts_v2 or alerts_api 2`() {
        assertTrue(flags(FeaturesDto(priceAlertsV2 = true)).v2Available)
        assertTrue(flags(FeaturesDto(alertsApi = 2)).v2Available)
        assertFalse(flags(FeaturesDto(alertsApi = 1)).v2Available)
        assertFalse(flags(FeaturesDto(livePrices = true)).v2Available)
    }

    @Test
    fun `one tap needs v2 and live prices, stories do not`() {
        val noLive = flags(FeaturesDto(alertsApi = 2))
        assertTrue(noLive.v2Available)
        assertFalse(noLive.livePricesAvailable)
        assertFalse(noLive.oneTapAvailable)
        val live = flags(FeaturesDto(alertsApi = 2, livePrices = true))
        assertTrue(live.livePricesAvailable && live.oneTapAvailable)
        assertFalse(flags(FeaturesDto(livePrices = true)).oneTapAvailable)
    }

    @Test
    fun `the alerts block is preferred and carries kinds and canCreate`() {
        val c =
            ClientConfigDto(
                // Legacy scalars left off on purpose: the block must win field by field.
                features = FeaturesDto(alertsApi = 0, priceAlertsV2 = false, livePrices = false),
                alerts =
                    AlertsConfigDto(
                        api = 2,
                        priceAlertsV2 = true,
                        livePrices = true,
                        kinds = listOf("flight", "hotel", "activity", "trip"),
                        createRequiresLivePrices = true,
                    ),
            )
        val f = AlertsFlags(c)
        assertTrue(f.v2Available && f.livePricesAvailable && f.canCreate)
        assertEquals(listOf(AlertKind.FLIGHT, AlertKind.HOTEL, AlertKind.ACTIVITY, AlertKind.TRIP), f.kinds)
    }

    @Test
    fun `an older backend falls back to the legacy features scalars and assumes all four kinds`() {
        val f = AlertsFlags(ClientConfigDto(features = FeaturesDto(alertsApi = 2, livePrices = true)))
        assertTrue(f.v2Available && f.canCreate)
        assertEquals(AlertKind.entries.toList(), f.kinds)
        // No block and no features at all is everything off, with no kinds.
        assertEquals(emptyList<AlertKind>(), AlertsFlags(ClientConfigDto()).kinds)
    }

    @Test
    fun `canCreate honours create_requires_live_prices`() {
        // v2 on, no live prices, but the server does not require live prices to create: creating is allowed.
        val lenient = AlertsFlags(ClientConfigDto(alerts = AlertsConfigDto(api = 2, livePrices = false, createRequiresLivePrices = false)))
        assertTrue(lenient.v2Available)
        assertFalse(lenient.livePricesAvailable)
        assertTrue(lenient.canCreate)
        // Today's backend (and the safe default): creating needs live prices, so the read-only UI still works.
        val strict = AlertsFlags(ClientConfigDto(alerts = AlertsConfigDto(api = 2, livePrices = false, createRequiresLivePrices = true)))
        assertTrue(strict.v2Available)
        assertFalse(strict.canCreate)
        assertEquals(strict.canCreate, strict.oneTapAvailable)
    }

    @Test
    fun `unknown kinds in the block are dropped`() {
        val f = AlertsFlags(ClientConfigDto(alerts = AlertsConfigDto(api = 2, kinds = listOf("flight", "mystery", "trip"))))
        assertEquals(listOf(AlertKind.FLIGHT, AlertKind.TRIP), f.kinds)
    }

    @Test
    fun `journey flags carry the alerts gates`() {
        val j = JourneyFlags(ClientConfigDto(features = FeaturesDto(alertsApi = 2, livePrices = true)))
        assertTrue(j.alerts.oneTapAvailable)
        assertEquals(AlertsFlags.OFF, JourneyFlags.OFF.alerts)
    }
}
