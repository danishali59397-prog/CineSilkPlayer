package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val CineSilkDarkColorScheme = darkColorScheme(
    primary = AuroraCyan,
    onPrimary = OnAuroraCyan,
    primaryContainer = AuroraCyanContainer,
    onPrimaryContainer = AuroraCyan,
    secondary = ChampagneGold,
    onSecondary = OnChampagneGold,
    secondaryContainer = ChampagneGoldContainer,
    onSecondaryContainer = ChampagneGold,
    tertiary = PeriwinkleGlow,
    tertiaryContainer = PeriwinkleContainer,
    onTertiaryContainer = SilkTextPrimary,
    background = ObsidianBlack,
    onBackground = SilkTextPrimary,
    surface = DeepMidnight,
    onSurface = SilkTextPrimary,
    surfaceVariant = SurfaceElevated,
    onSurfaceVariant = SilkTextSecondary,
    surfaceContainerLowest = ObsidianBlack,
    surfaceContainerLow = DeepMidnight,
    surfaceContainer = SurfaceElevated,
    surfaceContainerHigh = SurfaceHigh,
    surfaceContainerHighest = SurfaceHighest,
    outline = GlassBorder,
    outlineVariant = SurfaceHighest,
    error = SilkError,
    onError = ObsidianBlack
)

val CineSilkShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun CineSilkTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = CineSilkDarkColorScheme,
        typography = CineSilkTypography,
        shapes = CineSilkShapes,
        content = content
    )
}
