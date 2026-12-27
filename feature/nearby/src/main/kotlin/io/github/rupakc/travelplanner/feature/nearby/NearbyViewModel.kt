package io.github.rupakc.travelplanner.feature.nearby

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.rupakc.travelplanner.core.common.AppClock
import io.github.rupakc.travelplanner.core.common.AppResult
import io.github.rupakc.travelplanner.core.data.repository.JournalRepository
import io.github.rupakc.travelplanner.core.data.repository.NearbyRepository
import io.github.rupakc.travelplanner.core.data.repository.SettingsRepository
import io.github.rupakc.travelplanner.core.data.repository.TripsRepository
import io.github.rupakc.travelplanner.core.data.telemetry.Telemetry
import io.github.rupakc.travelplanner.core.domain.journey.PlaceKey
import io.github.rupakc.travelplanner.core.domain.live.LiveErrorCodes
import io.github.rupakc.travelplanner.core.domain.live.LiveFailure
import io.github.rupakc.travelplanner.core.domain.live.safeWebUri
import io.github.rupakc.travelplanner.core.domain.live.toLiveError
import io.github.rupakc.travelplanner.core.domain.telemetry.TelemetryEvents
import io.github.rupakc.travelplanner.core.model.grounding.GroundingSource
import io.github.rupakc.travelplanner.core.model.nearby.NearbyPlace
import io.github.rupakc.travelplanner.core.model.nearby.NearbyRequest
import java.util.Locale
import javax.inject.Inject
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Where the Near me screen is. */
sealed interface NearbyPhase {
    /** Explain why, then ask (coarse; precise optional). */
    data object NeedsPermission : NearbyPhase

    data object Denied : NearbyPhase

    data object Locating : NearbyPhase

    /** Asking the server (a grounded answer takes several seconds). */
    data object Loading : NearbyPhase

    data object Loaded : NearbyPhase

    data object LocationOff : NearbyPhase

    data object NoFix : NearbyPhase

    /** 404 `no_place`: [message] is the backend's own words. */
    data class NoPlace(val message: String?) : NearbyPhase

    /** Any other failure; [message] is the backend `detail` (429, 503, 502) or null → copy for [failure]. */
    data class Failed(val message: String?, val failure: LiveFailure = LiveFailure.OTHER) : NearbyPhase
}

/**
 * Near me state. The answer lives only here (ViewModel memory): it is never written to Room, DataStore
 * or a repository cache (Google Maps grounding terms), so leaving the screen forgets it.
 */
@Immutable
data class NearbyUiState(
    val phase: NearbyPhase = NearbyPhase.Locating,
    val place: NearbyPlace? = null,
    val sections: List<NearbySectionUi> = emptyList(),
    /** "Google Maps", shown as sent. */
    val attribution: String? = null,
    val sources: List<GroundingSource> = emptyList(),
    /** The two result switches (both off = most popular & trending). Toggling re-runs the search. */
    val personalize: Boolean = false,
    val serendipity: Boolean = false,
    /** Trips an "I'm here" can go on (empty = the action is hidden). */
    val hereTrips: List<HereTrip> = emptyList(),
    /** Card key waiting for the user to pick a trip. */
    val pickingFor: String? = null,
    /** Card keys already recorded as visited. */
    val markedKeys: Set<String> = emptySet(),
    /** Last "I'm here" attempt failed (shown once as a message). */
    val hereFailed: Boolean = false,
) {
    val isEmpty: Boolean get() = sections.all { it.cards.isEmpty() }
}

sealed interface NearbyEvent {
    /** The system permission dialog answered. */
    data class PermissionResult(val granted: Boolean) : NearbyEvent

    data object Refresh : NearbyEvent

    /** Flip "Personalize"; re-runs the search for the same spot with the new flags. */
    data object TogglePersonalize : NearbyEvent

    /** Flip "Serendipity"; re-runs the search for the same spot with the new flags. */
    data object ToggleSerendipity : NearbyEvent

    /** "I'm here" on the card with this key. */
    data class ImHere(val cardKey: String) : NearbyEvent

    data class PickTrip(val tripId: Long) : NearbyEvent

    data object DismissPicker : NearbyEvent

    data object HereMessageShown : NearbyEvent
}

/**
 * Near me v2: current location → `POST /api/nearby` with `sections: true` → places to see, eat,
 * shop and stay (Google Maps grounding). Nothing is cached; Refresh asks again.
 */
@HiltViewModel
class NearbyViewModel
    @Inject
    constructor(
        private val location: LocationClient,
        private val nearby: NearbyRepository,
        private val settings: SettingsRepository,
        private val trips: TripsRepository,
        private val journal: JournalRepository,
        private val telemetry: Telemetry,
        private val clock: AppClock,
    ) : ViewModel() {
        private var tripList: List<io.github.rupakc.travelplanner.core.model.trips.Trip> = emptyList()
        private var lastFix: LocationFix.Found? = null
        private val mutable = MutableStateFlow(NearbyUiState(phase = if (location.hasPermission()) NearbyPhase.Locating else NearbyPhase.NeedsPermission))
        val state: StateFlow<NearbyUiState> = mutable.asStateFlow()
        private var job: Job? = null

        init {
            if (location.hasPermission()) load()
        }

        fun onEvent(event: NearbyEvent) {
            when (event) {
                is NearbyEvent.PermissionResult -> {
                    if (event.granted) load() else mutable.update { it.copy(phase = NearbyPhase.Denied) }
                }

                NearbyEvent.Refresh -> {
                    if (location.hasPermission()) load() else mutable.update { it.copy(phase = NearbyPhase.NeedsPermission) }
                }

                NearbyEvent.TogglePersonalize -> {
                    mutable.update { it.copy(personalize = !it.personalize) }
                    reload()
                }

                NearbyEvent.ToggleSerendipity -> {
                    mutable.update { it.copy(serendipity = !it.serendipity) }
                    reload()
                }

                is NearbyEvent.ImHere -> {
                    imHere(event.cardKey)
                }

                is NearbyEvent.PickTrip -> {
                    mutable.value.pickingFor?.let { key -> record(key, event.tripId) }
                }

                NearbyEvent.DismissPicker -> {
                    mutable.update { it.copy(pickingFor = null) }
                }

                NearbyEvent.HereMessageShown -> {
                    mutable.update { it.copy(hereFailed = false) }
                }
            }
        }

        private fun cardOf(key: String): NearbyCard? = mutable.value.sections.flatMap { it.cards }.firstOrNull { it.key == key }

        private fun imHere(key: String) {
            val card = cardOf(key) ?: return
            if (!ImHere.available(card, mutable.value.hereTrips) || key in mutable.value.markedKeys) return
            val auto = ImHere.autoTrip(tripList)
            if (auto != null) record(key, auto.id) else mutable.update { it.copy(pickingFor = key) }
        }

        private fun record(key: String, tripId: Long) {
            val card = cardOf(key) ?: return
            mutable.update { it.copy(pickingFor = null) }
            viewModelScope.launch {
                val request = ImHere.request(card, clock.today().toString(), lastFix?.lat, lastFix?.lng)
                when (journal.putPlace(tripId, PlaceKey.of(ImHere.KIND, request.name), request)) {
                    is AppResult.Success -> {
                        telemetry.emit(TelemetryEvents.PLACE_ACTION, mapOf("action" to "visited", "kind" to ImHere.KIND))
                        mutable.update { it.copy(markedKeys = it.markedKeys + key) }
                    }

                    is AppResult.Failure -> {
                        mutable.update { it.copy(hereFailed = true) }
                    }
                }
            }
        }

        /** Best effort: a failure (old backend, offline, signed out) just leaves the action hidden. */
        private suspend fun loadTrips() {
            val list = (trips.list(clock.today().toString()) as? AppResult.Success)?.value?.trips.orEmpty()
            tripList = list
            val choices = ImHere.pickable(list)
            mutable.update { it.copy(hereTrips = choices) }
        }

        /** A fresh search: get a location fix, then ask the server with the current switch flags. */
        private fun load() {
            job?.cancel()
            job =
                viewModelScope.launch {
                    mutable.update { it.copy(phase = NearbyPhase.Locating) }
                    val fix =
                        when (val f = location.current()) {
                            is LocationFix.Found -> f
                            LocationFix.NoPermission -> return@launch mutable.update { it.copy(phase = NearbyPhase.NeedsPermission) }
                            LocationFix.Off -> return@launch mutable.update { it.copy(phase = NearbyPhase.LocationOff) }
                            LocationFix.Unavailable -> return@launch mutable.update { it.copy(phase = NearbyPhase.NoFix) }
                        }
                    lastFix = fix
                    // Remembered as a ~5 km cell to gate the background invitation, only while it is turned on.
                    if (settings.settings.first().nearbyNotifications) nearby.rememberLocation(fix.lat, fix.lng)
                    fetch(fix)
                }
        }

        /**
         * Re-run the search for the same spot when a switch flips: no new location prompt. Falls back
         * to a full [load] if there is no remembered fix yet (e.g. a toggle before the first answer).
         */
        private fun reload() {
            val fix = lastFix ?: return load()
            job?.cancel()
            job = viewModelScope.launch { fetch(fix) }
        }

        /** Ask `/api/nearby` for [fix] with the current switches, then render (or show the failure). */
        private suspend fun fetch(fix: LocationFix.Found) {
            val personalize = mutable.value.personalize
            val serendipity = mutable.value.serendipity
            mutable.update { it.copy(phase = NearbyPhase.Loading) }
            when (
                val result =
                    nearby.nearby(
                        fix.lat,
                        fix.lng,
                        NearbyRequest.DEFAULT_LIMIT,
                        Locale.getDefault().language.ifBlank { null },
                        personalize = personalize,
                        serendipity = serendipity,
                    )
            ) {
                is AppResult.Success -> {
                    val r = result.value
                    mutable.update {
                        NearbyUiState(
                            phase = NearbyPhase.Loaded,
                            place = r.place,
                            sections = sectionsOf(r),
                            attribution = r.attribution?.takeIf(String::isNotBlank),
                            sources = r.sources.filter { s -> safeWebUri(s.uri) != null },
                            personalize = personalize,
                            serendipity = serendipity,
                        )
                    }
                    loadTrips()
                }

                is AppResult.Failure -> {
                    val e = result.error.toLiveError()
                    val phase =
                        if (e.failure == LiveFailure.NOT_FOUND && e.code == LiveErrorCodes.NO_PLACE) {
                            NearbyPhase.NoPlace(e.message)
                        } else {
                            NearbyPhase.Failed(e.message, e.failure)
                        }
                    // A failed refresh drops the old answer too: nothing stale is shown as current, but keep the switches.
                    mutable.update { NearbyUiState(phase = phase, personalize = personalize, serendipity = serendipity) }
                }
            }
        }
    }
