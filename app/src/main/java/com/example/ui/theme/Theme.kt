package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.example.data.ThemeMode

@Immutable
data class StudioPalette(
    val isDark: Boolean,
    val canvas: Color,
    val surface: Color,
    val surfaceElevated: Color,
    val trackWell: Color,
    val hairline: Color,
    val accentAmber: Color,
    val accentTeal: Color,
    val clipRed: Color,
    val clipContainer: Color,
    val tealContainer: Color
)

private val DarkStudioPalette = StudioPalette(
    isDark = true,
    canvas = DarkCanvas,
    surface = DarkSurface,
    surfaceElevated = DarkSurfaceElevated,
    trackWell = DarkTrackWell,
    hairline = DarkHairline,
    accentAmber = DarkAmber,
    accentTeal = DarkTeal,
    clipRed = DarkClipRed,
    clipContainer = DarkClipContainer,
    tealContainer = DarkTealContainer
)

private val LightStudioPalette = StudioPalette(
    isDark = false,
    canvas = LightCanvas,
    surface = LightSurface,
    surfaceElevated = LightSurfaceElevated,
    trackWell = LightTrackWell,
    hairline = LightHairline,
    accentAmber = LightAmber,
    accentTeal = LightTeal,
    clipRed = LightClipRed,
    clipContainer = LightClipContainer,
    tealContainer = LightTealContainer
)

val LocalStudioPalette = staticCompositionLocalOf { DarkStudioPalette }

private val DarkColorScheme = darkColorScheme(
    primary = DarkAmber,
    onPrimary = Color(0xFF140D05),
    primaryContainer = DarkAmberContainer,
    onPrimaryContainer = Color(0xFFFFD8B8),
    secondary = DarkTeal,
    onSecondary = Color(0xFF041A14),
    secondaryContainer = DarkTealContainer,
    onSecondaryContainer = Color(0xFFB5F7E4),
    tertiary = DarkClipRed,
    background = DarkCanvas,
    onBackground = DarkTextPrimary,
    surface = DarkSurface,
    onSurface = DarkTextPrimary,
    surfaceVariant = DarkSurfaceElevated,
    onSurfaceVariant = DarkTextSecondary,
    outline = DarkHairline,
    outlineVariant = Color(0xFF222A36),
    error = DarkClipRed,
    errorContainer = DarkClipContainer,
    onErrorContainer = Color(0xFFFFC9CE)
)

private val LightColorScheme = lightColorScheme(
    primary = LightAmber,
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = LightAmberContainer,
    onPrimaryContainer = Color(0xFF4A1E00),
    secondary = LightTeal,
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = LightTealContainer,
    onSecondaryContainer = Color(0xFF003B34),
    tertiary = LightClipRed,
    background = LightCanvas,
    onBackground = LightTextPrimary,
    surface = LightSurface,
    onSurface = LightTextPrimary,
    surfaceVariant = LightSurfaceElevated,
    onSurfaceVariant = LightTextSecondary,
    outline = LightHairline,
    outlineVariant = Color(0xFFE3DED4),
    error = LightClipRed,
    errorContainer = LightClipContainer,
    onErrorContainer = Color(0xFF690005)
)

private val StudioShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun SoundPulseTheme(
    themeMode: ThemeMode = ThemeMode.DARK,
    content: @Composable () -> Unit
) {
    val useDark = when (themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }

    val colorScheme = if (useDark) DarkColorScheme else LightColorScheme
    val studioPalette = if (useDark) DarkStudioPalette else LightStudioPalette

    CompositionLocalProvider(LocalStudioPalette provides studioPalette) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = SoundPulseTypography,
            shapes = StudioShapes,
            content = content
        )
    }
}
