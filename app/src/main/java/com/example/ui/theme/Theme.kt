package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val PrantoDarkColorScheme = darkColorScheme(
    primary = ElectricBlue,
    onPrimary = ObsidianBg,
    primaryContainer = DeepViolet,
    onPrimaryContainer = TextPrimary,
    secondary = VividPurple,
    onSecondary = TextPrimary,
    secondaryContainer = CardSurfaceElevated,
    onSecondaryContainer = ElectricBlue,
    tertiary = CyanGlow,
    onTertiary = ObsidianBg,
    background = ObsidianBg,
    onBackground = TextPrimary,
    surface = DeepNavySurface,
    onSurface = TextPrimary,
    surfaceVariant = CardSurface,
    onSurfaceVariant = TextSecondary,
    surfaceContainerLow = DeepNavySurface,
    surfaceContainer = CardSurface,
    surfaceContainerHigh = CardSurfaceElevated,
    outline = OutlineSubtle,
    error = CrimsonError,
    onError = TextPrimary
)

val PrantoShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun PrantoVauTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = PrantoDarkColorScheme,
        typography = Typography,
        shapes = PrantoShapes,
        content = content
    )
}
