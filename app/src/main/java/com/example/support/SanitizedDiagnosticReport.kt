package com.example.support

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Build
import com.example.BuildConfig
import com.example.model.OperatingMode
import com.example.model.UserProfile
import java.time.Instant
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

/**
 * Strictly allowlisted, privacy-safe diagnostic snapshot.
 *
 * By construction this model never holds or inspects Firebase auth tokens, API keys,
 * passwords, employee IDs, nursing registration numbers, user emails, private phone
 * numbers, colleague names, patient data, roster files, database dumps, or raw logs.
 */
data class SanitizedDiagnosticReport(
    val appVersionName: String,
    val buildNumber: Int,
    val androidVersion: String,
    val deviceModel: String,
    val activeWorkspaceType: String,
    val networkAvailability: String,
    val synchronizationStatus: String,
    val sanitizedErrorCode: String,
    val relevantFeatureStatus: String,
    val timestampUtc: String
) {
    fun toFormattedText(): String = buildString {
        appendLine("--- Sanitized Diagnostics (Optional) ---")
        appendLine("App Version: $appVersionName (Build $buildNumber)")
        appendLine("Android Version: $androidVersion")
        appendLine("Device: $deviceModel")
        appendLine("Workspace Mode: $activeWorkspaceType")
        appendLine("Network: $networkAvailability")
        appendLine("Sync Status: $synchronizationStatus")
        appendLine("Error Code: $sanitizedErrorCode")
        appendLine("Feature Status: $relevantFeatureStatus")
        append("Timestamp (UTC): $timestampUtc")
    }
}

object SanitizedDiagnosticBuilder {

    private val emailRegex = Regex("[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}")
    private val phoneRegex = Regex("\\+?\\d[\\d\\s\\-()]{6,}\\d")
    private val tokenLikeRegex = Regex("[A-Za-z0-9_\\-]{24,}")

    fun buildSanitizedReport(
        appVersionName: String,
        buildNumber: Int,
        androidRelease: String,
        androidSdkInt: Int,
        manufacturer: String,
        model: String,
        workspaceMode: OperatingMode,
        isNetworkAvailable: Boolean,
        isSyncHealthy: Boolean,
        hasPendingSync: Boolean = false,
        rawErrorCode: String? = null,
        remindersEnabled: Boolean = false,
        quietHoursEnabled: Boolean = false,
        autoBackupEnabled: Boolean = false,
        nowUtc: Instant = Instant.now()
    ): SanitizedDiagnosticReport {
        val cleanManufacturer = manufacturer.trim().replaceFirstChar { it.uppercase() }.ifBlank { "Unknown" }
        val cleanModel = model.trim().ifBlank { "Android Device" }
        val deviceLabel = if (cleanModel.startsWith(cleanManufacturer, ignoreCase = true)) {
            cleanModel
        } else {
            "$cleanManufacturer $cleanModel"
        }

        val syncLabel = when {
            !isNetworkAvailable -> "Offline (local cache active)"
            hasPendingSync -> "Online (syncing pending edits)"
            isSyncHealthy -> "Connected & synced"
            else -> "Sync error observed"
        }

        val featureSummary = buildList {
            add("Reminders=${if (remindersEnabled) "ON" else "OFF"}")
            add("QuietHours=${if (quietHoursEnabled) "ON" else "OFF"}")
            add("AutoBackup=${if (autoBackupEnabled) "ON" else "OFF"}")
        }.joinToString(", ")

        return SanitizedDiagnosticReport(
            appVersionName = appVersionName.ifBlank { "1.0" },
            buildNumber = buildNumber,
            androidVersion = "Android ${androidRelease.ifBlank { "?" }} (API $androidSdkInt)",
            deviceModel = deviceLabel.take(64),
            activeWorkspaceType = workspaceMode.label,
            networkAvailability = if (isNetworkAvailable) "Online" else "Offline",
            synchronizationStatus = syncLabel,
            sanitizedErrorCode = sanitizeErrorCode(rawErrorCode),
            relevantFeatureStatus = featureSummary,
            timestampUtc = DateTimeFormatter.ISO_INSTANT.format(nowUtc.atOffset(ZoneOffset.UTC))
        )
    }

    fun collectFromContext(
        context: Context,
        profile: UserProfile,
        isSyncHealthy: Boolean,
        lastErrorCode: String? = null
    ): SanitizedDiagnosticReport {
        val online = isNetworkConnected(context)
        return buildSanitizedReport(
            appVersionName = BuildConfig.VERSION_NAME,
            buildNumber = BuildConfig.VERSION_CODE,
            androidRelease = Build.VERSION.RELEASE ?: "Unknown",
            androidSdkInt = Build.VERSION.SDK_INT,
            manufacturer = Build.MANUFACTURER ?: "Unknown",
            model = Build.MODEL ?: "Device",
            workspaceMode = profile.operatingModeEnum,
            isNetworkAvailable = online,
            isSyncHealthy = isSyncHealthy,
            rawErrorCode = lastErrorCode,
            remindersEnabled = profile.remindUpcomingDuties,
            quietHoursEnabled = profile.quietHoursEnabled,
            autoBackupEnabled = profile.autoBackupEnabled
        )
    }

    fun sanitizeErrorCode(raw: String?): String {
        if (raw.isNullOrBlank()) return "NONE"
        val cleaned = raw
            .replace(emailRegex, "[REDACTED]")
            .replace(phoneRegex, "[REDACTED]")
            .replace(tokenLikeRegex, "[REDACTED]")
            .replace(Regex("[^A-Za-z0-9_\\-:\\s.]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
            .take(48)
        return cleaned.ifBlank { "NONE" }
    }

    fun isNetworkConnected(context: Context): Boolean {
        return try {
            val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
                ?: return false
            val network = cm.activeNetwork ?: return false
            val caps = cm.getNetworkCapabilities(network) ?: return false
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
                caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
        } catch (_: Exception) {
            false
        }
    }
}
