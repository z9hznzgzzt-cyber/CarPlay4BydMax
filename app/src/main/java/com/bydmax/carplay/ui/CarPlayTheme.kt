package com.bydmax.carplay.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

/** High-contrast dark automotive palette written from scratch (GPL-3.0). */
object CarPlayColors {
    val Background = Color(0xFF0B0F14)
    val Surface = Color(0xFF141B24)
    val SurfaceElevated = Color(0xFF1D2733)
    val Border = Color(0xFF2B394A)
    val Primary = Color(0xFF38BDF8)
    val OnPrimary = Color(0xFF05131E)
    val Success = Color(0xFF22C55E)
    val Warning = Color(0xFFF59E0B)
    val Danger = Color(0xFFEF4444)
    val TextPrimary = Color(0xFFF1F5F9)
    val TextSecondary = Color(0xFF94A3B8)
}

private val AutomotiveDarkScheme = darkColorScheme(
    primary = CarPlayColors.Primary,
    onPrimary = CarPlayColors.OnPrimary,
    background = CarPlayColors.Background,
    onBackground = CarPlayColors.TextPrimary,
    surface = CarPlayColors.Surface,
    onSurface = CarPlayColors.TextPrimary,
    surfaceVariant = CarPlayColors.SurfaceElevated,
    onSurfaceVariant = CarPlayColors.TextSecondary,
    outline = CarPlayColors.Border,
    error = CarPlayColors.Danger,
    onError = Color.White,
)

private val AutomotiveTypography = Typography(
    headlineMedium = TextStyle(
        fontSize = 26.sp,
        fontWeight = FontWeight.Bold,
        color = CarPlayColors.TextPrimary,
    ),
    titleLarge = TextStyle(
        fontSize = 20.sp,
        fontWeight = FontWeight.SemiBold,
        color = CarPlayColors.TextPrimary,
    ),
    titleMedium = TextStyle(
        fontSize = 17.sp,
        fontWeight = FontWeight.SemiBold,
        color = CarPlayColors.TextPrimary,
    ),
    bodyLarge = TextStyle(
        fontSize = 15.sp,
        color = CarPlayColors.TextPrimary,
    ),
    bodyMedium = TextStyle(
        fontSize = 14.sp,
        color = CarPlayColors.TextSecondary,
    ),
    labelLarge = TextStyle(
        fontSize = 15.sp,
        fontWeight = FontWeight.SemiBold,
    ),
)

@Composable
fun CarPlayTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = AutomotiveDarkScheme,
        typography = AutomotiveTypography,
        content = content,
    )
}
