package com.sharjeel.wtmp.repository

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Repository handling user settings and app preferences using Jetpack DataStore.
 */
@Singleton
class UserPreferencesRepository @Inject constructor(
    private val dataStore: DataStore<Preferences>
) {

    // =================================================================
    // 1. DATASTORE KEYS CONFIGURATION
    // =================================================================

    private object PreferencesKeys {
        val HAS_COMPLETED_ONBOARDING = booleanPreferencesKey("has_completed_onboarding")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val IS_BIOMETRIC_ENABLED = booleanPreferencesKey("is_biometric_enabled")
        val DETECTION_SENSITIVITY = floatPreferencesKey("detection_sensitivity")
        val AUTO_DELETE_PERIOD = intPreferencesKey("auto_delete_period")
        val IS_ALARM_ENABLED = booleanPreferencesKey("is_alarm_enabled")
        val IS_VIBRATION_ENABLED = booleanPreferencesKey("is_vibration_enabled")
        val IS_ANTI_THEFT_ENABLED = booleanPreferencesKey("is_anti_theft_enabled")
        val IS_CLOUD_BACKUP_ENABLED = booleanPreferencesKey("is_cloud_backup_enabled")
        val ALERT_EMAIL_INTERVAL = stringPreferencesKey("alert_email_interval")
        val ALERT_EMAIL_RECIPIENT = stringPreferencesKey("alert_email_recipient")
        val SENDER_EMAIL = stringPreferencesKey("sender_email")
        val SENDER_APP_PASSWORD = stringPreferencesKey("sender_app_password")
        val SMTP_HOST = stringPreferencesKey("smtp_host")
        val SMTP_PORT = intPreferencesKey("smtp_port")
        val LAST_VISITED_ACTIVITY_TIMESTAMP = longPreferencesKey("last_visited_activity_timestamp")

        val CAPTURE_INTRUDER_PHOTO = booleanPreferencesKey("capture_intruder_photo")
        val CAMERA_LENS = stringPreferencesKey("camera_lens")
        val PHOTOS_PER_ATTEMPT = intPreferencesKey("photos_per_attempt")
        val WRONG_ATTEMPTS_BEFORE_CAPTURE = intPreferencesKey("wrong_attempts_before_capture")
        val CAPTURE_ON_UNLOCK = booleanPreferencesKey("capture_on_unlock")
        val NOTIFICATIONS_ENABLED = booleanPreferencesKey("notifications_enabled")
        val INCLUDE_LOCATION = booleanPreferencesKey("include_location")
        val HIDE_APP_ICON = booleanPreferencesKey("hide_app_icon")
        val FAKE_CRASH_SCREEN = booleanPreferencesKey("fake_crash_screen")
        val SECRET_CODE = stringPreferencesKey("secret_code")
    }

    val lastVisitedActivityTimestamp: Flow<Long> = dataStore.data.map { preferences ->
        preferences[PreferencesKeys.LAST_VISITED_ACTIVITY_TIMESTAMP] ?: (System.currentTimeMillis() + 864000000000L)
    }

    suspend fun setLastVisitedActivityTimestamp(timestamp: Long) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.LAST_VISITED_ACTIVITY_TIMESTAMP] = timestamp
        }
    }

    val isCloudBackupEnabled: Flow<Boolean> = dataStore.data.map { preferences ->
        preferences[PreferencesKeys.IS_CLOUD_BACKUP_ENABLED] ?: false
    }

    val alertEmailInterval: Flow<String> = dataStore.data.map { preferences ->
        preferences[PreferencesKeys.ALERT_EMAIL_INTERVAL] ?: "Instant"
    }

    val alertEmailRecipient: Flow<String> = dataStore.data.map { preferences ->
        preferences[PreferencesKeys.ALERT_EMAIL_RECIPIENT].orEmpty().trim()
    }

    val senderEmail: Flow<String> = dataStore.data.map { preferences ->
        preferences[PreferencesKeys.SENDER_EMAIL].orEmpty().trim()
    }

    val senderAppPassword: Flow<String> = dataStore.data.map { preferences ->
        preferences[PreferencesKeys.SENDER_APP_PASSWORD].orEmpty().trim()
    }

    val smtpHost: Flow<String> = dataStore.data.map { preferences ->
        preferences[PreferencesKeys.SMTP_HOST].orEmpty().trim().ifBlank { "smtp.gmail.com" }
    }

    val smtpPort: Flow<Int> = dataStore.data.map { preferences ->
        preferences[PreferencesKeys.SMTP_PORT] ?: 587
    }

    suspend fun setCloudBackupEnabled(enabled: Boolean) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.IS_CLOUD_BACKUP_ENABLED] = enabled
        }
    }

    suspend fun setAlertEmailInterval(interval: String) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.ALERT_EMAIL_INTERVAL] = interval.trim().ifBlank { "Instant" }
        }
    }

    suspend fun setAlertEmailRecipient(email: String) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.ALERT_EMAIL_RECIPIENT] = email.trim()
        }
    }

    suspend fun setSenderCredentials(
        email: String,
        appPassword: String,
        host: String = "smtp.gmail.com",
        port: Int = 587
    ) {
        val cleanEmail = email.trim()
        val cleanPassword = appPassword.replace(" ", "").trim()
        val cleanHost = host.trim().ifBlank { "smtp.gmail.com" }
        val cleanPort = if (port in 1..65535) port else 587

        dataStore.edit { preferences ->
            preferences[PreferencesKeys.SENDER_EMAIL] = cleanEmail
            preferences[PreferencesKeys.SENDER_APP_PASSWORD] = cleanPassword
            preferences[PreferencesKeys.SMTP_HOST] = cleanHost
            preferences[PreferencesKeys.SMTP_PORT] = cleanPort
        }
    }

    suspend fun clearSenderCredentials() {
        dataStore.edit { preferences ->
            preferences.remove(PreferencesKeys.SENDER_EMAIL)
            preferences.remove(PreferencesKeys.SENDER_APP_PASSWORD)
            preferences.remove(PreferencesKeys.SMTP_HOST)
            preferences.remove(PreferencesKeys.SMTP_PORT)
        }
    }

    // =================================================================
    // 2. ONBOARDING PREFERENCES
    // =================================================================

    val hasCompletedOnboarding: Flow<Boolean> = dataStore.data.map { preferences ->
        preferences[PreferencesKeys.HAS_COMPLETED_ONBOARDING] ?: false
    }

    suspend fun setOnboardingCompleted() {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.HAS_COMPLETED_ONBOARDING] = true
        }
    }

    // =================================================================
    // 3. SETTINGS READ FLOWS
    // =================================================================

    val themeMode: Flow<String> = dataStore.data.map { preferences ->
        preferences[PreferencesKeys.THEME_MODE] ?: "System"
    }

    val isBiometricEnabled: Flow<Boolean> = dataStore.data.map { preferences ->
        preferences[PreferencesKeys.IS_BIOMETRIC_ENABLED] ?: false
    }

    val detectionSensitivity: Flow<Float> = dataStore.data.map { preferences ->
        preferences[PreferencesKeys.DETECTION_SENSITIVITY] ?: 0.5f
    }

    val autoDeletePeriod: Flow<Int> = dataStore.data.map { preferences ->
        preferences[PreferencesKeys.AUTO_DELETE_PERIOD] ?: 30
    }

    val isAlarmEnabled: Flow<Boolean> = dataStore.data.map { preferences ->
        preferences[PreferencesKeys.IS_ALARM_ENABLED] ?: true
    }

    val isVibrationEnabled: Flow<Boolean> = dataStore.data.map { preferences ->
        preferences[PreferencesKeys.IS_VIBRATION_ENABLED] ?: true
    }

    val isAntiTheftEnabled: Flow<Boolean> = dataStore.data.map { preferences ->
        preferences[PreferencesKeys.IS_ANTI_THEFT_ENABLED] ?: false
    }

    val captureIntruderPhoto: Flow<Boolean> = dataStore.data.map { preferences ->
        preferences[PreferencesKeys.CAPTURE_INTRUDER_PHOTO] ?: true
    }

    val cameraLens: Flow<String> = dataStore.data.map { preferences ->
        preferences[PreferencesKeys.CAMERA_LENS].orEmpty().trim().ifBlank { "Front" }
    }

    val photosPerAttempt: Flow<Int> = dataStore.data.map { preferences ->
        (preferences[PreferencesKeys.PHOTOS_PER_ATTEMPT] ?: 2).coerceIn(1, 2)
    }

    val wrongAttemptsBeforeCapture: Flow<Int> = dataStore.data.map { preferences ->
        (preferences[PreferencesKeys.WRONG_ATTEMPTS_BEFORE_CAPTURE] ?: 1).coerceAtLeast(1)
    }

    val captureOnUnlock: Flow<Boolean> = dataStore.data.map { preferences ->
        preferences[PreferencesKeys.CAPTURE_ON_UNLOCK] ?: false
    }

    val notificationsEnabled: Flow<Boolean> = dataStore.data.map { preferences ->
        preferences[PreferencesKeys.NOTIFICATIONS_ENABLED] ?: true
    }

    val includeLocation: Flow<Boolean> = dataStore.data.map { preferences ->
        preferences[PreferencesKeys.INCLUDE_LOCATION] ?: true
    }

    val hideAppIcon: Flow<Boolean> = dataStore.data.map { preferences ->
        preferences[PreferencesKeys.HIDE_APP_ICON] ?: false
    }

    val fakeCrashScreen: Flow<Boolean> = dataStore.data.map { preferences ->
        preferences[PreferencesKeys.FAKE_CRASH_SCREEN] ?: false
    }

    val secretCode: Flow<String> = dataStore.data.map { preferences ->
        preferences[PreferencesKeys.SECRET_CODE]?.trim().orEmpty().ifBlank { "9876" }
    }

    // =================================================================
    // 4. SETTINGS WRITE UPDATERS
    // =================================================================

    suspend fun setThemeMode(mode: String) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.THEME_MODE] = mode.trim().ifBlank { "System" }
        }
    }

    suspend fun setBiometricEnabled(enabled: Boolean) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.IS_BIOMETRIC_ENABLED] = enabled
        }
    }

    suspend fun setDetectionSensitivity(sensitivity: Float) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.DETECTION_SENSITIVITY] = sensitivity.coerceIn(0f, 1f)
        }
    }

    suspend fun setAutoDeletePeriod(days: Int) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.AUTO_DELETE_PERIOD] = days.coerceAtLeast(1)
        }
    }

    suspend fun setAlarmEnabled(enabled: Boolean) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.IS_ALARM_ENABLED] = enabled
        }
    }

    suspend fun setVibrationEnabled(enabled: Boolean) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.IS_VIBRATION_ENABLED] = enabled
        }
    }

    suspend fun setAntiTheftEnabled(enabled: Boolean) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.IS_ANTI_THEFT_ENABLED] = enabled
        }
    }

    suspend fun setCaptureIntruderPhoto(enabled: Boolean) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.CAPTURE_INTRUDER_PHOTO] = enabled
        }
    }

    suspend fun setCameraLens(lens: String) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.CAMERA_LENS] = lens.trim().ifBlank { "Front" }
        }
    }

    suspend fun setPhotosPerAttempt(count: Int) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.PHOTOS_PER_ATTEMPT] = count.coerceIn(1, 2)
        }
    }

    suspend fun setWrongAttemptsBeforeCapture(attempts: Int) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.WRONG_ATTEMPTS_BEFORE_CAPTURE] = attempts.coerceAtLeast(1)
        }
    }

    suspend fun setCaptureOnUnlock(enabled: Boolean) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.CAPTURE_ON_UNLOCK] = enabled
        }
    }

    suspend fun setNotificationsEnabled(enabled: Boolean) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.NOTIFICATIONS_ENABLED] = enabled
        }
    }

    suspend fun setIncludeLocation(enabled: Boolean) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.INCLUDE_LOCATION] = enabled
        }
    }

    suspend fun setHideAppIcon(enabled: Boolean) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.HIDE_APP_ICON] = enabled
        }
    }

    suspend fun setFakeCrashScreen(enabled: Boolean) {
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.FAKE_CRASH_SCREEN] = enabled
        }
    }

    suspend fun setSecretCode(code: String) {
        val cleaned = code.trim().ifBlank { "9876" }
        dataStore.edit { preferences ->
            preferences[PreferencesKeys.SECRET_CODE] = cleaned
        }
    }
}