package com.sharjeel.wtmp.service

import android.accessibilityservice.AccessibilityService
import android.annotation.SuppressLint
import android.app.KeyguardManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Color
import android.graphics.PixelFormat
import android.os.Build
import android.os.SystemClock
import android.util.Log
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.FrameLayout
import androidx.core.content.ContextCompat
import com.sharjeel.wtmp.domain.repository.SecurityRepository
import com.sharjeel.wtmp.repository.UserPreferencesRepository
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import javax.inject.Inject
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

/**
 * Accessibility Service for:
 * 1. Intercepting the system power menu and gating it behind fingerprint auth (PowerAuthActivity).
 * 2. Auto-dismissing Quick Settings / shade on the lock screen, signaling an alert hook,
 *    and best-effort reverting Airplane Mode via RootGuardController when rooted.
 */
@SuppressLint("AccessibilityPolicy")
@AndroidEntryPoint
class AntiTheftService : AccessibilityService() {

    // =================================================================
    // 1. INJECTED DEPENDENCIES & SCOPES
    // =================================================================

    @Inject
    lateinit var repository: SecurityRepository

    @Inject
    lateinit var userPreferencesRepository: UserPreferencesRepository

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var bypassJob: Job? = null
    private var overlayTimeoutJob: Job? = null
    private var rootRevertJob: Job? = null

    // =================================================================
    // STATE VARIABLES
    // =================================================================

    @Volatile
    private var isAntiTheftActive = false

    @Volatile
    private var isLockQuickSettingsEnabled = false

    @Volatile
    private var isBypassingInterception = false

    @Volatile
    private var isBiometricCheckInProgress = false

    @Volatile
    private var isReceiverRegistered = false

    @Volatile
    private var isRootAvailable = false

    @Volatile
    private var lastLaunchTimestampMs = 0L

    @Volatile
    private var lastQsDismissTimestampMs = 0L

    @Volatile
    private var lastQsAlertTimestampMs = 0L

    @Volatile
    private var lastRootRevertTimestampMs = 0L

    private var windowManager: WindowManager? = null
    private var keyguardManager: KeyguardManager? = null
    private var overlayView: View? = null
    private var isOverlayShowing = false
    private var qsShieldView: View? = null
    private var isQsShieldShowing = false

    // =================================================================
    // 2. BROADCAST RECEIVER
    // =================================================================

    private val authReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            when (intent?.action) {
                ACTION_AUTHENTICATED -> {
                    Log.d(TAG, "Fingerprint verified -> Showing Power Menu")
                    isBiometricCheckInProgress = false
                    showSystemPowerMenu()
                }
                ACTION_AUTH_CANCELLED -> {
                    Log.d(TAG, "Fingerprint cancelled/failed -> Keeping Power Menu locked")
                    isBiometricCheckInProgress = false
                    removeLockOverlay()
                }
                ACTION_RESET_STATE -> {
                    Log.d(TAG, "Anti-Theft State Reset")
                    bypassJob?.cancel()
                    overlayTimeoutJob?.cancel()
                    rootRevertJob?.cancel()
                    isBiometricCheckInProgress = false
                    isBypassingInterception = false
                    removeLockOverlay()
                    removeQsTopShield()
                }
            }
        }
    }

    // =================================================================
    // 3. SERVICE LIFECYCLE
    // =================================================================

    override fun onServiceConnected() {
        super.onServiceConnected()
        Log.d(TAG, "Service Connected")
        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager
        keyguardManager = getSystemService(KEYGUARD_SERVICE) as KeyguardManager

        serviceScope.launch(Dispatchers.IO) {
            isRootAvailable = RootGuardController.isRootAvailable()
            Log.d(TAG, "Root availability check: $isRootAvailable")
        }

        if (!isReceiverRegistered) {
            val filter = IntentFilter().apply {
                addAction(ACTION_AUTHENTICATED)
                addAction(ACTION_AUTH_CANCELLED)
                addAction(ACTION_RESET_STATE)
            }
            ContextCompat.registerReceiver(
                this,
                authReceiver,
                filter,
                ContextCompat.RECEIVER_NOT_EXPORTED
            )
            isReceiverRegistered = true
        }

        serviceScope.launch {
            combine(
                repository.isAntiTheftEnabled,
                userPreferencesRepository.isLockQuickSettingsEnabled
            ) { antiTheft, lockQs -> antiTheft to lockQs }
                .distinctUntilChanged()
                .collect { (antiTheft, lockQs) ->
                    isAntiTheftActive = antiTheft
                    isLockQuickSettingsEnabled = lockQs

                    if (lockQs && keyguardManager?.isKeyguardLocked == true) {
                        showQsTopShield()
                    } else {
                        removeQsTopShield()
                    }

                    if (!antiTheft && !lockQs) {
                        bypassJob?.cancel()
                        overlayTimeoutJob?.cancel()
                        rootRevertJob?.cancel()
                        isBiometricCheckInProgress = false
                        isBypassingInterception = false
                        removeLockOverlay()
                        removeQsTopShield()
                    }
                }
        }
    }

    override fun onInterrupt() {}

    override fun onDestroy() {
        super.onDestroy()
        bypassJob?.cancel()
        overlayTimeoutJob?.cancel()
        rootRevertJob?.cancel()
        if (isReceiverRegistered) {
            try {
                unregisterReceiver(authReceiver)
            } catch (_: Exception) {}
            isReceiverRegistered = false
        }
        removeLockOverlay()
        removeQsTopShield()
        serviceScope.cancel()
    }

    // =================================================================
    // 4. ACCESSIBILITY EVENT HANDLING
    // =================================================================

    override fun onAccessibilityEvent(event: AccessibilityEvent) {
        if (!isAntiTheftActive && !isLockQuickSettingsEnabled) return
        if (isBypassingInterception) return

        val packageName = event.packageName?.toString().orEmpty()
        val className = event.className?.toString().orEmpty()

        // Ignore WTMP's own windows so opening the app never self-triggers
        if (packageName == this.packageName) return

        val isLocked = keyguardManager?.isKeyguardLocked == true

        // 1. Lock Quick Settings on Lock Screen (state + content + window changes)
        if (isLockQuickSettingsEnabled && isLocked) {
            if (!isQsShieldShowing) showQsTopShield()
            val isShadeEvent = packageName == "com.android.systemui" &&
                    (event.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED ||
                            event.eventType == AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED ||
                            event.eventType == AccessibilityEvent.TYPE_WINDOWS_CHANGED)
            if (isShadeEvent && isQuickSettingsOpen(packageName, className)) {
                dismissQuickSettingsShade()
                onQuickSettingsAttempt()
                return
            }
        } else if (isQsShieldShowing) {
            removeQsTopShield()
        }

        if (!isAntiTheftActive) return

        // 2. Power Menu Interception -> Fingerprint Gate
        if (event.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED && !isBiometricCheckInProgress) {
            if (isSystemPowerMenu(packageName, className)) {
                Log.d(TAG, "Power Menu Intercepted -> Requesting Fingerprint")
                isBiometricCheckInProgress = true
                dismissSystemPowerDialog()
                showTouchShieldAndLaunchPowerAuth()
            }
        }
    }

    // =================================================================
    // 5. POWER MENU, QUICK SETTINGS & OVERLAY OPERATIONS
    // =================================================================

    private fun showSystemPowerMenu() {
        bypassJob?.cancel()
        bypassJob = serviceScope.launch {
            isBypassingInterception = true
            removeLockOverlay()
            removeQsTopShield()

            delay(350.milliseconds)

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                val success = performGlobalAction(GLOBAL_ACTION_POWER_DIALOG)
                Log.d(TAG, "Power Dialog Action Success: $success")
            }

            delay(10.seconds)
            isBypassingInterception = false
        }
    }

    private fun dismissSystemPowerDialog() {
        performGlobalAction(GLOBAL_ACTION_BACK)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            performGlobalAction(GLOBAL_ACTION_DISMISS_NOTIFICATION_SHADE)
        }
    }

    private fun dismissQuickSettingsShade() {
        val now = SystemClock.elapsedRealtime()
        if (now - lastQsDismissTimestampMs < QS_DISMISS_DEBOUNCE_MS) return
        lastQsDismissTimestampMs = now

        var dismissed = false
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            dismissed = performGlobalAction(GLOBAL_ACTION_DISMISS_NOTIFICATION_SHADE)
        }
        if (!dismissed) {
            performGlobalAction(GLOBAL_ACTION_BACK)
        }
    }

    private fun onQuickSettingsAttempt() {
        val now = SystemClock.elapsedRealtime()
        if (now - lastQsAlertTimestampMs < QS_ALERT_COOLDOWN_MS) return
        lastQsAlertTimestampMs = now

        Log.w(TAG, "Quick Settings / shade attempt detected on lock screen")
        sendBroadcast(
            Intent(ACTION_QS_ATTEMPTED).apply {
                setPackage(packageName)
            }
        )
        scheduleRootAirplaneRevert()
    }

    private fun scheduleRootAirplaneRevert() {
        val now = SystemClock.elapsedRealtime()
        if (now - lastRootRevertTimestampMs < ROOT_REVERT_COOLDOWN_MS) return
        lastRootRevertTimestampMs = now

        rootRevertJob?.cancel()
        rootRevertJob = serviceScope.launch(Dispatchers.IO) {
            val available = RootGuardController.isRootAvailable()
            isRootAvailable = available
            if (!available) return@launch

            val reverted = RootGuardController.disableAirplaneModeIfRooted()
            Log.d(TAG, "Root Airplane Mode revert result: $reverted")
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun showQsTopShield() {
        if (isQsShieldShowing) return
        val wm = windowManager ?: return
        val shieldHeightPx = (resources.displayMetrics.density * 72).toInt().coerceAtLeast(120)

        runCatching {
            @Suppress("DEPRECATION")
            val flags = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                    WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                    WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED

            val params = WindowManager.LayoutParams(
                WindowManager.LayoutParams.MATCH_PARENT,
                shieldHeightPx,
                WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                flags,
                PixelFormat.TRANSLUCENT
            ).apply {
                gravity = Gravity.TOP or Gravity.START
            }

            val view = FrameLayout(this).apply {
                setBackgroundColor(Color.TRANSPARENT)
                setOnTouchListener { _, _ ->
                    dismissQuickSettingsShade()
                    onQuickSettingsAttempt()
                    true
                }
            }

            qsShieldView = view
            wm.addView(view, params)
            isQsShieldShowing = true
        }.onFailure { e ->
            Log.w(TAG, "QS top shield skipped: ${e.message}")
            qsShieldView = null
            isQsShieldShowing = false
        }
    }

    private fun removeQsTopShield() {
        val view = qsShieldView ?: run {
            isQsShieldShowing = false
            return
        }
        try {
            windowManager?.removeViewImmediate(view)
        } catch (_: Exception) {
            try {
                windowManager?.removeView(view)
            } catch (_: Exception) {}
        } finally {
            qsShieldView = null
            isQsShieldShowing = false
        }
    }

    private fun showTouchShieldAndLaunchPowerAuth() {
        if (!isOverlayShowing) {
            runCatching {
                @Suppress("DEPRECATION")
                val flags = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                        WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                        WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED

                val params = WindowManager.LayoutParams(
                    WindowManager.LayoutParams.MATCH_PARENT,
                    WindowManager.LayoutParams.MATCH_PARENT,
                    WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                    flags,
                    PixelFormat.TRANSLUCENT
                ).apply {
                    gravity = Gravity.FILL
                }

                val transparentView = FrameLayout(this).apply {
                    setBackgroundColor(Color.TRANSPARENT)
                }

                overlayView = transparentView
                windowManager?.addView(overlayView, params)
                isOverlayShowing = true
            }.onFailure { e ->
                Log.e(TAG, "Shield failed", e)
                overlayView = null
                isOverlayShowing = false
            }
        }

        launchPowerAuthActivity()

        overlayTimeoutJob?.cancel()
        overlayTimeoutJob = serviceScope.launch {
            delay(500.milliseconds)
            removeLockOverlay()
        }
    }

    fun removeLockOverlay() {
        overlayTimeoutJob?.cancel()
        overlayTimeoutJob = null
        val view = overlayView ?: run {
            isOverlayShowing = false
            return
        }
        try {
            windowManager?.removeViewImmediate(view)
        } catch (_: Exception) {
            try {
                windowManager?.removeView(view)
            } catch (_: Exception) {}
        } finally {
            overlayView = null
            isOverlayShowing = false
        }
    }

    // =================================================================
    // 6. HELPER METHODS
    // =================================================================

    private fun isQuickSettingsOpen(packageName: String, className: String): Boolean {
        if (packageName != "com.android.systemui") return false

        val qsMarkers = listOf(
            "QuickSettings",
            "QsPanel",
            "QSPanel",
            "QuickStatusBar",
            "NotificationShade",
            "ShadeWindow"
        )
        if (qsMarkers.any { className.contains(it, ignoreCase = true) }) {
            return true
        }

        val root = rootInActiveWindow ?: return false
        return try {
            val viewId = root.viewIdResourceName.orEmpty()
            if (viewId.contains("quick_settings", true) ||
                viewId.contains("qs_panel", true)
            ) {
                return true
            }
            hasQuickSettingsDescendant(root)
        } finally {
            @Suppress("DEPRECATION")
            root.recycle()
        }
    }

    private fun hasQuickSettingsDescendant(node: AccessibilityNodeInfo): Boolean {
        val queue = ArrayDeque<AccessibilityNodeInfo>()
        queue.add(node)
        var visited = 0

        while (queue.isNotEmpty() && visited < 80) {
            val current = queue.removeFirst()
            visited++
            val id = current.viewIdResourceName.orEmpty()
            if (id.contains("qs_footer", true) ||
                id.contains("quick_settings_panel", true) ||
                id.contains("tile_label", true)
            ) {
                return true
            }
            for (i in 0 until current.childCount) {
                current.getChild(i)?.let { queue.add(it) }
            }
        }
        return false
    }

    private fun isSystemPowerMenu(packageName: String, className: String): Boolean {
        val powerPackages = setOf(
            "android",
            "com.android.systemui",
            "com.samsung.android.app.poweroff",
            "com.samsung.android.systemui",
            "com.miui.securitycenter",
            "com.android.settings",
            "com.coloros.powermenu"
        )
        if (
            !powerPackages.contains(packageName) &&
            !packageName.contains("power", ignoreCase = true) &&
            !packageName.contains("systemui", ignoreCase = true)
        ) {
            return false
        }

        val powerClasses = setOf(
            "com.android.server.policy.GlobalActions",
            "com.android.systemui.globalactions.GlobalActionsDialog",
            "com.android.systemui.globalactions.GlobalActionsDialogLite",
            "com.samsung.android.app.poweroff.PowerOffActivity",
            "com.android.internal.policy.impl.GlobalActions",
            "Shutdown",
            "Restart",
            "PowerUI",
            "GlobalActions",
            "PowerOff",
            "PowerMenu"
        )

        return powerClasses.any { className.contains(it, ignoreCase = true) }
    }

    private fun canLaunchNow(): Boolean {
        val now = SystemClock.elapsedRealtime()
        if (now - lastLaunchTimestampMs < LAUNCH_DEBOUNCE_MS) return false
        lastLaunchTimestampMs = now
        return true
    }

    private fun launchPowerAuthActivity() {
        if (!canLaunchNow()) return
        runCatching {
            val intent = Intent(this, PowerAuthActivity::class.java).apply {
                @Suppress("DEPRECATION")
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                        Intent.FLAG_ACTIVITY_CLEAR_TOP or
                        Intent.FLAG_ACTIVITY_SINGLE_TOP or
                        Intent.FLAG_ACTIVITY_NO_ANIMATION or
                        Intent.FLAG_ACTIVITY_EXCLUDE_FROM_RECENTS
            }
            startActivity(intent)
        }.onFailure { e ->
            Log.e(TAG, "Failed to launch PowerAuthActivity", e)
            isBiometricCheckInProgress = false
        }
    }

    // =================================================================
    // 7. CONSTANTS & ACTION KEYS
    // =================================================================

    companion object {
        private const val TAG = "AntiTheftService"
        private const val LAUNCH_DEBOUNCE_MS = 1200L
        private const val QS_DISMISS_DEBOUNCE_MS = 80L
        private const val QS_ALERT_COOLDOWN_MS = 5000L
        private const val ROOT_REVERT_COOLDOWN_MS = 4000L
        const val ACTION_AUTHENTICATED = "com.sharjeel.wtmp.ACTION_AUTHENTICATED"
        const val ACTION_AUTH_CANCELLED = "com.sharjeel.wtmp.ACTION_AUTH_CANCELLED"
        const val ACTION_RESET_STATE = "com.sharjeel.wtmp.ACTION_RESET_STATE"
        const val ACTION_QS_ATTEMPTED = "com.sharjeel.wtmp.ACTION_QS_ATTEMPTED"
    }
}