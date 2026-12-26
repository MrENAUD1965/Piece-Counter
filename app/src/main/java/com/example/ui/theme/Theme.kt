package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val DarkColorScheme = darkColorScheme(
    primary = NeonCyan,
    onPrimary = DarkBgPrimary,
    primaryContainer = Color(0xFF004D56),
    onPrimaryContainer = NeonCyan,
    secondary = AmberGold,
    onSecondary = DarkBgPrimary,
    secondaryContainer = Color(0xFF534500),
    onSecondaryContainer = AmberGold,
    tertiary = EmeraldGreen,
    onTertiary = DarkBgPrimary,
    background = DarkBgPrimary,
    onBackground = TextPrimary,
    surface = DarkBgSurface,
    onSurface = TextPrimary,
    surfaceVariant = DarkBgSurfaceElevated,
    onSurfaceVariant = TextSecondary,
    outline = DarkBorder,
    outlineVariant = Color(0xFF1E293B)
)

@Composable
fun PieceCountTheme(
    darkTheme: Boolean = true, // Default to sleek dark mode as requested
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = DarkColorScheme,
        typography = Typography,
        content = content
    )
}
