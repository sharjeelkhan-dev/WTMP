package com.sharjeel.wtmp.ui.screens.settings

import android.content.Context
import android.util.Log
import android.util.Patterns
import androidx.core.content.edit
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.work.Constraints
import androidx.work.Data
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import com.sharjeel.wtmp.domain.repository.SecurityRepository
import com.sharjeel.wtmp.model.SecurityEvent
import com.sharjeel.wtmp.model.SecurityEventType
import com.sharjeel.wtmp.repository.UserPreferencesRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.Locale
import javax.inject.Inject

data class SettingsUiState(
    val themeMode: String = "System",
    val isBiometricEnabled: Boolean = false,
    val detectionSensitivity: Float = 0.5f,
    val autoDeletePeriod: Int = 30,
    val isAlarmEnabled: Boolean = true,
    val isVibrationEnabled: Boolean = true,
    val isAntiTheftEnabled: Boolean = false,
    val captureIntruderPhoto: Boolean = true,
    val cameraLens: String = "Front",
    val photosPerAttempt: Int = 2,
    val wrongAttemptsBeforeCapture: Int = 1,
    val captureOnUnlock: Boolean = false,
    val notificationsEnabled: Boolean = true,
    val includeLocation: Boolean = true,
    val fakeCrashScreen: Boolean = false,
    val isSimRemovalAlarmEnabled: Boolean = true,
    val isLockQuickSettingsEnabled: Boolean = false,
    val emergencySmsNumber: String = "",
    val unreadActivityCount: Int = 0,
    val alertEmailInterval: String = "Instant",
    val alertEmailRecipient: String = "",
    val senderEmail: String = "",
    val hasSenderPassword: Boolean = false,
    val smtpHost: String = "smtp.gmail.com",
    val smtpPort: String = "587",
    val storageText: String = "0.0 MB of 500 MB",
    val storageProgress: Float = 0.01f,
    val appVersionText: String = "WTMP 1.0.0 (1)",
    val isLoading: Boolean = false
)

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val repository: SecurityRepository,
    val userPreferencesRepository: UserPreferencesRepository,
    @ApplicationContext private val appContext: Context
) : ViewModel() {

    companion object {
        private const val TAG = "SettingsViewModel"
        private const val PREFS_NAME = "wtmp_email_alert_prefs"
        private const val KEY_RECIPIENT_EMAIL = "alert_recipient_email"
        private const val KEY_SENDER_EMAIL = "sender_email"
        private const val KEY_SENDER_PASS = "sender_app_password"
        private const val KEY_SMTP_HOST = "smtp_host"
        private const val KEY_SMTP_PORT = "smtp_port"
        private const val KEY_LAST_ALERTED_EVENT_ID = "last_alerted_event_id"
        private const val DAY_MS = 86_400_000L
        const val WORK_NAME_INTRUDER_EMAIL_ALERT = "wtmp_intruder_email_alert_work"
    }

    private val alertPrefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _alertEmailRecipient = MutableStateFlow(
        alertPrefs.getString(KEY_RECIPIENT_EMAIL, "").orEmpty()
    )

    private val _senderState = MutableStateFlow(
        SenderState(
            senderEmail = alertPrefs.getString(KEY_SENDER_EMAIL, "").orEmpty(),
            hasSenderPassword = !alertPrefs.getString(KEY_SENDER_PASS, "").isNullOrBlank(),
            smtpHost = alertPrefs.getString(KEY_SMTP_HOST, "smtp.gmail.com").orEmpty().ifBlank { "smtp.gmail.com" },
            smtpPort = alertPrefs.getInt(KEY_SMTP_PORT, 587).toString()
        )
    )

    private val _storageState = MutableStateFlow(Pair("0.0 MB of 500 MB", 0.01f))

    private val _feedbackMessage = MutableSharedFlow<String>(extraBufferCapacity = 2)
    val feedbackMessage: SharedFlow<String> = _feedbackMessage.asSharedFlow()

    val uiState: StateFlow<SettingsUiState> = combine(
        combine(
            repository.themeMode,
            repository.isBiometricEnabled,
            repository.detectionSensitivity,
            repository.autoDeletePeriod,
            repository.isAlarmEnabled,
            repository.isVibrationEnabled,
            repository.isAntiTheftEnabled
        ) { flows: Array<Any?> -> flows },
        combine(
            repository.getAllEvents(),
            userPreferencesRepository.lastVisitedActivityTimestamp,
            userPreferencesRepository.alertEmailInterval,
            _alertEmailRecipient
        ) { events, lastVisited, emailInterval, recipientEmail ->
            val unread = events.count {
                (it.type == SecurityEventType.FAILED_UNLOCK || it.type == SecurityEventType.FAILED_ATTEMPT) &&
                        it.timestamp > lastVisited
            }
            QuadEmailState(unread, emailInterval, recipientEmail)
        },
        _senderState,
        combine(
            repository.captureIntruderPhoto,
            repository.cameraLens,
            repository.photosPerAttempt,
            repository.wrongAttemptsBeforeCapture,
            repository.captureOnUnlock,
            repository.notificationsEnabled,
            repository.includeLocation,
            repository.fakeCrashScreen
        ) { extraFlows: Array<Any?> -> extraFlows },
        combine(
            repository.isSimRemovalAlarmEnabled,
            userPreferencesRepository.isLockQuickSettingsEnabled,
            repository.emergencySmsNumber,
            _storageState
        ) { flows: Array<Any?> -> flows }
    ) { settingsArray, extra, sender, extraPrefsArray, lockDownArray ->
        @Suppress("UNCHECKED_CAST")
        val storagePair = lockDownArray[3] as Pair<String, Float>
        SettingsUiState(
            themeMode = settingsArray[0] as String,
            isBiometricEnabled = settingsArray[1] as Boolean,
            detectionSensitivity = settingsArray[2] as Float,
            autoDeletePeriod = settingsArray[3] as Int,
            isAlarmEnabled = settingsArray[4] as Boolean,
            isVibrationEnabled = settingsArray[5] as Boolean,
            isAntiTheftEnabled = settingsArray[6] as Boolean,
            captureIntruderPhoto = extraPrefsArray[0] as Boolean,
            cameraLens = extraPrefsArray[1] as String,
            photosPerAttempt = extraPrefsArray[2] as Int,
            wrongAttemptsBeforeCapture = extraPrefsArray[3] as Int,
            captureOnUnlock = extraPrefsArray[4] as Boolean,
            notificationsEnabled = extraPrefsArray[5] as Boolean,
            includeLocation = extraPrefsArray[6] as Boolean,
            fakeCrashScreen = extraPrefsArray[7] as Boolean,
            isSimRemovalAlarmEnabled = lockDownArray[0] as Boolean,
            isLockQuickSettingsEnabled = lockDownArray[1] as Boolean,
            emergencySmsNumber = lockDownArray[2] as String,
            unreadActivityCount = extra.unread,
            alertEmailInterval = extra.emailInterval,
            alertEmailRecipient = extra.recipientEmail,
            senderEmail = sender.senderEmail,
            hasSenderPassword = sender.hasSenderPassword,
            smtpHost = sender.smtpHost,
            smtpPort = sender.smtpPort,
            storageText = storagePair.first,
            storageProgress = storagePair.second,
            appVersionText = getAppVersionString(),
            isLoading = false
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = SettingsUiState(
            alertEmailRecipient = _alertEmailRecipient.value,
            senderEmail = _senderState.value.senderEmail,
            hasSenderPassword = _senderState.value.hasSenderPassword,
            smtpHost = _senderState.value.smtpHost,
            smtpPort = _senderState.value.smtpPort,
            isLoading = true
        )
    )

    init {
        syncInitialEmailPrefsFromDataStore()
        refreshStorageUsage()
        observeUnauthorizedEventsForWorkManager()
        performAutoDeleteCleanup()
    }

    fun refreshStorageUsage() {
        viewModelScope.launch(Dispatchers.IO) {
            _storageState.value = calculateStorageUsage()
        }
    }

    private fun calculateStorageUsage(): Pair<String, Float> {
        var totalBytes = 0L
        runCatching {
            appContext.filesDir?.walkTopDown()?.forEach { file ->
                if (file.isFile) totalBytes += file.length()
            }
            appContext.getExternalFilesDir(null)?.walkTopDown()?.forEach { file ->
                if (file.isFile) totalBytes += file.length()
            }
            val dbFile = appContext.getDatabasePath("wtmp_database")
            if (dbFile.exists()) totalBytes += dbFile.length()
        }

        val mbUsed = totalBytes / (1024f * 1024f)
        val formatted = if (mbUsed < 0.1f) {
            val kbUsed = totalBytes / 1024f
            String.format(Locale.getDefault(), "%.1f KB of 500 MB", kbUsed)
        } else {
            String.format(Locale.getDefault(), "%.1f MB of 500 MB", mbUsed)
        }
        val progress = (mbUsed / 500f).coerceIn(0.01f, 1f)
        return Pair(formatted, progress)
    }

    private fun getAppVersionString(): String {
        return runCatching {
            val pInfo = appContext.packageManager.getPackageInfo(appContext.packageName, 0)
            val versionName = pInfo.versionName ?: "1.0.0"
            val versionCode = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.P) {
                pInfo.longVersionCode
            } else {
                @Suppress("DEPRECATION") pInfo.versionCode.toLong()
            }
            "WTMP $versionName ($versionCode)"
        }.getOrDefault("WTMP 1.0.0 (1)")
    }

    fun performAutoDeleteCleanup() {
        viewModelScope.launch(Dispatchers.IO) {
            val days = runCatching { repository.autoDeletePeriod.first() }.getOrDefault(30)
            val cutoffTimestamp = System.currentTimeMillis() - (days.toLong() * DAY_MS)
            repository.deleteOlderThan(cutoffTimestamp)
            runCatching {
                appContext.filesDir?.listFiles()?.forEach { file ->
                    if (file.isFile && file.lastModified() < cutoffTimestamp) {
                        file.delete()
                    }
                }
            }
            _storageState.value = calculateStorageUsage()
        }
    }

    private fun syncInitialEmailPrefsFromDataStore() {
        viewModelScope.launch {
            runCatching {
                val prefsRecipient = userPreferencesRepository.alertEmailRecipient.first().trim()
                if (prefsRecipient.isNotBlank() && _alertEmailRecipient.value.isBlank()) {
                    _alertEmailRecipient.value = prefsRecipient
                    alertPrefs.edit { putString(KEY_RECIPIENT_EMAIL, prefsRecipient) }
                }

                val dsSender = userPreferencesRepository.senderEmail.first().trim()
                val dsPass = userPreferencesRepository.senderAppPassword.first().replace(" ", "").trim()
                val dsHost = userPreferencesRepository.smtpHost.first().trim().ifBlank { "smtp.gmail.com" }
                val dsPort = userPreferencesRepository.smtpPort.first()

                if (dsSender.isNotBlank() && dsPass.isNotBlank() && _senderState.value.senderEmail.isBlank()) {
                    _senderState.value = SenderState(
                        senderEmail = dsSender,
                        hasSenderPassword = true,
                        smtpHost = dsHost,
                        smtpPort = dsPort.toString()
                    )
                    alertPrefs.edit {
                        putString(KEY_SENDER_EMAIL, dsSender)
                        putString(KEY_SENDER_PASS, dsPass)
                        putString(KEY_SMTP_HOST, dsHost)
                        putInt(KEY_SMTP_PORT, dsPort)
                    }
                } else if (_senderState.value.senderEmail.isNotBlank() && dsSender.isBlank()) {
                    val savedPass = alertPrefs.getString(KEY_SENDER_PASS, "").orEmpty()
                    if (savedPass.isNotBlank()) {
                        userPreferencesRepository.setSenderCredentials(
                            email = _senderState.value.senderEmail,
                            appPassword = savedPass,
                            host = _senderState.value.smtpHost,
                            port = _senderState.value.smtpPort.toIntOrNull() ?: 587
                        )
                    }
                }
            }.onFailure { e ->
                Log.w(TAG, "Initial DataStore email sync skipped: ${e.message}")
            }
        }
    }

    private fun observeUnauthorizedEventsForWorkManager() {
        viewModelScope.launch {
            repository.getAllEvents()
                .map { events -> events.maxByOrNull { it.timestamp } }
                .distinctUntilChanged { old, new -> old?.id == new?.id && old?.timestamp == new?.timestamp }
                .collect { latestEvent ->
                    if (latestEvent == null) return@collect
                    val interval = runCatching {
                        userPreferencesRepository.alertEmailInterval.first()
                    }.getOrDefault("Instant")
                    val recipient = _alertEmailRecipient.value.trim()
                        .ifBlank { runCatching { userPreferencesRepository.alertEmailRecipient.first().trim() }.getOrDefault("") }
                    if (interval == "Off" || recipient.isBlank()) return@collect

                    val isUnauthorizedEvent =
                        latestEvent.type == SecurityEventType.FAILED_UNLOCK ||
                                latestEvent.type == SecurityEventType.FAILED_ATTEMPT ||
                                latestEvent.type == SecurityEventType.UNEXPECTED_UNLOCK

                    if (!isUnauthorizedEvent) return@collect

                    val lastAlertedId = alertPrefs.getString(KEY_LAST_ALERTED_EVENT_ID, null)
                    if (latestEvent.id == lastAlertedId) return@collect

                    alertPrefs.edit { putString(KEY_LAST_ALERTED_EVENT_ID, latestEvent.id) }
                    enqueueIntruderAlertWork(recipient, interval, latestEvent)
                }
        }
    }

    fun saveAlertEmailAddress(recipientEmail: String) {
        val cleaned = recipientEmail.trim()
        viewModelScope.launch {
            if (cleaned.isNotBlank() && !Patterns.EMAIL_ADDRESS.matcher(cleaned).matches()) {
                _feedbackMessage.tryEmit("Please enter a valid email address.")
                return@launch
            }
            _alertEmailRecipient.value = cleaned
            alertPrefs.edit { putString(KEY_RECIPIENT_EMAIL, cleaned) }
            runCatching { userPreferencesRepository.setAlertEmailRecipient(cleaned) }

            if (cleaned.isBlank()) {
                _feedbackMessage.tryEmit("Alert email cleared.")
            } else {
                _feedbackMessage.tryEmit("Alert email saved: $cleaned")
            }
        }
    }

    fun saveSenderCredentials(
        email: String,
        appPassword: String,
        smtpHost: String = "smtp.gmail.com",
        smtpPort: Int = 587
    ) {
        val cleanedEmail = email.trim()
        val cleanedPassword = appPassword.replace(" ", "").trim()
        val cleanedHost = smtpHost.trim().ifBlank { "smtp.gmail.com" }
        val cleanedPort = if (smtpPort in 1..65535) smtpPort else 587

        viewModelScope.launch {
            if (cleanedEmail.isBlank() || !Patterns.EMAIL_ADDRESS.matcher(cleanedEmail).matches()) {
                _feedbackMessage.tryEmit("Please enter a valid sender email address.")
                return@launch
            }

            val existingPrefsPass = alertPrefs.getString(KEY_SENDER_PASS, "").orEmpty().replace(" ", "").trim()
            val existingDsPass = runCatching {
                userPreferencesRepository.senderAppPassword.first().replace(" ", "").trim()
            }.getOrDefault("")
            val finalPassword = cleanedPassword.ifBlank { existingPrefsPass.ifBlank { existingDsPass } }

            if (finalPassword.isBlank()) {
                _feedbackMessage.tryEmit("Please enter an App Password.")
                return@launch
            }

            alertPrefs.edit {
                putString(KEY_SENDER_EMAIL, cleanedEmail)
                putString(KEY_SENDER_PASS, finalPassword)
                putString(KEY_SMTP_HOST, cleanedHost)
                putInt(KEY_SMTP_PORT, cleanedPort)
            }

            _senderState.value = SenderState(
                senderEmail = cleanedEmail,
                hasSenderPassword = true,
                smtpHost = cleanedHost,
                smtpPort = cleanedPort.toString()
            )

            runCatching {
                userPreferencesRepository.setSenderCredentials(
                    email = cleanedEmail,
                    appPassword = finalPassword,
                    host = cleanedHost,
                    port = cleanedPort
                )
            }.onFailure { e ->
                Log.e(TAG, "DataStore write failed while saving sender credentials", e)
            }

            _feedbackMessage.tryEmit("Sender account saved: $cleanedEmail")
        }
    }

    fun clearSenderCredentials() {
        viewModelScope.launch {
            alertPrefs.edit {
                remove(KEY_SENDER_EMAIL)
                remove(KEY_SENDER_PASS)
                remove(KEY_SMTP_HOST)
                remove(KEY_SMTP_PORT)
            }

            _senderState.value = SenderState(
                senderEmail = "",
                hasSenderPassword = false,
                smtpHost = "smtp.gmail.com",
                smtpPort = "587"
            )

            runCatching {
                userPreferencesRepository.clearSenderCredentials()
            }.onFailure { e ->
                Log.e(TAG, "DataStore clear failed", e)
            }

            _feedbackMessage.tryEmit("Sender account cleared.")
        }
    }

    private suspend fun enqueueIntruderAlertWork(
        recipientEmail: String,
        interval: String,
        event: SecurityEvent
    ) {
        val includeLocation = runCatching { repository.includeLocation.first() }.getOrDefault(true)
        val captureEnabled = runCatching { repository.captureIntruderPhoto.first() }.getOrDefault(true)

        val locationSummary = if (!includeLocation) {
            "Location hidden by user preference"
        } else {
            event.locationName?.takeIf { it.isNotBlank() }
                ?: if (event.latitude != null && event.longitude != null) {
                    "${event.latitude}, ${event.longitude}"
                } else {
                    "Location unavailable"
                }
        }

        val frontPhoto = if (captureEnabled) event.evidencePath.orEmpty() else ""
        val backPhoto = if (captureEnabled) event.secondaryEvidencePath.orEmpty() else ""

        val inputData = Data.Builder()
            .putString(IntruderAlertWorker.KEY_RECIPIENT_EMAIL, recipientEmail)
            .putString(IntruderAlertWorker.KEY_INTERVAL, interval)
            .putString(IntruderAlertWorker.KEY_EVENT_ID, event.id)
            .putString(IntruderAlertWorker.KEY_EVENT_TYPE, event.type.title)
            .putLong(IntruderAlertWorker.KEY_TIMESTAMP, event.timestamp)
            .putString(IntruderAlertWorker.KEY_LOCATION, locationSummary)
            .putString(IntruderAlertWorker.KEY_FRONT_PHOTO, frontPhoto)
            .putString(IntruderAlertWorker.KEY_BACK_PHOTO, backPhoto)
            .build()

        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()

        val workRequest = OneTimeWorkRequestBuilder<IntruderAlertWorker>()
            .setInputData(inputData)
            .setConstraints(constraints)
            .build()

        WorkManager.getInstance(appContext).enqueueUniqueWork(
            WORK_NAME_INTRUDER_EMAIL_ALERT,
            ExistingWorkPolicy.REPLACE,
            workRequest
        )
    }

    fun updateTheme(mode: String) {
        viewModelScope.launch {
            repository.setThemeMode(mode)
            _feedbackMessage.tryEmit("Theme updated to $mode")
        }
    }

    fun updateBiometric(enabled: Boolean) {
        viewModelScope.launch {
            repository.setBiometricEnabled(enabled)
        }
    }

    fun updateSensitivity(sensitivity: Float) {
        viewModelScope.launch {
            repository.setDetectionSensitivity(sensitivity)
        }
    }

    fun updateAutoDeletePeriod(days: Int) {
        viewModelScope.launch {
            repository.setAutoDeletePeriod(days)
            performAutoDeleteCleanup()
            _feedbackMessage.tryEmit("Auto-delete set to $days days")
        }
    }

    fun updateAlarm(enabled: Boolean) {
        viewModelScope.launch {
            repository.setAlarmEnabled(enabled)
        }
    }

    fun updateVibration(enabled: Boolean) {
        viewModelScope.launch {
            repository.setVibrationEnabled(enabled)
        }
    }

    fun updateAntiTheft(enabled: Boolean) {
        viewModelScope.launch {
            repository.setAntiTheftEnabled(enabled)
        }
    }

    fun updateSimRemovalAlarm(enabled: Boolean) {
        viewModelScope.launch {
            repository.setSimRemovalAlarmEnabled(enabled)
        }
    }

    fun updateLockQuickSettings(enabled: Boolean) {
        viewModelScope.launch {
            userPreferencesRepository.setLockQuickSettingsEnabled(enabled)
            _feedbackMessage.tryEmit(
                if (enabled) "Lock screen quick settings guard enabled"
                else "Lock screen quick settings guard disabled"
            )
        }
    }

    fun updateEmergencySmsNumber(number: String) {
        val cleaned = number.trim().filterIndexed { index, ch -> ch.isDigit() || (index == 0 && ch == '+') }
        viewModelScope.launch {
            repository.setEmergencySmsNumber(cleaned)
        }
    }

    fun updateCaptureIntruderPhoto(enabled: Boolean) {
        viewModelScope.launch {
            repository.setCaptureIntruderPhoto(enabled)
        }
    }

    fun updateCameraLens(lens: String) {
        val cleaned = lens.trim().ifBlank { "Front" }
        viewModelScope.launch {
            repository.setCameraLens(cleaned)
            _feedbackMessage.tryEmit("Camera set to $cleaned")
        }
    }

    fun updatePhotosPerAttempt(count: Int) {
        val clamped = count.coerceIn(1, 2)
        viewModelScope.launch {
            repository.setPhotosPerAttempt(clamped)
            _feedbackMessage.tryEmit("Photos per attempt set to $clamped")
        }
    }

    fun updateWrongAttemptsBeforeCapture(attempts: Int) {
        val validAttempts = attempts.coerceAtLeast(1)
        viewModelScope.launch {
            repository.setWrongAttemptsBeforeCapture(validAttempts)
            _feedbackMessage.tryEmit("Wrong attempts threshold set to $validAttempts")
        }
    }

    fun updateCaptureOnUnlock(enabled: Boolean) {
        viewModelScope.launch {
            repository.setCaptureOnUnlock(enabled)
        }
    }

    fun updateNotificationsEnabled(enabled: Boolean) {
        viewModelScope.launch {
            repository.setNotificationsEnabled(enabled)
        }
    }

    fun updateIncludeLocation(enabled: Boolean) {
        viewModelScope.launch {
            repository.setIncludeLocation(enabled)
        }
    }

    fun updateFakeCrashScreen(enabled: Boolean) {
        viewModelScope.launch {
            repository.setFakeCrashScreen(enabled)
        }
    }

    fun clearData() {
        viewModelScope.launch {
            repository.deleteOlderThan(System.currentTimeMillis())
            refreshStorageUsage()
            _feedbackMessage.tryEmit("Security history cleared.")
        }
    }
}

private data class QuadEmailState(
    val unread: Int,
    val emailInterval: String,
    val recipientEmail: String
)

private data class SenderState(
    val senderEmail: String,
    val hasSenderPassword: Boolean,
    val smtpHost: String,
    val smtpPort: String
)
