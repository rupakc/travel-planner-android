package io.github.rupakc.travelplanner.core.domain.alerts

import io.github.rupakc.travelplanner.core.model.alerts.AlertKind
import io.github.rupakc.travelplanner.core.model.config.ClientConfigDto

/**
 * Alerts 2.0 gates from `GET /config` (ruling R3). Everything is off for an older backend or a missing config.
 *
 * Prefers the additive `alerts` discovery block (docs/Alerts-API.md) when present, falling back field-by-field to the
 * legacy `features.{alerts_api, price_alerts_v2, live_prices}` scalars, so an older backend behaves exactly as before.
 *
 * - [v2Available]: the v2 routes may be called (`price_alerts_v2` or `alerts_api >= 2`). Gates the whole Alerts UI
 *   (browse, stories, savings, manage, preferences) for all four [kinds] — these work from stored data with no live prices.
 * - [livePricesAvailable]: a price source is configured (`live_prices`).
 * - [canCreate]: creating/one-tap/suggestions may show. The server states whether creating needs live prices
 *   ([createRequiresLivePrices], `true` today); when it does, this also needs [livePricesAvailable].
 * - [oneTapAvailable]: kept for existing callers; identical to [canCreate].
 */
data class AlertsFlags(
    val alertsApi: Int = 0,
    val priceAlertsV2: Boolean = false,
    val livePrices: Boolean = false,
    /** Watch kinds the backend can track; the UI shows all of them. Empty only when everything is off. */
    val kinds: List<AlertKind> = emptyList(),
    /** The server requires live prices to create a watch (always `true` today; see docs/Alerts-API.md). */
    val createRequiresLivePrices: Boolean = true,
) {
    val v2Available: Boolean get() = priceAlertsV2 || alertsApi >= V2_API

    val livePricesAvailable: Boolean get() = livePrices

    /** Create / one-tap / suggestions gate: v2 on, and live prices on unless the server says creating does not need them. */
    val canCreate: Boolean get() = v2Available && (livePrices || !createRequiresLivePrices)

    val oneTapAvailable: Boolean get() = canCreate

    companion object {
        private const val V2_API = 2

        /** The four kinds a v2 backend tracks, assumed when a legacy `features.*`-only backend sends no `kinds`. */
        private val ALL_KINDS = AlertKind.entries.toList()

        /** Everything off. */
        val OFF = AlertsFlags()

        /**
         * Derives the gates from [config]; null means everything off. The additive `alerts` block wins field by field,
         * each field falling back to the matching legacy `features.*` scalar so an older backend behaves as before.
         */
        operator fun invoke(config: ClientConfigDto?): AlertsFlags {
            val block = config?.alerts
            val f = config?.features
            if (block == null && f == null) return OFF
            return AlertsFlags(
                alertsApi = block?.api ?: f?.alertsApi ?: 0,
                priceAlertsV2 = block?.priceAlertsV2 ?: f?.priceAlertsV2 ?: false,
                livePrices = block?.livePrices ?: f?.livePrices ?: false,
                kinds = block?.kinds?.mapNotNull(AlertKind::from) ?: ALL_KINDS,
                createRequiresLivePrices = block?.createRequiresLivePrices ?: true,
            )
        }
    }
}
