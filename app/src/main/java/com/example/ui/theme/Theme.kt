package com.example.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable

private val DojoColorScheme = darkColorScheme(
    primary = DojoGold,
    onPrimary = DojoWoodDark,
    primaryContainer = DojoAmber,
    onPrimaryContainer = DojoWoodDark,
    secondary = ClassicEmerald,
    onSecondary = DojoWoodDark,
    secondaryContainer = DojoWoodSurface,
    onSecondaryContainer = DojoParchment,
    tertiary = ZenJade,
    onTertiary = DojoWoodDark,
    background = DojoWoodDark,
    onBackground = DojoParchment,
    surface = DojoWoodMid,
    onSurface = DojoParchment,
    surfaceVariant = DojoWoodSurface,
    onSurfaceVariant = DojoParchmentMuted,
    error = DojoCrimson,
    onError = DojoParchment,
    outline = DojoGold.copy(alpha = 0.45f)
)

@Composable
fun DojoSliceTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = DojoColorScheme,
        typography = DojoTypography,
        content = content
    )
}
