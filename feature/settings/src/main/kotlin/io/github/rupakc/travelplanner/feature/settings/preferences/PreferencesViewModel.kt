package io.github.rupakc.travelplanner.feature.settings.preferences

import androidx.compose.runtime.Immutable
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.rupakc.travelplanner.core.common.AppError
import io.github.rupakc.travelplanner.core.common.AppResult
import io.github.rupakc.travelplanner.core.data.repository.AuthRepository
import io.github.rupakc.travelplanner.core.data.repository.HealthRepository
import io.github.rupakc.travelplanner.core.data.repository.PreferencesRepository
import io.github.rupakc.travelplanner.core.data.repository.SearchRepository
import io.github.rupakc.travelplanner.core.model.auth.AuthErrorCodes
import io.github.rupakc.travelplanner.core.model.auth.EmailResponse
import io.github.rupakc.travelplanner.core.model.json.TravelJson
import io.github.rupakc.travelplanner.core.model.preferences.Preferences
import io.github.rupakc.travelplanner.core.model.reference.Nationality
import javax.inject.Inject
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Outcome line next to "Save Preferences" (web: "Preferences saved!" / "Error: {detail}" / "Save failed"). */
sealed interface SaveStatus {
    data object Saved : SaveStatus

    data class Failed(val error: AppError) : SaveStatus
}

/** Outcome of the separate "Save email" action (web AlertEmailField). */
sealed interface EmailStatus {
    data object Saved : EmailStatus

    /** A link went to [address], which is used once the link is opened. */
    data class Pending(val address: String) : EmailStatus

    data object Invalid : EmailStatus

    /** An account without a password must sign in again first. */
    data object SignInAgain : EmailStatus

    data class Failed(val error: AppError) : EmailStatus
}

/** The password dialog of an email change. */
@Immutable
data class EmailPassword(val input: String = "", val busy: Boolean = false, val incorrect: Boolean = false)

@Immutable
data class PreferencesUiState(
    val loading: Boolean = true,
    /** GET failed: shown with Retry (we never save defaults over the server's values). */
    val loadError: AppError? = null,
    val prefs: Preferences = Preferences(),
    val saving: Boolean = false,
    val saveStatus: SaveStatus? = null,
    val nationalitySuggestions: List<Nationality> = emptyList(),
    val email: String = "",
    val emailSaving: Boolean = false,
    val emailStatus: EmailStatus? = null,
    /** Non-null while the server wants the password for the email change (never saved). */
    val emailPassword: EmailPassword? = null,
    /** `/health.email_alerts_available`. */
    val emailAlertsAvailable: Boolean = false,
    /** Text typed in the permits / visas fields but not yet turned into a tag (committed on Save too). */
    val permitInput: String = "",
    val visaInput: String = "",
)

sealed interface PreferencesEvent {
    data object Retry : PreferencesEvent

    data class SetBudget(val category: String) : PreferencesEvent

    data class NationalityChanged(val text: String) : PreferencesEvent

    data class NationalityPicked(val nationality: Nationality) : PreferencesEvent

    data object DismissSuggestions : PreferencesEvent

    data class ResidenceChanged(val text: String) : PreferencesEvent

    /** Typing in the permits field; a comma commits the text before it (web TagInput). */
    data class PermitInputChanged(val text: String) : PreferencesEvent

    data class VisaInputChanged(val text: String) : PreferencesEvent

    /** Commits [raw] (Enter, the add button or focus leaving the field) and clears the pending text. */
    data class AddPermits(val raw: String) : PreferencesEvent

    data class RemovePermit(val tag: String) : PreferencesEvent

    data class AddVisas(val raw: String) : PreferencesEvent

    data class RemoveVisa(val tag: String) : PreferencesEvent

    data class ChangeCount(val field: TravellerField, val delta: Int) : PreferencesEvent

    data class ToggleAccessibility(val id: String) : PreferencesEvent

    data class ToggleInterest(val id: String) : PreferencesEvent

    data object Save : PreferencesEvent

    data class EmailChanged(val text: String) : PreferencesEvent

    data object SaveEmail : PreferencesEvent

    data class EmailPasswordChanged(val text: String) : PreferencesEvent

    data object ConfirmEmailPassword : PreferencesEvent

    data object DismissEmailPassword : PreferencesEvent
}

/** Settings → Travel preferences: the web PreferencesPage (`GET/PUT /api/preferences`, `PUT /api/auth/email`). */
@HiltViewModel
class PreferencesViewModel
    @Inject
    constructor(
        private val savedStateHandle: SavedStateHandle,
        private val preferencesRepository: PreferencesRepository,
        private val searchRepository: SearchRepository,
        private val authRepository: AuthRepository,
        private val healthRepository: HealthRepository,
    ) : ViewModel() {
        private val mutableState = MutableStateFlow(PreferencesUiState())
        val state: StateFlow<PreferencesUiState> = mutableState.asStateFlow()

        private var nationalityJob: Job? = null
        private var savedMessageJob: Job? = null

        init {
            val draft = savedStateHandle.get<String>(KEY_DRAFT)?.let { runCatching { TravelJson.decodeFromString(Preferences.serializer(), it) }.getOrNull() }
            if (draft != null) mutableState.update { it.copy(loading = false, prefs = draft) } else load()
            viewModelScope.launch {
                val email = authRepository.session.first()?.user?.email.orEmpty()
                mutableState.update { it.copy(email = savedStateHandle.get<String>(KEY_EMAIL) ?: email) }
            }
            viewModelScope.launch {
                val health = healthRepository.capabilities.value ?: (healthRepository.refresh() as? AppResult.Success)?.value
                mutableState.update { it.copy(emailAlertsAvailable = health?.emailAlertsAvailable == true) }
            }
        }

        fun onEvent(event: PreferencesEvent) {
            when (event) {
                PreferencesEvent.Retry -> {
                    load()
                }

                is PreferencesEvent.SetBudget -> {
                    edit { it.copy(budgetCategory = event.category) }
                }

                is PreferencesEvent.NationalityChanged -> {
                    edit { it.copy(nationality = event.text) }
                    searchNationalities(event.text)
                }

                is PreferencesEvent.NationalityPicked -> {
                    nationalityJob?.cancel()
                    edit { it.copy(nationality = event.nationality.nationality.orEmpty()) }
                    mutableState.update { it.copy(nationalitySuggestions = emptyList()) }
                }

                PreferencesEvent.DismissSuggestions -> {
                    mutableState.update { it.copy(nationalitySuggestions = emptyList()) }
                }

                is PreferencesEvent.ResidenceChanged -> {
                    edit { it.copy(currentResidence = event.text) }
                }

                is PreferencesEvent.PermitInputChanged, is PreferencesEvent.VisaInputChanged, is PreferencesEvent.AddPermits,
                is PreferencesEvent.RemovePermit, is PreferencesEvent.AddVisas, is PreferencesEvent.RemoveVisa,
                -> {
                    onTagEvent(event)
                }

                is PreferencesEvent.ChangeCount -> {
                    edit { PreferencesRules.change(it, event.field, event.delta) }
                }

                is PreferencesEvent.ToggleAccessibility -> {
                    edit { it.copy(accessibilityNeeds = PreferencesRules.toggle(it.accessibilityNeeds, event.id)) }
                }

                is PreferencesEvent.ToggleInterest -> {
                    edit { it.copy(interests = PreferencesRules.toggle(it.interests, event.id)) }
                }

                PreferencesEvent.Save -> {
                    save()
                }

                is PreferencesEvent.EmailChanged -> {
                    savedStateHandle[KEY_EMAIL] = event.text
                    mutableState.update { it.copy(email = event.text, emailStatus = null) }
                }

                PreferencesEvent.SaveEmail -> {
                    saveEmail()
                }

                is PreferencesEvent.EmailPasswordChanged -> {
                    mutableState.update { it.copy(emailPassword = it.emailPassword?.copy(input = event.text, incorrect = false)) }
                }

                PreferencesEvent.ConfirmEmailPassword -> {
                    confirmEmailPassword()
                }

                PreferencesEvent.DismissEmailPassword -> {
                    mutableState.update { it.copy(emailPassword = null) }
                }
            }
        }

        /** Permits / visas tag inputs (web TagInput). */
        private fun onTagEvent(event: PreferencesEvent) {
            when (event) {
                is PreferencesEvent.PermitInputChanged -> {
                    if (event.text.contains(',')) commitPermits(event.text) else mutableState.update { it.copy(permitInput = event.text) }
                }

                is PreferencesEvent.VisaInputChanged -> {
                    if (event.text.contains(',')) commitVisas(event.text) else mutableState.update { it.copy(visaInput = event.text) }
                }

                is PreferencesEvent.AddPermits -> {
                    commitPermits(event.raw)
                }

                is PreferencesEvent.RemovePermit -> {
                    edit { it.copy(residencePermits = it.residencePermits - event.tag) }
                }

                is PreferencesEvent.AddVisas -> {
                    commitVisas(event.raw)
                }

                is PreferencesEvent.RemoveVisa -> {
                    edit { it.copy(existingVisas = it.existingVisas - event.tag) }
                }

                else -> {
                    Unit
                }
            }
        }

        private fun edit(transform: (Preferences) -> Preferences) {
            mutableState.update { it.copy(prefs = transform(it.prefs), saveStatus = null) }
            savedStateHandle[KEY_DRAFT] = TravelJson.encodeToString(Preferences.serializer(), mutableState.value.prefs)
        }

        private fun load() {
            mutableState.update { it.copy(loading = true, loadError = null) }
            viewModelScope.launch {
                when (val result = preferencesRepository.get()) {
                    is AppResult.Success -> mutableState.update { it.copy(loading = false, prefs = result.value) }
                    is AppResult.Failure -> mutableState.update { it.copy(loading = false, loadError = result.error) }
                }
            }
        }

        private fun searchNationalities(query: String) {
            nationalityJob?.cancel()
            if (query.isBlank()) {
                mutableState.update { it.copy(nationalitySuggestions = emptyList()) }
                return
            }
            nationalityJob =
                viewModelScope.launch {
                    delay(NATIONALITY_DEBOUNCE_MILLIS)
                    val found = (searchRepository.nationalities(query.trim(), NATIONALITY_LIMIT) as? AppResult.Success)?.value.orEmpty()
                    mutableState.update { it.copy(nationalitySuggestions = found.filter { n -> !n.nationality.isNullOrBlank() }) }
                }
        }

        private fun commitPermits(raw: String) {
            mutableState.update { it.copy(permitInput = "") }
            if (raw.isNotBlank()) edit { it.copy(residencePermits = PreferencesRules.addTags(it.residencePermits, raw)) }
        }

        private fun commitVisas(raw: String) {
            mutableState.update { it.copy(visaInput = "") }
            if (raw.isNotBlank()) edit { it.copy(existingVisas = PreferencesRules.addTags(it.existingVisas, raw)) }
        }

        private fun save() {
            if (mutableState.value.saving) return
            // Web TagInput adds pending text on blur; Save must never drop what the user typed.
            commitPermits(mutableState.value.permitInput)
            commitVisas(mutableState.value.visaInput)
            mutableState.update { it.copy(saving = true, saveStatus = null) }
            viewModelScope.launch {
                when (val result = preferencesRepository.save(PreferencesRules.forSave(mutableState.value.prefs))) {
                    is AppResult.Success -> {
                        savedStateHandle.remove<String>(KEY_DRAFT)
                        mutableState.update { it.copy(saving = false, prefs = result.value, saveStatus = SaveStatus.Saved) }
                        savedMessageJob?.cancel()
                        savedMessageJob =
                            launch {
                                delay(SAVED_MESSAGE_MILLIS)
                                mutableState.update { s -> if (s.saveStatus == SaveStatus.Saved) s.copy(saveStatus = null) else s }
                            }
                    }

                    is AppResult.Failure -> {
                        mutableState.update { it.copy(saving = false, saveStatus = SaveStatus.Failed(result.error)) }
                    }
                }
            }
        }

        private fun confirmEmailPassword() {
            val dialog = mutableState.value.emailPassword
            if (dialog != null && !dialog.busy && dialog.input.isNotEmpty()) saveEmail(dialog.input)
        }

        private fun saveEmail(password: String? = null) {
            val email = mutableState.value.email.trim()
            if (email.isNotEmpty() && !PreferencesRules.isEmail(email)) {
                mutableState.update { it.copy(emailStatus = EmailStatus.Invalid) }
                return
            }
            mutableState.update { it.copy(emailSaving = true, emailStatus = null, emailPassword = it.emailPassword?.copy(busy = true)) }
            viewModelScope.launch {
                when (val result = authRepository.updateEmail(email, password)) {
                    is AppResult.Success -> onEmailSaved(result.value)
                    is AppResult.Failure -> onEmailRefused(result.error, password != null)
                }
            }
        }

        private fun onEmailSaved(saved: EmailResponse) {
            savedStateHandle.remove<String>(KEY_EMAIL)
            val shown = saved.pendingEmail ?: saved.email.orEmpty()
            val status = if (saved.verificationSent) EmailStatus.Pending(shown) else EmailStatus.Saved
            mutableState.update { it.copy(emailSaving = false, email = shown, emailStatus = status, emailPassword = null) }
        }

        private fun onEmailRefused(error: AppError, withPassword: Boolean) {
            val code = (error as? AppError.Forbidden)?.code
            mutableState.update {
                when {
                    code == AuthErrorCodes.REAUTH_REQUIRED -> {
                        it.copy(emailSaving = false, emailPassword = EmailPassword())
                    }

                    code == AuthErrorCodes.PASSWORD_INCORRECT && withPassword -> {
                        it.copy(emailSaving = false, emailPassword = EmailPassword(incorrect = true))
                    }

                    code == AuthErrorCodes.FRESH_LOGIN_REQUIRED -> {
                        it.copy(emailSaving = false, emailStatus = EmailStatus.SignInAgain, emailPassword = null)
                    }

                    else -> {
                        it.copy(emailSaving = false, emailStatus = EmailStatus.Failed(error), emailPassword = null)
                    }
                }
            }
        }

        private companion object {
            const val KEY_DRAFT = "preferences_draft"
            const val KEY_EMAIL = "preferences_email"
            const val NATIONALITY_DEBOUNCE_MILLIS = 200L
            const val NATIONALITY_LIMIT = 10
            const val SAVED_MESSAGE_MILLIS = 3_000L
        }
    }
