package com.redstar.ai.core.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val RedStarDarkScheme = darkColorScheme(
    primary = CrimsonRed,
    onPrimary = StarWhite,
    primaryContainer = DeepWine,
    onPrimaryContainer = Color(0xFFFFD9E2),
    secondary = PurpleAccent,
    onSecondary = StarWhite,
    secondaryContainer = Color(0xFF281A45),
    onSecondaryContainer = Color(0xFFE5DBFF),
    tertiary = CrimsonBright,
    onTertiary = StarWhite,
    background = ObsidianBlack,
    onBackground = StarWhite,
    surface = DeepSurface,
    onSurface = StarWhite,
    surfaceVariant = CardSurface,
    onSurfaceVariant = MutedText,
    surfaceContainerLowest = ObsidianBlack,
    surfaceContainerLow = DeepSurface,
    surfaceContainer = CardSurface,
    surfaceContainerHigh = CardSurfaceElevated,
    surfaceContainerHighest = Color(0xFF261E31),
    outline = Color(0xFF362D42),
    outlineVariant = Color(0xFF221B2B),
    error = ErrorRose,
    onError = Color(0xFF29000A),
)

private val RedStarLightScheme = lightColorScheme(
    primary = CrimsonRed,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFFFD9E2),
    onPrimaryContainer = DarkRed,
    secondary = PurpleAccent,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFEDE9FE),
    onSecondaryContainer = Color(0xFF2E1065),
    background = Color(0xFFF8F6FA),
    onBackground = Color(0xFF141118),
    surface = Color.White,
    onSurface = Color(0xFF141118),
    surfaceVariant = Color(0xFFF1ECF5),
    onSurfaceVariant = Color(0xFF5A5268),
    outline = Color(0xFFD9D1E2),
    error = Color(0xFFBE123C),
    onError = Color.White
)

@Composable
fun RedStarTheme(
    darkTheme: Boolean = true,
    fontScale: Float = 1f,
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) RedStarDarkScheme else RedStarLightScheme
    MaterialTheme(
        colorScheme = colorScheme,
        typography = redStarTypography(fontScale),
        shapes = RedStarShapes,
        content = content
    )
}
