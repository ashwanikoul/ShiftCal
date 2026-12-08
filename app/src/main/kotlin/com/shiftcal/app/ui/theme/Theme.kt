package com.shiftcal.app.ui.theme

import android.app.Activity
import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import com.shiftcal.app.domain.model.ThemeMode

val LocalShiftCalDarkTheme = staticCompositionLocalOf { false }

private val LightColorScheme = lightColorScheme(
    primary = Color(0xFF005B7F),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFC8E9FF),
    onPrimaryContainer = Color(0xFF001E2E),
    secondary = Color(0xFF446273),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFD2EBF9),
    onSecondaryContainer = Color(0xFF0F2C3B),
    tertiary = Color(0xFF5D5386),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFE4DFFF),
    onTertiaryContainer = Color(0xFF1A1240),
    background = Color(0xFFF7FAFC),
    onBackground = Color(0xFF171C20),
    surface = Color(0xFFF7FAFC),
    onSurface = Color(0xFF171C20),
    surfaceVariant = Color(0xFFDEE5EC),
    onSurfaceVariant = Color(0xFF424B52),
    outline = Color(0xFF727C84),
    outlineVariant = Color(0xFFC2CCD4),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFF1F5F9),
    surfaceContainer = Color(0xFFEBF0F5),
    surfaceContainerHigh = Color(0xFFE4EBF1),
    surfaceContainerHighest = Color(0xFFDEE6ED),
)

private val DarkColorScheme = darkColorScheme(
    primary = Color(0xFF87CFF9),
    onPrimary = Color(0xFF00344A),
    primaryContainer = Color(0xFF004C6A),
    onPrimaryContainer = Color(0xFFC8E9FF),
    secondary = Color(0xFFB0CADC),
    onSecondary = Color(0xFF193342),
    secondaryContainer = Color(0xFF2B4859),
    onSecondaryContainer = Color(0xFFD2EBF9),
    tertiary = Color(0xFFC8BFFF),
    onTertiary = Color(0xFF2F2655),
    tertiaryContainer = Color(0xFF453C6D),
    onTertiaryContainer = Color(0xFFE4DFFF),
    background = Color(0xFF0F1417),
    onBackground = Color(0xFFE0E5E9),
    surface = Color(0xFF0F1417),
    onSurface = Color(0xFFE0E5E9),
    surfaceVariant = Color(0xFF40484F),
    onSurfaceVariant = Color(0xFFC0C9D1),
    outline = Color(0xFF8A939B),
    outlineVariant = Color(0xFF40484F),
    surfaceContainerLowest = Color(0xFF0A0E11),
    surfaceContainerLow = Color(0xFF171C20),
    surfaceContainer = Color(0xFF1B2125),
    surfaceContainerHigh = Color(0xFF252B30),
    surfaceContainerHighest = Color(0xFF30363C),
)

@Composable
fun ShiftCalTheme(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit,
) {
    val systemDark = isSystemInDarkTheme()
    val darkTheme = when (themeMode) {
        ThemeMode.SYSTEM -> systemDark
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }

    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val context = LocalContext.current
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        darkTheme -> DarkColorScheme
        else -> LightColorScheme
    }

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window
            if (window != null) {
                val controller = WindowCompat.getInsetsController(window, view)
                controller.isAppearanceLightStatusBars = !darkTheme
                controller.isAppearanceLightNavigationBars = !darkTheme
            }
        }
    }

    CompositionLocalProvider(LocalShiftCalDarkTheme provides darkTheme) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = Typography,
            content = content,
        )
    }
}
