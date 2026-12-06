package com.example.ui.theme

import androidx.compose.ui.graphics.Color

// NurseFlow Expressive Lavender, Violet & Seafoam Teal Palette
val LavenderPrimary = Color(0xFF5B4794)
val OnLavenderPrimary = Color(0xFFFFFFFF)
val LavenderPrimaryContainer = Color(0xFFEADDFF)
val OnLavenderPrimaryContainer = Color(0xFF1D0D4A)

val TealSecondary = Color(0xFF1E7A75)
val OnTealSecondary = Color(0xFFFFFFFF)
val TealSecondaryContainer = Color(0xFFBCECE7)
val OnTealSecondaryContainer = Color(0xFF00201E)

val PlumTertiary = Color(0xFF8C4A6E)
val OnPlumTertiary = Color(0xFFFFFFFF)
val PlumTertiaryContainer = Color(0xFFFFD8EA)
val OnPlumTertiaryContainer = Color(0xFF390725)

val LightBackground = Color(0xFFF7F4FC)
val LightSurface = Color(0xFFF7F4FC)
val LightSurfaceContainerLow = Color(0xFFF4F1FA)
val LightSurfaceContainer = Color(0xFFEEEAF6)
val LightSurfaceContainerHigh = Color(0xFFE7E2F0)
val LightOnSurface = Color(0xFF1B1923)
val LightOnSurfaceVariant = Color(0xFF494554)
val LightOutline = Color(0xFF7A7585)
val LightOutlineVariant = Color(0xFFCBC4D5)

// Dark Theme Tokens
val DarkLavenderPrimary = Color(0xFFCFBCFF)
val DarkOnLavenderPrimary = Color(0xFF2D1962)
val DarkLavenderPrimaryContainer = Color(0xFF432F7B)
val DarkOnLavenderPrimaryContainer = Color(0xFFEADDFF)

val DarkTealSecondary = Color(0xFF80D5CE)
val DarkOnTealSecondary = Color(0xFF003734)
val DarkTealSecondaryContainer = Color(0xFF00504C)
val DarkOnTealSecondaryContainer = Color(0xFFBCECE7)

val DarkPlumTertiary = Color(0xFFFFB0D7)
val DarkOnPlumTertiary = Color(0xFF541C3E)
val DarkPlumTertiaryContainer = Color(0xFF703356)
val DarkOnPlumTertiaryContainer = Color(0xFFFFD8EA)

val DarkBackground = Color(0xFF13111A)
val DarkSurface = Color(0xFF13111A)
val DarkSurfaceContainerLow = Color(0xFF1B1923)
val DarkSurfaceContainer = Color(0xFF211E2A)
val DarkSurfaceContainerHigh = Color(0xFF2C2836)
val DarkOnSurface = Color(0xFFE7E2EE)
val DarkOnSurfaceVariant = Color(0xFFCBC4D5)
val DarkOutline = Color(0xFF948E9E)
val DarkOutlineVariant = Color(0xFF494554)

// Semantic Shift & Leave Pastel Accents
object ShiftColors {
    // Morning: Warm Amber Gold
    val MorningBgLight = Color(0xFFFFF3D6)
    val MorningFgLight = Color(0xFF7A4F00)
    val MorningBgDark = Color(0xFF473100)
    val MorningFgDark = Color(0xFFFFDF99)

    // Evening: Soft Sky Indigo
    val EveningBgLight = Color(0xFFE2EEFF)
    val EveningFgLight = Color(0xFF14488A)
    val EveningBgDark = Color(0xFF16345C)
    val EveningFgDark = Color(0xFFB8D6FF)

    // Night: Deep Violet
    val NightBgLight = Color(0xFFEDE4FF)
    val NightFgLight = Color(0xFF462787)
    val NightBgDark = Color(0xFF332061)
    val NightFgDark = Color(0xFFD7C5FF)

    // Full Day: Crisp Seafoam Teal
    val FullDayBgLight = Color(0xFFD6F5F0)
    val FullDayFgLight = Color(0xFF0C5B54)
    val FullDayBgDark = Color(0xFF09423D)
    val FullDayFgDark = Color(0xFF9DEAE2)

    // Public Holiday: Coral Rose
    val HolidayBgLight = Color(0xFFFFE4E6)
    val HolidayFgLight = Color(0xFF9F1239)
    val HolidayBgDark = Color(0xFF5E1428)
    val HolidayFgDark = Color(0xFFFFB8C6)

    // Annual Leave: Mint Sage
    val AnnualLeaveBgLight = Color(0xFFDCFCE7)
    val AnnualLeaveFgLight = Color(0xFF166534)
    val AnnualLeaveBgDark = Color(0xFF144228)
    val AnnualLeaveFgDark = Color(0xFFA7F3C0)

    // Casual Leave: Soft Peach
    val CasualLeaveBgLight = Color(0xFFFFEDD5)
    val CasualLeaveFgLight = Color(0xFF9A3412)
    val CasualLeaveBgDark = Color(0xFF542510)
    val CasualLeaveFgDark = Color(0xFFFED7AA)

    // Lieu Leave: Cyan Mist
    val LieuLeaveBgLight = Color(0xFFE0F2FE)
    val LieuLeaveFgLight = Color(0xFF075985)
    val LieuLeaveBgDark = Color(0xFF0D3954)
    val LieuLeaveFgDark = Color(0xFFBAE6FD)

    // Sick Leave: Warm Rose Alert
    val SickLeaveBgLight = Color(0xFFFEE2E2)
    val SickLeaveFgLight = Color(0xFF991B1B)
    val SickLeaveBgDark = Color(0xFF5C1919)
    val SickLeaveFgDark = Color(0xFFFECACA)

    // Other Leave: Orchid Blush
    val OtherLeaveBgLight = Color(0xFFFCE7F3)
    val OtherLeaveFgLight = Color(0xFF9D174D)
    val OtherLeaveBgDark = Color(0xFF591736)
    val OtherLeaveFgDark = Color(0xFFFBCFE8)

    // Day Off: Soft Slate Neutral
    val DayOffBgLight = Color(0xFFEDEBF2)
    val DayOffFgLight = Color(0xFF565163)
    val DayOffBgDark = Color(0xFF2B2836)
    val DayOffFgDark = Color(0xFFBFB9CC)

    // Changed Duty: Vivid Lavender-Coral Accent
    val ChangedBgLight = Color(0xFFF3E8FF)
    val ChangedFgLight = Color(0xFF6B21A8)
    val ChangedBgDark = Color(0xFF421969)
    val ChangedFgDark = Color(0xFFE9D5FF)
}

fun parseHexColor(hex: String, fallback: Color): Color {
    val clean = hex.trim().removePrefix("#")
    return try {
        when (clean.length) {
            6 -> Color(android.graphics.Color.parseColor("#$clean"))
            8 -> Color(android.graphics.Color.parseColor("#$clean"))
            else -> fallback
        }
    } catch (_: Exception) {
        fallback
    }
}

fun contrastingForegroundFor(bg: Color): Color {
    val luminance = (0.299f * bg.red + 0.587f * bg.green + 0.114f * bg.blue)
    return if (luminance > 0.62f) Color(0xFF1B1923) else Color(0xFFFFFFFF)
}
