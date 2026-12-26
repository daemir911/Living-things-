package com.invi.app.ui

import android.accounts.AccountManager
import android.app.Activity
import android.app.PendingIntent
import android.content.Intent
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.invi.app.core.AppContainer
import com.invi.app.data.calendar.CalendarInfo
import com.invi.app.data.calendar.CalendarResult
import com.invi.app.data.calendar.GoogleAuthOutcome
import com.invi.app.data.calendar.UpcomingCalendarEvent
import com.invi.app.data.local.ScannedInvitationEntity
import com.invi.app.data.local.ThemeMode
import com.invi.app.data.local.UserPreferences
import com.invi.app.data.parser.ParsedInvitation
import com.invi.app.data.repository.SaveToCalendarOutcome
import com.invi.app.data.repository.ScanPipelineEvent
import com.invi.app.data.repository.ScanStage
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class ScanUiState(
    val isScanning: Boolean = false,
    val imageUri: Uri? = null,
    val currentStage: ScanStage = ScanStage.LOADING_IMAGE,
    val completedStages: Set<ScanStage> = emptySet(),
    val errorMessage: String? = null,
    val failedStage: ScanStage? = null,
    val duplicateWarning: String? = null,
    val completedScanId: Long? = null,
    val queuedCount: Int = 0
)

data class CalendarUiState(
    val isAuthorized: Boolean = false,
    val isAuthorizing: Boolean = false,
    val accountEmail: String? = null,
    val authError: String? = null,
    val pendingConsentIntent: PendingIntent? = null,
    val isLoadingEvents: Boolean = false,
    val upcomingEvents: List<UpcomingCalendarEvent> = emptyList(),
    val eventsError: String? = null,
    val calendars: List<CalendarInfo> = emptyList(),
    val isLoadingCalendars: Boolean = false,
    val appSigningSha1: String = ""
)

data class SaveState(
    val isSaving: Boolean = false,
    val errorMessage: String? = null,
    val duplicateEventId: String? = null,
    val duplicateEventSummary: String? = null,
    val duplicateEventHtmlLink: String? = null
)

sealed class UiEvent {
    data object NavigateToScanning : UiEvent()
    data class NavigateToReview(val scanId: Long, val duplicateWarning: String? = null) : UiEvent()
    data class NavigateToDetails(val scanId: Long) : UiEvent()
    data class ShowMessage(val message: String) : UiEvent()
    data class LaunchAuthConsent(val pendingIntent: PendingIntent) : UiEvent()
    data class LaunchAccountPicker(val intent: Intent) : UiEvent()
    data class LaunchFallbackConsent(val intent: Intent) : UiEvent()
}

class InviViewModel(
    private val container: AppContainer
) : ViewModel() {

    val preferences: StateFlow<UserPreferences> = container.preferences.preferences
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), UserPreferences())

    val allScans: StateFlow<List<ScannedInvitationEntity>> = container.repository.observeAllScans()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val recentScans: StateFlow<List<ScannedInvitationEntity>> = container.repository.observeRecentScans(8)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _scanState = MutableStateFlow(ScanUiState())
    val scanState: StateFlow<ScanUiState> = _scanState.asStateFlow()

    private val _calendarState = MutableStateFlow(CalendarUiState())
    val calendarState: StateFlow<CalendarUiState> = _calendarState.asStateFlow()

    private val _saveState = MutableStateFlow(SaveState())
    val saveState: StateFlow<SaveState> = _saveState.asStateFlow()

    private val _events = MutableSharedFlow<UiEvent>(extraBufferCapacity = 8)
    val events = _events.asSharedFlow()

    private val pendingShareQueue = ArrayDeque<Uri>()

    // Track whether the user initiated auth specifically to save an invitation
    private var pendingSaveAfterAuth: (() -> Unit)? = null

    init {
        val sha1 = container.authManager.getAppSigningSha1()
        _calendarState.update { it.copy(appSigningSha1 = sha1) }
        viewModelScope.launch {
            val prefs = container.preferences.preferences.first()
            if (!prefs.connectedAccountEmail.isNullOrBlank()) {
                _calendarState.update { it.copy(accountEmail = prefs.connectedAccountEmail) }
            }
        }
    }

    // -------------------------------------------------------------------------
    // Image intake & OCR pipeline
    // -------------------------------------------------------------------------

    fun onSharedImagesReceived(uris: List<Uri>) {
        if (uris.isEmpty()) return
        val first = uris.first()
        if (uris.size > 1) {
            pendingShareQueue.addAll(uris.drop(1))
        }
        startScan(first)
    }

    fun startScan(uri: Uri) {
        viewModelScope.launch {
            val defaultReminder = preferences.value.defaultReminderMinutes
            _scanState.value = ScanUiState(
                isScanning = true,
                imageUri = uri,
                currentStage = ScanStage.LOADING_IMAGE,
                completedStages = emptySet(),
                errorMessage = null,
                failedStage = null,
                duplicateWarning = null,
                completedScanId = null,
                queuedCount = pendingShareQueue.size
            )
            _events.emit(UiEvent.NavigateToScanning)

            container.scanPipeline.processImage(uri, defaultReminder).collect { event ->
                when (event) {
                    is ScanPipelineEvent.InProgress -> {
                        val all = ScanStage.entries
                        val idx = all.indexOf(event.stage)
                        val done = if (idx > 0) all.take(idx).toSet() else emptySet()
                        _scanState.update {
                            it.copy(
                                isScanning = true,
                                currentStage = event.stage,
                                completedStages = done
                            )
                        }
                    }
                    is ScanPipelineEvent.Completed -> {
                        _scanState.update {
                            it.copy(
                                isScanning = false,
                                completedStages = ScanStage.entries.toSet(),
                                completedScanId = event.entityId,
                                duplicateWarning = event.duplicateWarning
                            )
                        }
                        _events.emit(UiEvent.NavigateToReview(event.entityId, event.duplicateWarning))
                    }
                    is ScanPipelineEvent.Failed -> {
                        _scanState.update {
                            it.copy(
                                isScanning = false,
                                failedStage = event.stage,
                                errorMessage = event.message
                            )
                        }
                    }
                }
            }
        }
    }

    fun retryLastScan() {
        val uri = _scanState.value.imageUri ?: return
        startScan(uri)
    }

    fun hasNextQueuedShare(): Boolean = pendingShareQueue.isNotEmpty()

    fun processNextQueuedShare() {
        val next = pendingShareQueue.removeFirstOrNull() ?: return
        startScan(next)
    }

    fun clearDuplicateWarning() {
        _scanState.update { it.copy(duplicateWarning = null) }
    }

    // -------------------------------------------------------------------------
    // Local Room CRUD
    // -------------------------------------------------------------------------

    fun observeScan(id: Long) = container.repository.observeScanById(id)

    fun saveDraftEdits(entity: ScannedInvitationEntity, edited: ParsedInvitation) {
        viewModelScope.launch {
            container.repository.updateInvitationDraft(entity, edited)
            _events.emit(UiEvent.ShowMessage("Changes saved."))
        }
    }

    fun deleteScan(id: Long) {
        viewModelScope.launch {
            container.repository.deleteScan(id)
            _events.emit(UiEvent.ShowMessage("Removed from history."))
        }
    }

    fun clearHistory() {
        viewModelScope.launch {
            container.repository.clearHistory()
            _events.emit(UiEvent.ShowMessage("Scan history cleared."))
        }
    }

    // -------------------------------------------------------------------------
    // Google Identity Services OAuth & Calendar sync
    // -------------------------------------------------------------------------

    fun connectGoogleAccount(activity: Activity? = null, onAuthorized: (() -> Unit)? = null) {
        pendingSaveAfterAuth = onAuthorized
        viewModelScope.launch {
            _calendarState.update { it.copy(isAuthorizing = true, authError = null) }
            handleAuthOutcome(container.authManager.authorize(activity))
        }
    }

    fun startAlternateGoogleSignIn(onAuthorized: (() -> Unit)? = null) {
        if (onAuthorized != null) pendingSaveAfterAuth = onAuthorized
        viewModelScope.launch {
            _calendarState.update { it.copy(authError = null) }
            _events.emit(UiEvent.LaunchAccountPicker(container.authManager.createAccountPickerIntent()))
        }
    }

    fun onFallbackAccountPicked(resultCode: Int, data: Intent?) {
        if (resultCode != Activity.RESULT_OK || data == null) {
            _calendarState.update {
                it.copy(isAuthorizing = false, authError = "Account selection was cancelled.")
            }
            return
        }
        val email = data.getStringExtra(AccountManager.KEY_ACCOUNT_NAME)
        if (email.isNullOrBlank()) {
            _calendarState.update {
                it.copy(isAuthorizing = false, authError = "Could not read selected Google account email.")
            }
            return
        }
        viewModelScope.launch {
            _calendarState.update { it.copy(isAuthorizing = true, authError = null) }
            handleAuthOutcome(container.authManager.authorizeWithPickedAccount(email))
        }
    }

    fun onFallbackConsentResult(resultCode: Int) {
        if (resultCode != Activity.RESULT_OK) {
            pendingSaveAfterAuth = null
            _calendarState.update {
                it.copy(
                    isAuthorizing = false,
                    authError = "Google Calendar permission was not granted. Please approve both Calendar checkboxes to save events."
                )
            }
            return
        }
        viewModelScope.launch {
            _calendarState.update { it.copy(isAuthorizing = true, authError = null) }
            handleAuthOutcome(container.authManager.retryPendingFallbackAccount())
        }
    }

    fun onAuthConsentResult(resultCode: Int, data: Intent?, activity: Activity? = null) {
        _calendarState.update { it.copy(pendingConsentIntent = null) }
        viewModelScope.launch {
            handleAuthOutcome(container.authManager.handleAuthorizationActivityResult(resultCode, data, activity))
        }
    }

    private suspend fun handleAuthOutcome(outcome: GoogleAuthOutcome) {
        when (outcome) {
            is GoogleAuthOutcome.Authorized -> handleAuthorized(outcome)
            is GoogleAuthOutcome.ResolutionRequired -> {
                _calendarState.update { it.copy(isAuthorizing = false, pendingConsentIntent = outcome.pendingIntent) }
                _events.emit(UiEvent.LaunchAuthConsent(outcome.pendingIntent))
            }
            is GoogleAuthOutcome.IntentRequired -> {
                _calendarState.update { it.copy(isAuthorizing = false) }
                _events.emit(UiEvent.LaunchFallbackConsent(outcome.intent))
            }
            is GoogleAuthOutcome.Denied -> {
                pendingSaveAfterAuth = null
                _calendarState.update {
                    it.copy(isAuthorizing = false, isAuthorized = false, authError = outcome.message)
                }
            }
            is GoogleAuthOutcome.ConfigurationError -> {
                pendingSaveAfterAuth = null
                _calendarState.update {
                    it.copy(isAuthorizing = false, isAuthorized = false, authError = outcome.message)
                }
            }
            is GoogleAuthOutcome.Failed -> {
                pendingSaveAfterAuth = null
                _calendarState.update {
                    it.copy(isAuthorizing = false, authError = outcome.message)
                }
            }
        }
    }

    private suspend fun handleAuthorized(outcome: GoogleAuthOutcome.Authorized) {
        if (!outcome.accountEmail.isNullOrBlank()) {
            container.preferences.setConnectedAccount(outcome.accountEmail)
        }
        _calendarState.update {
            it.copy(
                isAuthorized = true,
                isAuthorizing = false,
                accountEmail = outcome.accountEmail ?: it.accountEmail,
                authError = null
            )
        }
        refreshCalendars()
        refreshUpcomingEvents()

        val callback = pendingSaveAfterAuth
        pendingSaveAfterAuth = null
        callback?.invoke()
    }

    fun disconnectGoogleAccount() {
        viewModelScope.launch {
            container.authManager.disconnect()
            container.preferences.setConnectedAccount(null)
            container.preferences.setSelectedCalendar("primary", "Primary calendar")
            _calendarState.value = CalendarUiState()
            _events.emit(UiEvent.ShowMessage("Disconnected Google account."))
        }
    }

    fun refreshUpcomingEvents() {
        val token = container.authManager.getInMemoryAccessToken() ?: return
        val prefs = preferences.value
        viewModelScope.launch {
            _calendarState.update { it.copy(isLoadingEvents = true, eventsError = null) }
            when (
                val res = container.repository.fetchUpcomingEvents(
                    accessToken = token,
                    calendarId = prefs.selectedCalendarId,
                    timeZoneId = prefs.defaultTimeZoneId
                )
            ) {
                is CalendarResult.Success -> {
                    _calendarState.update {
                        it.copy(isLoadingEvents = false, upcomingEvents = res.data, eventsError = null)
                    }
                }
                is CalendarResult.Unauthorized -> {
                    container.authManager.invalidateToken()
                    _calendarState.update {
                        it.copy(isLoadingEvents = false, isAuthorized = false, authError = res.message)
                    }
                }
                is CalendarResult.PermissionDenied -> {
                    _calendarState.update {
                        it.copy(isLoadingEvents = false, isAuthorized = false, eventsError = res.message)
                    }
                }
                is CalendarResult.NetworkError -> {
                    _calendarState.update { it.copy(isLoadingEvents = false, eventsError = res.message) }
                }
                is CalendarResult.ApiError -> {
                    _calendarState.update { it.copy(isLoadingEvents = false, eventsError = res.message) }
                }
                is CalendarResult.DuplicateFound -> Unit
            }
        }
    }

    fun refreshCalendars() {
        val token = container.authManager.getInMemoryAccessToken() ?: return
        viewModelScope.launch {
            _calendarState.update { it.copy(isLoadingCalendars = true) }
            when (val res = container.repository.fetchCalendars(token)) {
                is CalendarResult.Success -> {
                    _calendarState.update {
                        it.copy(isLoadingCalendars = false, calendars = res.data.filter { c -> c.canWrite })
                    }
                }
                is CalendarResult.Unauthorized -> {
                    container.authManager.invalidateToken()
                    _calendarState.update { it.copy(isLoadingCalendars = false, isAuthorized = false, authError = res.message) }
                }
                else -> {
                    _calendarState.update { it.copy(isLoadingCalendars = false) }
                }
            }
        }
    }

    fun saveEventToGoogleCalendar(
        entity: ScannedInvitationEntity,
        edited: ParsedInvitation,
        allowDuplicate: Boolean = false,
        activity: Activity? = null
    ) {
        val token = container.authManager.getInMemoryAccessToken()
        if (token.isNullOrBlank()) {
            // Connect first, then automatically resume saving!
            connectGoogleAccount(activity) {
                saveEventToGoogleCalendar(entity, edited, allowDuplicate, activity)
            }
            return
        }

        val prefs = preferences.value
        viewModelScope.launch {
            _saveState.value = SaveState(isSaving = true)
            when (
                val outcome = container.repository.saveToGoogleCalendar(
                    accessToken = token,
                    calendarId = prefs.selectedCalendarId,
                    existingEntity = entity,
                    editedInvitation = edited,
                    defaultDurationMinutes = prefs.defaultDurationMinutes,
                    allowDuplicate = allowDuplicate
                )
            ) {
                is SaveToCalendarOutcome.Saved -> {
                    _saveState.value = SaveState(isSaving = false)
                    val reminderNote = if (outcome.reminderVerified) {
                        "Saved with verified ${outcome.reminderMinutes / 60}-hour Google Calendar reminder."
                    } else {
                        "Event saved to Google Calendar."
                    }
                    _events.emit(UiEvent.ShowMessage(reminderNote))
                    refreshUpcomingEvents()
                    _events.emit(UiEvent.NavigateToDetails(outcome.entity.id))
                }
                is SaveToCalendarOutcome.DuplicateDetected -> {
                    _saveState.value = SaveState(
                        isSaving = false,
                        duplicateEventId = outcome.existingEventId,
                        duplicateEventSummary = outcome.existingSummary,
                        duplicateEventHtmlLink = outcome.existingHtmlLink
                    )
                }
                is SaveToCalendarOutcome.NeedsReauthorization -> {
                    container.authManager.invalidateToken()
                    _calendarState.update { it.copy(isAuthorized = false, authError = outcome.message) }
                    _saveState.value = SaveState(isSaving = false, errorMessage = outcome.message)
                }
                is SaveToCalendarOutcome.Failed -> {
                    _saveState.value = SaveState(isSaving = false, errorMessage = outcome.message)
                }
            }
        }
    }

    fun clearSaveState() {
        _saveState.value = SaveState()
    }

    // -------------------------------------------------------------------------
    // Preferences
    // -------------------------------------------------------------------------

    fun selectCalendar(calendar: CalendarInfo) {
        viewModelScope.launch {
            container.preferences.setSelectedCalendar(calendar.id, calendar.name)
            refreshUpcomingEvents()
        }
    }

    fun setDefaultReminderMinutes(minutes: Int) {
        viewModelScope.launch {
            container.preferences.setDefaultReminderMinutes(minutes)
        }
    }

    fun setDefaultDurationMinutes(minutes: Int) {
        viewModelScope.launch {
            container.preferences.setDefaultDurationMinutes(minutes)
        }
    }

    fun setDefaultTimeZoneId(tzId: String) {
        viewModelScope.launch {
            container.preferences.setDefaultTimeZoneId(tzId)
        }
    }

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch {
            container.preferences.setThemeMode(mode)
        }
    }

    class Factory(private val container: AppContainer) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return InviViewModel(container) as T
        }
    }
}
