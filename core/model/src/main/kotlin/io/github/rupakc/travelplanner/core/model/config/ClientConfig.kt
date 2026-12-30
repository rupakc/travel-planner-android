package io.github.rupakc.travelplanner.core.model.config

import io.github.rupakc.travelplanner.core.model.json.LenientBoolean
import io.github.rupakc.travelplanner.core.model.json.LenientDouble
import io.github.rupakc.travelplanner.core.model.json.LenientInt
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** Response of `GET /api/config`; unknown keys are ignored. */
@Serializable
data class ClientConfigDto(
    @SerialName("public_base_url") val publicBaseUrl: String? = null,
    val telemetry: TelemetryConfigDto? = null,
    /** Feature flags (Phase 1/2); absent on older backends, which decode to all-false. */
    val features: FeaturesDto? = null,
    /** Accounts block (Phase 1); absent on older backends. */
    val auth: AuthConfigDto? = null,
    /**
     * Price alerts 2.0 discovery block (additive; docs/Alerts-API.md). Self-contained so the full Alerts UI can render for
     * all four watch kinds whether or not live prices are configured. Absent on older backends, which keep the legacy
     * [FeaturesDto.alertsApi] / [FeaturesDto.priceAlertsV2] / [FeaturesDto.livePrices] scalars above.
     */
    val alerts: AlertsConfigDto? = null,
    /**
     * Map tile provider for the Itinerary Studio map (English labels, Google-Maps-like look). Absent on older backends, and
     * a malformed block decodes to null instead of failing the whole config: the map then keeps OpenStreetMap tiles.
     */
    @Serializable(with = MapTilesConfigSerializer::class)
    val map: MapTilesConfig? = null,
)

/**
 * `alerts` of `GET /api/config` (docs/Alerts-API.md, frozen/additive). Mirrors the legacy `features.*` scalars and adds
 * the watch [kinds] and [createRequiresLivePrices]. Absent on older backends; when absent, read the `features.*` scalars.
 */
@Serializable
data class AlertsConfigDto(
    /** Alerts API version (2 = the v2 routes exist); null or 0 on older backends. */
    val api: LenientInt = null,
    @SerialName("price_alerts_v2") val priceAlertsV2: Boolean = false,
    /** A SerpAPI key is configured server-side: watches can be created and the one-tap button / suggestions can work. */
    @SerialName("live_prices") val livePrices: Boolean = false,
    /** Every watch kind the backend can track (`flight`, `hotel`, `activity`, `trip`); clients show all of them. */
    val kinds: List<String> = emptyList(),
    /**
     * When true, creating a watch (and the one-tap button / suggestions) needs live prices, while listing and the read
     * models work without a key. Defaults true so an unexpected block shape never offers creation without live prices.
     */
    @SerialName("create_requires_live_prices") val createRequiresLivePrices: Boolean = true,
)

/** `features` of `GET /api/config`; unknown flags are ignored, absent ones are false. */
@Serializable
data class FeaturesDto(
    val accounts: Boolean = false,
    val game: Boolean = false,
    val trips: Boolean = false,
    val journey: Boolean = false,
    @SerialName("offline_pack") val offlinePack: Boolean = false,
    /** Alerts API version (2 = the v2 routes exist); null or 0 on older backends. */
    @SerialName("alerts_api") val alertsApi: LenientInt = null,
    @SerialName("price_alerts_v2") val priceAlertsV2: Boolean = false,
    /** A SerpAPI key is configured server-side: one-tap watches and suggestions can work. */
    @SerialName("live_prices") val livePrices: Boolean = false,
    /** Notifications API version (1 = `/notification-settings` and the catalog exist); null or 0 on older backends. */
    @SerialName("notifications_api") val notificationsApi: LenientInt = null,
    /** Category checks, trip pushes and platform routing are active server side. */
    @SerialName("notifications_v2") val notificationsV2: Boolean = false,
    /** An Apple push key is configured (iOS only; informational on Android). */
    val apns: Boolean = false,
    /** Share links 2.0 version (1 = `/shares` routes exist); null or 0 on older backends. */
    val sharing: LenientInt = null,
    /** Social (profiles, ideas feed) version: 1 = the `/social` routes exist; null or 0 on older backends. */
    val social: LenientInt = null,
    /** Play (quizzes, head-to-head, boards) version: 1 = the `/play` routes exist; null or 0 on older backends. */
    val play: LenientInt = null,
    /** Trip carbon footprint version: 1 = `POST /carbon/trip` exists; null or 0 on older backends. */
    val carbon: LenientInt = null,
    /**
     * Place facts (`1`/`0`): informational. The app shows the section only when the stream sends a `facts` section
     * with at least one fact, which a backend with the feature off (or an older one) never does.
     */
    @SerialName("place_facts") val placeFacts: LenientInt = null,
    /**
     * Hero images on result cards (`1`/`0`): off by default on the free production VM, which has no budget-viable image
     * source within SLA. When `0` the backend attaches no photo and clients neither show a hero nor ask `/item-images`.
     * Absent on older backends (treated as off, mirroring the web client), which simply keeps cards photo-less.
     */
    @SerialName("item_images") val itemImages: LenientInt = null,
    /** Workspace v2 (the trip co-pilot); absent or false on older backends. */
    @SerialName("workspace_v2") val workspaceV2: Boolean = false,
    /** The backend reads `trip_type` (round trip / one way) on search requests; absent (false) on older backends. */
    @SerialName("trip_type") val tripType: LenientBoolean = false,
    /** The backend reads the `carbon_appetite` dial on search requests; absent (false) on older backends. */
    @SerialName("carbon_appetite") val carbonAppetite: LenientBoolean = false,
    /** Carbon planner "Re-plan trip" (`carbon_target_kg` / `carbon_targets`) is supported; show the button only when true. */
    @SerialName("carbon_replan") val carbonReplan: LenientBoolean = false,
    /** Trip Optimization "Re-plan with N selected" (`optimizations`) is supported; show the button only when true. */
    @SerialName("optimization_replan") val optimizationReplan: LenientBoolean = false,
    /** `POST /api/plan-name` exists (batch-4 #7): clients may ask for a catchy LLM plan name; absent/false falls back locally. */
    @SerialName("plan_namer") val planNamer: LenientBoolean = false,
    /**
     * The backend passes the saved spending style (Preferences `budget_category`) to the agents as a hint when a search
     * has no budget, and never turns it into an amount; absent (false) on older backends.
     */
    @SerialName("spending_style") val spendingStyle: LenientBoolean = false,
    /** `POST /api/layover/details` exists: flights with a layover show the "Layover Details" icon; absent/false on older backends. */
    @SerialName("layover_details") val layoverDetails: LenientBoolean = false,
    /**
     * Live collaborative plan editing (`1`/`0`): the backend versions plans, accepts a `sections` patch with
     * `base_version` (conflict-safe merge), and serves `GET /api/plans/{id}/events` + `POST /presence`. Absent/0 on
     * older backends — the app then saves the whole `selections` blob and shows no live/presence UI.
     */
    @SerialName("collab_live") val collabLive: LenientInt = null,
    /** Group voting on a shared plan (`1`/`0`): `GET`/`PUT /api/plans/{id}/votes`. Absent/0 on older backends. */
    @SerialName("collab_voting") val collabVoting: LenientInt = null,
    /**
     * `POST /api/import/extract/stream` (SSE) exists: "From a link" can show real staged progress with a visible
     * Cancel instead of the faked timer. Absent/false on older backends — the app then uses the plain POST only.
     */
    @SerialName("import_stream") val importStream: Boolean = false,
    /**
     * The backend can watch a YouTube video (full video understanding). Ships `false`; when false the import reads the
     * caption only, so the client is honest that it did not watch. Absent/false on older backends.
     */
    @SerialName("import_video") val importVideo: Boolean = false,
    /**
     * Confidence below which an imported place starts unticked in the review (it is kept, not dropped — "unsure").
     * Absent on older backends (and when the backend has not published it) — the app then auto-unticks nothing,
     * preserving today's behaviour. The backend's default when present is `0.35`.
     */
    @SerialName("import_low_confidence_threshold") val importLowConfidenceThreshold: LenientDouble = null,
    /**
     * Multi-modal transport (`1`/`0`): the Explore/Compare/Discover forms show the "ways to get there" picker and
     * Results render the "How to get there" section. Absent/0 on older backends — the app then shows neither, and the
     * flights-only flow is unchanged.
     */
    @SerialName("multimodal_transport") val multimodalTransport: LenientInt = null,
    /** A SerpAPI key is configured so live transit lookups can run (informational; live vs estimate comes from each option's `basis`). */
    @SerialName("live_transit") val liveTransit: LenientBoolean = false,
)

/** `auth` of `GET /api/config`. [signupMode] is `open` | `invite`. */
@Serializable
data class AuthConfigDto(
    @SerialName("signup_mode") val signupMode: String? = null,
    @SerialName("signup_available") val signupAvailable: Boolean = false,
    @SerialName("password_reset_available") val passwordResetAvailable: Boolean = false,
    @SerialName("min_password_length") val minPasswordLength: LenientInt = null,
    @SerialName("verify_ttl_s") val verifyTtlS: LenientInt = null,
)

/** The telemetry block of [ClientConfigDto]; values are clamped by the client, not here. */
@Serializable
data class TelemetryConfigDto(
    val enabled: Boolean = false,
    @SerialName("flush_interval_s") val flushIntervalS: LenientInt = null,
    @SerialName("max_batch") val maxBatch: LenientInt = null,
)
