package com.example.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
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

@Composable
fun NurseFlowTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = false,
    amoled: Boolean = false,
    content: @Composable () -> Unit
) {
    val colorScheme = when {
        amoled -> NurseFlowDarkColorScheme.copy(
            background = androidx.compose.ui.graphics.Color.Black, surface = androidx.compose.ui.graphics.Color.Black
        )
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val context = LocalContext.current
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        darkTheme -> NurseFlowDarkColorScheme
        else -> NurseFlowLightColorScheme
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = NurseFlowTypography,
        shapes = NurseFlowShapes,
        content = content
    )
}
