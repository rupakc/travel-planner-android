package io.github.rupakc.travelplanner.feature.search.booking

import android.net.Uri
import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.rupakc.travelplanner.core.common.AppError
import io.github.rupakc.travelplanner.core.common.AppResult
import io.github.rupakc.travelplanner.core.data.repository.ImportRepository
import io.github.rupakc.travelplanner.core.domain.search.BookingTrip
import io.github.rupakc.travelplanner.core.domain.search.ImportAction
import io.github.rupakc.travelplanner.core.domain.search.ImportErrorView
import io.github.rupakc.travelplanner.core.domain.search.ImportInput
import io.github.rupakc.travelplanner.core.domain.search.ImportLimits
import io.github.rupakc.travelplanner.core.domain.search.detectImportInput
import io.github.rupakc.travelplanner.core.domain.search.importErrorView
import io.github.rupakc.travelplanner.core.domain.search.tripFromBooking
import io.github.rupakc.travelplanner.core.model.importlink.BookingPreview
import io.github.rupakc.travelplanner.core.model.importlink.ImportRequest
import io.github.rupakc.travelplanner.feature.search.importlink.PreparedShot
import io.github.rupakc.travelplanner.feature.search.importlink.ScreenshotReader
import io.github.rupakc.travelplanner.feature.search.importlink.ShotProblem
import io.github.rupakc.travelplanner.feature.search.importlink.ShotProblemException
import javax.inject.Inject
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/** Search "From a booking" (web `ImportPanel` with the booking extractor + `BookingReview`). */
@Immutable
data class BookingUiState(
    /** The Search tab's "A booking" source is selected (the other is "A travel post"). */
    val active: Boolean = false,
    val text: String = "",
    val shots: List<PreparedShot> = emptyList(),
    val shotProblems: List<ShotProblem> = emptyList(),
    /** Set when more than 4 screenshots were picked: how many were kept. */
    val keptShots: Int? = null,
    val busy: Boolean = false,
    val elapsedSeconds: Int = 0,
    val error: ImportErrorView? = null,
    val preview: BookingPreview? = null,
) {
    val input: ImportInput get() = detectImportInput(text)
    val tooLong: Boolean get() = shots.isEmpty() && text.length > ImportLimits.MAX_TEXT
    val canSubmit: Boolean get() = !busy && !tooLong && (shots.isNotEmpty() || input !is ImportInput.Empty)

    /** The trip "Plan a trip around this" would prefill (null before a preview). */
    val trip: BookingTrip? get() = preview?.let(::tripFromBooking)
}

sealed interface BookingEvent {
    data class Activate(val active: Boolean) : BookingEvent

    data class TextChanged(val text: String) : BookingEvent

    data class AddShots(val uris: List<Uri>) : BookingEvent

    data class RemoveShot(val id: Long) : BookingEvent

    data object Submit : BookingEvent

    data object Cancel : BookingEvent

    data class RunAction(val action: ImportAction) : BookingEvent

    data object StartOver : BookingEvent

    data object PlanTrip : BookingEvent
}

sealed interface BookingEffect {
    /** The error card's "Drop a screenshot": open the Photo Picker. */
    data object PickImages : BookingEffect

    /** Prefill the known-destination form with [trip] (web `handleBookingPlanTrip`). */
    data class PlanTrip(val trip: BookingTrip) : BookingEffect
}

/** `POST /api/import/booking` from a link, pasted text or 1-4 screenshots; the review offers "Plan a trip around this". */
@HiltViewModel
class BookingViewModel
    @Inject
    constructor(
        private val importRepository: ImportRepository,
        private val screenshotReader: ScreenshotReader,
    ) : ViewModel() {
        private val _state = MutableStateFlow(BookingUiState())
        val state: StateFlow<BookingUiState> = _state.asStateFlow()
        private val effects = Channel<BookingEffect>(Channel.BUFFERED)
        val effect: Flow<BookingEffect> = effects.receiveAsFlow()

        private var job: Job? = null
        private var failedWithLink = false
        private var shotSeq = 0L

        fun onEvent(event: BookingEvent) {
            when (event) {
                is BookingEvent.Activate -> _state.update { it.copy(active = event.active) }
                is BookingEvent.TextChanged -> _state.update { it.copy(text = event.text, error = null) }
                is BookingEvent.AddShots -> addShots(event.uris)
                is BookingEvent.RemoveShot -> _state.update { s -> s.copy(shots = s.shots.filterNot { it.id == event.id }) }
                BookingEvent.Submit -> submit()
                BookingEvent.Cancel -> cancel()
                is BookingEvent.RunAction -> runAction(event.action)
                BookingEvent.StartOver -> _state.update { it.copy(preview = null, error = null) }
                BookingEvent.PlanTrip -> planTrip()
            }
        }

        private fun addShots(uris: List<Uri>) {
            if (uris.isEmpty()) return
            viewModelScope.launch {
                val room = (ImportLimits.MAX_IMAGES - _state.value.shots.size).coerceAtLeast(0)
                val problems = mutableListOf<ShotProblem>()
                val added = mutableListOf<PreparedShot>()
                uris.take(room).forEach { uri ->
                    screenshotReader.read(uri, ++shotSeq)
                        .onSuccess { added += it }
                        .onFailure { e -> problems += (e as? ShotProblemException)?.problem ?: ShotProblem.Unreadable(uri.lastPathSegment.orEmpty()) }
                }
                _state.update { s ->
                    s.copy(
                        shots = (s.shots + added).take(ImportLimits.MAX_IMAGES),
                        shotProblems = problems,
                        keptShots = room.takeIf { uris.size > it },
                        error = if (added.isNotEmpty()) null else s.error,
                    )
                }
            }
        }

        private fun submit() {
            val s = _state.value
            if (!s.canSubmit) return
            val input = s.input
            val request =
                when {
                    s.shots.isNotEmpty() -> ImportRequest(images = s.shots.map { it.image })
                    input is ImportInput.Url -> ImportRequest(url = input.url)
                    else -> ImportRequest(text = s.text.trim())
                }
            failedWithLink = s.shots.isEmpty() && input is ImportInput.Url
            job?.cancel()
            _state.update { it.copy(error = null, busy = true, elapsedSeconds = 0) }
            val ticker = viewModelScope.launch { tick() }
            job =
                viewModelScope.launch {
                    val result = importRepository.extractBooking(request)
                    ticker.cancel()
                    when (result) {
                        is AppResult.Success -> _state.update { it.copy(busy = false, preview = result.value) }
                        is AppResult.Failure -> _state.update { it.copy(busy = false, error = bookingErrorView(result.error)) }
                    }
                }
            job?.invokeOnCompletion { ticker.cancel() }
        }

        private suspend fun tick() {
            var seconds = 0
            while (viewModelScope.isActive) {
                delay(MS_PER_SECOND)
                seconds++
                _state.update { it.copy(elapsedSeconds = seconds) }
            }
        }

        private fun cancel() {
            job?.cancel()
            job = null
            _state.update { it.copy(busy = false) }
        }

        private fun runAction(action: ImportAction) {
            _state.update { it.copy(error = null) }
            when (action) {
                // A failed link makes room for its text; pasted text is kept to trim.
                ImportAction.TEXT -> _state.update { s -> s.copy(text = if (failedWithLink) "" else s.text, shots = emptyList()) }

                ImportAction.IMAGES -> effects.trySend(BookingEffect.PickImages)

                ImportAction.RETRY -> submit()
            }
        }

        private fun planTrip() {
            val trip = _state.value.trip ?: return
            if (trip.canPlan) effects.trySend(BookingEffect.PlanTrip(trip))
        }

        private companion object {
            const val MS_PER_SECOND = 1000L
        }
    }

/** The shared import error mapping; an unreadable booking also offers the text and screenshot routes. */
internal fun bookingErrorView(error: AppError): ImportErrorView =
    importErrorView(error).let { view ->
        if (view.code == "no_bookings") view.copy(actions = listOf(ImportAction.TEXT, ImportAction.IMAGES)) else view
    }
