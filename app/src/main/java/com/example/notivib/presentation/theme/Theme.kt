package com.example.notivib.presentation.theme

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SwitchColors
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat

val LocalIsDarkTheme = compositionLocalOf { false }

@Composable
fun notiVibSwitchColors(isDark: Boolean = LocalIsDarkTheme.current): SwitchColors {
    return if (isDark) {
        SwitchDefaults.colors(
            checkedThumbColor = VibInkDark,
            checkedTrackColor = VibLime,
            checkedBorderColor = Color.Transparent,
            uncheckedThumbColor = DarkText,
            uncheckedTrackColor = Color(0xFF3A3631),
            uncheckedBorderColor = Color.Transparent
        )
    } else {
        SwitchDefaults.colors(
            checkedThumbColor = VibLime,
            checkedTrackColor = LightPrimary,
            checkedBorderColor = Color.Transparent,
            uncheckedThumbColor = Color.White,
            uncheckedTrackColor = Color(0xFFCFC6B8),
            uncheckedBorderColor = Color.Transparent
        )
    }
}

private val LightColorScheme = lightColorScheme(
    primary = LightPrimary,
    onPrimary = LightOnPrimary,
    secondary = VibLime,
    onSecondary = VibInkDark,
    background = LightScreen,
    onBackground = LightText,
    surface = LightSurface,
    onSurface = LightText,
    surfaceVariant = LightSurfaceVariant,
    onSurfaceVariant = LightTextMuted,
    error = VibDanger,
    onError = LightSurface,
    errorContainer = VibDanger.copy(alpha = 0.14f),
    onErrorContainer = VibDanger
)

private val DarkColorScheme = darkColorScheme(
    primary = DarkPrimary,
    onPrimary = DarkOnPrimary,
    secondary = VibLime,
    onSecondary = VibInkDark,
    background = DarkBackground,
    onBackground = DarkText,
    surface = DarkSurface,
    onSurface = DarkText,
    surfaceVariant = DarkSurfaceVariant,
    onSurfaceVariant = DarkTextMuted,
    error = VibDanger,
    onError = DarkText,
    errorContainer = VibDanger.copy(alpha = 0.18f),
    onErrorContainer = VibDanger
)

@Composable
fun NotiVibTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window
            if (window != null) {
                @Suppress("DEPRECATION")
                window.statusBarColor = colorScheme.background.toArgb()
                @Suppress("DEPRECATION")
                window.navigationBarColor = colorScheme.background.toArgb()
                val controller = WindowCompat.getInsetsController(window, view)
                controller.isAppearanceLightStatusBars = !darkTheme
                controller.isAppearanceLightNavigationBars = !darkTheme
            }
        }
    }

    CompositionLocalProvider(LocalIsDarkTheme provides darkTheme) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = Typography,
            content = content
        )
    }
}
