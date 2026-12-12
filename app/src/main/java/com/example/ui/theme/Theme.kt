package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

enum class ApexThemeMode(val label: String) {
    DARK("Apex Dark"),
    AMOLED("AMOLED Black"),
    LIGHT("Executive Light")
}

data class ApexSemanticColors(
    val success: Color,
    val warning: Color,
    val error: Color,
    val border: Color,
    val surfaceElevated: Color,
    val cyanAccent: Color,
    val violetAccent: Color,
    val textMuted: Color
)

val LocalApexColors = staticCompositionLocalOf {
    ApexSemanticColors(
        success = ApexSuccess,
        warning = ApexWarning,
        error = ApexError,
        border = ApexBorder,
        surfaceElevated = ApexSurfaceElevated,
        cyanAccent = ApexCyan,
        violetAccent = ApexViolet,
        textMuted = ApexTextMuted
    )
}

private val ApexDarkColorScheme = darkColorScheme(
    primary = ApexCyan,
    onPrimary = Color(0xFF041A24),
    primaryContainer = Color(0xFF063244),
    onPrimaryContainer = ApexCyan,
    secondary = ApexViolet,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFF2B1959),
    onSecondaryContainer = ApexVioletLight,
    tertiary = ApexSuccess,
    onTertiary = Color(0xFF032310),
    background = ApexBackground,
    onBackground = ApexTextPrimary,
    surface = ApexSurface,
    onSurface = ApexTextPrimary,
    surfaceVariant = ApexSurfaceSecondary,
    onSurfaceVariant = ApexTextSecondary,
    outline = ApexBorder,
    outlineVariant = Color(0xFF1A2636),
    error = ApexError,
    onError = Color.White
)

private val ApexAmoledColorScheme = ApexDarkColorScheme.copy(
    background = ApexAmoledBackground,
    surface = Color(0xFF0A0F1A),
    surfaceVariant = Color(0xFF141D2E)
)

private val ApexLightColorScheme = lightColorScheme(
    primary = ApexLightPrimary,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFE0F2FE),
    onPrimaryContainer = Color(0xFF0369A1),
    secondary = ApexLightSecondary,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFEDE9FE),
    onSecondaryContainer = Color(0xFF5B21B6),
    tertiary = Color(0xFF15803D),
    onTertiary = Color.White,
    background = ApexLightBackground,
    onBackground = ApexLightOnBackground,
    surface = ApexLightSurface,
    onSurface = ApexLightOnBackground,
    surfaceVariant = ApexLightSurfaceVariant,
    onSurfaceVariant = ApexLightOnSurfaceVariant,
    outline = ApexLightBorder,
    outlineVariant = Color(0xFFE2E8F0),
    error = Color(0xFFDC2626),
    onError = Color.White
)

val ApexShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(18.dp),
    extraLarge = RoundedCornerShape(24.dp)
)

@Composable
fun ApexBusinessStudioTheme(
    themeMode: ApexThemeMode = ApexThemeMode.DARK,
    content: @Composable () -> Unit
) {
    val colorScheme = when (themeMode) {
        ApexThemeMode.DARK -> ApexDarkColorScheme
        ApexThemeMode.AMOLED -> ApexAmoledColorScheme
        ApexThemeMode.LIGHT -> ApexLightColorScheme
    }

    val semanticColors = when (themeMode) {
        ApexThemeMode.LIGHT -> ApexSemanticColors(
            success = Color(0xFF16A34A),
            warning = Color(0xFFD97706),
            error = Color(0xFFDC2626),
            border = ApexLightBorder,
            surfaceElevated = Color(0xFFF8FAFC),
            cyanAccent = ApexLightPrimary,
            violetAccent = ApexLightSecondary,
            textMuted = Color(0xFF64748B)
        )
        ApexThemeMode.AMOLED -> ApexSemanticColors(
            success = ApexSuccess,
            warning = ApexWarning,
            error = ApexError,
            border = Color(0xFF1E293B),
            surfaceElevated = Color(0xFF0C1220),
            cyanAccent = ApexCyan,
            violetAccent = ApexViolet,
            textMuted = ApexTextMuted
        )
        ApexThemeMode.DARK -> ApexSemanticColors(
            success = ApexSuccess,
            warning = ApexWarning,
            error = ApexError,
            border = ApexBorder,
            surfaceElevated = ApexSurfaceElevated,
            cyanAccent = ApexCyan,
            violetAccent = ApexViolet,
            textMuted = ApexTextMuted
        )
    }

    CompositionLocalProvider(LocalApexColors provides semanticColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = Typography,
            shapes = ApexShapes,
            content = content
        )
    }
}
