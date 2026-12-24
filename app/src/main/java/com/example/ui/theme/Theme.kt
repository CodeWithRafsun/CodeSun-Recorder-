package com.example.ui.theme

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat

enum class AccentPreset(
    val displayName: String,
    val primary: Color,
    val pressed: Color,
    val onPrimary: Color,
) {
    EMERALD("Emerald", EmeraldAccent, EmeraldAccentDark, Color(0xFF022C22)),
    CYAN("Cyan", CyanAccent, CyanAccentDark, Color(0xFF083344)),
    AMBER("Amber", AmberAccent, AmberAccentDark, Color(0xFF451A03)),
    ROSE("Rose", RoseAccent, RoseAccentDark, Color(0xFFFFFFFF)),
    MONOCHROME("Mono", SlateAccent, SlateAccentDark, Color(0xFF0B0B0B)),
}

enum class ThemeMode(val displayName: String) {
    DARK("Dark"),
    LIGHT("Light"),
    SYSTEM("System"),
}

enum class UiDensity(val displayName: String, val multiplier: Float) {
    COMPACT("Compact", 0.85f),
    COMFORTABLE("Comfortable", 1.0f),
    SPACIOUS("Spacious", 1.15f),
}

@Immutable
data class StudioExtendedColors(
    val border: Color,
    val borderSubtle: Color,
    val surfaceElevated: Color,
    val textMuted: Color,
    val accentPressed: Color,
    val accentContainer: Color,
    val recordingActive: Color,
    val warning: Color,
    val success: Color,
    val isDark: Boolean,
)

val LocalStudioColors = staticCompositionLocalOf {
    StudioExtendedColors(
        border = CodeSunBorder,
        borderSubtle = CodeSunBorderSubtle,
        surfaceElevated = CodeSunSurfaceElevated,
        textMuted = CodeSunTextMuted,
        accentPressed = EmeraldAccentDark,
        accentContainer = EmeraldAccent.copy(alpha = 0.14f),
        recordingActive = RecordingRed,
        warning = WarningAmber,
        success = SuccessGreen,
        isDark = true,
    )
}

val LocalUiDensity = staticCompositionLocalOf { UiDensity.COMFORTABLE }
val LocalReduceMotion = staticCompositionLocalOf { false }

val CodeSunShapes = Shapes(
    extraSmall = RoundedCornerShape(4.dp),
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(12.dp),
    large = RoundedCornerShape(16.dp),
    extraLarge = RoundedCornerShape(24.dp),
)

@Composable
fun CodeSunScreenStudioTheme(
    themeMode: ThemeMode = ThemeMode.DARK,
    accentPreset: AccentPreset = AccentPreset.EMERALD,
    uiDensity: UiDensity = UiDensity.COMFORTABLE,
    reduceMotion: Boolean = false,
    content: @Composable () -> Unit,
) {
    val isDark = when (themeMode) {
        ThemeMode.DARK -> true
        ThemeMode.LIGHT -> false
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
    }

    val colorScheme = if (isDark) {
        darkColorScheme(
            primary = accentPreset.primary,
            onPrimary = accentPreset.onPrimary,
            primaryContainer = accentPreset.primary.copy(alpha = 0.16f),
            onPrimaryContainer = accentPreset.primary,
            secondary = CodeSunWhite,
            onSecondary = CodeSunBlack,
            secondaryContainer = CodeSunSurfaceSecondary,
            onSecondaryContainer = CodeSunWhite,
            tertiary = WarningAmber,
            onTertiary = CodeSunBlack,
            background = CodeSunBlack,
            onBackground = CodeSunWhite,
            surface = CodeSunSurface,
            onSurface = CodeSunWhite,
            surfaceVariant = CodeSunSurfaceSecondary,
            onSurfaceVariant = CodeSunTextSecondary,
            outline = CodeSunBorder,
            outlineVariant = CodeSunBorderSubtle,
            error = RecordingRed,
            onError = CodeSunWhite,
            errorContainer = RecordingRedMuted,
            onErrorContainer = Color(0xFFFCA5A5),
            surfaceContainerLowest = CodeSunBlack,
            surfaceContainerLow = CodeSunSurface,
            surfaceContainer = CodeSunSurfaceSecondary,
            surfaceContainerHigh = CodeSunSurfaceElevated,
            surfaceContainerHighest = Color(0xFF282828),
        )
    } else {
        lightColorScheme(
            primary = accentPreset.pressed,
            onPrimary = Color.White,
            primaryContainer = accentPreset.primary.copy(alpha = 0.14f),
            onPrimaryContainer = accentPreset.pressed,
            secondary = CodeSunLightInk,
            onSecondary = Color.White,
            secondaryContainer = CodeSunLightSurfaceSecondary,
            onSecondaryContainer = CodeSunLightInk,
            tertiary = AmberAccentDark,
            onTertiary = Color.White,
            background = CodeSunLightBg,
            onBackground = CodeSunLightInk,
            surface = CodeSunLightSurface,
            onSurface = CodeSunLightInk,
            surfaceVariant = CodeSunLightSurfaceSecondary,
            onSurfaceVariant = CodeSunLightTextSecondary,
            outline = CodeSunLightBorder,
            outlineVariant = CodeSunLightSurfaceSecondary,
            error = Color(0xFFDC2626),
            onError = Color.White,
            errorContainer = Color(0xFFFEE2E2),
            onErrorContainer = Color(0xFF991B1B),
            surfaceContainerLowest = CodeSunLightBg,
            surfaceContainerLow = CodeSunLightSurface,
            surfaceContainer = CodeSunLightSurfaceSecondary,
            surfaceContainerHigh = Color(0xFFE4E4E0),
            surfaceContainerHighest = Color(0xFFDBDBD6),
        )
    }

    val extendedColors = if (isDark) {
        StudioExtendedColors(
            border = CodeSunBorder,
            borderSubtle = CodeSunBorderSubtle,
            surfaceElevated = CodeSunSurfaceElevated,
            textMuted = CodeSunTextMuted,
            accentPressed = accentPreset.pressed,
            accentContainer = accentPreset.primary.copy(alpha = 0.14f),
            recordingActive = RecordingRed,
            warning = WarningAmber,
            success = SuccessGreen,
            isDark = true,
        )
    } else {
        StudioExtendedColors(
            border = CodeSunLightBorder,
            borderSubtle = CodeSunLightSurfaceSecondary,
            surfaceElevated = CodeSunLightSurface,
            textMuted = Color(0xFF7A7A75),
            accentPressed = accentPreset.pressed,
            accentContainer = accentPreset.primary.copy(alpha = 0.12f),
            recordingActive = Color(0xFFDC2626),
            warning = AmberAccentDark,
            success = EmeraldAccentDark,
            isDark = false,
        )
    }

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window ?: return@SideEffect
            @Suppress("DEPRECATION")
            window.statusBarColor = Color.Transparent.toArgb()
            @Suppress("DEPRECATION")
            window.navigationBarColor = Color.Transparent.toArgb()
            val controller = WindowCompat.getInsetsController(window, view)
            controller.isAppearanceLightStatusBars = !isDark
            controller.isAppearanceLightNavigationBars = !isDark
        }
    }

    CompositionLocalProvider(
        LocalStudioColors provides extendedColors,
        LocalUiDensity provides uiDensity,
        LocalReduceMotion provides reduceMotion,
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = CodeSunTypography,
            shapes = CodeSunShapes,
            content = content,
        )
    }
}

object StudioTheme {
    val colors: StudioExtendedColors
        @Composable get() = LocalStudioColors.current
    val density: UiDensity
        @Composable get() = LocalUiDensity.current
    val reduceMotion: Boolean
        @Composable get() = LocalReduceMotion.current
}
