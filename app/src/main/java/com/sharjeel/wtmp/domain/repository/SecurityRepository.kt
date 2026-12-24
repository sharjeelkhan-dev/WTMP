package com.sharjeel.wtmp.domain.repository

import com.sharjeel.wtmp.model.SecurityEvent
import kotlinx.coroutines.flow.Flow

/**
 * Domain Repository interface defining contract for Security Events management
 * and User Preference operations.
 */
interface SecurityRepository {

    // =================================================================
    // 1. SECURITY EVENT OPERATIONS
    // =================================================================

    fun getAllEvents(): Flow<List<SecurityEvent>>

    suspend fun getEventById(id: String): SecurityEvent?

    suspend fun saveEvent(event: SecurityEvent)

    suspend fun deleteEvent(event: SecurityEvent)

    suspend fun deleteOlderThan(timestamp: Long)

    // =================================================================
    // 2. PREFERENCE READ STREAMS (FLOWS)
    // =================================================================

    val isFirstTime: Flow<Boolean>
    val themeMode: Flow<String>
    val isBiometricEnabled: Flow<Boolean>
    val detectionSensitivity: Flow<Float>
    val isProtectionActive: Flow<Boolean>
    val autoDeletePeriod: Flow<Int>
    val isAlarmEnabled: Flow<Boolean>
    val isVibrationEnabled: Flow<Boolean>
    val isAntiTheftEnabled: Flow<Boolean>

    val captureIntruderPhoto: Flow<Boolean>
    val cameraLens: Flow<String>
    val photosPerAttempt: Flow<Int>
    val wrongAttemptsBeforeCapture: Flow<Int>
    val captureOnUnlock: Flow<Boolean>
    val notificationsEnabled: Flow<Boolean>
    val includeLocation: Flow<Boolean>
    val hideAppIcon: Flow<Boolean>
    val fakeCrashScreen: Flow<Boolean>
    val secretCode: Flow<String>

    val isLockDownGuardEnabled: Flow<Boolean>
    val isFakeShutdownEnabled: Flow<Boolean>
    val isSimRemovalAlarmEnabled: Flow<Boolean>
    val emergencySmsNumber: Flow<String>

    // =================================================================
    // 3. PREFERENCE WRITE OPERATIONS (SETTERS)
    // =================================================================

    suspend fun setFirstTime(isFirstTime: Boolean)

    suspend fun setThemeMode(mode: String)

    suspend fun setBiometricEnabled(enabled: Boolean)

    suspend fun setDetectionSensitivity(sensitivity: Float)

    suspend fun setProtectionActive(active: Boolean)

    suspend fun setAutoDeletePeriod(days: Int)

    suspend fun setAlarmEnabled(enabled: Boolean)

    suspend fun setVibrationEnabled(enabled: Boolean)

    suspend fun setAntiTheftEnabled(enabled: Boolean)

    suspend fun setCaptureIntruderPhoto(enabled: Boolean)

    suspend fun setCameraLens(lens: String)

    suspend fun setPhotosPerAttempt(count: Int)

    suspend fun setWrongAttemptsBeforeCapture(attempts: Int)

    suspend fun setCaptureOnUnlock(enabled: Boolean)

    suspend fun setNotificationsEnabled(enabled: Boolean)

    suspend fun setIncludeLocation(enabled: Boolean)

    suspend fun setHideAppIcon(enabled: Boolean)

    suspend fun setFakeCrashScreen(enabled: Boolean)

    suspend fun setLockDownGuardEnabled(enabled: Boolean)

    suspend fun setFakeShutdownEnabled(enabled: Boolean)

    suspend fun setSimRemovalAlarmEnabled(enabled: Boolean)

    suspend fun setEmergencySmsNumber(number: String)

    suspend fun setSecretCode(code: String)
}