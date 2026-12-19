package io.github.rupakc.travelplanner.feedback

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.rupakc.travelplanner.core.data.repository.FeedbackRepository
import io.github.rupakc.travelplanner.core.model.feedback.FeedbackRequest
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** The in-memory state of the feedback sheet (web `FeedbackWidget`): a star rating, a category, an optional message. */
data class FeedbackUiState(
    val rating: Int = 0,
    val category: String = DEFAULT_CATEGORY,
    val message: String = "",
    val submitting: Boolean = false,
    val done: Boolean = false,
) {
    /** A rating is required before the feedback can be sent. */
    val canSend: Boolean get() = rating > 0 && !submitting

    companion object {
        const val DEFAULT_CATEGORY = "general"

        /** Matches the backend contract (`category`: bug | feature_request | general | praise). */
        val CATEGORIES = listOf("bug", "feature_request", "general", "praise")
        const val MAX_MESSAGE = 500
    }
}

/**
 * The app-wide feedback sheet's ViewModel (web `FeedbackWidget`): collects a rating, category and optional message and
 * posts them to `POST /api/feedback` through [FeedbackRepository]. Feedback is non-critical, so a failed send is
 * swallowed and the sheet still thanks the user.
 */
@HiltViewModel
class FeedbackViewModel
    @Inject
    constructor(
        private val feedback: FeedbackRepository,
    ) : ViewModel() {
        private val _state = MutableStateFlow(FeedbackUiState())
        val state: StateFlow<FeedbackUiState> = _state.asStateFlow()

        fun setRating(rating: Int) = _state.update { it.copy(rating = rating) }

        fun setCategory(category: String) = _state.update { it.copy(category = category) }

        fun setMessage(message: String) = _state.update { it.copy(message = message.take(FeedbackUiState.MAX_MESSAGE)) }

        fun reset() {
            _state.value = FeedbackUiState()
        }

        /** Sends the feedback for [page]; a blank message goes as null (web parity). */
        fun submit(page: String) {
            val current = _state.value
            if (!current.canSend) return
            _state.update { it.copy(submitting = true) }
            viewModelScope.launch {
                feedback.sendFeedback(
                    FeedbackRequest(
                        page = page,
                        rating = current.rating,
                        category = current.category,
                        message = current.message.trim().ifBlank { null },
                    ),
                )
                _state.update { it.copy(submitting = false, done = true) }
            }
        }
    }
