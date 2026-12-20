package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val ColorContainerViolet = Color(0xFF2D1956)
private val ColorContainerCyan = Color(0xFF0E3346)

private val AnimeNeonDarkColorScheme = darkColorScheme(
    primary = NeonViolet,
    onPrimary = ObsidianNight,
    primaryContainer = ColorContainerViolet,
    onPrimaryContainer = TextPrimary,
    secondary = ElectricCyan,
    onSecondary = ObsidianNight,
    secondaryContainer = ColorContainerCyan,
    onSecondaryContainer = TextPrimary,
    tertiary = SakuraPink,
    onTertiary = ObsidianNight,
    background = ObsidianNight,
    onBackground = TextPrimary,
    surface = DeepIndigoSurface,
    onSurface = TextPrimary,
    surfaceVariant = GlassSurface,
    onSurfaceVariant = TextSecondary,
    surfaceContainerLowest = ObsidianNight,
    surfaceContainerLow = DeepIndigoSurface,
    surfaceContainer = GlassSurface,
    surfaceContainerHigh = GlassSurfaceElevated,
    outline = GlassBorder,
    outlineVariant = GlassBorder.copy(alpha = 0.5f),
    error = CrimsonHangup,
    onError = TextPrimary
)

private val AppShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(32.dp)
)

@Composable
fun AnimeXNepalTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = AnimeNeonDarkColorScheme,
        typography = AppTypography,
        shapes = AppShapes,
        content = content
    )
}
