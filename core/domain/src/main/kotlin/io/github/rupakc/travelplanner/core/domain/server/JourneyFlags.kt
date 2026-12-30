package io.github.rupakc.travelplanner.core.domain.server

import io.github.rupakc.travelplanner.core.domain.alerts.AlertsFlags
import io.github.rupakc.travelplanner.core.domain.notifications.NotificationsFlags
import io.github.rupakc.travelplanner.core.model.config.ClientConfigDto
import io.github.rupakc.travelplanner.core.model.config.MapTilesConfig

/**
 * Feature gates of Phase 1/2, derived from `GET /api/config`. Pure; every flag is false when the
 * config (or its `features` / `auth` block) is missing, i.e. against the previous backend, so the app then
 * behaves exactly as before.
 *
 * - [journey] is the tab shell and Trips hub (`features.trips && features.journey`).
 * - [offlinePack] is false when `features.offline_pack` is false or absent: the offline tab hides and every
 *   pack and the outbox are deleted.
 * - [game] hides Play and every celebration when false (the user's `hide_game` setting is applied on top).
 */
data class JourneyFlags(
    val accounts: Boolean = false,
    val game: Boolean = false,
    val trips: Boolean = false,
    val journey: Boolean = false,
    val offlinePack: Boolean = false,
    val signupAvailable: Boolean = false,
    val resetAvailable: Boolean = false,
    /** Alerts 2.0 gates (off against an older backend). */
    val alerts: AlertsFlags = AlertsFlags.OFF,
    /** Notifications 2.0 gates (off against an older backend). */
    val notifications: NotificationsFlags = NotificationsFlags.OFF,
    /** Share links 2.0 (`features.sharing >= 1`); off keeps the legacy plan share. */
    val sharing: Boolean = false,
    /** Profiles and the ideas feed (`features.social >= 1`). */
    val social: Boolean = false,
    /** Quizzes, head-to-head, boards (`features.play >= 1`); the game must also be visible (`game`, `hide_game`). */
    val play: Boolean = false,
    /** Trip carbon footprint card (`features.carbon >= 1`); off hides the card and never calls `/carbon/trip`. */
    val carbon: Boolean = false,
    /** Trip co-pilot on Results (`features.workspace_v2`); off hides the entry point. */
    val workspaceV2: Boolean = false,
    /**
     * Hero images on result cards (`features.item_images >= 1`); off by default on the free production VM. When off,
     * the cards show no hero and never ask `/item-images` (mirrors the web client), so the modal and lists stay calm.
     */
    val itemImages: Boolean = false,
    /**
     * The `map` block (tile provider with English labels, Google-Maps-like look); null against an older backend, where the maps
     * keep OpenStreetMap. Not a gate and not persisted by the shell cache: it arrives with every fresh config answer.
     */
    val mapTiles: MapTilesConfig? = null,
    /** Trip Optimization "Re-plan with N selected" (`features.optimization_replan`); off hides the checkboxes and button. */
    val optimizationReplan: Boolean = false,
    /** Carbon planner sliders and "Re-plan trip" (`features.carbon_replan`); off shows the footprint card alone. */
    val carbonReplan: Boolean = false,
    /**
     * Round trip / One way picker on the search form (`features.trip_type`); off keeps the legacy
     * "blank return date = one way" form, so we never promise "no return flight" to a backend that
     * would still price a round trip.
     */
    val tripType: Boolean = false,
    /** Carbon footprint dial on the search form (`features.carbon_appetite`); off hides the dial. */
    val carbonAppetite: Boolean = false,
    /** Catchy LLM plan name (`features.plan_namer`, `POST /api/plan-name`); off falls back to the local generator. */
    val planNamer: Boolean = false,
    /**
     * The backend uses the saved spending style as a hint for a search without a budget (`features.spending_style`);
     * off keeps the Search form silent about it, so we never say so to a backend that does not do it.
     */
    val spendingStyle: Boolean = false,
    /** Layover Details (`features.layover_details`, `POST /api/layover/details`); off hides the info icon on every layover. */
    val layoverDetails: Boolean = false,
    /**
     * "From a link" streaming (`features.import_stream`, `POST /api/import/extract/stream`); off keeps the plain POST
     * with the faked timer story, so against an older backend the import behaves exactly as before.
     */
    val importStream: Boolean = false,
    /**
     * The backend can watch a YouTube video (`features.import_video`); ships off. Off ⇒ caption-only: the client is
     * honest that it read the caption, never claims to have watched. Off on an older backend.
     */
    val importVideo: Boolean = false,
    /**
     * Confidence below which an imported place starts unticked ("unsure") in the review (`features.import_low_confidence_threshold`).
     * Null when absent (older backend, or not published) ⇒ nothing is auto-unticked, preserving today's behaviour.
     */
    val importLowConfidenceThreshold: Double? = null,
    /**
     * Multi-modal transport (`features.multimodal_transport >= 1`): gates the "ways to get there" picker on the
     * Explore/Compare/Discover forms. Off keeps the flights-only forms; the Results "How to get there" section shows
     * whenever the stream sends it, which an off/older backend never does.
     */
    val multimodalTransport: Boolean = false,
    /**
     * A SerpAPI key is configured so live transit lookups can run (`features.live_transit`); informational — each
     * transport option's own `basis` (live/estimate) drives its price chip, so the UI never depends on this.
     */
    val liveTransit: Boolean = false,
) {
    companion object {
        /** Everything off (config not loaded, or an older backend). */
        val OFF = JourneyFlags()

        /** Derives the flags from [config]; null means everything off. */
        operator fun invoke(config: ClientConfigDto?): JourneyFlags {
            val f = config?.features ?: return OFF
            val trips = f.trips
            return JourneyFlags(
                accounts = f.accounts,
                game = f.game,
                trips = trips,
                journey = trips && f.journey,
                offlinePack = trips && f.offlinePack,
                signupAvailable = f.accounts && config.auth?.signupAvailable == true,
                resetAvailable = f.accounts && config.auth?.passwordResetAvailable == true,
                alerts = AlertsFlags(config),
                notifications = NotificationsFlags(config),
                sharing = (f.sharing ?: 0) >= 1,
                social = (f.social ?: 0) >= 1,
                play = (f.play ?: 0) >= 1,
                carbon = (f.carbon ?: 0) >= 1,
                workspaceV2 = f.workspaceV2,
                itemImages = (f.itemImages ?: 0) >= 1,
                mapTiles = config.map,
                optimizationReplan = f.optimizationReplan == true,
                carbonReplan = f.carbonReplan == true,
                tripType = f.tripType == true,
                carbonAppetite = f.carbonAppetite == true,
                planNamer = f.planNamer == true,
                spendingStyle = f.spendingStyle == true,
                layoverDetails = f.layoverDetails == true,
                importStream = f.importStream,
                importVideo = f.importVideo,
                importLowConfidenceThreshold = f.importLowConfidenceThreshold,
                multimodalTransport = (f.multimodalTransport ?: 0) >= 1,
                liveTransit = f.liveTransit == true,
            )
        }
    }
}
