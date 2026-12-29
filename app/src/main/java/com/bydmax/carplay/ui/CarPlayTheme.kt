package com.bydmax.carplay.ui

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bydmax.carplay.session.AppThemeMode

/**
 * High-contrast automotive OLED palette aligned to BYD Max `UI_SPEC.md` (GPL-3.0).
 * Strict 4 semantic colors: Positive Green `#00A86B`, Info Blue `#2B82F6`,
 * Warning Amber `#F59E0B`, and Danger Red `#E53935`.
 */
@Immutable
data class CarPlayPalette(
    val background: Color,
    val surface: Color,
    val surfaceElevated: Color,
    val border: Color,
    val primary: Color,
    val onPrimary: Color,
    val info: Color,
    val success: Color,
    val warning: Color,
    val danger: Color,
    val textPrimary: Color,
    val textSecondary: Color,
)

private val DarkPalette = CarPlayPalette(
    background = Color(0xFF000000),
    surface = Color(0xFF12161C),
    surfaceElevated = Color(0xFF1E232B),
    border = Color(0xFF262C36),
    primary = Color(0xFF00A86B),
    onPrimary = Color(0xFFFFFFFF),
    info = Color(0xFF2B82F6),
    success = Color(0xFF00A86B),
    warning = Color(0xFFF59E0B),
    danger = Color(0xFFE53935),
    textPrimary = Color(0xFFF3F4F6),
    textSecondary = Color(0xFF9CA3AF),
)

private val LightPalette = CarPlayPalette(
    background = Color(0xFFF2F4F7),
    surface = Color(0xFFFFFFFF),
    surfaceElevated = Color(0xFFE5E7EB),
    border = Color(0xFFD8DEE6),
    primary = Color(0xFF00A86B),
    onPrimary = Color(0xFFFFFFFF),
    info = Color(0xFF2B82F6),
    success = Color(0xFF00A86B),
    warning = Color(0xFFF59E0B),
    danger = Color(0xFFE53935),
    textPrimary = Color(0xFF111827),
    textSecondary = Color(0xFF4B5563),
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
    val Info: Color @Composable get() = LocalCarPlayPalette.current.info
    val Success: Color @Composable get() = LocalCarPlayPalette.current.success
    val Warning: Color @Composable get() = LocalCarPlayPalette.current.warning
    val Danger: Color @Composable get() = LocalCarPlayPalette.current.danger
    val TextPrimary: Color @Composable get() = LocalCarPlayPalette.current.textPrimary
    val TextSecondary: Color @Composable get() = LocalCarPlayPalette.current.textSecondary
}

/**
 * Typography intentionally omits hardcoded `color` so buttons, chips, and badges always inherit
 * `LocalContentColor` (e.g., white text on green primary buttons in both Dark and Light modes).
 */
private val AutomotiveTypography = Typography(
    headlineMedium = TextStyle(
        fontSize = 26.sp,
        fontWeight = FontWeight.SemiBold,
    ),
    titleLarge = TextStyle(
        fontSize = 20.sp,
        fontWeight = FontWeight.SemiBold,
    ),
    titleMedium = TextStyle(
        fontSize = 17.sp,
        fontWeight = FontWeight.SemiBold,
    ),
    bodyLarge = TextStyle(
        fontSize = 16.sp,
    ),
    bodyMedium = TextStyle(
        fontSize = 14.sp,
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
            secondary = palette.info,
            onSecondary = Color.White,
            secondaryContainer = palette.primary,
            onSecondaryContainer = Color.White,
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
            secondary = palette.info,
            onSecondary = Color.White,
            secondaryContainer = palette.primary,
            onSecondaryContainer = Color.White,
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
            typography = AutomotiveTypography,
            content = content,
        )
    }
}

@Composable
fun carPlayFilterChipColors() = FilterChipDefaults.filterChipColors(
    containerColor = CarPlayColors.SurfaceElevated,
    labelColor = CarPlayColors.TextPrimary,
    selectedContainerColor = CarPlayColors.Primary,
    selectedLabelColor = CarPlayColors.OnPrimary,
)

/** Unified BYD Max-style header (`< Voltar` top-left >= 56 dp, title, optional right badge). */
@Composable
fun CarPlayTopHeader(
    title: String,
    subtitle: String? = null,
    onBack: (() -> Unit)? = null,
    backLabel: String = "Voltar",
    trailingBadge: (@Composable () -> Unit)? = null,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 60.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        if (onBack != null) {
            OutlinedButton(
                onClick = onBack,
                modifier = Modifier
                    .height(56.dp)
                    .widthIn(min = 112.dp),
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, CarPlayColors.Border),
                colors = ButtonDefaults.outlinedButtonColors(
                    containerColor = CarPlayColors.Surface,
                    contentColor = CarPlayColors.TextPrimary,
                ),
            ) {
                BackChevronIcon(color = CarPlayColors.TextPrimary, size = 18.dp)
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = backLabel,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }

        androidx.compose.foundation.layout.Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = title,
                color = CarPlayColors.TextPrimary,
                style = MaterialTheme.typography.headlineMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    color = CarPlayColors.TextSecondary,
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        if (trailingBadge != null) {
            trailingBadge()
        }
    }
}

@Composable
fun CarPlayStatusPill(
    text: String,
    accentColor: Color,
) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(12.dp))
            .background(accentColor.copy(alpha = 0.16f))
            .padding(horizontal = 16.dp, vertical = 10.dp),
    ) {
        Text(
            text = text,
            color = accentColor,
            fontSize = 15.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
        )
    }
}

@Composable
private fun BackChevronIcon(color: Color, size: Dp) {
    Canvas(modifier = Modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val path = Path().apply {
            moveTo(w * 0.65f, h * 0.18f)
            lineTo(w * 0.30f, h * 0.50f)
            lineTo(w * 0.65f, h * 0.82f)
        }
        drawPath(
            path = path,
            color = color,
            style = Stroke(width = 2.2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
        )
    }
}

/** Deep-link helper to open BYD Max CarPlay settings or Android Bluetooth pairing safely. */
object BydMaxNavigationHelper {
    private const val BYD_MAX_PACKAGE = "com.bydmax.app"
    private const val BYD_MAX_CARPLAY_ACTIVITY = "com.bydmax.app.carplay.CarPlayBridgeActivity"
    private const val EXTRA_OPEN_CARPLAY_SETTINGS = "open_carplay_settings"

    fun openBydMaxCarPlaySettings(context: Context): Boolean {
        val direct = Intent().apply {
            component = ComponentName(BYD_MAX_PACKAGE, BYD_MAX_CARPLAY_ACTIVITY)
            putExtra(EXTRA_OPEN_CARPLAY_SETTINGS, true)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        if (runCatching { context.startActivity(direct); true }.getOrDefault(false)) {
            return true
        }
        val launch = context.packageManager.getLaunchIntentForPackage(BYD_MAX_PACKAGE)?.apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        } ?: return false
        return runCatching { context.startActivity(launch); true }.getOrDefault(false)
    }

    fun openBluetoothPairingSettings(context: Context): Boolean {
        val intent = Intent(Settings.ACTION_BLUETOOTH_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return runCatching { context.startActivity(intent); true }.getOrDefault(false)
    }
}
