package com.example.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable

private val DarkColorScheme = darkColorScheme(
    primary = EmeraldGreen,
    onPrimary = androidx.compose.ui.graphics.Color.White,
    secondary = SlateGray,
    onSecondary = DarkOnBackground,
    background = DarkBackground,
    onBackground = DarkOnBackground,
    surface = DarkSurface,
    onSurface = DarkOnSurface,
    surfaceVariant = SoftCharcoal,
    onSurfaceVariant = DarkOnSurface,
    outline = BorderGray
)

private val LightColorScheme = lightColorScheme(
    primary = EmeraldGreen,
    onPrimary = androidx.compose.ui.graphics.Color.White,
    secondary = LightSecondary,
    onSecondary = LightOnBackground,
    background = LightBackground,
    onBackground = LightOnBackground,
    surface = LightSurface,
    onSurface = LightOnSurface,
    surfaceVariant = LightSecondary,
    onSurfaceVariant = LightOnBackground,
    outline = androidx.compose.ui.graphics.Color.LightGray
)

@Composable
fun MyApplicationTheme(
    darkTheme: Boolean = true, // Dark theme is default as requested
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme

    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography,
        content = content
    )
}
