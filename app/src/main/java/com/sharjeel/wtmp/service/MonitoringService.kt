package com.sharjeel.wtmp.service

import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.admin.DeviceAdminReceiver
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.graphics.BitmapFactory
import android.graphics.ImageFormat
import android.hardware.camera2.CameraCaptureSession
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraDevice
import android.hardware.camera2.CameraManager
import android.hardware.camera2.CaptureRequest
import android.media.ImageReader
import android.media.RingtoneManager
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleService
import androidx.lifecycle.lifecycleScope
import com.sharjeel.wtmp.R
import com.sharjeel.wtmp.domain.repository.SecurityRepository
import com.sharjeel.wtmp.model.AppUsageInfo
import com.sharjeel.wtmp.model.EventSeverity
import com.sharjeel.wtmp.model.SecurityEvent
import com.sharjeel.wtmp.model.SecurityEventType
import com.sharjeel.wtmp.ui.screens.history.CaptureLocationHelper
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.concurrent.atomic.AtomicBoolean
import javax.inject.Inject
import kotlin.coroutines.resume
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

@AndroidEntryPoint
class MonitoringService : LifecycleService() {

    @Inject
    lateinit var repository: SecurityRepository

    private var isReceiverRegistered = false
    private var protectionObserverJob: Job? = null
    private val isProcessingEvent = AtomicBoolean(false)
    private val eventMutex = Mutex()

    @Volatile
    private var lastAlertTimeMs = 0L

    private val securityReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            lifecycleScope.launch {
                val isActive = runCatching { repository.isProtectionActive.first() }.getOrDefault(false)
                if (!isActive) {
                    Log.d(TAG, "Protection is OFF. Ignoring event: ${intent.action}")
                    return@launch
                }

                when (intent.action) {
                    Intent.ACTION_USER_PRESENT -> {
                        Log.d(TAG, "Device unlocked successfully.")
                        handleSecurityEvent(isFailedAttempt = false)
                    }
                    ACTION_FAILED_UNLOCK -> {
                        Log.d(TAG, "Failed unlock attempt captured via broadcast.")
                        triggerFailedAttemptAlertDebounced()
                        handleSecurityEvent(isFailedAttempt = true)
                    }
                }
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        createNotificationChannels()
        observeProtectionStatusOnce()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        super.onStartCommand(intent, flags, startId)
        startForegroundServiceSafely()
        registerSecurityReceivers()

        when (intent?.action) {
            ACTION_FAILED_UNLOCK -> {
                lifecycleScope.launch {
                    val isActive = runCatching { repository.isProtectionActive.first() }.getOrDefault(false)
                    if (isActive) {
                        triggerFailedAttemptAlertDebounced()
                        handleSecurityEvent(isFailedAttempt = true)
                    }
                }
            }
            ACTION_START_IF_ACTIVE -> {
                lifecycleScope.launch {
                    val isActive = runCatching { repository.isProtectionActive.first() }.getOrDefault(false)
                    if (!isActive) {
                        stopServiceCleanly()
                    }
                }
            }
        }

        return START_STICKY
    }

    override fun onDestroy() {
        protectionObserverJob?.cancel()
        unregisterSecurityReceivers()
        super.onDestroy()
    }

    private fun stopServiceCleanly() {
        unregisterSecurityReceivers()
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun observeProtectionStatusOnce() {
        if (protectionObserverJob?.isActive == true) return
        protectionObserverJob = lifecycleScope.launch {
            repository.isProtectionActive.collect { isActive ->
                if (!isActive) {
                    stopServiceCleanly()
                }
            }
        }
    }

    private fun registerSecurityReceivers() {
        if (isReceiverRegistered) return
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_USER_PRESENT)
            addAction(ACTION_FAILED_UNLOCK)
        }
        ContextCompat.registerReceiver(
            this,
            securityReceiver,
            filter,
            ContextCompat.RECEIVER_EXPORTED
        )
        isReceiverRegistered = true
        Log.d(TAG, "Security receivers dynamically registered.")
    }

    private fun unregisterSecurityReceivers() {
        if (!isReceiverRegistered) return
        try {
            unregisterReceiver(securityReceiver)
        } catch (e: Exception) {
            Log.e(TAG, "Receiver unregister error", e)
        } finally {
            isReceiverRegistered = false
        }
    }

    private fun startForegroundServiceSafely() {
        val notification = createServiceNotification()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            try {
                startForeground(
                    NOTIFICATION_ID,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE or ServiceInfo.FOREGROUND_SERVICE_TYPE_CAMERA
                )
            } catch (_: Exception) {
                try {
                    startForeground(
                        NOTIFICATION_ID,
                        notification,
                        ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
                    )
                } catch (e: Exception) {
                    Log.e(TAG, "Failed starting foreground service on API 34+", e)
                }
            }
        } else {
            try {
                startForeground(NOTIFICATION_ID, notification)
            } catch (e: Exception) {
                Log.e(TAG, "Failed starting foreground service", e)
            }
        }
    }

    private fun createNotificationChannels() {
        val notificationManager = getSystemService(NotificationManager::class.java) ?: return

        val serviceChannel = NotificationChannel(
            CHANNEL_ID,
            "WTMP Protection Service",
            NotificationManager.IMPORTANCE_LOW
        )

        val alertChannel = NotificationChannel(
            ALERT_CHANNEL_ID,
            "WTMP Security Alerts",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "High priority notifications for failed unlock attempts"
            enableVibration(true)
        }

        notificationManager.createNotificationChannel(serviceChannel)
        notificationManager.createNotificationChannel(alertChannel)
    }

    private fun createServiceNotification(): Notification {
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("WTMP Security Monitoring Active")
            .setContentText("Listening for device unlock events...")
            .setSmallIcon(R.drawable.webcam_icon)
            .setLargeIcon(BitmapFactory.decodeResource(resources, R.drawable.webcam_icon))
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setOngoing(true)
            .build()
    }

    private fun triggerFailedAttemptAlertDebounced() {
        val now = System.currentTimeMillis()
        if (now - lastAlertTimeMs < ALERT_DEBOUNCE_MS) return
        lastAlertTimeMs = now
        showFailedAttemptNotification()
    }

    private fun showFailedAttemptNotification() {
        val notificationManager = getSystemService(NOTIFICATION_SERVICE) as? NotificationManager ?: return

        val launchIntent = packageManager.getLaunchIntentForPackage(packageName)?.apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            this,
            0,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val alertNotification = NotificationCompat.Builder(this, ALERT_CHANNEL_ID)
            .setContentTitle("Failed Unlock Attempt Detected")
            .setContentText("Another failed Attempt to unlock the Device")
            .setSmallIcon(R.drawable.webcam_icon)
            .setLargeIcon(BitmapFactory.decodeResource(resources, R.drawable.webcam_icon))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setDefaults(NotificationCompat.DEFAULT_ALL)
            .setContentIntent(pendingIntent)
            .setAutoCancel(true)
            .build()

        notificationManager.notify(ALERT_NOTIFICATION_ID, alertNotification)
    }

    private suspend fun capturePhotoWithRetry(lensFacing: Int): String? {
        return withTimeoutOrNull(4500L.milliseconds) {
            var path = capturePhotoForLens(lensFacing)
            var retries = 2
            while (path == null && retries > 0) {
                delay(300.milliseconds)
                Log.d(TAG, "Retrying capture for lens $lensFacing (remaining retries: $retries)...")
                path = capturePhotoForLens(lensFacing)
                retries--
            }
            path
        }
    }

    private fun handleSecurityEvent(isFailedAttempt: Boolean) {
        if (!isProcessingEvent.compareAndSet(false, true)) {
            Log.d(TAG, "Event processing already in progress. Skipping duplicate trigger.")
            return
        }

        lifecycleScope.launch {
            val eventStartTime = System.currentTimeMillis()
            try {
                eventMutex.withLock {
                    delay(150.milliseconds)

                    val isConcurrentSupported = Build.VERSION.SDK_INT >= Build.VERSION_CODES.R &&
                            packageManager.hasSystemFeature(PackageManager.FEATURE_CAMERA_CONCURRENT)

                    val frontPhotoPath: String?
                    val backPhotoPath: String?

                    if (isConcurrentSupported) {
                        Log.d(TAG, "Hardware supports concurrent camera. Capturing in parallel...")
                        val frontDeferred = async(Dispatchers.IO) {
                            capturePhotoWithRetry(CameraCharacteristics.LENS_FACING_FRONT)
                        }
                        val backDeferred = async(Dispatchers.IO) {
                            capturePhotoWithRetry(CameraCharacteristics.LENS_FACING_BACK)
                        }
                        frontPhotoPath = frontDeferred.await()
                        backPhotoPath = backDeferred.await()
                    } else {
                        Log.d(TAG, "Executing sequential dual capture with hardware release delay...")
                        frontPhotoPath = capturePhotoWithRetry(CameraCharacteristics.LENS_FACING_FRONT)
                        delay(350.milliseconds)
                        backPhotoPath = capturePhotoWithRetry(CameraCharacteristics.LENS_FACING_BACK)
                    }

                    val capturedLoc = runCatching {
                        CaptureLocationHelper.captureExactLocation(applicationContext)
                    }.getOrNull()

                    val eventType = if (isFailedAttempt) {
                        SecurityEventType.FAILED_UNLOCK
                    } else {
                        SecurityEventType.DEVICE_UNLOCKED
                    }

                    val initialEvent = SecurityEvent(
                        type = eventType,
                        timestamp = eventStartTime,
                        severity = if (isFailedAttempt) EventSeverity.HIGH else EventSeverity.MEDIUM,
                        evidencePath = frontPhotoPath ?: backPhotoPath,
                        secondaryEvidencePath = backPhotoPath,
                        latitude = capturedLoc?.latitude,
                        longitude = capturedLoc?.longitude,
                        locationName = capturedLoc?.locationName,
                        deviceState = if (isFailedAttempt) "Wrong PIN" else "Device Unlocked",
                        accessedApps = emptyList()
                    )

                    withContext(Dispatchers.IO) {
                        repository.saveEvent(initialEvent)
                        Log.d(TAG, "Security event saved: $initialEvent")

                        if (runCatching { repository.isAlarmEnabled.first() }.getOrDefault(false)) {
                            playAlarm()
                        }
                        if (runCatching { repository.isVibrationEnabled.first() }.getOrDefault(false)) {
                            vibrate()
                        }
                    }

                    if (!isFailedAttempt) {
                        lifecycleScope.launch(Dispatchers.IO) {
                            delay(20.seconds)
                            val apps = getLaunchedAppsAfterUnlock(eventStartTime)
                            if (apps.isNotEmpty()) {
                                val updatedEvent = initialEvent.copy(accessedApps = apps)
                                repository.saveEvent(updatedEvent)
                                Log.d(TAG, "Updated event with ${apps.size} apps")
                            }
                        }
                    }
                }
            } catch (e: Exception) {
                Log.e(TAG, "Error executing security event processing", e)
            } finally {
                isProcessingEvent.set(false)
            }
        }
    }

    private suspend fun getLaunchedAppsAfterUnlock(startTime: Long): List<AppUsageInfo> =
        withContext(Dispatchers.IO) {
            val usageStatsManager = getSystemService(USAGE_STATS_SERVICE) as? UsageStatsManager
                ?: return@withContext emptyList()

            val endTime = System.currentTimeMillis()
            val usageEvents = usageStatsManager.queryEvents(startTime, endTime)
            val appList = mutableListOf<AppUsageInfo>()

            val event = UsageEvents.Event()
            while (usageEvents.hasNextEvent()) {
                usageEvents.getNextEvent(event)
                if (event.eventType == UsageEvents.Event.ACTIVITY_RESUMED) {
                    val pkgName = event.packageName
                    if (pkgName != packageName && !pkgName.contains("launcher", ignoreCase = true)) {
                        try {
                            val appInfo = packageManager.getApplicationInfo(pkgName, 0)
                            val appName = packageManager.getApplicationLabel(appInfo).toString()
                            appList.add(
                                AppUsageInfo(
                                    packageName = pkgName,
                                    appName = appName,
                                    launchedTimestamp = event.timeStamp
                                )
                            )
                        } catch (e: Exception) {
                            Log.e(TAG, "Could not fetch app label for $pkgName", e)
                        }
                    }
                }
            }
            appList.distinctBy { it.packageName }
        }

    @SuppressLint("MissingPermission")
    private suspend fun capturePhotoForLens(lensFacing: Int): String? =
        suspendCancellableCoroutine { continuation ->
            var cameraDevice: CameraDevice? = null
            var imageReader: ImageReader? = null
            var backgroundThread: HandlerThread? = null

            fun cleanupResources() {
                runCatching { cameraDevice?.close() }
                runCatching { imageReader?.close() }
                runCatching { backgroundThread?.quitSafely() }
                cameraDevice = null
                imageReader = null
                backgroundThread = null
            }

            continuation.invokeOnCancellation {
                cleanupResources()
            }

            try {
                val cameraManager = getSystemService(CAMERA_SERVICE) as? CameraManager
                val cameraId = cameraManager?.cameraIdList?.firstOrNull { id ->
                    val characteristics = cameraManager.getCameraCharacteristics(id)
                    characteristics.get(CameraCharacteristics.LENS_FACING) == lensFacing
                } ?: cameraManager?.cameraIdList?.firstOrNull()

                if (cameraId == null) {
                    Log.e(TAG, "No camera found on device for lens $lensFacing")
                    cleanupResources()
                    if (continuation.isActive) continuation.resume(null)
                    return@suspendCancellableCoroutine
                }

                backgroundThread = HandlerThread("CameraBg_${lensFacing}_${System.currentTimeMillis()}").apply { start() }
                val backgroundHandler = Handler(backgroundThread!!.looper)

                imageReader = ImageReader.newInstance(640, 480, ImageFormat.JPEG, 1)

                val mediaDir = getExternalFilesDir(null)?.let {
                    File(it, "WTMP_Captures").apply { mkdirs() }
                }
                val outputDirectory = if (mediaDir != null && mediaDir.exists()) mediaDir else filesDir
                val lensPrefix = if (lensFacing == CameraCharacteristics.LENS_FACING_FRONT) "FRONT" else "BACK"
                val photoFile = File(
                    outputDirectory,
                    "${lensPrefix}_IMG_${SimpleDateFormat("yyyyMMdd_HHmmss_SSS", Locale.US).format(System.currentTimeMillis())}.jpg"
                )

                imageReader!!.setOnImageAvailableListener({ reader ->
                    var savedPath: String? = null
                    try {
                        reader.acquireLatestImage()?.use { image ->
                            val buffer = image.planes[0].buffer
                            val bytes = ByteArray(buffer.remaining())
                            buffer.get(bytes)
                            FileOutputStream(photoFile).use { it.write(bytes) }
                            savedPath = photoFile.absolutePath
                            Log.d(TAG, "Camera2 $lensPrefix photo saved: $savedPath")
                        }
                    } catch (e: Exception) {
                        Log.e(TAG, "Failed to save image for lens $lensFacing", e)
                    } finally {
                        cleanupResources()
                        if (continuation.isActive) continuation.resume(savedPath)
                    }
                }, backgroundHandler)

                cameraManager?.openCamera(cameraId, object : CameraDevice.StateCallback() {
                    override fun onOpened(camera: CameraDevice) {
                        cameraDevice = camera
                        val targetReader = imageReader ?: run {
                            cleanupResources()
                            if (continuation.isActive) continuation.resume(null)
                            return
                        }
                        try {
                            val captureBuilder = camera.createCaptureRequest(CameraDevice.TEMPLATE_STILL_CAPTURE).apply {
                                addTarget(targetReader.surface)
                                set(CaptureRequest.CONTROL_AF_MODE, CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_PICTURE)
                                val jpegRotation = if (lensFacing == CameraCharacteristics.LENS_FACING_FRONT) 270 else 90
                                set(CaptureRequest.JPEG_ORIENTATION, jpegRotation)
                            }

                            @Suppress("DEPRECATION")
                            camera.createCaptureSession(
                                listOf(targetReader.surface),
                                object : CameraCaptureSession.StateCallback() {
                                    override fun onConfigureFailed(session: CameraCaptureSession) {
                                        cleanupResources()
                                        if (continuation.isActive) continuation.resume(null)
                                    }

                                    override fun onConfigured(session: CameraCaptureSession) {
                                        try {
                                            session.capture(
                                                captureBuilder.build(),
                                                object : CameraCaptureSession.CaptureCallback() {
                                                },
                                                backgroundHandler
                                            )
                                        } catch (e: Exception) {
                                            Log.e(TAG, "Capture session execution failed for lens $lensFacing", e)
                                            cleanupResources()
                                            if (continuation.isActive) continuation.resume(null)
                                        }
                                    }
                                },
                                backgroundHandler
                            )
                        } catch (e: Exception) {
                            Log.e(TAG, "Session creation failed for lens $lensFacing", e)
                            cleanupResources()
                            if (continuation.isActive) continuation.resume(null)
                        }
                    }

                    override fun onDisconnected(camera: CameraDevice) {
                        cleanupResources()
                        if (continuation.isActive) continuation.resume(null)
                    }

                    override fun onError(camera: CameraDevice, error: Int) {
                        Log.e(TAG, "Camera device open error for lens $lensFacing: $error")
                        cleanupResources()
                        if (continuation.isActive) continuation.resume(null)
                    }
                }, backgroundHandler)
            } catch (e: Exception) {
                Log.e(TAG, "Fatal Camera2 background exception for lens $lensFacing", e)
                cleanupResources()
                if (continuation.isActive) continuation.resume(null)
            }
        }

    private fun playAlarm() {
        try {
            val notification = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
            val r = RingtoneManager.getRingtone(applicationContext, notification)
            r.play()
        } catch (e: Exception) {
            Log.e(TAG, "Failed to play alarm", e)
        }
    }

    private fun vibrate() {
        try {
            val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val vibratorManager = getSystemService(VIBRATOR_MANAGER_SERVICE) as? VibratorManager
                vibratorManager?.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                getSystemService(VIBRATOR_SERVICE) as? Vibrator
            }

            vibrator?.vibrate(VibrationEffect.createOneShot(500, VibrationEffect.DEFAULT_AMPLITUDE))
        } catch (e: Exception) {
            Log.e(TAG, "Vibration failed", e)
        }
    }

    companion object {
        private const val TAG = "MonitoringService"
        private const val CHANNEL_ID = "monitoring_channel"
        private const val ALERT_CHANNEL_ID = "wtmp_alert_channel"
        private const val NOTIFICATION_ID = 101
        private const val ALERT_NOTIFICATION_ID = 102
        private const val ALERT_DEBOUNCE_MS = 2000L

        const val ACTION_START_IF_ACTIVE = "com.sharjeel.wtmp.action.START_IF_ACTIVE"
        const val ACTION_FAILED_UNLOCK = "com.sharjeel.wtmp.action.FAILED_UNLOCK"
    }
}

class AdminReceiver : DeviceAdminReceiver() {
    @Deprecated("Deprecated in Java")
    override fun onPasswordFailed(context: Context, intent: Intent) {
        super.onPasswordFailed(context, intent)
        Log.d("AdminReceiver", "Device Admin detected failed password attempt")

        val serviceIntent = Intent(context, MonitoringService::class.java).apply {
            action = MonitoringService.ACTION_FAILED_UNLOCK
        }
        try {
            ContextCompat.startForegroundService(context, serviceIntent)
        } catch (e: Exception) {
            Log.e("AdminReceiver", "Failed starting foreground service", e)
        }
    }
}