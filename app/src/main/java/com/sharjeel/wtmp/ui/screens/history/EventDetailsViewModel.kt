package com.sharjeel.wtmp.ui.screens.history

import android.app.Activity
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.webkit.MimeTypeMap
import androidx.core.content.FileProvider
import androidx.core.net.toUri
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.google.firebase.ai.GenerativeModel
import com.sharjeel.wtmp.domain.repository.SecurityRepository
import com.sharjeel.wtmp.domain.service.AiSecurityService
import com.sharjeel.wtmp.model.AiEventAnalysis
import com.sharjeel.wtmp.model.SecurityEvent
import com.sharjeel.wtmp.model.SecurityEventType
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import javax.inject.Inject

data class EventLocationInfo(
    val title: String,
    val address: String,
    val latitude: Double,
    val longitude: Double
)

@HiltViewModel
class EventDetailsViewModel @Inject constructor(
    @ApplicationContext private val appContext: Context,
    private val repository: SecurityRepository,
    private val aiSecurityService: AiSecurityService,
    private val dualCameraCaptureManager: DualCameraCaptureManager,
    private val generativeModel: GenerativeModel?
) : ViewModel() {

    private val _event = MutableStateFlow<SecurityEvent?>(null)
    val event: StateFlow<SecurityEvent?> = _event.asStateFlow()

    private val _frontPhotoPath = MutableStateFlow<String?>(null)
    val frontPhotoPath: StateFlow<String?> = _frontPhotoPath.asStateFlow()

    private val _backPhotoPath = MutableStateFlow<String?>(null)
    val backPhotoPath: StateFlow<String?> = _backPhotoPath.asStateFlow()

    private val _isCapturingDualCamera = MutableStateFlow(false)
    val isCapturingDualCamera: StateFlow<Boolean> = _isCapturingDualCamera.asStateFlow()

    private val _locationInfo = MutableStateFlow(
        EventLocationInfo(
            title = "Location unavailable",
            address = "No GPS coordinates recorded for this event",
            latitude = 0.0,
            longitude = 0.0
        )
    )
    val locationInfo: StateFlow<EventLocationInfo> = _locationInfo.asStateFlow()

    private val _aiAnalysis = MutableStateFlow<AiEventAnalysis?>(null)
    val aiAnalysis: StateFlow<AiEventAnalysis?> = _aiAnalysis.asStateFlow()

    private val _isAiLoading = MutableStateFlow(false)
    val isAiLoading: StateFlow<Boolean> = _isAiLoading.asStateFlow()

    private val _aiError = MutableStateFlow<String?>(null)
    val aiError: StateFlow<String?> = _aiError.asStateFlow()

    private val _knownPersonName = MutableStateFlow<String?>(null)
    val knownPersonName: StateFlow<String?> = _knownPersonName.asStateFlow()

    private val _uiMessage = MutableSharedFlow<String>(extraBufferCapacity = 1)
    val uiMessage: SharedFlow<String> = _uiMessage.asSharedFlow()

    private val _allEvents = MutableStateFlow<List<SecurityEvent>>(emptyList())
    private var currentIndex = -1

    init {
        viewModelScope.launch {
            repository.getAllEvents().collect { events ->
                _allEvents.value = events

                val current = _event.value
                if (current != null) {
                    val updated = events.find { it.id == current.id }
                    if (updated != null && updated != current) {
                        _event.value = updated
                        syncPhotosFromEvent(updated)
                        syncLocationFromEvent(updated)
                    }
                }

                updateCurrentIndex()
            }
        }
    }

    fun loadEvent(eventId: String) {
        viewModelScope.launch {
            val fetchedEvent = repository.getEventById(eventId)
            _event.value = fetchedEvent
            _aiAnalysis.value = null
            _aiError.value = null
            _knownPersonName.value = null
            if (fetchedEvent != null) {
                syncPhotosFromEvent(fetchedEvent)
                syncLocationFromEvent(fetchedEvent)
            } else {
                _frontPhotoPath.value = null
                _backPhotoPath.value = null
                resetLocationInfo()
            }
            updateCurrentIndex()
        }
    }

    fun captureFrontAndBackPhotos(lifecycleOwner: LifecycleOwner) {
        if (_isCapturingDualCamera.value) return
        viewModelScope.launch {
            _isCapturingDualCamera.value = true
            val result = dualCameraCaptureManager.captureFrontAndBackPhotos(lifecycleOwner)
            _isCapturingDualCamera.value = false

            if (!result.frontPhotoPath.isNullOrBlank()) {
                _frontPhotoPath.value = result.frontPhotoPath
            }
            if (!result.backPhotoPath.isNullOrBlank()) {
                _backPhotoPath.value = result.backPhotoPath
            }

            val capturedCount = listOfNotNull(result.frontPhotoPath, result.backPhotoPath).size
            when (capturedCount) {
                2 -> _uiMessage.tryEmit("Front & back camera photos captured.")
                1 -> _uiMessage.tryEmit(
                    "Captured 1 photo (${result.errorMessage ?: "second camera unavailable"})."
                )
                else -> _uiMessage.tryEmit(
                    result.errorMessage ?: "Unable to capture photos from front/back camera."
                )
            }
        }
    }

    fun navigateToPrevious() {
        if (_allEvents.value.isNotEmpty() && currentIndex > 0) {
            currentIndex--
            val next = _allEvents.value[currentIndex]
            _event.value = next
            _aiAnalysis.value = null
            _aiError.value = null
            _knownPersonName.value = null
            syncPhotosFromEvent(next)
            syncLocationFromEvent(next)
        }
    }

    fun navigateToNext() {
        if (_allEvents.value.isNotEmpty() && currentIndex < _allEvents.value.lastIndex) {
            currentIndex++
            val next = _allEvents.value[currentIndex]
            _event.value = next
            _aiAnalysis.value = null
            _aiError.value = null
            _knownPersonName.value = null
            syncPhotosFromEvent(next)
            syncLocationFromEvent(next)
        }
    }

    fun deleteEvent(event: SecurityEvent) {
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                listOfNotNull(event.evidencePath, event.secondaryEvidencePath, _frontPhotoPath.value, _backPhotoPath.value)
                    .distinct()
                    .forEach { path ->
                        val file = File(path)
                        if (file.exists()) {
                            file.delete()
                        }
                    }
            }
            repository.deleteEvent(event)
            _uiMessage.tryEmit("Report deleted.")
        }
    }

    fun markAsKnownPerson(name: String) {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) {
            _uiMessage.tryEmit("Please enter a name first.")
            return
        }
        _knownPersonName.value = trimmed
        _locationInfo.value = _locationInfo.value.copy(title = trimmed)
        _uiMessage.tryEmit("Marked as known person: $trimmed")
    }

    fun updatePinnedCoordinates(lat: Double, lng: Double) {
        val formattedAddress = String.format(Locale.US, "%.4f, %.4f", lat, lng)
        _locationInfo.value = _locationInfo.value.copy(
            address = formattedAddress,
            latitude = lat,
            longitude = lng
        )
    }

    fun savePhotosToGallery(event: SecurityEvent) {
        viewModelScope.launch {
            val savedCount = withContext(Dispatchers.IO) {
                val paths = listOfNotNull(
                    _frontPhotoPath.value ?: event.evidencePath,
                    _backPhotoPath.value ?: event.secondaryEvidencePath
                ).distinct()

                var count = 0
                paths.forEachIndexed { idx, path ->
                    if (path.isBlank()) return@forEachIndexed
                    val sourceFile = File(path)
                    if (!sourceFile.exists() || !sourceFile.isFile) return@forEachIndexed

                    val extension = MimeTypeMap.getFileExtensionFromUrl(Uri.fromFile(sourceFile).toString())
                        .orEmpty()
                        .lowercase(Locale.ROOT)
                        .ifBlank { "jpg" }
                    val mimeType = MimeTypeMap.getSingleton()
                        .getMimeTypeFromExtension(extension) ?: "image/jpeg"
                    val lensTag = if (idx == 0) "FRONT" else "BACK"
                    val displayName = "WTMP_${event.id}_${lensTag}_${System.currentTimeMillis()}.$extension"

                    val resolver = appContext.contentResolver
                    val contentValues = ContentValues().apply {
                        put(MediaStore.Images.Media.DISPLAY_NAME, displayName)
                        put(MediaStore.Images.Media.MIME_TYPE, mimeType)
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                            put(
                                MediaStore.Images.Media.RELATIVE_PATH,
                                "${Environment.DIRECTORY_PICTURES}/WTMP"
                            )
                            put(MediaStore.Images.Media.IS_PENDING, 1)
                        }
                    }

                    val targetUri = resolver.insert(
                        MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                        contentValues
                    ) ?: return@forEachIndexed

                    try {
                        resolver.openOutputStream(targetUri)?.use { output ->
                            FileInputStream(sourceFile).use { input ->
                                input.copyTo(output)
                            }
                        }
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                            contentValues.clear()
                            contentValues.put(MediaStore.Images.Media.IS_PENDING, 0)
                            resolver.update(targetUri, contentValues, null, null)
                        }
                        count++
                    } catch (_: Exception) {
                        resolver.delete(targetUri, null, null)
                    }
                }
                count
            }

            if (savedCount > 0) {
                _uiMessage.tryEmit("Saved $savedCount photo(s) to gallery.")
            } else {
                _uiMessage.tryEmit("No captured photos found to save.")
            }
        }
    }

    fun shareReport(context: Context, event: SecurityEvent) {
        val formattedTime = SimpleDateFormat("MMM dd, yyyy 'at' hh:mm:ss a", Locale.getDefault())
            .format(Date(event.timestamp))
        val statusLabel = when (event.type) {
            SecurityEventType.FAILED_UNLOCK -> "Failed Unlock"
            SecurityEventType.UNEXPECTED_UNLOCK -> "Unexpected Unlock"
            SecurityEventType.DEVICE_UNLOCKED -> "Device Unlocked"
            else -> "Security Event"
        }
        val stateText = event.deviceState.takeIf { it.isNotBlank() } ?: "Recorded state"
        val loc = _locationInfo.value
        val personLine = _knownPersonName.value?.let { "\nKnown Person: $it" }.orEmpty()

        val summaryText = buildString {
            append("WTMP Security Report\n")
            append("Event: $statusLabel\n")
            append("Time: $formattedTime\n")
            append("Device State: $stateText\n")
            append("Location: ${loc.title} (${loc.address} | ${loc.latitude}, ${loc.longitude})")
            append(personLine)
            _aiAnalysis.value?.let { analysis ->
                append("\nAI Category: ${analysis.category} (${analysis.riskLevel})")
                if (analysis.explanation.isNotBlank()) {
                    append("\nAnalysis: ${analysis.explanation}")
                }
            }
        }

        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, "WTMP Security Report - $statusLabel")
            putExtra(Intent.EXTRA_TEXT, summaryText)
        }

        val attachPath = listOfNotNull(_frontPhotoPath.value, _backPhotoPath.value, event.evidencePath, event.secondaryEvidencePath)
            .firstOrNull { it.isNotBlank() && File(it).exists() }

        if (attachPath != null) {
            val file = File(attachPath)
            val authority = "${context.packageName}.fileprovider"
            val contentUri = runCatching {
                FileProvider.getUriForFile(context, authority, file)
            }.getOrNull()

            if (contentUri != null) {
                shareIntent.type = "image/*"
                shareIntent.putExtra(Intent.EXTRA_STREAM, contentUri)
                shareIntent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
        }

        val chooser = Intent.createChooser(shareIntent, "Share Security Report").apply {
            if (context !is Activity) {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        }
        runCatching {
            context.startActivity(chooser)
        }.onFailure {
            _uiMessage.tryEmit("Unable to open share sheet.")
        }
    }

    fun openLocationInMaps(context: Context, info: EventLocationInfo = _locationInfo.value) {
        val label = Uri.encode("${info.title} - ${info.address}")
        val geoUri =
            "geo:${info.latitude},${info.longitude}?q=${info.latitude},${info.longitude}($label)".toUri()
        val geoIntent = Intent(Intent.ACTION_VIEW, geoUri).apply {
            if (context !is Activity) {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        }

        val webUri = "[https://www.google.com/maps/search/?api=1&query=$](https://www.google.com/maps/search/?api=1&query=$){info.latitude},${info.longitude}".toUri()
        val webIntent = Intent(Intent.ACTION_VIEW, webUri).apply {
            if (context !is Activity) {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        }

        runCatching {
            context.startActivity(geoIntent)
        }.recoverCatching {
            context.startActivity(webIntent)
        }.onFailure {
            _uiMessage.tryEmit("Unable to open Maps on this device.")
        }
    }

    fun analyzeEvent() {
        val currentEvent = _event.value ?: return

        viewModelScope.launch {
            _isAiLoading.value = true
            _aiError.value = null
            try {
                val primaryImagePath = withContext(Dispatchers.IO) {
                    listOfNotNull(
                        _frontPhotoPath.value,
                        currentEvent.evidencePath,
                        _backPhotoPath.value,
                        currentEvent.secondaryEvidencePath
                    ).firstOrNull { path ->
                        path.isNotBlank() && File(path).let { it.exists() && it.isFile && it.length() > 0L }
                    }
                }

                val secondaryImagePath = withContext(Dispatchers.IO) {
                    listOfNotNull(
                        _backPhotoPath.value,
                        currentEvent.secondaryEvidencePath
                    ).firstOrNull { path ->
                        path.isNotBlank() &&
                                path != primaryImagePath &&
                                File(path).let { it.exists() && it.isFile && it.length() > 0L }
                    }
                }

                if (primaryImagePath == null) {
                    val message = "Captured evidence image not found on device."
                    _aiError.value = message
                    _uiMessage.tryEmit(message)
                    _aiAnalysis.value = createEventLogFallbackAnalysis(
                        event = currentEvent,
                        hasImage = false
                    )
                    return@launch
                }

                val eventForVision = currentEvent.copy(
                    evidencePath = primaryImagePath,
                    secondaryEvidencePath = secondaryImagePath
                )

                if (generativeModel == null) {
                    val message = "AI vision model is not available."
                    _aiError.value = message
                    _uiMessage.tryEmit(message)
                    _aiAnalysis.value = createEventLogFallbackAnalysis(
                        event = eventForVision,
                        hasImage = true
                    )
                    return@launch
                }

                val liveAnalysis = withContext(Dispatchers.IO) {
                    aiSecurityService.analyzeEventWithVision(eventForVision)
                }

                if (liveAnalysis != null) {
                    _aiAnalysis.value = liveAnalysis
                } else {
                    val message = "Unable to generate AI visual analysis right now."
                    _aiError.value = message
                    _uiMessage.tryEmit(message)
                    _aiAnalysis.value = createEventLogFallbackAnalysis(
                        event = eventForVision,
                        hasImage = true
                    )
                }
            } catch (e: Exception) {
                val message = e.localizedMessage?.takeIf { it.isNotBlank() }
                    ?: "Failed to run AI visual analysis."
                _aiError.value = message
                _uiMessage.tryEmit(message)
                _aiAnalysis.value = createEventLogFallbackAnalysis(
                    event = currentEvent,
                    hasImage = !currentEvent.evidencePath.isNullOrBlank()
                )
            } finally {
                _isAiLoading.value = false
            }
        }
    }

    private fun syncPhotosFromEvent(event: SecurityEvent) {
        val primary = event.evidencePath?.takeIf { it.isNotBlank() }
        if (primary != null) {
            _frontPhotoPath.value = primary
            val explicitBack = event.secondaryEvidencePath?.takeIf { it.isNotBlank() && it != primary }
            if (explicitBack != null) {
                _backPhotoPath.value = explicitBack
                return
            }
            val parentDir = File(primary).parentFile
            val candidateBack = parentDir?.listFiles()
                ?.filter { f ->
                    f.isFile &&
                            f.absolutePath != primary &&
                            (f.name.contains("BACK", ignoreCase = true) ||
                                    f.name.contains("REAR", ignoreCase = true))
                }
                ?.maxByOrNull { it.lastModified() }
            if (candidateBack != null) {
                _backPhotoPath.value = candidateBack.absolutePath
            }
        } else {
            _frontPhotoPath.value = null
            _backPhotoPath.value = event.secondaryEvidencePath?.takeIf { it.isNotBlank() }
        }
    }

    private fun resetLocationInfo() {
        _locationInfo.value = EventLocationInfo(
            title = "Location unavailable",
            address = "No GPS coordinates recorded for this event",
            latitude = 0.0,
            longitude = 0.0
        )
    }

    private fun syncLocationFromEvent(event: SecurityEvent) {
        val lat = event.latitude
        val lng = event.longitude
        if (lat != null && lng != null) {
            val title = event.locationName?.takeIf { it.isNotBlank() } ?: "Recorded Location"
            val address = String.format(Locale.US, "%.5f, %.5f", lat, lng)
            _locationInfo.value = EventLocationInfo(
                title = title,
                address = address,
                latitude = lat,
                longitude = lng
            )
            return
        }

        val coordRegex = Regex("""(-?\d+\.\d+)\s*,\s*(-?\d+\.\d+)""")
        val match = coordRegex.find(event.deviceState)
        if (match != null) {
            val parsedLat = match.groupValues[1].toDoubleOrNull()
            val parsedLng = match.groupValues[2].toDoubleOrNull()
            if (parsedLat != null && parsedLng != null) {
                _locationInfo.value = EventLocationInfo(
                    title = event.locationName?.takeIf { it.isNotBlank() } ?: "Recorded Location",
                    address = String.format(Locale.US, "%.5f, %.5f", parsedLat, parsedLng),
                    latitude = parsedLat,
                    longitude = parsedLng
                )
                return
            }
        }

        resetLocationInfo()
    }

    private fun createEventLogFallbackAnalysis(
        event: SecurityEvent,
        hasImage: Boolean
    ): AiEventAnalysis {
        val isUnlockSuccess =
            event.type == SecurityEventType.DEVICE_UNLOCKED ||
                    event.type == SecurityEventType.UNEXPECTED_UNLOCK

        val formattedTime = SimpleDateFormat("MMM dd, yyyy 'at' hh:mm:ss a", Locale.getDefault())
            .format(Date(event.timestamp))

        val stateDetail = event.deviceState.takeIf { it.isNotBlank() }
            ?: if (isUnlockSuccess) "Device unlock event recorded" else "Failed unlock attempt recorded"

        val explanationText = if (isUnlockSuccess) {
            "A device unlock event ($stateDetail) was logged on $formattedTime."
        } else {
            "A failed unlock event ($stateDetail) was logged on $formattedTime."
        }

        val riskText = when (event.type) {
            SecurityEventType.FAILED_UNLOCK -> "High"
            SecurityEventType.UNEXPECTED_UNLOCK -> "Medium"
            SecurityEventType.DEVICE_UNLOCKED -> "Low"
            else -> "Medium"
        }

        val categoryText = when (event.type) {
            SecurityEventType.FAILED_UNLOCK -> "Failed Unlock Event"
            SecurityEventType.UNEXPECTED_UNLOCK -> "Unexpected Unlock Event"
            SecurityEventType.DEVICE_UNLOCKED -> "Device Unlock Event"
            else -> "Security Event"
        }

        val recommendationText = if (isUnlockSuccess) {
            "Confirm you initiated the unlock at $formattedTime."
        } else {
            "Verify whether you attempted to unlock the device at $formattedTime and check security settings if unrecognized."
        }

        val subjectDescriptionText = if (hasImage) {
            "Subject image is attached to this event, but visual forensics could not complete."
        } else {
            "No captured subject image is available in this event log."
        }

        return AiEventAnalysis(
            explanation = explanationText,
            riskLevel = riskText,
            category = categoryText,
            recommendation = recommendationText,
            intruderDescription = subjectDescriptionText
        )
    }

    private fun updateCurrentIndex() {
        val current = _event.value
        if (current != null && _allEvents.value.isNotEmpty()) {
            currentIndex = _allEvents.value.indexOfFirst { it.id == current.id }
        }
    }
}