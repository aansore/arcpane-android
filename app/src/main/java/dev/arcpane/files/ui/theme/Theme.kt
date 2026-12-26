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
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import dev.arcpane.files.data.AppLanguage
import dev.arcpane.files.data.AppPreferences
import dev.arcpane.files.data.ThemeMode
import dev.arcpane.files.ui.i18n.ArcStrings
import dev.arcpane.files.ui.i18n.LocalArcStrings
import java.util.Locale

@Immutable
data class ArcPaneUiScale(
    val fontScale: Float = AppPreferences.DEFAULT_UI_FONT_SCALE,
    val iconSizeDp: Float = AppPreferences.DEFAULT_UI_ICON_SIZE_DP
) {
    val iconScale: Float
        get() = (iconSizeDp / AppPreferences.DEFAULT_UI_ICON_SIZE_DP).coerceIn(0.65f, 1.75f)
}

val LocalArcPaneUiScale = compositionLocalOf { ArcPaneUiScale() }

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
    surfaceContainerLow = Color(0xFF121926),
    surfaceContainer = DarkSurfaceElevated,
    surfaceContainerHigh = DarkSurfaceVariant,
    surfaceContainerHighest = Color(0xFF202B3F),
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

private fun buildScaledTypography(fontScale: Float): Typography {
    val s = fontScale.coerceIn(AppPreferences.MIN_UI_FONT_SCALE, AppPreferences.MAX_UI_FONT_SCALE)
    return Typography(
        titleLarge = TextStyle(fontSize = (17f * s).sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.2).sp),
        titleMedium = TextStyle(fontSize = (14.5f * s).sp, fontWeight = FontWeight.SemiBold, letterSpacing = (-0.1).sp),
        labelLarge = TextStyle(fontSize = (11f * s).sp, fontWeight = FontWeight.SemiBold, letterSpacing = 0.2.sp),
        bodyMedium = TextStyle(fontSize = (12f * s).sp, lineHeight = (16f * s).sp),
        bodySmall = TextStyle(fontSize = (10.5f * s).sp, lineHeight = (13.5f * s).sp),
        labelSmall = TextStyle(fontSize = (9.5f * s).sp, fontFamily = FontFamily.Monospace)
    )
}

@Composable
fun ArcPaneTheme(
    themeMode: ThemeMode = ThemeMode.DARK,
    dynamicColor: Boolean = false,
    uiFontScale: Float = AppPreferences.DEFAULT_UI_FONT_SCALE,
    uiIconSizeDp: Float = AppPreferences.DEFAULT_UI_ICON_SIZE_DP,
    language: AppLanguage = AppLanguage.SYSTEM,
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

    val clampedFont = uiFontScale.coerceIn(AppPreferences.MIN_UI_FONT_SCALE, AppPreferences.MAX_UI_FONT_SCALE)
    val clampedIcon = uiIconSizeDp.coerceIn(AppPreferences.MIN_UI_ICON_SIZE_DP, AppPreferences.MAX_UI_ICON_SIZE_DP)
    val typography = remember(clampedFont) { buildScaledTypography(clampedFont) }
    val uiScale = remember(clampedFont, clampedIcon) { ArcPaneUiScale(clampedFont, clampedIcon) }
    val configuration = LocalConfiguration.current
    val sysLocaleTag = configuration.locales[0]?.toLanguageTag() ?: Locale.getDefault().toLanguageTag()
    val strings = remember(language, sysLocaleTag) { ArcStrings.resolve(language, sysLocaleTag) }

    CompositionLocalProvider(
        LocalArcPaneUiScale provides uiScale,
        LocalArcStrings provides strings
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = typography,
            content = content
        )
    }
}
