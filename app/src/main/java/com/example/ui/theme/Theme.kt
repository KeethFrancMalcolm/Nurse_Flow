package com.example.ui.theme

import android.os.Build
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.runtime.key
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.luminance
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import android.app.Activity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.core.view.WindowCompat
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

private val NurseFlowLightColorScheme = lightColorScheme(
    primary = LavenderPrimary,
    onPrimary = OnLavenderPrimary,
    primaryContainer = LavenderPrimaryContainer,
    onPrimaryContainer = OnLavenderPrimaryContainer,
    secondary = TealSecondary,
    onSecondary = OnTealSecondary,
    secondaryContainer = TealSecondaryContainer,
    onSecondaryContainer = OnTealSecondaryContainer,
    tertiary = PlumTertiary,
    onTertiary = OnPlumTertiary,
    tertiaryContainer = PlumTertiaryContainer,
    onTertiaryContainer = OnPlumTertiaryContainer,
    background = LightBackground,
    onBackground = LightOnSurface,
    surface = LightSurface,
    onSurface = LightOnSurface,
    surfaceVariant = LightSurfaceContainer,
    onSurfaceVariant = LightOnSurfaceVariant,
    surfaceContainerLow = LightSurfaceContainerLow,
    surfaceContainer = LightSurfaceContainer,
    surfaceContainerHigh = LightSurfaceContainerHigh,
    outline = LightOutline,
    outlineVariant = LightOutlineVariant
)

private val NurseFlowDarkColorScheme = darkColorScheme(
    primary = DarkLavenderPrimary,
    onPrimary = DarkOnLavenderPrimary,
    primaryContainer = DarkLavenderPrimaryContainer,
    onPrimaryContainer = DarkOnLavenderPrimaryContainer,
    secondary = DarkTealSecondary,
    onSecondary = DarkOnTealSecondary,
    secondaryContainer = DarkTealSecondaryContainer,
    onSecondaryContainer = DarkOnTealSecondaryContainer,
    tertiary = DarkPlumTertiary,
    onTertiary = DarkOnPlumTertiary,
    tertiaryContainer = DarkPlumTertiaryContainer,
    onTertiaryContainer = DarkOnPlumTertiaryContainer,
    background = DarkBackground,
    onBackground = DarkOnSurface,
    surface = DarkSurface,
    onSurface = DarkOnSurface,
    surfaceVariant = DarkSurfaceContainer,
    onSurfaceVariant = DarkOnSurfaceVariant,
    surfaceContainerLow = DarkSurfaceContainerLow,
    surfaceContainer = DarkSurfaceContainer,
    surfaceContainerHigh = DarkSurfaceContainerHigh,
    outline = DarkOutline,
    outlineVariant = DarkOutlineVariant
)

val NurseFlowShapes = Shapes(
    extraSmall = RoundedCornerShape(10.dp),
    small = RoundedCornerShape(14.dp),
    medium = RoundedCornerShape(20.dp),
    large = RoundedCornerShape(26.dp),
    extraLarge = RoundedCornerShape(32.dp)
)

internal val LocalDarkAppearance = staticCompositionLocalOf { false }

@Composable
internal fun PersonalAppearanceTheme(mode: String?, dynamic: Boolean, animatePalette: Boolean = false, content: @Composable () -> Unit) {
    val effective = resolveAppearance(
        AppearanceMode.fromLabel(mode), isSystemInDarkTheme(), dynamic, Build.VERSION.SDK_INT >= Build.VERSION_CODES.S,
    )
    NurseFlowTheme(effective.dark, effective.dynamic, effective.amoled, animatePalette, content)
}

@Composable
fun NurseFlowTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = false,
    amoled: Boolean = false,
    animatePalette: Boolean = false,
    content: @Composable () -> Unit
) {
    val context = LocalContext.current
    val base = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S ->
            if (darkTheme || amoled) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        darkTheme || amoled -> NurseFlowDarkColorScheme
        else -> NurseFlowLightColorScheme
    }
    val scheme = if (amoled) base.copy(
        background = Color.Black, surface = Color.Black,
        surfaceContainerLowest = Color.Black, surfaceContainerLow = Color(0xFF111115),
        surfaceContainer = Color(0xFF19191F), surfaceContainerHigh = Color(0xFF222228),
        surfaceContainerHighest = Color(0xFF2A2A32),
    ) else base
    val window = (context as? Activity)?.window
    val dark = darkTheme || amoled
    val display = if (animatePalette) key(dark, amoled) {
        val accent by animateColorAsState(scheme.primary, tween(230), label = "NurseFlow accent")
        val container by animateColorAsState(scheme.primaryContainer, tween(230), label = "NurseFlow accent surface")
        val backdrop by animateColorAsState(scheme.background, tween(230), label = "NurseFlow background")
        val surface by animateColorAsState(scheme.surface, tween(230), label = "NurseFlow surface")
        fun contrasted(candidate: Color, text: Color, target: Color): Color {
            val a = candidate.luminance()
            val b = text.luminance()
            return if ((maxOf(a, b) + .05f) / (minOf(a, b) + .05f) >= 4.5f) candidate else target
        }
        scheme.copy(primary = contrasted(accent, scheme.onPrimary, scheme.primary),
            primaryContainer = contrasted(container, scheme.onPrimaryContainer, scheme.primaryContainer),
            background = contrasted(backdrop, scheme.onBackground, scheme.background),
            surface = contrasted(surface, scheme.onSurface, scheme.surface))
    } else scheme
    SideEffect {
        if (window != null) WindowCompat.getInsetsController(window, window.decorView).apply {
            isAppearanceLightStatusBars = !dark
            isAppearanceLightNavigationBars = !dark
        }
    }
    CompositionLocalProvider(LocalDarkAppearance provides dark) {
        MaterialTheme(colorScheme = display, typography = NurseFlowTypography, shapes = NurseFlowShapes, content = content)
    }
}
