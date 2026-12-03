package com.example.support

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import com.example.config.DeveloperConfig
import com.example.model.SupportFeedbackCategory
import java.net.URLEncoder

sealed interface ExternalLaunchResult {
    data class OpenedForUserReview(val userNotice: String) : ExternalLaunchResult
    data class NoCompatibleApp(val fallbackMessage: String) : ExternalLaunchResult
}

/**
 * Builds properly encoded WhatsApp, Email, and external share intents using
 * DeveloperConfig as the single source of truth. Never automatically sends
 * messages and never falsely claims message/email delivery.
 */
object SupportIntentHelper {

    fun encodeUrlParam(value: String): String =
        URLEncoder.encode(value, Charsets.UTF_8.name()).replace("+", "%20")

    fun buildWhatsAppUrl(message: String): String {
        val clean = message.trim().ifBlank { DeveloperConfig.defaultWhatsAppMessage }
        return "${DeveloperConfig.whatsAppUrl}?text=${encodeUrlParam(clean)}"
    }

    fun buildMailtoUriString(
        subject: String = DeveloperConfig.defaultEmailSubject,
        body: String = ""
    ): String {
        val encodedSubject = encodeUrlParam(subject.trim().ifBlank { DeveloperConfig.defaultEmailSubject })
        val encodedBody = encodeUrlParam(body.trim())
        return buildString {
            append("mailto:${DeveloperConfig.supportEmail}?subject=$encodedSubject")
            if (encodedBody.isNotEmpty()) {
                append("&body=$encodedBody")
            }
        }
    }

    fun buildCategoryWhatsAppMessage(
        draft: FeedbackDraft,
        diagnostics: SanitizedDiagnosticReport?
    ): String = buildString {
        when (draft.category) {
            SupportFeedbackCategory.FEATURE_REQUEST -> {
                appendLine("Hi! I'd like to suggest a feature for ${DeveloperConfig.appName}.")
                appendLine()
                if (draft.title.isNotBlank()) appendLine("Title: ${draft.title.trim()}")
                appendLine("Feature suggestion:")
                appendLine(draft.description.trim())
            }
            SupportFeedbackCategory.BUG_REPORT -> {
                appendLine("Hi! I'd like to report a problem in ${DeveloperConfig.appName}.")
                appendLine()
                if (draft.title.isNotBlank()) appendLine("Issue: ${draft.title.trim()}")
                appendLine("Description:")
                appendLine(draft.description.trim())
                if (draft.stepsToReproduce.isNotBlank()) {
                    appendLine()
                    appendLine("Steps to reproduce:")
                    appendLine(draft.stepsToReproduce.trim())
                }
                if (draft.expectedBehavior.isNotBlank()) {
                    appendLine()
                    appendLine("Expected behavior: ${draft.expectedBehavior.trim()}")
                }
                if (draft.actualBehavior.isNotBlank()) {
                    appendLine("Actual behavior: ${draft.actualBehavior.trim()}")
                }
                appendLine("Frequency: ${draft.frequency.label}")
            }
            SupportFeedbackCategory.DESIGN_SUGGESTION -> {
                appendLine("Hi! I have a design suggestion for ${DeveloperConfig.appName}.")
                appendLine()
                if (draft.title.isNotBlank()) appendLine("Area: ${draft.title.trim()}")
                appendLine("Design suggestion:")
                appendLine(draft.description.trim())
            }
            SupportFeedbackCategory.GENERAL_FEEDBACK -> {
                appendLine("Hi! I'd like to share feedback about ${DeveloperConfig.appName}.")
                appendLine()
                if (draft.title.isNotBlank()) appendLine("Topic: ${draft.title.trim()}")
                appendLine("Feedback:")
                appendLine(draft.description.trim())
            }
        }
        if (diagnostics != null) {
            appendLine()
            append(diagnostics.toFormattedText())
        }
    }.trim()

    fun buildCategoryEmailBody(
        draft: FeedbackDraft,
        diagnostics: SanitizedDiagnosticReport?
    ): String = buildString {
        appendLine("Category: ${draft.category.label}")
        if (draft.title.isNotBlank()) {
            appendLine("Title: ${draft.title.trim()}")
        }
        appendLine()
        appendLine("Details:")
        appendLine(draft.description.trim())

        if (draft.category == SupportFeedbackCategory.BUG_REPORT) {
            if (draft.stepsToReproduce.isNotBlank()) {
                appendLine()
                appendLine("Steps to reproduce:")
                appendLine(draft.stepsToReproduce.trim())
            }
            if (draft.expectedBehavior.isNotBlank()) {
                appendLine()
                appendLine("Expected behavior:")
                appendLine(draft.expectedBehavior.trim())
            }
            if (draft.actualBehavior.isNotBlank()) {
                appendLine()
                appendLine("Actual behavior:")
                appendLine(draft.actualBehavior.trim())
            }
            appendLine()
            appendLine("Frequency: ${draft.frequency.label}")
        }

        if (diagnostics != null) {
            appendLine()
            append(diagnostics.toFormattedText())
        }
    }.trim()

    fun launchWhatsApp(context: Context, message: String = DeveloperConfig.defaultWhatsAppMessage): ExternalLaunchResult {
        val url = buildWhatsAppUrl(message)
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return runCatching {
            context.startActivity(intent)
            ExternalLaunchResult.OpenedForUserReview(
                "Opened WhatsApp link for ${DeveloperConfig.whatsAppNumber}. Review your message and send when ready."
            )
        }.getOrElse {
            ExternalLaunchResult.NoCompatibleApp(
                "WhatsApp or a web browser is unavailable. You can copy ${DeveloperConfig.whatsAppNumber} and your message below."
            )
        }
    }

    fun launchEmailTextOnly(
        context: Context,
        subject: String = DeveloperConfig.defaultEmailSubject,
        body: String = ""
    ): ExternalLaunchResult {
        val mailtoUri = Uri.parse(buildMailtoUriString(subject = subject, body = body))
        val intent = Intent(Intent.ACTION_SENDTO).apply {
            data = mailtoUri
            putExtra(Intent.EXTRA_EMAIL, arrayOf(DeveloperConfig.supportEmail))
            putExtra(Intent.EXTRA_SUBJECT, subject)
            if (body.isNotBlank()) {
                putExtra(Intent.EXTRA_TEXT, body)
            }
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return runCatching {
            context.startActivity(intent)
            ExternalLaunchResult.OpenedForUserReview(
                "Opened your email app addressed to ${DeveloperConfig.supportEmail}. Review and send manually."
            )
        }.getOrElse {
            ExternalLaunchResult.NoCompatibleApp(
                "No email application was found. Copy ${DeveloperConfig.supportEmail} and your message using the fallback actions."
            )
        }
    }

    /**
     * Shares an optional redacted screenshot attachment via secure FileProvider content URI
     * with temporary read permissions. Third-party apps do not uniformly guarantee keeping
     * both recipient and attachment together, so the caller should surface fallback copy actions.
     */
    fun launchEmailWithAttachment(
        context: Context,
        subject: String,
        body: String,
        attachmentUri: Uri
    ): ExternalLaunchResult {
        val sendIntent = Intent(Intent.ACTION_SEND).apply {
            type = "image/*"
            putExtra(Intent.EXTRA_EMAIL, arrayOf(DeveloperConfig.supportEmail))
            putExtra(Intent.EXTRA_SUBJECT, subject)
            putExtra(Intent.EXTRA_TEXT, body)
            putExtra(Intent.EXTRA_STREAM, attachmentUri)
            clipData = ClipData.newRawUri("Redacted screenshot", attachmentUri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = Intent.createChooser(sendIntent, "Send feedback with screenshot").apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        return runCatching {
            context.startActivity(chooser)
            ExternalLaunchResult.OpenedForUserReview(
                "Opened share sheet with your redacted screenshot. Verify recipient (${DeveloperConfig.supportEmail}) and attachment before sending."
            )
        }.getOrElse {
            ExternalLaunchResult.NoCompatibleApp(
                "No compatible app found to share the screenshot. Copy the developer email and message instead."
            )
        }
    }

    fun launchShareScreenshotSeparately(
        context: Context,
        attachmentUri: Uri,
        caption: String = ""
    ): ExternalLaunchResult {
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = "image/*"
            putExtra(Intent.EXTRA_STREAM, attachmentUri)
            if (caption.isNotBlank()) {
                putExtra(Intent.EXTRA_TEXT, caption)
            }
            clipData = ClipData.newRawUri("NurseFlow screenshot", attachmentUri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = Intent.createChooser(shareIntent, "Share redacted screenshot").apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        return runCatching {
            context.startActivity(chooser)
            ExternalLaunchResult.OpenedForUserReview(
                "Opened Android share sheet for your redacted screenshot. Choose your app and confirm before sending."
            )
        }.getOrElse {
            ExternalLaunchResult.NoCompatibleApp("No app available to share this image.")
        }
    }

    fun launchExternalHttpsUrl(context: Context, url: String, label: String): ExternalLaunchResult {
        val validUrl = DeveloperConfig.validExternalUrlOrNull(url)
            ?: return ExternalLaunchResult.NoCompatibleApp("$label link is not configured.")
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(validUrl)).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return runCatching {
            context.startActivity(intent)
            ExternalLaunchResult.OpenedForUserReview("Opened $label in your browser.")
        }.getOrElse {
            ExternalLaunchResult.NoCompatibleApp("No browser available to open $label. You can copy the link instead.")
        }
    }

    fun copyToClipboard(context: Context, label: String, text: String): Boolean {
        return runCatching {
            val manager = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                ?: return false
            manager.setPrimaryClip(ClipData.newPlainText(label, text))
            true
        }.getOrDefault(false)
    }
}
