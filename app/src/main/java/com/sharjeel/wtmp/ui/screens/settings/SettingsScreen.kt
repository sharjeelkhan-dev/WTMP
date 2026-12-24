package com.sharjeel.wtmp.ui.screens.settings

import android.content.Intent
import android.content.res.Configuration
import android.util.Patterns
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.Collections
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.NearMe
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Sms
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.Tag
import androidx.compose.material.icons.filled.Vibration
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.core.net.toUri
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sharjeel.wtmp.R
import com.sharjeel.wtmp.ui.components.BentoCard
import com.sharjeel.wtmp.ui.screens.dashboard.DockedBottomNavBar
import com.sharjeel.wtmp.ui.theme.WTMPTheme

private val EmeraldPrimary = Color(0xFF059669)
private val SwitchActiveGreen = Color(0xFF10B981)
private val ErrorRed = Color(0xFFEF4444)

@Composable
fun SettingsScreen(
    viewModel: SettingsViewModel = hiltViewModel(),
    onNavigateBack: () -> Unit = {},
    onNavigateToHistory: () -> Unit = {},
    onNavigateToStats: () -> Unit = {}
) {
    val context = LocalContext.current
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    LaunchedEffect(Unit) {
        viewModel.feedbackMessage.collect { msg ->
            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
        }
    }

    SettingsContent(
        uiState = uiState,
        senderEmail = uiState.senderEmail,
        hasSenderPassword = uiState.hasSenderPassword,
        smtpHost = uiState.smtpHost,
        smtpPort = uiState.smtpPort,
        onNavigateBack = onNavigateBack,
        onNavigateToHistory = onNavigateToHistory,
        onNavigateToStats = onNavigateToStats,
        onThemeSelected = viewModel::updateTheme,
        onBiometricToggle = viewModel::updateBiometric,
        onAutoDeleteSelected = viewModel::updateAutoDeletePeriod,
        onAlarmToggle = viewModel::updateAlarm,
        onVibrationToggle = viewModel::updateVibration,
        onAntiTheftToggle = viewModel::updateAntiTheft,
        onCapturePhotoToggle = viewModel::updateCaptureIntruderPhoto,
        onCameraLensSelected = viewModel::updateCameraLens,
        onPhotosCountSelected = viewModel::updatePhotosPerAttempt,
        onWrongAttemptsSelected = viewModel::updateWrongAttemptsBeforeCapture,
        onCaptureOnUnlockToggle = viewModel::updateCaptureOnUnlock,
        onNotificationsToggle = viewModel::updateNotificationsEnabled,
        onIncludeLocationToggle = viewModel::updateIncludeLocation,
        onFakeCrashToggle = viewModel::updateFakeCrashScreen,
        onSimRemovalAlarmToggle = viewModel::updateSimRemovalAlarm,
        onLockQuickSettingsToggle = viewModel::updateLockQuickSettings,
        onSaveEmergencySmsNumber = viewModel::updateEmergencySmsNumber,
        onSaveAlertEmail = viewModel::saveAlertEmailAddress,
        onSaveSenderCredentials = viewModel::saveSenderCredentials,
        onClearSenderCredentials = viewModel::clearSenderCredentials,
        onClearData = viewModel::clearData
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsContent(
    uiState: SettingsUiState = SettingsUiState(),
    senderEmail: String = "",
    hasSenderPassword: Boolean = false,
    smtpHost: String = "smtp.gmail.com",
    smtpPort: String = "587",
    onNavigateBack: () -> Unit = {},
    onNavigateToHistory: () -> Unit = {},
    onNavigateToStats: () -> Unit = {},
    onThemeSelected: (String) -> Unit = {},
    onBiometricToggle: (Boolean) -> Unit = {},
    onAutoDeleteSelected: (Int) -> Unit = {},
    onAlarmToggle: (Boolean) -> Unit = {},
    onVibrationToggle: (Boolean) -> Unit = {},
    onAntiTheftToggle: (Boolean) -> Unit = {},
    onCapturePhotoToggle: (Boolean) -> Unit = {},
    onCameraLensSelected: (String) -> Unit = {},
    onPhotosCountSelected: (Int) -> Unit = {},
    onWrongAttemptsSelected: (Int) -> Unit = {},
    onCaptureOnUnlockToggle: (Boolean) -> Unit = {},
    onNotificationsToggle: (Boolean) -> Unit = {},
    onIncludeLocationToggle: (Boolean) -> Unit = {},
    onFakeCrashToggle: (Boolean) -> Unit = {},
    onSimRemovalAlarmToggle: (Boolean) -> Unit = {},
    onLockQuickSettingsToggle: (Boolean) -> Unit = {},
    onSaveEmergencySmsNumber: (String) -> Unit = {},
    onSaveAlertEmail: (String) -> Unit = {},
    onSaveSenderCredentials: (String, String, String, Int) -> Unit = { _, _, _, _ -> },
    onClearSenderCredentials: () -> Unit = {},
    onClearData: () -> Unit = {}
) {
    val context = LocalContext.current
    val isDark = isSystemInDarkTheme()
    val screenBg = if (isDark) Color(0xFF0F172A) else Color(0xFFF3F4F6)
    val cardBg = if (isDark) Color(0xFF1E293B) else Color.White
    val navBarPadding = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    var searchQuery by remember { mutableStateOf("") }
    val normalizedQuery = searchQuery.trim().lowercase()

    var showEmailDialog by remember { mutableStateOf(false) }
    var showSenderDialog by remember { mutableStateOf(false) }
    var showEmergencySmsDialog by remember { mutableStateOf(false) }
    var showCameraDialog by remember { mutableStateOf(false) }
    var showPhotosCountDialog by remember { mutableStateOf(false) }
    var showWrongAttemptsDialog by remember { mutableStateOf(false) }
    var showAutoDeleteDialog by remember { mutableStateOf(false) }
    var showThemeDialog by remember { mutableStateOf(false) }
    var showClearDataDialog by remember { mutableStateOf(false) }
    var infoDialogData by remember { mutableStateOf<Pair<String, String>?>(null) }

    fun matchesSearch(vararg keywords: String): Boolean {
        return normalizedQuery.isBlank() || keywords.any { it.lowercase().contains(normalizedQuery) }
    }

    val emailRowValue = if (uiState.alertEmailRecipient.isBlank()) {
        "Set email >"
    } else {
        "${uiState.alertEmailRecipient} >"
    }

    val senderRowValue = if (senderEmail.isBlank() || !hasSenderPassword) {
        "Set account >"
    } else {
        "$senderEmail >"
    }

    val emergencySmsRowValue = if (uiState.emergencySmsNumber.isBlank()) {
        "Set number >"
    } else {
        "${uiState.emergencySmsNumber} >"
    }

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            TopAppBar(
                modifier = Modifier.padding(horizontal = 6.dp),
                title = {},
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = screenBg
                )
            )
        },
        containerColor = screenBg,
        bottomBar = {
            DockedBottomNavBar(
                currentRoute = "settings",
                activityBadgeCount = uiState.unreadActivityCount,
                onRouteSelected = { route ->
                    when (route) {
                        "dashboard" -> onNavigateBack()
                        "history" -> onNavigateToHistory()
                        "stats" -> onNavigateToStats()
                    }
                }
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 4.dp, bottom = 100.dp + navBarPadding),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = "Settings",
                        style = MaterialTheme.typography.headlineLarge.copy(
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 32.sp,
                            letterSpacing = (-0.5).sp
                        ),
                        color = if (isDark) Color.White else Color(0xFF0F172A)
                    )

                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        placeholder = {
                            Text(
                                "Search",
                                style = MaterialTheme.typography.bodyMedium.copy(fontSize = 15.sp),
                                color = Color(0xFF94A3B8)
                            )
                        },
                        leadingIcon = {
                            Box(
                                modifier = Modifier.padding(start = 4.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    painter = painterResource(id = R.drawable.magnifying_glass_icon),
                                    contentDescription = null,
                                    tint = Color(0xFF94A3B8),
                                    modifier = Modifier.size(19.dp)
                                )
                            }
                        },
                        trailingIcon = {
                            if (searchQuery.isNotEmpty()) {
                                IconButton(onClick = { searchQuery = "" }) {
                                    Icon(
                                        imageVector = Icons.Default.Clear,
                                        contentDescription = "Clear search",
                                        tint = Color(0xFF94A3B8),
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = SwitchActiveGreen,
                            unfocusedBorderColor = Color.Transparent,
                            focusedContainerColor = cardBg,
                            unfocusedContainerColor = cardBg
                        ),
                        singleLine = true
                    )
                }
            }

            val searchHasResults = matchesSearch("profile", "account", "pro", "subscription", "wtmp") ||
                    matchesSearch("protection", "capture", "intruder", "photo", "camera", "attempts", "unlock", "anti-theft", "fingerprint", "power") ||
                    matchesSearch("sim", "swap", "alarm", "sms", "quick", "settings", "shade", "panel", "lock") ||
                    matchesSearch("alerts", "notifications", "alarm", "sound", "vibration", "sender", "smtp", "password", "recipient", "email", "location") ||
                    matchesSearch("backup", "storage", "drive", "delete", "theme", "appearance", "clear", "logs") ||
                    matchesSearch("privacy", "security", "lock", "biometric", "fingerprint", "face", "hide", "icon", "crash") ||
                    matchesSearch("support", "help", "rate", "privacy policy", "about")

            if (normalizedQuery.isNotBlank() && !searchHasResults) {
                item {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 40.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            painter = painterResource(id = R.drawable.magnifying_glass_icon),
                            contentDescription = null,
                            tint = Color(0xFF94A3B8),
                            modifier = Modifier.size(42.dp)
                        )
                        Text(
                            text = "No matching settings",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold, fontSize = 17.sp),
                            color = if (isDark) Color.White else Color(0xFF0F172A)
                        )
                        Text(
                            text = "Try searching for 'camera', 'email', 'alarm', or 'biometric'.",
                            style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp),
                            color = Color(0xFF64748B),
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }

            if (matchesSearch("profile", "account", "pro", "subscription", "wtmp")) {
                item {
                    BentoCard(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(20.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    infoDialogData = "WTMP Security Status" to
                                            "Active device security profile configured for local intrusion logging, background SMTP alerts, and biometric protection."
                                }
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                modifier = Modifier.weight(1f),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(42.dp)
                                        .clip(CircleShape)
                                        .background(Color(0xFF334155)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Person,
                                        contentDescription = null,
                                        tint = Color.White,
                                        modifier = Modifier.size(22.dp)
                                    )
                                }

                                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Text(
                                            text = "Security Profile",
                                            style = MaterialTheme.typography.titleMedium.copy(
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 15.sp
                                            ),
                                            color = if (isDark) Color.White else Color(0xFF0F172A)
                                        )

                                        Surface(
                                            color = EmeraldPrimary.copy(alpha = 0.15f),
                                            shape = RoundedCornerShape(6.dp)
                                        ) {
                                            Text(
                                                text = "ACTIVE",
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                                style = MaterialTheme.typography.labelSmall.copy(
                                                    fontWeight = FontWeight.ExtraBold,
                                                    fontSize = 10.sp
                                                ),
                                                color = EmeraldPrimary
                                            )
                                        }
                                    }

                                    Text(
                                        text = senderEmail.ifBlank { "SMTP & intrusion monitoring ready" },
                                        style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp),
                                        color = Color(0xFF64748B),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }

                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                contentDescription = null,
                                tint = Color(0xFF94A3B8),
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            }

            if (matchesSearch("protection", "capture", "intruder", "photo", "camera", "attempts", "unlock", "anti-theft", "fingerprint", "power")) {
                item {
                    SettingsSectionGroup(
                        title = "PROTECTION",
                        isDark = isDark,
                        footerText = "Photos are captured silently during security events. Anti-theft protection gates the power menu behind fingerprint verification."
                    ) {
                        SettingsSwitchRow(
                            icon = Icons.Default.CameraAlt,
                            iconBg = Color(0xFF007AFF),
                            title = "Capture intruder photo",
                            checked = uiState.captureIntruderPhoto,
                            onCheckedChange = onCapturePhotoToggle
                        )
                        SettingsDivider(isDark = isDark)
                        SettingsValueRow(
                            icon = Icons.Default.CameraAlt,
                            iconBg = Color(0xFF8E8E93),
                            title = "Camera",
                            value = "${uiState.cameraLens} >",
                            onClick = { showCameraDialog = true }
                        )
                        SettingsDivider(isDark = isDark)
                        SettingsValueRow(
                            icon = Icons.Default.Collections,
                            iconBg = Color(0xFF5856D6),
                            title = "Photos per attempt",
                            value = "${uiState.photosPerAttempt} >",
                            onClick = { showPhotosCountDialog = true }
                        )
                        SettingsDivider(isDark = isDark)
                        SettingsValueRow(
                            icon = Icons.Default.Tag,
                            iconBg = Color(0xFFFF9500),
                            title = "Wrong attempts before capture",
                            value = "${uiState.wrongAttemptsBeforeCapture} >",
                            onClick = { showWrongAttemptsDialog = true }
                        )
                        SettingsDivider(isDark = isDark)
                        SettingsSwitchRow(
                            icon = Icons.Default.LockOpen,
                            iconBg = EmeraldPrimary,
                            title = "Capture on successful unlock",
                            checked = uiState.captureOnUnlock,
                            onCheckedChange = onCaptureOnUnlockToggle
                        )
                        SettingsDivider(isDark = isDark)
                        SettingsSwitchRow(
                            icon = Icons.Default.Shield,
                            iconBg = Color(0xFF0F766E),
                            title = "Anti-theft power menu gate",
                            checked = uiState.isAntiTheftEnabled,
                            onCheckedChange = onAntiTheftToggle
                        )
                    }
                }
            }

            if (matchesSearch("sim", "swap", "alarm", "sms", "quick", "settings", "shade", "panel", "lock")) {
                item {
                    SettingsSectionGroup(
                        title = "LOCK SCREEN & SIM GUARD",
                        isDark = isDark,
                        footerText = "Auto-dismisses the Quick Settings panel on the lock screen and triggers siren/SMS alerts on SIM removal."
                    ) {
                        SettingsSwitchRow(
                            icon = Icons.Default.Lock,
                            iconBg = Color(0xFFDC2626),
                            title = "Lock quick settings on lock screen",
                            checked = uiState.isLockQuickSettingsEnabled,
                            onCheckedChange = onLockQuickSettingsToggle
                        )
                        SettingsDivider(isDark = isDark)
                        SettingsSwitchRow(
                            icon = Icons.AutoMirrored.Filled.VolumeUp,
                            iconBg = Color(0xFF8B5CF6),
                            title = "Siren alarm on SIM removal",
                            checked = uiState.isSimRemovalAlarmEnabled,
                            onCheckedChange = onSimRemovalAlarmToggle
                        )
                        SettingsDivider(isDark = isDark)
                        SettingsValueRow(
                            icon = Icons.Default.Sms,
                            iconBg = Color(0xFF16A34A),
                            title = "Emergency SMS number",
                            value = emergencySmsRowValue,
                            onClick = { showEmergencySmsDialog = true }
                        )
                    }
                }
            }

            if (matchesSearch("alerts", "notifications", "alarm", "sound", "vibration", "sender", "smtp", "password", "recipient", "email", "location")) {
                item {
                    SettingsSectionGroup(
                        title = "ALERTS",
                        isDark = isDark,
                        footerText = "Add your sender Gmail + 16-character App Password so alerts dispatch directly via SMTP."
                    ) {
                        SettingsSwitchRow(
                            icon = Icons.Default.Notifications,
                            iconBg = Color(0xFFFF3B30),
                            title = "Notifications",
                            checked = uiState.notificationsEnabled,
                            onCheckedChange = onNotificationsToggle
                        )
                        SettingsDivider(isDark = isDark)
                        SettingsSwitchRow(
                            icon = Icons.AutoMirrored.Filled.VolumeUp,
                            iconBg = Color(0xFFFF2D55),
                            title = "Alarm sound",
                            checked = uiState.isAlarmEnabled,
                            onCheckedChange = onAlarmToggle
                        )
                        SettingsDivider(isDark = isDark)
                        SettingsSwitchRow(
                            icon = Icons.Default.Vibration,
                            iconBg = Color(0xFFEA580C),
                            title = "Vibration alert",
                            checked = uiState.isVibrationEnabled,
                            onCheckedChange = onVibrationToggle
                        )
                        SettingsDivider(isDark = isDark)
                        SettingsValueRow(
                            icon = Icons.Default.Key,
                            iconBg = Color(0xFF0D9488),
                            title = "Sender account",
                            value = senderRowValue,
                            onClick = { showSenderDialog = true }
                        )
                        SettingsDivider(isDark = isDark)
                        SettingsValueRow(
                            icon = Icons.Default.Email,
                            iconBg = Color(0xFF007AFF),
                            title = "Recipient email",
                            value = emailRowValue,
                            onClick = { showEmailDialog = true }
                        )
                        SettingsDivider(isDark = isDark)
                        SettingsSwitchRow(
                            icon = Icons.Default.NearMe,
                            iconBg = Color(0xFF0284C7),
                            title = "Include location",
                            checked = uiState.includeLocation,
                            onCheckedChange = onIncludeLocationToggle
                        )
                    }
                }
            }

            if (matchesSearch("backup", "storage", "drive", "delete", "theme", "appearance", "clear", "logs")) {
                item {
                    SettingsSectionGroup(
                        title = "BACKUP & STORAGE",
                        isDark = isDark
                    ) {
                        SettingsValueRow(
                            icon = Icons.Default.Palette,
                            iconBg = Color(0xFF7C3AED),
                            title = "Theme",
                            value = "${uiState.themeMode} >",
                            onClick = { showThemeDialog = true }
                        )
                        SettingsDivider(isDark = isDark)
                        SettingsValueRow(
                            icon = Icons.Default.CloudDone,
                            iconBg = EmeraldPrimary,
                            title = "Google Drive",
                            value = "Local + Sync >",
                            onClick = {
                                infoDialogData = "Storage & Backup" to
                                        "Captured intruder photos and event records are stored locally in app storage and can be synced to Google Drive."
                            }
                        )
                        SettingsDivider(isDark = isDark)
                        SettingsValueRow(
                            icon = Icons.Default.History,
                            iconBg = Color(0xFF8E8E93),
                            title = "Auto-delete after",
                            value = "${uiState.autoDeletePeriod} days >",
                            onClick = { showAutoDeleteDialog = true }
                        )
                        SettingsDivider(isDark = isDark)
                        SettingsValueRow(
                            icon = Icons.Default.DeleteOutline,
                            iconBg = ErrorRed,
                            title = "Clear security history",
                            value = "Clear >",
                            onClick = { showClearDataDialog = true }
                        )
                        SettingsDivider(isDark = isDark)

                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(34.dp)
                                            .clip(RoundedCornerShape(9.dp))
                                            .background(Color(0xFF64748B)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Storage,
                                            contentDescription = null,
                                            tint = Color.White,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }

                                    Text(
                                        text = "Storage used",
                                        style = MaterialTheme.typography.bodyMedium.copy(
                                            fontWeight = FontWeight.Medium,
                                            fontSize = 15.sp
                                        ),
                                        color = if (isDark) Color.White else Color(0xFF0F172A)
                                    )
                                }

                                Text(
                                    text = uiState.storageText,
                                    style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.sp),
                                    color = Color(0xFF64748B)
                                )
                            }

                            LinearProgressIndicator(
                                progress = { uiState.storageProgress },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(5.dp)
                                    .clip(CircleShape),
                                color = EmeraldPrimary,
                                trackColor = if (isDark) Color(0xFF334155) else Color(0xFFE2E8F0)
                            )
                        }
                    }
                }
            }

            if (matchesSearch("privacy", "security", "lock", "biometric", "fingerprint", "face", "hide", "icon", "crash")) {
                item {
                    SettingsSectionGroup(
                        title = "PRIVACY & SECURITY",
                        isDark = isDark,
                        footerText = "Enable biometric lock to protect sensitive event history and settings."
                    ) {
                        SettingsSwitchRowWithValue(
                            icon = Icons.Default.Lock,
                            iconBg = EmeraldPrimary,
                            title = "App lock",
                            value = "Biometric",
                            checked = uiState.isBiometricEnabled,
                            onCheckedChange = onBiometricToggle
                        )
                        SettingsDivider(isDark = isDark)
                        SettingsSwitchRow(
                            icon = Icons.Default.Warning,
                            iconBg = Color(0xFFFF9500),
                            title = "Fake crash screen",
                            checked = uiState.fakeCrashScreen,
                            onCheckedChange = onFakeCrashToggle
                        )
                    }
                }
            }

            if (matchesSearch("support", "help", "rate", "privacy policy", "about")) {
                item {
                    SettingsSectionGroup(
                        title = "SUPPORT",
                        isDark = isDark
                    ) {
                        SettingsValueRowWithIcon(
                            title = "Help centre",
                            trailingIcon = Icons.Default.OpenInNew,
                            onClick = {
                                infoDialogData = "Help Centre & Setup Guide" to
                                        "1. PERMISSIONS & ADMIN\nEnable Device Admin and Camera permissions so WTMP can capture silent intruder evidence.\n\n2. AUTOMATIC SMTP ALERTS\nUnder Alerts, set your Sender Gmail + 16-character App Password (requires 2-Step Verification) and enter your Recipient Email.\n\n3. ANTI-THEFT & LOCK\nEnable Anti-Theft Power Menu Gate to require fingerprint verification before opening the power menu.\n\n4. QUICK SETTINGS LOCK\nEnable Lock quick settings on lock screen to auto-dismiss the shade while locked."
                            }
                        )
                        SettingsDivider(isDark = isDark)
                        SettingsValueRow(
                            title = "Rate WTMP",
                            value = ">",
                            onClick = {
                                val pkgName = context.packageName
                                try {
                                    val intent = Intent(Intent.ACTION_VIEW, "market://details?id=$pkgName".toUri()).apply {
                                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                    }
                                    context.startActivity(intent)
                                } catch (_: Exception) {
                                    try {
                                        val intent = Intent(Intent.ACTION_VIEW, "https://play.google.com/store/apps/details?id=$pkgName".toUri()).apply {
                                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                        }
                                        context.startActivity(intent)
                                    } catch (_: Exception) {
                                        Toast.makeText(context, "Thank you for using WTMP!", Toast.LENGTH_SHORT).show()
                                    }
                                }
                            }
                        )
                        SettingsDivider(isDark = isDark)
                        SettingsValueRow(
                            title = "Privacy policy",
                            value = ">",
                            onClick = {
                                infoDialogData = "Privacy Policy" to
                                        "WTMP respects your personal privacy:\n\n• Local Storage First: All captured intruder photos, device unlock logs, and location coordinates are stored strictly on your local device.\n\n• Zero Tracking: WTMP does not collect, track, sell, or share personal data with third parties or advertising networks.\n\n• Encrypted Email Dispatch: Email alerts are sent directly from your own configured SMTP sender account to your designated recipient.\n\n• Full Control: You can clear history or uninstall at any time."
                            }
                        )
                    }
                }
            }

            item {
                Text(
                    text = uiState.appVersionText,
                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp),
                    color = Color(0xFF94A3B8),
                    modifier = Modifier.fillMaxWidth(),
                    textAlign = TextAlign.Center
                )
            }
        }
    }

    if (showEmergencySmsDialog) {
        SetEmergencySmsDialog(
            currentNumber = uiState.emergencySmsNumber,
            onSave = { number ->
                onSaveEmergencySmsNumber(number)
                showEmergencySmsDialog = false
            },
            onDismiss = { showEmergencySmsDialog = false }
        )
    }

    if (showSenderDialog) {
        SetSenderAccountDialog(
            currentEmail = senderEmail,
            currentHost = smtpHost,
            currentPort = smtpPort,
            hasSavedPassword = hasSenderPassword,
            onSave = { email, password, host, port ->
                onSaveSenderCredentials(email, password, host, port)
                showSenderDialog = false
            },
            onClear = {
                onClearSenderCredentials()
                showSenderDialog = false
            },
            onDismiss = { showSenderDialog = false }
        )
    }

    if (showEmailDialog) {
        SetAlertEmailDialog(
            currentEmail = uiState.alertEmailRecipient,
            onSave = { email ->
                onSaveAlertEmail(email)
                showEmailDialog = false
            },
            onDismiss = { showEmailDialog = false }
        )
    }

    if (showCameraDialog) {
        SingleChoiceSettingsDialog(
            title = "Camera Lens",
            subtitle = "Choose which camera captures evidence on security events.",
            options = listOf("Front", "Back", "Both"),
            selectedOption = uiState.cameraLens,
            onSelect = { selected ->
                onCameraLensSelected(selected)
                showCameraDialog = false
            },
            onDismiss = { showCameraDialog = false }
        )
    }

    if (showPhotosCountDialog) {
        SingleChoiceSettingsDialog(
            title = "Photos Per Attempt",
            subtitle = "Select how many photos to capture per unauthorized attempt.",
            options = listOf("1", "2"),
            selectedOption = uiState.photosPerAttempt.toString(),
            labelFormatter = { if (it == "1") "1 photo" else "2 photos" },
            onSelect = { selected ->
                val count = selected.toIntOrNull()?.coerceIn(1, 2) ?: 2
                onPhotosCountSelected(count)
                showPhotosCountDialog = false
            },
            onDismiss = { showPhotosCountDialog = false }
        )
    }

    if (showWrongAttemptsDialog) {
        SingleChoiceSettingsDialog(
            title = "Wrong Attempts Before Capture",
            subtitle = "Trigger evidence capture after this many failed unlock attempts.",
            options = listOf("1", "2", "3", "5"),
            selectedOption = uiState.wrongAttemptsBeforeCapture.toString(),
            labelFormatter = { if (it == "1") "1 attempt" else "$it attempts" },
            onSelect = { selected ->
                val count = selected.toIntOrNull()?.coerceAtLeast(1) ?: 1
                onWrongAttemptsSelected(count)
                showWrongAttemptsDialog = false
            },
            onDismiss = { showWrongAttemptsDialog = false }
        )
    }

    if (showAutoDeleteDialog) {
        SingleChoiceSettingsDialog(
            title = "Auto-Delete After",
            subtitle = "Automatically remove older security events after selected days.",
            options = listOf("7", "14", "30", "60", "90"),
            selectedOption = uiState.autoDeletePeriod.toString(),
            labelFormatter = { "$it days" },
            onSelect = { selected ->
                val days = selected.toIntOrNull() ?: 30
                onAutoDeleteSelected(days)
                showAutoDeleteDialog = false
            },
            onDismiss = { showAutoDeleteDialog = false }
        )
    }

    if (showThemeDialog) {
        SingleChoiceSettingsDialog(
            title = "Theme Mode",
            subtitle = "Choose how WTMP appearance adapts to your device.",
            options = listOf("System", "Light", "Dark"),
            selectedOption = uiState.themeMode,
            onSelect = { selected ->
                onThemeSelected(selected)
                showThemeDialog = false
            },
            onDismiss = { showThemeDialog = false }
        )
    }

    if (showClearDataDialog) {
        val dialogBg = if (isDark) Color(0xFF1E293B) else Color.White
        val textColor = if (isDark) Color.White else Color(0xFF0F172A)
        val mutedColor = if (isDark) Color(0xFF94A3B8) else Color(0xFF64748B)

        Dialog(onDismissRequest = { showClearDataDialog = false }) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(24.dp),
                color = dialogBg,
                shadowElevation = 6.dp,
                tonalElevation = 0.dp
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 22.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = "Clear Security History?",
                        style = MaterialTheme.typography.titleLarge.copy(
                            fontWeight = FontWeight.Bold,
                            fontSize = 19.sp
                        ),
                        color = textColor
                    )
                    Text(
                        text = "This will remove recorded unlock and failed attempt logs from history. This action cannot be undone.",
                        style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.sp, lineHeight = 18.sp),
                        color = mutedColor
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TextButton(onClick = { showClearDataDialog = false }) {
                            Text("Cancel", color = mutedColor)
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Button(
                            onClick = {
                                showClearDataDialog = false
                                onClearData()
                            },
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = ErrorRed)
                        ) {
                            Text("Clear", color = Color.White, fontSize = 14.sp)
                        }
                    }
                }
            }
        }
    }

    if (infoDialogData != null) {
        val (title, message) = infoDialogData!!
        val dialogBg = if (isDark) Color(0xFF1E293B) else Color.White
        val textColor = if (isDark) Color.White else Color(0xFF0F172A)
        val mutedColor = if (isDark) Color(0xFF94A3B8) else Color(0xFF64748B)

        Dialog(onDismissRequest = { infoDialogData = null }) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(24.dp),
                color = dialogBg,
                shadowElevation = 6.dp,
                tonalElevation = 0.dp
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 22.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleLarge.copy(
                            fontWeight = FontWeight.Bold,
                            fontSize = 19.sp
                        ),
                        color = textColor
                    )
                    Text(
                        text = message,
                        style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.sp, lineHeight = 19.sp),
                        color = mutedColor
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End
                    ) {
                        Button(
                            onClick = { infoDialogData = null },
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = SwitchActiveGreen)
                        ) {
                            Text("OK", color = Color.White, fontSize = 14.sp)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SetEmergencySmsDialog(
    currentNumber: String,
    onSave: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val isDark = isSystemInDarkTheme()
    val dialogBg = if (isDark) Color(0xFF1E293B) else Color.White
    val textColor = if (isDark) Color.White else Color(0xFF0F172A)
    val mutedColor = if (isDark) Color(0xFF94A3B8) else Color(0xFF64748B)
    val fieldBg = if (isDark) Color(0xFF0F172A) else Color(0xFFF8FAFC)

    var draftNumber by remember(currentNumber) { mutableStateOf(currentNumber) }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(24.dp),
            color = dialogBg,
            shadowElevation = 6.dp,
            tonalElevation = 0.dp
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 22.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "Emergency SMS Number",
                    style = MaterialTheme.typography.titleLarge.copy(
                        fontWeight = FontWeight.Bold,
                        fontSize = 19.sp
                    ),
                    color = textColor
                )

                Text(
                    text = "Enter a trusted phone number for covert SIM removal or lockdown alerts.",
                    style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.sp, lineHeight = 18.sp),
                    color = mutedColor
                )

                OutlinedTextField(
                    value = draftNumber,
                    onValueChange = { draftNumber = it },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    placeholder = { Text("+923001234567", fontSize = 13.sp, color = mutedColor) },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = SwitchActiveGreen,
                        unfocusedBorderColor = Color.Transparent,
                        focusedContainerColor = fieldBg,
                        unfocusedContainerColor = fieldBg,
                        focusedTextColor = textColor,
                        unfocusedTextColor = textColor
                    )
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(onClick = onDismiss) {
                        Text("Cancel", color = mutedColor)
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Button(
                        onClick = { onSave(draftNumber) },
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = SwitchActiveGreen)
                    ) {
                        Text("Save", color = Color.White, fontSize = 14.sp)
                    }
                }
            }
        }
    }
}

@Composable
private fun SingleChoiceSettingsDialog(
    title: String,
    subtitle: String,
    options: List<String>,
    selectedOption: String,
    labelFormatter: (String) -> String = { it },
    onSelect: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val isDark = isSystemInDarkTheme()
    val dialogBg = if (isDark) Color(0xFF1E293B) else Color.White
    val groupCardBg = if (isDark) Color(0xFF162032) else Color(0xFFF8FAFC)
    val textColor = if (isDark) Color.White else Color(0xFF0F172A)
    val mutedColor = if (isDark) Color(0xFF94A3B8) else Color(0xFF64748B)
    val dividerColor = if (isDark) Color(0xFF334155) else Color(0xFFE2E8F0)

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(24.dp),
            color = dialogBg,
            shadowElevation = 6.dp,
            tonalElevation = 0.dp
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 22.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleLarge.copy(
                        fontWeight = FontWeight.Bold,
                        fontSize = 19.sp
                    ),
                    color = textColor
                )

                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.sp, lineHeight = 18.sp),
                    color = mutedColor
                )

                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    color = groupCardBg,
                    shadowElevation = 0.dp,
                    tonalElevation = 0.dp
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        options.forEachIndexed { index, option ->
                            val isSelected = selectedOption.equals(option, ignoreCase = true)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onSelect(option) }
                                    .padding(horizontal = 16.dp, vertical = 14.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = labelFormatter(option),
                                    style = MaterialTheme.typography.bodyMedium.copy(
                                        fontSize = 15.sp,
                                        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal
                                    ),
                                    color = textColor,
                                    modifier = Modifier.weight(1f)
                                )
                                if (isSelected) {
                                    Icon(
                                        imageVector = Icons.Default.Check,
                                        contentDescription = "Selected",
                                        tint = EmeraldPrimary,
                                        modifier = Modifier.size(19.dp)
                                    )
                                }
                            }
                            if (index < options.lastIndex) {
                                HorizontalDivider(
                                    modifier = Modifier.padding(horizontal = 16.dp),
                                    color = dividerColor,
                                    thickness = 1.dp
                                )
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    TextButton(onClick = onDismiss) {
                        Text("Cancel", color = mutedColor)
                    }
                }
            }
        }
    }
}

@Composable
private fun SetSenderAccountDialog(
    currentEmail: String,
    currentHost: String,
    currentPort: String,
    hasSavedPassword: Boolean,
    onSave: (String, String, String, Int) -> Unit,
    onClear: () -> Unit,
    onDismiss: () -> Unit
) {
    val isDark = isSystemInDarkTheme()
    val dialogBg = if (isDark) Color(0xFF1E293B) else Color.White
    val textColor = if (isDark) Color.White else Color(0xFF0F172A)
    val mutedColor = if (isDark) Color(0xFF94A3B8) else Color(0xFF64748B)
    val fieldBg = if (isDark) Color(0xFF0F172A) else Color(0xFFF8FAFC)

    var draftEmail by remember(currentEmail) { mutableStateOf(currentEmail) }
    var draftPassword by remember { mutableStateOf("") }
    var passwordVisible by remember { mutableStateOf(false) }
    var showAdvanced by remember { mutableStateOf(currentHost != "smtp.gmail.com" || currentPort != "587") }
    var draftHost by remember(currentHost) { mutableStateOf(currentHost.ifBlank { "smtp.gmail.com" }) }
    var draftPort by remember(currentPort) { mutableStateOf(currentPort.ifBlank { "587" }) }
    var errorText by remember { mutableStateOf<String?>(null) }
    var isSubmitting by remember { mutableStateOf(false) }

    LaunchedEffect(currentEmail, hasSavedPassword) {
        isSubmitting = false
    }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(24.dp),
            color = dialogBg,
            shadowElevation = 6.dp,
            tonalElevation = 0.dp
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 22.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "Sender Email Account",
                    style = MaterialTheme.typography.titleLarge.copy(
                        fontWeight = FontWeight.Bold,
                        fontSize = 19.sp
                    ),
                    color = textColor
                )

                Text(
                    text = if (hasSavedPassword) {
                        "Enter a new App Password below to replace the saved one, or update your sender address."
                    } else {
                        "Use a Gmail account with a 16-character App Password (2-Step Verification required)."
                    },
                    style = MaterialTheme.typography.bodyMedium.copy(
                        fontSize = 13.sp,
                        lineHeight = 18.sp
                    ),
                    color = mutedColor
                )

                OutlinedTextField(
                    value = draftEmail,
                    onValueChange = {
                        draftEmail = it
                        errorText = null
                    },
                    singleLine = true,
                    enabled = !isSubmitting,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                    placeholder = {
                        Text(
                            text = "sender@gmail.com",
                            fontSize = 13.sp,
                            color = mutedColor
                        )
                    },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = SwitchActiveGreen,
                        unfocusedBorderColor = Color.Transparent,
                        focusedContainerColor = fieldBg,
                        unfocusedContainerColor = fieldBg,
                        focusedTextColor = textColor,
                        unfocusedTextColor = textColor
                    )
                )

                OutlinedTextField(
                    value = draftPassword,
                    onValueChange = {
                        draftPassword = it
                        errorText = null
                    },
                    singleLine = true,
                    enabled = !isSubmitting,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    visualTransformation = if (passwordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                    placeholder = {
                        Text(
                            text = if (hasSavedPassword) "Saved (enter new to change)" else "16-character App Password",
                            fontSize = 13.sp,
                            color = mutedColor
                        )
                    },
                    trailingIcon = {
                        IconButton(onClick = { passwordVisible = !passwordVisible }) {
                            Icon(
                                imageVector = if (passwordVisible) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                contentDescription = if (passwordVisible) "Hide password" else "Show password",
                                tint = mutedColor,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = SwitchActiveGreen,
                        unfocusedBorderColor = Color.Transparent,
                        focusedContainerColor = fieldBg,
                        unfocusedContainerColor = fieldBg,
                        focusedTextColor = textColor,
                        unfocusedTextColor = textColor
                    )
                )

                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(enabled = !isSubmitting) { showAdvanced = !showAdvanced }
                        .padding(vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = "SMTP server settings",
                        style = MaterialTheme.typography.labelLarge.copy(fontSize = 12.sp),
                        color = EmeraldPrimary
                    )
                    Icon(
                        imageVector = if (showAdvanced) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                        contentDescription = null,
                        tint = EmeraldPrimary,
                        modifier = Modifier.size(18.dp)
                    )
                }

                if (showAdvanced) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedTextField(
                            value = draftHost,
                            onValueChange = { draftHost = it },
                            singleLine = true,
                            enabled = !isSubmitting,
                            placeholder = { Text("smtp.gmail.com", fontSize = 12.sp, color = mutedColor) },
                            modifier = Modifier.weight(1.7f),
                            shape = RoundedCornerShape(14.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = SwitchActiveGreen,
                                unfocusedBorderColor = Color.Transparent,
                                focusedContainerColor = fieldBg,
                                unfocusedContainerColor = fieldBg,
                                focusedTextColor = textColor,
                                unfocusedTextColor = textColor
                            )
                        )
                        OutlinedTextField(
                            value = draftPort,
                            onValueChange = { draftPort = it.filter { ch -> ch.isDigit() } },
                            singleLine = true,
                            enabled = !isSubmitting,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            placeholder = { Text("587", fontSize = 12.sp, color = mutedColor) },
                            modifier = Modifier.weight(0.9f),
                            shape = RoundedCornerShape(14.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = SwitchActiveGreen,
                                unfocusedBorderColor = Color.Transparent,
                                focusedContainerColor = fieldBg,
                                unfocusedContainerColor = fieldBg,
                                focusedTextColor = textColor,
                                unfocusedTextColor = textColor
                            )
                        )
                    }
                }

                if (errorText != null) {
                    Text(
                        text = errorText!!,
                        style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp),
                        color = ErrorRed
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (hasSavedPassword || currentEmail.isNotBlank()) {
                        TextButton(
                            onClick = {
                                if (!isSubmitting) {
                                    isSubmitting = true
                                    onClear()
                                }
                            },
                            enabled = !isSubmitting
                        ) {
                            Text("Clear", color = ErrorRed)
                        }
                    } else {
                        Spacer(modifier = Modifier.width(1.dp))
                    }

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        TextButton(
                            onClick = onDismiss,
                            enabled = !isSubmitting
                        ) {
                            Text("Cancel", color = mutedColor)
                        }
                        Spacer(modifier = Modifier.width(6.dp))
                        Button(
                            onClick = {
                                if (isSubmitting) return@Button
                                val cleanedEmail = draftEmail.trim()
                                val cleanedPassword = draftPassword.replace(" ", "").trim()
                                val portInt = draftPort.toIntOrNull() ?: 587

                                if (cleanedEmail.isBlank() || !Patterns.EMAIL_ADDRESS.matcher(cleanedEmail).matches()) {
                                    errorText = "Please enter a valid sender email address."
                                    return@Button
                                }
                                if (cleanedPassword.isBlank() && !hasSavedPassword) {
                                    errorText = "Please enter your App Password."
                                    return@Button
                                }
                                if (portInt !in 1..65535) {
                                    errorText = "Please enter a valid SMTP port (1–65535)."
                                    return@Button
                                }

                                isSubmitting = true
                                onSave(cleanedEmail, cleanedPassword, draftHost.trim(), portInt)
                            },
                            enabled = !isSubmitting,
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = SwitchActiveGreen)
                        ) {
                            Text("Save", color = Color.White, fontSize = 14.sp)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SetAlertEmailDialog(
    currentEmail: String,
    onSave: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val isDark = isSystemInDarkTheme()
    val dialogBg = if (isDark) Color(0xFF1E293B) else Color.White
    val textColor = if (isDark) Color.White else Color(0xFF0F172A)
    val mutedColor = if (isDark) Color(0xFF94A3B8) else Color(0xFF64748B)
    val fieldBg = if (isDark) Color(0xFF0F172A) else Color(0xFFF8FAFC)

    var draftEmail by remember(currentEmail) { mutableStateOf(currentEmail) }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(24.dp),
            color = dialogBg,
            shadowElevation = 6.dp,
            tonalElevation = 0.dp
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 22.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "Alert Email Address",
                    style = MaterialTheme.typography.titleLarge.copy(
                        fontWeight = FontWeight.Bold,
                        fontSize = 19.sp
                    ),
                    color = textColor
                )

                Text(
                    text = "Set the email address where security alerts are sent. Frequency is managed on the Home screen.",
                    style = MaterialTheme.typography.bodyMedium.copy(
                        fontSize = 13.sp,
                        lineHeight = 18.sp
                    ),
                    color = mutedColor
                )

                OutlinedTextField(
                    value = draftEmail,
                    onValueChange = { draftEmail = it },
                    singleLine = true,
                    placeholder = {
                        Text(
                            text = "your-email@gmail.com",
                            fontSize = 13.sp,
                            color = mutedColor
                        )
                    },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = SwitchActiveGreen,
                        unfocusedBorderColor = Color.Transparent,
                        focusedContainerColor = fieldBg,
                        unfocusedContainerColor = fieldBg,
                        focusedTextColor = textColor,
                        unfocusedTextColor = textColor
                    )
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(onClick = onDismiss) {
                        Text("Cancel", color = mutedColor)
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Button(
                        onClick = { onSave(draftEmail) },
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = SwitchActiveGreen)
                    ) {
                        Text("Save", color = Color.White, fontSize = 14.sp)
                    }
                }
            }
        }
    }
}

@Composable
fun SettingsSectionGroup(
    title: String,
    isDark: Boolean,
    footerText: String? = null,
    content: @Composable () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelMedium.copy(
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.8.sp,
                fontSize = 12.sp
            ),
            color = Color(0xFF64748B),
            modifier = Modifier.padding(horizontal = 2.dp)
        )

        BentoCard(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(20.dp)
        ) {
            Column(modifier = Modifier.padding(vertical = 2.dp)) {
                content()
            }
        }

        if (!footerText.isNullOrBlank()) {
            Text(
                text = footerText,
                style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp, lineHeight = 16.sp),
                color = Color(0xFF64748B),
                modifier = Modifier.padding(horizontal = 2.dp)
            )
        }
    }
}

@Composable
fun SettingsSwitchRow(
    icon: ImageVector,
    iconBg: Color,
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    val isDark = isSystemInDarkTheme()

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(RoundedCornerShape(9.dp))
                .background(iconBg),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(18.dp)
            )
        }
        Spacer(modifier = Modifier.width(12.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.bodyMedium.copy(
                fontWeight = FontWeight.Medium,
                fontSize = 15.sp
            ),
            color = if (isDark) Color.White else Color(0xFF0F172A),
            modifier = Modifier.weight(1f)
        )
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color.White,
                checkedTrackColor = SwitchActiveGreen,
                uncheckedThumbColor = Color.White,
                uncheckedTrackColor = Color(0xFFCBD5E1),
                uncheckedBorderColor = Color.Transparent
            )
        )
    }
}

@Composable
fun SettingsSwitchRowWithValue(
    icon: ImageVector,
    iconBg: Color,
    title: String,
    value: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    val isDark = isSystemInDarkTheme()

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(RoundedCornerShape(9.dp))
                .background(iconBg),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(18.dp)
            )
        }
        Spacer(modifier = Modifier.width(12.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.bodyMedium.copy(
                fontWeight = FontWeight.Medium,
                fontSize = 15.sp
            ),
            color = if (isDark) Color.White else Color(0xFF0F172A),
            modifier = Modifier.weight(1f)
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.sp),
            color = Color(0xFF64748B),
            modifier = Modifier.padding(end = 8.dp)
        )
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color.White,
                checkedTrackColor = SwitchActiveGreen,
                uncheckedThumbColor = Color.White,
                uncheckedTrackColor = Color(0xFFCBD5E1),
                uncheckedBorderColor = Color.Transparent
            )
        )
    }
}

@Composable
fun SettingsValueRow(
    icon: ImageVector? = null,
    iconBg: Color? = null,
    title: String,
    value: String,
    onClick: () -> Unit = {}
) {
    val isDark = isSystemInDarkTheme()

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (icon != null && iconBg != null) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(RoundedCornerShape(9.dp))
                    .background(iconBg),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(18.dp)
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
        }
        Text(
            text = title,
            style = MaterialTheme.typography.bodyMedium.copy(
                fontWeight = FontWeight.Medium,
                fontSize = 15.sp
            ),
            color = if (isDark) Color.White else Color(0xFF0F172A),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.sp),
            color = Color(0xFF64748B),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
fun SettingsValueRowWithIcon(
    title: String,
    trailingIcon: ImageVector,
    onClick: () -> Unit = {}
) {
    val isDark = isSystemInDarkTheme()

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.bodyMedium.copy(
                fontWeight = FontWeight.Medium,
                fontSize = 15.sp
            ),
            color = if (isDark) Color.White else Color(0xFF0F172A),
            modifier = Modifier.weight(1f)
        )
        Icon(
            imageVector = trailingIcon,
            contentDescription = null,
            tint = Color(0xFF64748B),
            modifier = Modifier.size(18.dp)
        )
    }
}

@Composable
fun SettingsDivider(isDark: Boolean) {
    HorizontalDivider(
        modifier = Modifier.padding(start = 62.dp, end = 16.dp),
        thickness = 1.dp,
        color = if (isDark) Color(0xFF334155) else Color(0xFFF1F5F9)
    )
}

@Preview(name = "Light Mode", showBackground = true)
@Preview(name = "Dark Mode", showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
fun SettingsScreenPreview() {
    WTMPTheme {
        SettingsContent()
    }
}