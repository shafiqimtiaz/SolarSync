package com.solarsync.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val SolarOrange = Color(0xFFFF8C42)
private val SolarOrangeLight = Color(0xFFFFB74D)
private val SolarAmber = Color(0xFFFFC107)
private val DeepSpace = Color(0xFF0D1117)
private val DarkSurface = Color(0xFF161B22)
private val DarkSurfaceVariant = Color(0xFF21262D)

private val DarkColorScheme = darkColorScheme(
    primary = SolarOrange,
    onPrimary = Color.Black,
    primaryContainer = Color(0xFF4A2800),
    onPrimaryContainer = SolarOrangeLight,
    secondary = SolarAmber,
    onSecondary = Color.Black,
    background = DeepSpace,
    onBackground = Color(0xFFE6EDF3),
    surface = DarkSurface,
    onSurface = Color(0xFFE6EDF3),
    surfaceVariant = DarkSurfaceVariant,
    onSurfaceVariant = Color(0xFF8B949E),
    error = Color(0xFFF85149),
    onError = Color.White
)

@Composable
fun SolarSyncTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = DarkColorScheme,
        typography = Typography(),
        content = content
    )
}
