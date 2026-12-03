package com.example.config

import com.example.model.SupportFeedbackCategory

/**
 * Single authoritative, strongly typed developer contact and attribution configuration
 * for NurseFlow. Public developer contact details live here rather than in user profiles
 * or editable runtime documents, preventing accidental overrides or broken "Unset" states.
 */
object DeveloperConfig {
    const val appName: String = "NurseFlow"
    const val developerName: String = "Keeth Franc Malcolm"
    const val supportEmail: String = "kfmalcolm2@gmail.com"
    const val whatsAppNumber: String = "+94704537747"
    const val whatsAppInternationalDigits: String = "94704537747"
    const val whatsAppUrl: String = "https://wa.me/94704537747"
    const val kofiUrl: String = "https://ko-fi.com/keethfranc"

    /**
     * Developer-controlled distribution flag governing whether the voluntary Ko-fi
     * support section is rendered. Review applicable Google Play Payments & External
     * Links policies before enabling in public Play Store release tracks.
     */
    const val enableKofiSupport: Boolean = true

    /**
     * Optional public URLs. Represented as null until real, verified destinations
     * are formally published (never use empty strings or fabricated placeholders).
     */
    val websiteUrl: String? = null
    val privacyPolicyUrl: String? = null
    val termsUrl: String? = null

    const val developerAttribution: String = "Made with ❤️ by Keeth Franc Malcolm"
    const val footerTagline: String = "Independent development. Nurse-first design."

    const val appDescription: String =
        "NurseFlow is an independent, nurse-first duty management application designed to simplify personal schedules, roster recognition, shift changes, leave tracking, overtime and everyday nursing workflows."

    const val defaultWhatsAppMessage: String =
        "Hi! I'm using NurseFlow and would like some assistance."

    const val defaultEmailSubject: String = "NurseFlow — Support Request"

    fun emailSubjectFor(category: SupportFeedbackCategory): String = when (category) {
        SupportFeedbackCategory.FEATURE_REQUEST -> "NurseFlow — Feature Suggestion"
        SupportFeedbackCategory.BUG_REPORT -> "NurseFlow — Bug Report"
        SupportFeedbackCategory.DESIGN_SUGGESTION -> "NurseFlow — Design Suggestion"
        SupportFeedbackCategory.GENERAL_FEEDBACK -> "NurseFlow — General Feedback"
    }

    fun validExternalUrlOrNull(url: String?): String? {
        val trimmed = url?.trim() ?: return null
        if (trimmed.isEmpty()) return null
        return if (trimmed.startsWith("https://", ignoreCase = true)) trimmed else null
    }
}
