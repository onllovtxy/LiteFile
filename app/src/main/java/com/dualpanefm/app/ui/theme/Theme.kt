package com.dualpanefm.app.ui.theme

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import com.dualpanefm.app.model.ThemeMode

@Immutable
data class PaneColors(
    val activeHeaderBg: Color,
    val inactiveHeaderBg: Color,
    val activeIndicator: Color,
    val inactiveIndicator: Color,
    val paneBg: Color,
    val inactivePaneBg: Color,
    val selectedRowBg: Color,
    val hairline: Color,
    val paneDivider: Color,
    val toolbarBg: Color,
    val subtleText: Color,
    val topBarBg: Color,
    val topBarContent: Color
)

private val LightPaneColors = PaneColors(
    activeHeaderBg = Color(0xFFEEEEEE),
    inactiveHeaderBg = Color(0xFFFAFAFA),
    activeIndicator = Color(0xFF111111),
    inactiveIndicator = Color(0xFFDCDCDC),
    paneBg = Color(0xFFFFFFFF),
    inactivePaneBg = Color(0xFFF5F5F5),
    selectedRowBg = Color(0xFFDCDCDC),
    hairline = Color(0xFFE6E6E6),
    paneDivider = Color(0xFFCCCCCC),
    toolbarBg = Color(0xFFFFFFFF),
    subtleText = Color(0xFF666666),
    topBarBg = Color(0xFFFFFFFF),
    topBarContent = Color(0xFF111111)
)

private val DarkPaneColors = PaneColors(
    activeHeaderBg = Color(0xFF1A1A1A),
    inactiveHeaderBg = Color(0xFF0D0D0D),
    activeIndicator = Color(0xFFFFFFFF),
    inactiveIndicator = Color(0xFF303030),
    paneBg = Color(0xFF0A0A0A),
    inactivePaneBg = Color(0xFF000000),
    selectedRowBg = Color(0xFF333333),
    hairline = Color(0xFF1E1E1E),
    paneDivider = Color(0xFF333333),
    toolbarBg = Color(0xFF000000),
    subtleText = Color(0xFF9E9E9E),
    topBarBg = Color(0xFF000000),
    topBarContent = Color(0xFFFFFFFF)
)

val LocalPaneColors = staticCompositionLocalOf { LightPaneColors }

private val LightColorScheme = lightColorScheme(
    primary = Color(0xFF111111),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFE5E5E5),
    onPrimaryContainer = Color(0xFF111111),
    secondary = Color(0xFF555555),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFE5E5E5),
    onSecondaryContainer = Color(0xFF111111),
    tertiary = Color(0xFF333333),
    onTertiary = Color(0xFFFFFFFF),
    background = Color(0xFFFFFFFF),
    onBackground = Color(0xFF111111),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF111111),
    surfaceVariant = Color(0xFFEEEEEE),
    onSurfaceVariant = Color(0xFF555555),
    surfaceTint = Color.Transparent,
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFFAFAFA),
    surfaceContainer = Color(0xFFF5F5F5),
    surfaceContainerHigh = Color(0xFFEEEEEE),
    surfaceContainerHighest = Color(0xFFE5E5E5),
    outline = Color(0xFFCCCCCC),
    outlineVariant = Color(0xFFDCDCDC),
    inverseSurface = Color(0xFF1A1A1A),
    inverseOnSurface = Color(0xFFFFFFFF),
    inversePrimary = Color(0xFFFFFFFF),
    error = Color(0xFF111111),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFE5E5E5),
    onErrorContainer = Color(0xFF111111)
)

private val DarkColorScheme = darkColorScheme(
    primary = Color(0xFFFFFFFF),
    onPrimary = Color(0xFF000000),
    primaryContainer = Color(0xFF2E2E2E),
    onPrimaryContainer = Color(0xFFFFFFFF),
    secondary = Color(0xFFAAAAAA),
    onSecondary = Color(0xFF000000),
    secondaryContainer = Color(0xFF2A2A2A),
    onSecondaryContainer = Color(0xFFFFFFFF),
    tertiary = Color(0xFFD4D4D4),
    onTertiary = Color(0xFF000000),
    background = Color(0xFF000000),
    onBackground = Color(0xFFFFFFFF),
    surface = Color(0xFF121212),
    onSurface = Color(0xFFFFFFFF),
    surfaceVariant = Color(0xFF242424),
    onSurfaceVariant = Color(0xFFB0B0B0),
    surfaceTint = Color.Transparent,
    surfaceContainerLowest = Color(0xFF000000),
    surfaceContainerLow = Color(0xFF0D0D0D),
    surfaceContainer = Color(0xFF141414),
    surfaceContainerHigh = Color(0xFF1C1C1C),
    surfaceContainerHighest = Color(0xFF262626),
    outline = Color(0xFF404040),
    outlineVariant = Color(0xFF2E2E2E),
    inverseSurface = Color(0xFFEAEAEA),
    inverseOnSurface = Color(0xFF111111),
    inversePrimary = Color(0xFF111111),
    error = Color(0xFFFFFFFF),
    onError = Color(0xFF000000),
    errorContainer = Color(0xFF2A2A2A),
    onErrorContainer = Color(0xFFFFFFFF)
)

@Composable
fun DualPaneFMTheme(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    content: @Composable () -> Unit
) {
    val isDark = when (themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }
    val colorScheme = if (isDark) DarkColorScheme else LightColorScheme
    val paneColors = if (isDark) DarkPaneColors else LightPaneColors
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window ?: return@SideEffect
            val controller = WindowCompat.getInsetsController(window, view)
            controller.isAppearanceLightStatusBars = !isDark
            controller.isAppearanceLightNavigationBars = !isDark
        }
    }

    CompositionLocalProvider(LocalPaneColors provides paneColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            content = content
        )
    }
}
