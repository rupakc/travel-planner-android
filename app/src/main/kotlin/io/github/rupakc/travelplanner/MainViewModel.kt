package io.github.rupakc.travelplanner

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.rupakc.travelplanner.core.common.AppLogger
import io.github.rupakc.travelplanner.core.common.AppResult
import io.github.rupakc.travelplanner.core.data.repository.AccountRepository
import io.github.rupakc.travelplanner.core.data.repository.AuthRepository
import io.github.rupakc.travelplanner.core.data.repository.GameEvents
import io.github.rupakc.travelplanner.core.data.repository.OfflinePackRepository
import io.github.rupakc.travelplanner.core.data.repository.ProfileRepository
import io.github.rupakc.travelplanner.core.data.repository.SettingsRepository
import io.github.rupakc.travelplanner.core.data.repository.TripsRepository
import io.github.rupakc.travelplanner.core.data.telemetry.ConsentPromptState
import io.github.rupakc.travelplanner.core.data.telemetry.ConsentRepository
import io.github.rupakc.travelplanner.core.data.telemetry.Telemetry
import io.github.rupakc.travelplanner.core.designsystem.component.UiEventSink
import io.github.rupakc.travelplanner.core.domain.journey.StartGate
import io.github.rupakc.travelplanner.core.domain.journey.StartRoute
import io.github.rupakc.travelplanner.core.domain.journey.resolveStartRoute
import io.github.rupakc.travelplanner.core.domain.server.JourneyFlags
import io.github.rupakc.travelplanner.core.domain.telemetry.TelemetryEvents
import io.github.rupakc.travelplanner.core.model.navigation.HomeRoute
import io.github.rupakc.travelplanner.core.model.navigation.SearchRoute
import io.github.rupakc.travelplanner.core.model.navigation.TripsRoute
import io.github.rupakc.travelplanner.core.model.notifications.NotificationCategory
import io.github.rupakc.travelplanner.core.model.settings.AppSettings
import io.github.rupakc.travelplanner.core.model.settings.ConsentChoice
import io.github.rupakc.travelplanner.core.model.settings.Session
import io.github.rupakc.travelplanner.core.model.settings.TravellerProfile
import io.github.rupakc.travelplanner.core.network.api.ClientConfigApi
import io.github.rupakc.travelplanner.navigation.ShellMode
import io.github.rupakc.travelplanner.telemetry.ScreenTracker
import io.github.rupakc.travelplanner.telemetry.TelemetryUiBridge
import java.time.LocalDate
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** Where the auth gate sends the user (spec §4 Networking + task brief). */
enum class AuthGate { LOADING, SIGNED_OUT, MUST_CHANGE_PASSWORD, NEEDS_ONBOARDING, READY }

/**
 * [flags] are the Phase 1/2 feature gates (all off against the previous backend), [startRoute] the home rule's answer and
 * [hold] keeps the splash while the config / trip count that decide the start screen are still unknown (at most 2 s).
 */
data class MainUiState(
    val gate: AuthGate = AuthGate.LOADING,
    val settings: AppSettings = AppSettings(),
    val flags: JourneyFlags = JourneyFlags.OFF,
    val startRoute: StartRoute = StartRoute.Classic,
    val hold: Boolean = false,
    /** The signed-in user's game is on (not hidden by `hide_game`); false until known. */
    val gameVisible: Boolean = false,
    /** The signed-in user's `hide_community` setting; false (shown) until known or when absent. */
    val communityHidden: Boolean = false,
)

/** The shell's view of [MainUiState]: tabs, start screen, celebrations and the Offline tab. */
fun MainUiState.shellMode(): ShellMode =
    ShellMode(
        journey = flags.journey,
        home =
            when (startRoute) {
                StartRoute.Classic -> HomeRoute
                StartRoute.Trips -> TripsRoute
                StartRoute.Explore -> SearchRoute()
            },
        gameEnabled = flags.game && gameVisible,
        offlinePack = flags.offlinePack,
        sharing = flags.sharing,
        social = flags.social && !communityHidden,
        play = flags.play,
        coPilot = flags.workspaceV2,
        mapTiles = flags.mapTiles,
        optimizationReplan = flags.optimizationReplan,
        itemImages = flags.itemImages,
    )

private const val HTTP_NOT_FOUND = 404

/** How often the visible app re-reads `GET /api/config`. */
const val FLAGS_REFRESH_MS = 15 * 60 * 1000L
private const val FLAGS_MAX_ATTEMPTS = 5
private const val FLAGS_RETRY_BASE_MS = 3_000L

/** Pure gate rule, unit-tested. */
fun gateFor(session: Session?, profile: TravellerProfile): AuthGate =
    when {
        session == null -> AuthGate.SIGNED_OUT
        session.user.requiresPasswordChange -> AuthGate.MUST_CHANGE_PASSWORD
        !profile.onboardingCompleted -> AuthGate.NEEDS_ONBOARDING
        else -> AuthGate.READY
    }

@HiltViewModel
class MainViewModel
    @Inject
    constructor(
        authRepository: AuthRepository,
        profileRepository: ProfileRepository,
        settingsRepository: SettingsRepository,
        private val consentRepository: ConsentRepository,
        private val telemetry: Telemetry,
        private val configApi: ClientConfigApi,
        private val tripsRepository: TripsRepository,
        private val flagsCache: JourneyFlagsCache,
        private val accountRepository: AccountRepository,
        private val offlinePackRepository: OfflinePackRepository,
        private val gameEvents: GameEvents,
    ) : ViewModel() {
        /** Null until `GET /api/config` answered (or a cached answer exists). */
        private val flags = MutableStateFlow(flagsCache.read())

        /** The signed-in user's trip count for the home rule; null = unknown. */
        private val tripCount = MutableStateFlow<Int?>(null)
        private val tripCountKnown = MutableStateFlow(false)
        private val waitOver = MutableStateFlow(false)

        /** Set only from a fresh `GET /api/config` answer (200 or 404), never from the cache. */
        private val freshFlags = MutableStateFlow<JourneyFlags?>(null)

        private data class Extras(val count: Int?, val countKnown: Boolean, val over: Boolean, val gameVisible: Boolean, val communityHidden: Boolean)

        private val extras = combine(tripCount, tripCountKnown, waitOver, gameEvents.visible, gameEvents.communityHidden, ::Extras)

        /** The signed-in user's key; null when signed out. Per-user work restarts when it changes. */
        private val userKeys = authRepository.session.map { s -> s?.let { it.userId ?: it.user.username } }.distinctUntilChanged()

        private val base =
            combine(
                authRepository.session,
                profileRepository.profile,
                settingsRepository.settings,
            ) { session, profile, settings -> Triple(session, gateFor(session, profile), settings) }

        val state: StateFlow<MainUiState> =
            combine(base, flags, extras) { (session, gate, settings), f, x ->
                val (count, countKnown, over) = x
                val resolved = f ?: JourneyFlags.OFF
                val signedIn = session != null
                val hold =
                    gate != AuthGate.LOADING &&
                        StartGate.hold(f != null, resolved, signedIn && gate == AuthGate.READY, countKnown, if (over) StartGate.MAX_WAIT_MS else 0L)
                MainUiState(gate, settings, resolved, resolveStartRoute(resolved, signedIn, count), hold, x.gameVisible, x.communityHidden)
            }.stateIn(viewModelScope, SharingStarted.Eagerly, MainUiState())

        init {
            viewModelScope.launch { refreshFlags() }
            viewModelScope.launch {
                delay(StartGate.MAX_WAIT_MS)
                waitOver.value = true
            }
            // The home rule needs the trip count once per signed-in user, when the journey UI is on.
            viewModelScope.launch {
                userKeys.collectLatest { key ->
                    tripCountKnown.value = false
                    tripCount.value = null
                    if (key == null) return@collectLatest
                    state.first { it.gate == AuthGate.READY && it.flags.journey && it.flags.trips }
                    val result = tripsRepository.list(LocalDate.now().toString())
                    tripCount.value = (result as? AppResult.Success)?.value?.trips?.size
                    tripCountKnown.value = true
                }
            }
            // `hide_game` decides whether celebrations show: hidden until known, reset whenever the user changes.
            viewModelScope.launch {
                combine(userKeys, flags) { key, f -> Triple(key, f?.game == true, f?.accounts == true) to (f?.social == true) }
                    .distinctUntilChanged()
                    .collectLatest { (a, social) -> applyGameVisibility(a.first, a.second, a.third, social) }
            }
            // The server says offline packs are off: drop the packs and queued snapshot uploads (not expenses or journal).
            viewModelScope.launch {
                combine(userKeys, freshFlags.filterNotNull()) { key, f -> key to f.offlinePack }
                    .distinctUntilChanged()
                    .collect { (key, on) -> if (key != null && !on) offlinePackRepository.purgeAll() }
            }
        }

        private suspend fun applyGameVisibility(key: String?, game: Boolean, accounts: Boolean, social: Boolean) {
            gameEvents.setVisible(false)
            gameEvents.setCommunityHidden(false)
            if (key == null) return
            // Without accounts there is no `hide_game` / `hide_community` setting to read. With them, settings() applies both
            // (independent of the game flag: social can be on while the game is off); the game stays hidden when it is off.
            if (accounts && (game || social)) {
                accountRepository.settings()
                if (!game) gameEvents.setVisible(false)
                if (!social) gameEvents.setCommunityHidden(false)
            } else if (game && !accounts) {
                gameEvents.setVisible(true)
            }
        }

        /**
         * Asks the server for the feature flags (launch, every return to the foreground, and every [FLAGS_REFRESH_MS] while
         * the app is visible: see `MainActivity`). A failed read is retried with a short backoff instead of leaving the
         * cached or "everything off" flags in place until the process dies; the previous flags are kept meanwhile.
         */
        suspend fun refreshFlags() {
            // Callers that arrive while a read is running (cold start: ViewModel + activity) share it.
            val running =
                inFlight ?: viewModelScope.async { readFlagsWithRetry() }.also { job ->
                    inFlight = job
                    job.invokeOnCompletion { inFlight = null }
                }
            running.await()
        }

        private var inFlight: Deferred<Unit>? = null

        private suspend fun readFlagsWithRetry() {
            for (attempt in 0 until FLAGS_MAX_ATTEMPTS) {
                val fresh = loadFlags()
                if (fresh != null) {
                    flags.value = fresh
                    return
                }
                // Nothing cached and nothing fresh: let the shell proceed on the classic tabs while we keep trying.
                if (flags.value == null) flags.value = JourneyFlags.OFF
                if (attempt < FLAGS_MAX_ATTEMPTS - 1) delay(FLAGS_RETRY_BASE_MS shl attempt)
            }
        }

        /** `GET /api/config`; null when it could not be read (offline, older backend without it keeps every flag off). */
        @Suppress("TooGenericExceptionCaught")
        private suspend fun loadFlags(): JourneyFlags? =
            try {
                val response = configApi.config()
                if (response.isSuccessful) {
                    JourneyFlags(response.body()).also { flagsCache.write(it) }.also { freshFlags.value = it }
                } else if (response.code() == HTTP_NOT_FOUND) {
                    JourneyFlags.OFF.also { flagsCache.write(it) }.also { freshFlags.value = it }
                } else {
                    null
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                AppLogger.w("MainViewModel", "GET /api/config failed; keeping the cached journey flags", e)
                null
            }

        /** What the shell's consent host shows (first-run prompt, reopened choices, or nothing). */
        val consentPrompt: StateFlow<ConsentPromptState> = consentRepository.prompt

        /** Design-system taps and toggles → `ui_tap` / `ui_toggle`. */
        val uiEventSink: UiEventSink = TelemetryUiBridge(telemetry)

        /** Destination changes → `screen_view` by route template. */
        val screenTracker: ScreenTracker = ScreenTracker(telemetry)

        fun chooseConsent(choice: ConsentChoice) {
            viewModelScope.launch { consentRepository.choose(choice) }
        }

        fun closeConsentChoices() = consentRepository.closeChoices()

        /** `notif_open` (source push) for a tapped, category-tagged notification; the category is one of the closed names. */
        fun reportPushOpen(category: NotificationCategory) {
            telemetry.emit(TelemetryEvents.NOTIF_OPEN, mapOf("category" to category.wire, "source" to "push"))
        }

        /** `perf cold_start` for a launch [io.github.rupakc.travelplanner.telemetry.ColdStartGate] accepted. */
        fun reportColdStart(ms: Long) {
            telemetry.emit(
                TelemetryEvents.PERF,
                mapOf("metric" to "cold_start", "value" to ms.toDouble(), "route" to telemetry.currentRoute()),
            )
        }
    }
