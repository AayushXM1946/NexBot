package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val NexBotDarkColorScheme = darkColorScheme(
    primary = DiscordBlurple,
    onPrimary = Color.White,
    primaryContainer = ObsidianSurfaceHighest,
    onPrimaryContainer = Color(0xFFDDE1FF),
    secondary = CyberCyan,
    onSecondary = ObsidianCanvas,
    secondaryContainer = Color(0xFF10344A),
    onSecondaryContainer = Color(0xFFBAE6FD),
    tertiary = LavenderGlow,
    onTertiary = ObsidianCanvas,
    background = ObsidianCanvas,
    onBackground = TextPrimaryDark,
    surface = ObsidianSurface,
    onSurface = TextPrimaryDark,
    surfaceVariant = ObsidianSurfaceElevated,
    onSurfaceVariant = TextSecondaryDark,
    surfaceContainerLow = ObsidianSurface,
    surfaceContainer = ObsidianSurfaceElevated,
    surfaceContainerHigh = ObsidianSurfaceHighest,
    outline = ObsidianBorder,
    outlineVariant = Color(0xFF1E2740),
    error = StatusDnd,
    onError = Color.White
)

private val NexBotLightColorScheme = lightColorScheme(
    primary = DiscordBlurpleDark,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFE0E3FF),
    onPrimaryContainer = Color(0xFF1B2472),
    secondary = Color(0xFF0284C7),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFE0F2FE),
    onSecondaryContainer = Color(0xFF0C4A6E),
    tertiary = Color(0xFF7C3AED),
    onTertiary = Color.White,
    background = MistCanvas,
    onBackground = TextPrimaryLight,
    surface = MistSurface,
    onSurface = TextPrimaryLight,
    surfaceVariant = MistSurfaceElevated,
    onSurfaceVariant = TextSecondaryLight,
    surfaceContainerLow = MistSurface,
    surfaceContainer = MistSurfaceElevated,
    surfaceContainerHigh = Color(0xFFDDE6F5),
    outline = MistBorder,
    outlineVariant = Color(0xFFE2E8F0),
    error = Color(0xFFDC2626),
    onError = Color.White
)

val NexBotShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(24.dp)
)

@Composable
fun NexBotTheme(
    themePreference: String = "dark",
    content: @Composable () -> Unit
) {
    val useDarkTheme = when (themePreference) {
        "light" -> false
        "dark" -> true
        else -> isSystemInDarkTheme()
    }
    val colorScheme = if (useDarkTheme) NexBotDarkColorScheme else NexBotLightColorScheme

    MaterialTheme(
        colorScheme = colorScheme,
        typography = NexBotTypography,
        shapes = NexBotShapes,
        content = content
    )
}
