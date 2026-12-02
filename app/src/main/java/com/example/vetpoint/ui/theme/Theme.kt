package com.example.vetpoint.ui.theme

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat

private val LightColorScheme = lightColorScheme(
    primary = VetPrimary,
    onPrimary = VetOnPrimary,
    primaryContainer = VetPrimaryContainer,
    onPrimaryContainer = VetOnPrimaryContainer,
    secondary = VetSecondary,
    onSecondary = VetOnSecondary,
    secondaryContainer = VetSecondaryContainer,
    onSecondaryContainer = VetOnSecondaryContainer,
    error = VetEmergency,
    onError = VetOnEmergency,
    errorContainer = VetEmergencyContainer,
    onErrorContainer = VetOnEmergencyContainer,
    background = VetBackground,
    onBackground = VetOnBackground,
    surface = VetSurface,
    onSurface = VetOnSurface,
    surfaceVariant = VetSurfaceVariant,
    onSurfaceVariant = VetOnSurfaceVariant,
    outline = VetOutline
)

private val DarkColorScheme = darkColorScheme(
    primary = VetDarkPrimary,
    onPrimary = VetDarkOnPrimary,
    primaryContainer = VetDarkPrimaryContainer,
    onPrimaryContainer = VetDarkOnPrimaryContainer,
    secondary = VetDarkSecondary,
    onSecondary = VetDarkOnSecondary,
    secondaryContainer = VetDarkSecondaryContainer,
    onSecondaryContainer = VetDarkOnSecondaryContainer,
    error = VetDarkEmergency,
    onError = VetDarkOnEmergency,
    errorContainer = VetDarkEmergencyContainer,
    onErrorContainer = VetDarkOnEmergencyContainer,
    background = VetDarkBackground,
    onBackground = VetDarkOnBackground,
    surface = VetDarkSurface,
    onSurface = VetDarkOnSurface,
    surfaceVariant = VetDarkSurfaceVariant,
    onSurfaceVariant = VetDarkOnSurfaceVariant,
    outline = VetDarkOutline
)

@Composable
fun VetPointTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme
    val view = LocalView.current

    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as Activity).window
            val barColor = if (darkTheme) VetDarkSurface.toArgb() else VetPrimary.toArgb()
            @Suppress("DEPRECATION")
            window.statusBarColor = barColor
            WindowCompat.getInsetsController(window, view).isAppearanceLightStatusBars = false
        }
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography,
        content = content
    )
}