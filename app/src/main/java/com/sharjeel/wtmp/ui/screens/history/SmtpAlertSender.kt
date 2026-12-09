package com.sharjeel.wtmp.ui.screens.history

import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Date
import java.util.Properties
import javax.mail.Authenticator
import javax.mail.Message
import javax.mail.MessagingException
import javax.mail.PasswordAuthentication
import javax.mail.Session
import javax.mail.Transport
import javax.mail.internet.InternetAddress
import javax.mail.internet.MimeBodyPart
import javax.mail.internet.MimeMessage
import javax.mail.internet.MimeMultipart

data class SmtpConfig(
    val host: String = "smtp.gmail.com",
    val port: String = "587",
    val senderEmail: String = "",
    val appPassword: String = "",
    val useStartTls: Boolean = true
)

object SmtpAlertSender {

    private const val TAG = "SmtpAlertSender"

    // Fill in your sender Gmail address and 16-character App Password (without spaces)
    val defaultConfig = SmtpConfig(
        host = "smtp.gmail.com",
        port = "587",
        senderEmail = "",
        appPassword = "",
        useStartTls = true
    )

    suspend fun sendAlertEmail(
        recipientEmail: String,
        subject: String,
        bodyText: String,
        attachmentPaths: List<String>,
        config: SmtpConfig = defaultConfig
    ): Result<Unit> = withContext(Dispatchers.IO) {
        val cleanRecipient = recipientEmail.trim()
        val cleanSender = config.senderEmail.trim()
        val cleanPassword = config.appPassword.replace(" ", "").trim()

        if (cleanRecipient.isBlank()) {
            Log.e(TAG, "Recipient email is blank")
            return@withContext Result.failure(IllegalArgumentException("Recipient email is blank"))
        }
        if (cleanSender.isBlank() || cleanPassword.isBlank()) {
            Log.e(TAG, "SMTP senderEmail or appPassword is missing in SmtpConfig.")
            return@withContext Result.failure(IllegalStateException("SMTP sender credentials not configured"))
        }

        val validFiles = attachmentPaths
            .filter { it.isNotBlank() }
            .map { File(it) }
            .filter { it.exists() && it.isFile && it.length() > 0L }
            .distinctBy { it.absolutePath }

        val primaryPort = config.port.trim().ifBlank { "587" }
        val attemptConfigs = buildList {
            add(config.copy(port = primaryPort))
            if (config.host.contains("gmail", ignoreCase = true) && primaryPort == "587") {
                add(config.copy(port = "465", useStartTls = false))
            }
        }

        var lastError: Throwable? = null

        for ((index, attemptConfig) in attemptConfigs.withIndex()) {
            val result = attemptSend(
                cleanRecipient = cleanRecipient,
                cleanSender = cleanSender,
                cleanPassword = cleanPassword,
                subject = subject,
                bodyText = bodyText,
                validFiles = validFiles,
                config = attemptConfig
            )
            if (result.isSuccess) {
                if (index > 0) {
                    Log.d(TAG, "Succeeded on fallback SMTP port ${attemptConfig.port}")
                }
                return@withContext Result.success(Unit)
            } else {
                lastError = result.exceptionOrNull()
                Log.e(
                    TAG,
                    "SMTP send attempt ${index + 1} failed (${attemptConfig.host}:${attemptConfig.port}, tls=${attemptConfig.useStartTls}): ${lastError?.message}",
                    lastError
                )
            }
        }

        Result.failure(lastError ?: IllegalStateException("SMTP email delivery failed"))
    }

    private fun attemptSend(
        cleanRecipient: String,
        cleanSender: String,
        cleanPassword: String,
        subject: String,
        bodyText: String,
        validFiles: List<File>,
        config: SmtpConfig
    ): Result<Unit> {
        return try {
            val previousClassLoader = Thread.currentThread().contextClassLoader
            Thread.currentThread().contextClassLoader = SmtpAlertSender::class.java.classLoader

            try {
                val props = Properties().apply {
                    put("mail.smtp.auth", "true")
                    put("mail.smtp.host", config.host)
                    put("mail.smtp.port", config.port)
                    put("mail.smtp.connectiontimeout", "20000")
                    put("mail.smtp.timeout", "20000")
                    put("mail.smtp.writetimeout", "20000")
                    if (config.useStartTls) {
                        put("mail.smtp.starttls.enable", "true")
                        put("mail.smtp.starttls.required", "true")
                        put("mail.smtp.ssl.protocols", "TLSv1.2 TLSv1.3")
                    } else {
                        put("mail.smtp.ssl.enable", "true")
                        put("mail.smtp.ssl.protocols", "TLSv1.2 TLSv1.3")
                        put("mail.smtp.socketFactory.port", config.port)
                        put("mail.smtp.socketFactory.class", "javax.net.ssl.SSLSocketFactory")
                        put("mail.smtp.socketFactory.fallback", "false")
                    }
                }

                val session = Session.getInstance(props, object : Authenticator() {
                    override fun getPasswordAuthentication(): PasswordAuthentication {
                        return PasswordAuthentication(cleanSender, cleanPassword)
                    }
                })

                val message = MimeMessage(session).apply {
                    setFrom(InternetAddress(cleanSender))
                    setRecipients(Message.RecipientType.TO, InternetAddress.parse(cleanRecipient, false))
                    this.subject = subject
                    sentDate = Date()
                }

                var attachedCount = 0
                if (validFiles.isEmpty()) {
                    message.setText(bodyText, "utf-8")
                } else {
                    val multipart = MimeMultipart().apply {
                        val textPart = MimeBodyPart().apply {
                            setText(bodyText, "utf-8")
                        }
                        addBodyPart(textPart)

                        for (file in validFiles) {
                            val attached = runCatching {
                                val attachmentPart = MimeBodyPart()
                                attachmentPart.attachFile(file)
                                attachmentPart.fileName = file.name
                                addBodyPart(attachmentPart)
                            }.isSuccess
                            if (attached) {
                                attachedCount++
                            } else {
                                Log.w(TAG, "Skipping unreadable/unsupported attachment file: ${file.absolutePath}")
                            }
                        }
                    }

                    if (attachedCount > 0) {
                        message.setContent(multipart)
                    } else {
                        message.setText(bodyText, "utf-8")
                    }
                }
                Transport.send(message)
                Log.d(TAG, "SMTP alert email sent successfully to $cleanRecipient with $attachedCount attachment(s).")
                Result.success(Unit)
            } finally {
                Thread.currentThread().contextClassLoader = previousClassLoader
            }
        } catch (e: MessagingException) {
            Log.e(TAG, "SMTP MessagingException while sending to $cleanRecipient: ${e.message}", e)
            Result.failure(e)
        } catch (e: Exception) {
            Log.e(TAG, "Unexpected SMTP error while sending to $cleanRecipient: ${e.message}", e)
            Result.failure(e)
        }
    }
}