package com.example.localpilot.ui.theme

import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color

// Navy and cyan, taken from the app icon. Change `primary` to re-colour the app.
internal val DarkColors = darkColorScheme(
    primary = Color(0xFF6FE0F5),
    onPrimary = Color(0xFF04222A),
    secondaryContainer = Color(0xFF1B3646), // your messages
    onSecondaryContainer = Color(0xFFE8EDF4),
    background = Color(0xFF0B0F17),
    onBackground = Color(0xFFE8EDF4),
    surface = Color(0xFF151B26),
    onSurface = Color(0xFFE8EDF4),
    surfaceContainerHighest = Color(0xFF232C3A),
    onSurfaceVariant = Color(0xFF93A0B3),
    outline = Color(0xFF5C6A7E),
    outlineVariant = Color(0xFF232C3A),
    error = Color(0xFFFF9A8F),
    onError = Color(0xFF3B0D08)
)

internal val LightColors = lightColorScheme(
    primary = Color(0xFF0B7285),
    onPrimary = Color.White,
    secondaryContainer = Color(0xFFD5EDF3),
    onSecondaryContainer = Color(0xFF121822),
    background = Color(0xFFF5F8FB),
    onBackground = Color(0xFF121822),
    surface = Color.White,
    onSurface = Color(0xFF121822),
    surfaceContainerHighest = Color(0xFFDDE4EC),
    onSurfaceVariant = Color(0xFF5A6678),
    outline = Color(0xFF7C889A),
    outlineVariant = Color(0xFFDDE4EC),
    error = Color(0xFFB3392F),
    onError = Color.White
)
