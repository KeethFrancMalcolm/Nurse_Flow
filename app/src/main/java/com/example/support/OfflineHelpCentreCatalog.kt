package com.example.support

import com.example.config.DeveloperConfig

enum class HelpArticleCategory(val label: String) {
    ALL("All"),
    GETTING_STARTED("Getting Started"),
    CALENDAR_SHIFTS("Calendar & Shifts"),
    SMARTSCAN("Roster Scanning"),
    LEAVE_OVERTIME("Leave & Overtime"),
    SYNC_PRIVACY("Sync, Backup & Privacy"),
    TROUBLESHOOTING("Troubleshooting")
}

data class HelpCentreArticle(
    val id: String,
    val title: String,
    val category: HelpArticleCategory,
    val summary: String,
    val body: String,
    val keywords: List<String> = emptyList()
)

/**
 * Complete built-in offline Help Centre covering all 15 core NurseFlow topics.
 * Available 100% offline with zero network dependency.
 */
object OfflineHelpCentreCatalog {

    val articles: List<HelpCentreArticle> = listOf(
        HelpCentreArticle(
            id = "getting_started",
            title = "Getting started with NurseFlow",
            category = HelpArticleCategory.GETTING_STARTED,
            summary = "Sign in with Google, pick your workspace mode, and add your first shifts.",
            body = """
                1. Sign in securely with your Google account via Android Credential Manager.
                2. Choose your starting workspace during onboarding: Self-Managed Personal Mode (ideal for tracking your own roster right away) or Organization-Managed Mode (for connected hospital wards).
                3. Open the Calendar tab to paint your upcoming shifts with Paint Mode, or open Roster to import a spreadsheet or photo of your duty schedule.
                4. Visit Settings from Home or Profile anytime to tailor shift hours, colors, custom leave types, roster cycles, and pre-shift reminders.
            """.trimIndent(),
            keywords = listOf("onboarding", "setup", "start", "sign in", "first")
        ),
        HelpCentreArticle(
            id = "workspaces",
            title = "Personal and Hospital-managed workspaces",
            category = HelpArticleCategory.GETTING_STARTED,
            summary = "Switch instantly between Self-Managed Personal Mode and Connected Hospital Mode without losing history.",
            body = """
                • Self-Managed Personal Mode: Gives you full control over your calendar, Paint Mode, custom shift codes, custom leaves, local reminders, and personal overtime/leave logs without needing a hospital administrator.
                • Organization-Managed Mode: Connects your view to department rosters, peer shift exchanges, supervisor verification, and administrator approvals.
                • Immediate Switching: Switch anytime from Profile or Settings → Workspace & Mode. Your personal duties remain safely preserved as personal records and are never confused with official hospital-published rosters.
            """.trimIndent(),
            keywords = listOf("personal", "hospital", "organization", "mode", "workspace", "switch")
        ),
        HelpCentreArticle(
            id = "painting_schedule",
            title = "Painting a duty schedule",
            category = HelpArticleCategory.CALENDAR_SHIFTS,
            summary = "Tap or drag across calendar dates in Paint Mode with instant Undo and Redo.",
            body = """
                1. Open Calendar and tap Paint Shifts to display the compact brush palette (M, E, N, FD, custom shifts, OFF, PH, leaves, and Eraser).
                2. Select a brush and tap individual dates or drag smoothly across multiple days—vertical scrolling automatically locks while dragging so strokes stay accurate.
                3. Use Undo or Redo to step backward or forward through edits, and tap Done when finished.
                4. Outside Paint Mode, tap any date cell to open the detail sheet for notes, actual-duty completion status, or overtime logging.
            """.trimIndent(),
            keywords = listOf("paint", "drag", "tap", "brush", "eraser", "undo", "redo", "calendar")
        ),
        HelpCentreArticle(
            id = "combined_shifts",
            title = "Combined shifts",
            category = HelpArticleCategory.CALENDAR_SHIFTS,
            summary = "How Morning + Evening normalizes to Full Day (FD) and combines cleanly with Night (FD+N).",
            body = """
                NurseFlow normalizes multi-shift combinations automatically without double-counting hours:
                • Morning (M) + Evening (E) automatically becomes Full Day (FD, 12h).
                • Full Day (FD) + Night (N) becomes Full Day + Night (FD+N, 24h) rendered with a clean split-color tile.
                • Morning + Night (M+N) and Evening + Night (E+N) are also supported with split visuals.
                • Overnight shifts anchor to their start calendar date while their end time still feeds next-day rest-gap conflict warnings.
                • In the Monthly Shift Summary, toggle between Daily Patterns (mutually exclusive day counts) and Shift Units (underlying M/E/N counts)—Total Scheduled Hours always stays mathematically exact.
            """.trimIndent(),
            keywords = listOf("full day", "fd", "fd+n", "m+n", "e+n", "double", "hours", "overnight", "split")
        ),
        HelpCentreArticle(
            id = "custom_shifts",
            title = "Custom shift definitions",
            category = HelpArticleCategory.CALENDAR_SHIFTS,
            summary = "Create ward-specific shift codes with custom times, overnight flags, and multi-shift rules.",
            body = """
                Open Settings → Duty & Shift Preferences → Custom Shifts to add your own shift codes (for example, L8, ONCALL, or TWILIGHT).
                • Set a short code, readable label, base shift category, start time, and end time.
                • Duration hours are computed automatically, including shifts crossing midnight.
                • Saved personal shift codes appear immediately in your Paint Mode palette and Roster Scanner dictionary.
            """.trimIndent(),
            keywords = listOf("custom", "code", "dictionary", "timing", "midnight", "hours")
        ),
        HelpCentreArticle(
            id = "roster_cycle",
            title = "Roster cycle configuration",
            category = HelpArticleCategory.CALENDAR_SHIFTS,
            summary = "Configure Calendar Month, Fixed Monthly Start Day (e.g., 21st–20th), Custom Range, or Auto-Detect.",
            body = """
                Many nursing rosters run across two calendar months (such as 21st to 20th or 26th to 25th).
                1. Go to Settings → Duty & Shift Preferences → Duty & Cycle Prefs.
                2. Choose Calendar Month, Fixed Monthly Start Day (1–28), Custom Date Range, or Auto-Detect from Roster.
                3. On the Calendar tab, toggle Period View to inspect cross-month periods seamlessly without losing dates at month boundaries.
            """.trimIndent(),
            keywords = listOf("cycle", "period", "21st", "20th", "cross-month", "custom range")
        ),
        HelpCentreArticle(
            id = "scanning_rosters",
            title = "Scanning and importing rosters",
            category = HelpArticleCategory.SMARTSCAN,
            summary = "Import Excel (.xlsx), CSV, PDF, or camera photos with offline-first SmartScan and optional AI extraction.",
            body = """
                1. Open the Roster tab and choose Use Camera or Upload a File (.xlsx, .csv, .pdf, JPEG, PNG).
                2. Excel (.xlsx) and CSV rosters can be parsed immediately offline using NurseFlow's Free Offline SmartScan parser with zero cloud requirement.
                3. Complex photographed, handwritten, or multi-page PDF rosters can use Cloud AI SmartScan when online.
                4. Legacy binary .xls files should first be saved as .xlsx, .csv, or PDF.
                5. In Personal Mode, always confirm your own row on the "Is this your roster?" step—other colleagues' rows are discarded and never imported into your personal calendar.
            """.trimIndent(),
            keywords = listOf("scan", "smartscan", "excel", "xlsx", "csv", "pdf", "camera", "import", "gemini")
        ),
        HelpCentreArticle(
            id = "uncertain_recognition",
            title = "Correcting uncertain recognition results",
            category = HelpArticleCategory.SMARTSCAN,
            summary = "Review highlighted amber cells, adjust shift codes or period dates, and confirm before saving.",
            body = """
                NurseFlow never guesses illegible handwriting silently.
                • Any cell with low recognition confidence, an unfamiliar code, or a strike-through is highlighted for review with an explanation.
                • Tap any extracted cell in the Review Grid to fix the shift code, category, start/end time, or remove a stray entry.
                • Verify the detected roster period dates before tapping Save & Publish, or switch straight to Calendar Paint Mode if the photo quality is too blurry.
            """.trimIndent(),
            keywords = listOf("uncertain", "confidence", "handwriting", "blurry", "correct", "edit", "review")
        ),
        HelpCentreArticle(
            id = "leave_overtime",
            title = "Leave and overtime",
            category = HelpArticleCategory.LEAVE_OVERTIME,
            summary = "Track overtime across 19+ clinical departments and manage built-in or custom leave types.",
            body = """
                • Overtime Register: Choose from 19 standard clinical departments (ICU, Emergency, Medical, Surgical, Paediatric, NICU, OT, and more) or add your own custom department. NurseFlow remembers your last selected department automatically.
                • Leave Tracking: Built-in AL, CL, SL, LL, and OL categories are always ready. Add custom leaves (such as Study Leave or Maternity Leave) under Settings → Custom Leave Types with optional balance and organization-approval flags.
                • Leave records stay cleanly separated from working shift hours so working-hour totals remain accurate.
            """.trimIndent(),
            keywords = listOf("overtime", "ot", "department", "leave", "annual", "sick", "casual", "lieu")
        ),
        HelpCentreArticle(
            id = "notifications_quiet_hours",
            title = "Notifications and quiet hours",
            category = HelpArticleCategory.SYNC_PRIVACY,
            summary = "Configure pre-shift reminders, Android notification permission, and Do-Not-Disturb quiet hours.",
            body = """
                1. Open Settings → Notifications & Quiet Hours.
                2. Enable Upcoming Duty Reminders and select your preferred lead time (1 hr, 2 hrs, 12 hrs, or 24 hrs prior).
                3. Set Quiet Hours (for example, 22:00 to 07:00) so non-urgent reminders stay muted while you rest between shifts.
                4. Tap Send Test Reminder Notification to verify Android 13+ notification permissions and channel delivery.
            """.trimIndent(),
            keywords = listOf("notification", "reminder", "alarm", "quiet hours", "dnd", "mute")
        ),
        HelpCentreArticle(
            id = "offline_sync",
            title = "Offline operation and synchronization",
            category = HelpArticleCategory.SYNC_PRIVACY,
            summary = "Keep viewing schedules, painting shifts, and reading Help articles without internet access.",
            body = """
                • NurseFlow enables persistent local disk caching on your signed-in workspace. Once loaded, your schedule, shifts, and settings remain readable offline.
                • Edits made offline are queued safely on-device and sync automatically to Cloud Firestore when connectivity returns.
                • Offline Help Centre articles, local PDF/CSV/JSON exports, and tabular (.xlsx/.csv) SmartScan parsing work completely without internet.
                • Avoid signing out while offline if you have unsynced edits waiting to upload.
            """.trimIndent(),
            keywords = listOf("offline", "sync", "cache", "airplane", "internet", "network", "queue")
        ),
        HelpCentreArticle(
            id = "backup_restore",
            title = "Backup and restoration",
            category = HelpArticleCategory.SYNC_PRIVACY,
            summary = "Create cloud snapshots, pin important versions, and export or import portable .nfbackup files.",
            body = """
                Open Settings → Backup, Sync & Local Exports:
                • Cloud Snapshots: Tap Backup Now to store a compressed, SHA-256 checksummed snapshot of your duties, custom shifts, custom leaves, and preferences. Pin key snapshots to protect them from automatic rolling cleanup.
                • Local .nfbackup Files: Export a portable .nfbackup archive to local storage or Google Drive, and re-import it anytime.
                • Restore Modes: Choose Merge with Current Data to add missing records safely, or Replace Personal Schedule for an exact point-in-time restore. Official hospital baseline references remain protected.
            """.trimIndent(),
            keywords = listOf("backup", "restore", "nfbackup", "snapshot", "export", "import", "pin", "json")
        ),
        HelpCentreArticle(
            id = "troubleshooting_permissions",
            title = "Troubleshooting permission errors",
            category = HelpArticleCategory.TROUBLESHOOTING,
            summary = "Resolve notification, photo picker, or cloud permission messages safely.",
            body = """
                • Photo Selection: NurseFlow uses the zero-permission Android Photo Picker, so no broad storage permission is required.
                • Notifications (Android 13+): If reminders do not appear, check Android System Settings → Apps → NurseFlow → Notifications and confirm reminders are allowed.
                • Cloud Permission Denied: Sign out and sign back in with your verified Google account to refresh your session token. In Connected Hospital Mode, official ward roster publishing and staff directory edits are restricted to authorized Supervisors and Administrators.
                • Still seeing an error? Use Report a Problem with optional Sanitized Diagnostics enabled so the error code can be reviewed.
            """.trimIndent(),
            keywords = listOf("permission", "denied", "error", "firestore", "notification", "camera", "troubleshoot")
        ),
        HelpCentreArticle(
            id = "privacy_document_handling",
            title = "Privacy and safe document handling",
            category = HelpArticleCategory.SYNC_PRIVACY,
            summary = "Never upload patient identifiers, redact screenshots before sharing, and manage local drafts safely.",
            body = """
                • Never include patient names, medical record numbers, diagnoses, passwords, or authentication tokens in roster scans, notes, or support screenshots.
                • Before sharing a support screenshot, use NurseFlow's built-in Preview, Crop, and Blackout Redaction editor to permanently cover any sensitive hospital or colleague information.
                • Unfinished feedback drafts stay strictly on your device, isolated per signed-in account, and temporary redacted screenshot files are automatically deleted on sign-out or after 24 hours.
                • Optional Sanitized Diagnostics exclude emails, phone numbers, employee IDs, nursing registration numbers, tokens, and roster data by design.
            """.trimIndent(),
            keywords = listOf("privacy", "redact", "screenshot", "patient", "hipaa", "draft", "security", "pii")
        ),
        HelpCentreArticle(
            id = "contacting_developer",
            title = "Contacting the developer",
            category = HelpArticleCategory.TROUBLESHOOTING,
            summary = "Reach ${DeveloperConfig.developerName} via WhatsApp, Email, or structured feedback forms.",
            body = """
                NurseFlow is independently developed by ${DeveloperConfig.developerName}.
                • WhatsApp: ${DeveloperConfig.whatsAppNumber} — fastest for quick questions or short feedback. Note that WhatsApp quick-links prefill text only; attach redacted screenshots directly inside WhatsApp or use Share Screenshot Separately.
                • Email: ${DeveloperConfig.supportEmail} — best for detailed bug reports, optional sanitized diagnostics, and redacted screenshot attachments.
                • Dedicated Feedback Forms: Open Suggest a Feature, Report a Problem, Design Suggestions, or General Feedback from Help & Support to preview everything before sending. NurseFlow never sends messages automatically without your confirmation.
            """.trimIndent(),
            keywords = listOf("contact", "developer", "whatsapp", "email", "support", "keeth", "help")
        )
    )

    fun filter(query: String, category: HelpArticleCategory): List<HelpCentreArticle> {
        val q = query.trim().lowercase()
        return articles.filter { article ->
            val categoryMatch = category == HelpArticleCategory.ALL || article.category == category
            val queryMatch = q.isEmpty() ||
                article.title.lowercase().contains(q) ||
                article.summary.lowercase().contains(q) ||
                article.body.lowercase().contains(q) ||
                article.keywords.any { it.lowercase().contains(q) }
            categoryMatch && queryMatch
        }
    }
}
