package com.bydmax.carplay.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.bydmax.carplay.session.AppThemeMode

/** High-contrast automotive color palette written from scratch (GPL-3.0). */
@Immutable
data class CarPlayPalette(
    val background: Color,
    val surface: Color,
    val surfaceElevated: Color,
    val border: Color,
    val primary: Color,
    val onPrimary: Color,
    val success: Color,
    val warning: Color,
    val danger: Color,
    val textPrimary: Color,
    val textSecondary: Color,
)

private val DarkPalette = CarPlayPalette(
    background = Color(0xFF0B0F14),
    surface = Color(0xFF141B24),
    surfaceElevated = Color(0xFF1D2733),
    border = Color(0xFF2B394A),
    primary = Color(0xFF38BDF8),
    onPrimary = Color(0xFF05131E),
    success = Color(0xFF22C55E),
    warning = Color(0xFFF59E0B),
    danger = Color(0xFFEF4444),
    textPrimary = Color(0xFFF1F5F9),
    textSecondary = Color(0xFF94A3B8),
)

private val LightPalette = CarPlayPalette(
    background = Color(0xFFF3F6FA),
    surface = Color(0xFFFFFFFF),
    surfaceElevated = Color(0xFFE7EEF6),
    border = Color(0xFFCBD5E1),
    primary = Color(0xFF0284C7),
    onPrimary = Color(0xFFFFFFFF),
    success = Color(0xFF15803D),
    warning = Color(0xFFB45309),
    danger = Color(0xFFDC2626),
    textPrimary = Color(0xFF0F172A),
    textSecondary = Color(0xFF475569),
)

private val LocalCarPlayPalette = staticCompositionLocalOf { DarkPalette }

/** Convenience accessor for current theme-aware automotive tokens. */
object CarPlayColors {
    val Background: Color @Composable get() = LocalCarPlayPalette.current.background
    val Surface: Color @Composable get() = LocalCarPlayPalette.current.surface
    val SurfaceElevated: Color @Composable get() = LocalCarPlayPalette.current.surfaceElevated
    val Border: Color @Composable get() = LocalCarPlayPalette.current.border
    val Primary: Color @Composable get() = LocalCarPlayPalette.current.primary
    val OnPrimary: Color @Composable get() = LocalCarPlayPalette.current.onPrimary
    val Success: Color @Composable get() = LocalCarPlayPalette.current.success
    val Warning: Color @Composable get() = LocalCarPlayPalette.current.warning
    val Danger: Color @Composable get() = LocalCarPlayPalette.current.danger
    val TextPrimary: Color @Composable get() = LocalCarPlayPalette.current.textPrimary
    val TextSecondary: Color @Composable get() = LocalCarPlayPalette.current.textSecondary
}

private fun typographyFor(palette: CarPlayPalette) = Typography(
    headlineMedium = TextStyle(
        fontSize = 26.sp,
        fontWeight = FontWeight.Bold,
        color = palette.textPrimary,
    ),
    titleLarge = TextStyle(
        fontSize = 20.sp,
        fontWeight = FontWeight.SemiBold,
        color = palette.textPrimary,
    ),
    titleMedium = TextStyle(
        fontSize = 17.sp,
        fontWeight = FontWeight.SemiBold,
        color = palette.textPrimary,
    ),
    bodyLarge = TextStyle(
        fontSize = 15.sp,
        color = palette.textPrimary,
    ),
    bodyMedium = TextStyle(
        fontSize = 14.sp,
        color = palette.textSecondary,
    ),
    labelLarge = TextStyle(
        fontSize = 15.sp,
        fontWeight = FontWeight.SemiBold,
    ),
)

@Composable
fun CarPlayTheme(
    themeMode: AppThemeMode = AppThemeMode.AUTO,
    content: @Composable () -> Unit,
) {
    val useDark = when (themeMode) {
        AppThemeMode.AUTO -> isSystemInDarkTheme()
        AppThemeMode.DARK -> true
        AppThemeMode.LIGHT -> false
    }
    val palette = if (useDark) DarkPalette else LightPalette
    val colorScheme = if (useDark) {
        darkColorScheme(
            primary = palette.primary,
            onPrimary = palette.onPrimary,
            background = palette.background,
            onBackground = palette.textPrimary,
            surface = palette.surface,
            onSurface = palette.textPrimary,
            surfaceVariant = palette.surfaceElevated,
            onSurfaceVariant = palette.textSecondary,
            outline = palette.border,
            error = palette.danger,
            onError = Color.White,
        )
    } else {
        lightColorScheme(
            primary = palette.primary,
            onPrimary = palette.onPrimary,
            background = palette.background,
            onBackground = palette.textPrimary,
            surface = palette.surface,
            onSurface = palette.textPrimary,
            surfaceVariant = palette.surfaceElevated,
            onSurfaceVariant = palette.textSecondary,
            outline = palette.border,
            error = palette.danger,
            onError = Color.White,
        )
    }

    CompositionLocalProvider(LocalCarPlayPalette provides palette) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = typographyFor(palette),
            content = content,
        )
    }
}
