package com.sharjeel.wtmp.ui.screens.settings

import android.content.Context
import android.util.Log
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.sharjeel.wtmp.repository.UserPreferencesRepository
import com.sharjeel.wtmp.ui.screens.history.SmtpAlertSender
import com.sharjeel.wtmp.ui.screens.history.SmtpConfig
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * CoroutineWorker responsible for automatically sending background email alerts
 * with captured evidence photos and location reports to the user's recipient address
 * using the user's configured sender credentials.
 */
@HiltWorker
class IntruderAlertWorker @AssistedInject constructor(
    @Assisted appContext: Context,
    @Assisted workerParams: WorkerParameters,
    private val userPreferencesRepository: UserPreferencesRepository
) : CoroutineWorker(appContext, workerParams) {

    companion object {
        private const val TAG = "IntruderAlertWorker"
        private const val MAX_RETRY_ATTEMPTS = 3

        private const val EMAIL_PREFS_NAME = "wtmp_email_alert_prefs"
        private const val KEY_PREFS_RECIPIENT = "alert_recipient_email"
        private const val KEY_PREFS_SENDER_EMAIL = "sender_email"
        private const val KEY_PREFS_SENDER_PASS = "sender_app_password"
        private const val KEY_PREFS_SMTP_HOST = "smtp_host"
        private const val KEY_PREFS_SMTP_PORT = "smtp_port"

        const val KEY_RECIPIENT_EMAIL = "recipient_email"
        const val KEY_INTERVAL = "interval"
        const val KEY_EVENT_ID = "event_id"
        const val KEY_EVENT_TYPE = "event_type"
        const val KEY_TIMESTAMP = "timestamp"
        const val KEY_LOCATION = "location"
        const val KEY_FRONT_PHOTO = "front_photo"
        const val KEY_BACK_PHOTO = "back_photo"
    }

    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        val prefs = applicationContext.getSharedPreferences(EMAIL_PREFS_NAME, Context.MODE_PRIVATE)
        Log.d(TAG, "IntruderAlertWorker started (attempt $runAttemptCount)")

        val recipient = inputData.getString(KEY_RECIPIENT_EMAIL)
            ?.trim()
            ?.ifBlank {
                runCatching { userPreferencesRepository.alertEmailRecipient.first() }
                    .getOrDefault("")
                    .trim()
            }
            ?.ifBlank {
                prefs.getString(KEY_PREFS_RECIPIENT, "").orEmpty().trim()
            }
            .orEmpty()

        if (recipient.isBlank()) {
            Log.w(TAG, "No recipient email configured; skipping background email dispatch.")
            return@withContext Result.success()
        }

        val interval = inputData.getString(KEY_INTERVAL) ?: "Instant"
        val eventId = inputData.getString(KEY_EVENT_ID).orEmpty()
        val eventType = inputData.getString(KEY_EVENT_TYPE).orEmpty().ifBlank { "Unauthorized Attempt" }

        val normalizedType = eventType.lowercase(Locale.getDefault())
        val isFailedAttempt = normalizedType.contains("fail") ||
                normalizedType.contains("wrong") ||
                normalizedType.contains("unauthorized") ||
                normalizedType.contains("intruder")

        if (!isFailedAttempt) {
            Log.d(TAG, "Skipping background email for non-failed eventType='$eventType'")
            return@withContext Result.success()
        }

        val cleanSender = runCatching { userPreferencesRepository.senderEmail.first() }
            .getOrDefault("")
            .trim()
            .ifBlank { prefs.getString(KEY_PREFS_SENDER_EMAIL, "").orEmpty().trim() }

        val cleanPassword = runCatching { userPreferencesRepository.senderAppPassword.first() }
            .getOrDefault("")
            .replace(" ", "")
            .trim()
            .ifBlank { prefs.getString(KEY_PREFS_SENDER_PASS, "").orEmpty().replace(" ", "").trim() }

        val host = runCatching { userPreferencesRepository.smtpHost.first() }
            .getOrDefault("")
            .trim()
            .ifBlank { prefs.getString(KEY_PREFS_SMTP_HOST, "smtp.gmail.com").orEmpty().trim() }
            .ifBlank { "smtp.gmail.com" }

        val port = runCatching { userPreferencesRepository.smtpPort.first() }
            .getOrElse { prefs.getInt(KEY_PREFS_SMTP_PORT, 587) }

        if (cleanSender.isBlank() || cleanPassword.isBlank()) {
            Log.e(TAG, "Sender email or app password is not configured in Settings; cannot dispatch SMTP email.")
            return@withContext Result.failure()
        }

        val timestamp = inputData.getLong(KEY_TIMESTAMP, System.currentTimeMillis())
        val location = inputData.getString(KEY_LOCATION).orEmpty().ifBlank { "Location unavailable" }
        val frontPhoto = inputData.getString(KEY_FRONT_PHOTO).orEmpty()
        val backPhoto = inputData.getString(KEY_BACK_PHOTO).orEmpty()

        val validPhotos = listOf(frontPhoto, backPhoto)
            .filter { it.isNotBlank() }
            .map { File(it) }
            .filter { it.exists() && it.isFile && it.length() > 0L }
            .distinctBy { it.absolutePath }

        val formattedTime = SimpleDateFormat("MMM dd, yyyy hh:mm:ss a", Locale.getDefault())
            .format(Date(timestamp))

        val emailBody = buildString {
            append("⚠️ WTMP Security Intruder Alert ($interval)\n\n")
            append("Event Type: $eventType\n")
            append("Timestamp: $formattedTime\n")
            append("Location: $location\n")
            append("Photo Evidence: ${validPhotos.size} photo(s) attached below\n")
            if (eventId.isNotBlank()) append("Report ID: $eventId\n")
            append("\nThis is an automated background alert from your WTMP Anti-Theft Security App.")
        }

        val subjectText = "🚨 WTMP Intruder Alert: $eventType ($formattedTime)"

        val smtpConfig = SmtpConfig(
            host = host,
            port = port.toString(),
            senderEmail = cleanSender,
            appPassword = cleanPassword,
            useStartTls = port != 465
        )

        Log.d(TAG, "Dispatching background automated email -> from=$cleanSender, to=$recipient, host=$host:$port, photos=${validPhotos.size}")

        val sendResult = SmtpAlertSender.sendAlertEmail(
            recipientEmail = recipient,
            subject = subjectText,
            bodyText = emailBody,
            attachmentPaths = validPhotos.map { it.absolutePath },
            config = smtpConfig
        )

        if (sendResult.isSuccess) {
            Log.d(TAG, "Automated background email sent successfully from $cleanSender to $recipient!")
            Result.success()
        } else {
            val error = sendResult.exceptionOrNull()
            Log.e(TAG, "Automated background email sending failed (attempt $runAttemptCount)", error)
            if (runAttemptCount < MAX_RETRY_ATTEMPTS) {
                Result.retry()
            } else {
                Result.failure()
            }
        }
    }
}