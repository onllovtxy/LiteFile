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
    activeHeaderBg = Color(0xFFE6F4F1),
    inactiveHeaderBg = Color(0xFFF1F5F9),
    activeIndicator = Color(0xFF0D9488),
    inactiveIndicator = Color(0xFFCBD5E1),
    paneBg = Color(0xFFFFFFFF),
    inactivePaneBg = Color(0xFFFAFAFC),
    selectedRowBg = Color(0xFFCCFBF1),
    hairline = Color(0xFFEAECEF),
    paneDivider = Color(0xFFCBD5E1),
    toolbarBg = Color(0xFFF8FAFC),
    subtleText = Color(0xFF64748B),
    topBarBg = Color(0xFF0F766E),
    topBarContent = Color(0xFFFFFFFF)
)

private val DarkPaneColors = PaneColors(
    activeHeaderBg = Color(0xFF132E2B),
    inactiveHeaderBg = Color(0xFF1B1F24),
    activeIndicator = Color(0xFF2DD4BF),
    inactiveIndicator = Color(0xFF334155),
    paneBg = Color(0xFF111418),
    inactivePaneBg = Color(0xFF0E1115),
    selectedRowBg = Color(0xFF154743),
    hairline = Color(0xFF1F262E),
    paneDivider = Color(0xFF2D3748),
    toolbarBg = Color(0xFF161B22),
    subtleText = Color(0xFF94A3B8),
    topBarBg = Color(0xFF0F2F2C),
    topBarContent = Color(0xFFE6FFFA)
)

val LocalPaneColors = staticCompositionLocalOf { LightPaneColors }

private val LightColorScheme = lightColorScheme(
    primary = Color(0xFF0F766E),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFCCFBF1),
    onPrimaryContainer = Color(0xFF134E4A),
    secondary = Color(0xFF475569),
    onSecondary = Color.White,
    background = Color(0xFFF8FAFC),
    onBackground = Color(0xFF0F172A),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF0F172A),
    surfaceVariant = Color(0xFFF1F5F9),
    onSurfaceVariant = Color(0xFF475569),
    outline = Color(0xFFCBD5E1),
    error = Color(0xFFDC2626),
    onError = Color.White
)

private val DarkColorScheme = darkColorScheme(
    primary = Color(0xFF2DD4BF),
    onPrimary = Color(0xFF042F2E),
    primaryContainer = Color(0xFF115E59),
    onPrimaryContainer = Color(0xFFCCFBF1),
    secondary = Color(0xFF94A3B8),
    onSecondary = Color(0xFF0F172A),
    background = Color(0xFF0E1115),
    onBackground = Color(0xFFE2E8F0),
    surface = Color(0xFF161B22),
    onSurface = Color(0xFFE2E8F0),
    surfaceVariant = Color(0xFF1E293B),
    onSurfaceVariant = Color(0xFF94A3B8),
    outline = Color(0xFF334155),
    error = Color(0xFFF87171),
    onError = Color(0xFF450A0A)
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
            // Top bar uses deep teal in both themes, so status bar icons always stay light.
            controller.isAppearanceLightStatusBars = false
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
