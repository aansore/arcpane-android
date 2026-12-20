package dev.arcpane.files.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import dev.arcpane.files.data.ThemeMode

private val LightColors = lightColorScheme(
    primary = ArcBlue,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFE0F2FE),
    onPrimaryContainer = Color(0xFF0C4A6E),
    secondary = Color(0xFF0F766E),
    secondaryContainer = Color(0xFFCCFBF1),
    onSecondaryContainer = Color(0xFF115E59),
    background = LightBackground,
    surface = LightSurface,
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = LightSurfaceElevated,
    surfaceContainer = LightSurface,
    surfaceContainerHigh = LightSurfaceVariant,
    surfaceVariant = LightSurfaceVariant,
    onBackground = LightOnSurface,
    onSurface = LightOnSurface,
    onSurfaceVariant = LightOnSurfaceVariant,
    outlineVariant = LightOutline,
    error = Color(0xFFDC2626)
)

private val DarkColors = darkColorScheme(
    primary = ArcCyan,
    onPrimary = Color(0xFF082F49),
    primaryContainer = Color(0xFF0C4A6E),
    onPrimaryContainer = Color(0xFFE0F2FE),
    secondary = ArcTeal,
    secondaryContainer = Color(0xFF134E4A),
    onSecondaryContainer = Color(0xFFCCFBF1),
    background = DarkBackground,
    surface = DarkSurface,
    surfaceContainerLowest = DarkBackground,
    surfaceContainerLow = Color(0xFF0C1425),
    surfaceContainer = DarkSurfaceElevated,
    surfaceContainerHigh = DarkSurfaceVariant,
    surfaceVariant = DarkSurfaceVariant,
    onBackground = DarkOnSurface,
    onSurface = DarkOnSurface,
    onSurfaceVariant = DarkOnSurfaceVariant,
    outlineVariant = DarkOutline,
    error = ArcRed
)

private val OledColors = darkColorScheme(
    primary = ArcCyan,
    onPrimary = Color(0xFF082F49),
    primaryContainer = Color(0xFF0A324C),
    onPrimaryContainer = Color(0xFFE0F2FE),
    secondary = ArcTeal,
    secondaryContainer = Color(0xFF0E3A37),
    onSecondaryContainer = Color(0xFFCCFBF1),
    background = OledBackground,
    surface = OledSurface,
    surfaceContainerLowest = Color.Black,
    surfaceContainerLow = OledSurface,
    surfaceContainer = OledSurfaceElevated,
    surfaceContainerHigh = OledSurfaceVariant,
    surfaceContainerHighest = Color(0xFF202633),
    surfaceVariant = OledSurfaceVariant,
    onBackground = Color(0xFFF8FAFC),
    onSurface = Color(0xFFF8FAFC),
    onSurfaceVariant = Color(0xFF94A3B8),
    outlineVariant = Color(0xFF1F2735),
    error = ArcRed
)

private val ArcTypography = Typography(
    titleLarge = TextStyle(fontSize = 20.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.2).sp),
    titleMedium = TextStyle(fontSize = 16.sp, fontWeight = FontWeight.SemiBold, letterSpacing = (-0.1).sp),
    labelLarge = TextStyle(fontSize = 12.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 0.2.sp),
    bodyMedium = TextStyle(fontSize = 13.5.sp, lineHeight = 18.sp),
    bodySmall = TextStyle(fontSize = 11.5.sp, lineHeight = 15.sp),
    labelSmall = TextStyle(fontSize = 10.sp, fontFamily = FontFamily.Monospace)
)

@Composable
fun ArcPaneTheme(
    themeMode: ThemeMode = ThemeMode.DARK,
    dynamicColor: Boolean = true,
    content: @Composable () -> Unit
) {
    val systemDark = isSystemInDarkTheme()
    val useDark = when (themeMode) {
        ThemeMode.SYSTEM -> systemDark
        ThemeMode.LIGHT -> false
        ThemeMode.DARK, ThemeMode.OLED -> true
    }

    val colorScheme = when {
        themeMode == ThemeMode.OLED -> {
            if (dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                dynamicDarkColorScheme(LocalContext.current).copy(
                    background = Color.Black,
                    surface = OledSurface,
                    surfaceContainerLowest = Color.Black,
                    surfaceContainerLow = OledSurface,
                    surfaceContainer = OledSurfaceElevated,
                    surfaceContainerHigh = OledSurfaceVariant
                )
            } else {
                OledColors
            }
        }
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val ctx = LocalContext.current
            if (useDark) dynamicDarkColorScheme(ctx) else dynamicLightColorScheme(ctx)
        }
        useDark -> DarkColors
        else -> LightColors
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = ArcTypography,
        content = content
    )
}
