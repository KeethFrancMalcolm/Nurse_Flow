package com.example.ui.theme

internal enum class AppearanceMode(val label: String) {
    SYSTEM("System"), LIGHT("Light"), DARK("Dark"), AMOLED("AMOLED");

    companion object {
        fun fromLabel(label: String?) = entries.firstOrNull { it.label == label } ?: SYSTEM
    }
}

internal data class EffectiveAppearance(val dark: Boolean, val amoled: Boolean, val dynamic: Boolean)

internal fun resolveAppearance(
    mode: AppearanceMode, systemDark: Boolean, dynamicEnabled: Boolean, supportsDynamic: Boolean,
) = EffectiveAppearance(
    dark = when (mode) {
        AppearanceMode.SYSTEM -> systemDark
        AppearanceMode.LIGHT -> false
        AppearanceMode.DARK, AppearanceMode.AMOLED -> true
    },
    amoled = mode == AppearanceMode.AMOLED,
    dynamic = dynamicEnabled && supportsDynamic,
)
