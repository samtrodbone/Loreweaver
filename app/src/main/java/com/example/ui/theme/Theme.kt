package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val LightColorScheme = lightColorScheme(
    primary = PineInk,
    onPrimary = ParchmentWhite,
    primaryContainer = SageParchment,
    onPrimaryContainer = DeepPineText,
    secondary = EmberTerracotta,
    onSecondary = ParchmentWhite,
    secondaryContainer = ApricotClay,
    onSecondaryContainer = DeepTerracottaText,
    tertiary = AntiqueBrass,
    onTertiary = ParchmentWhite,
    tertiaryContainer = SunlitVellum,
    onTertiaryContainer = DeepBrassText,
    background = VellumCream,
    onBackground = ArchivalInk,
    surface = ParchmentWhite,
    onSurface = ArchivalInk,
    surfaceVariant = SoftLinen,
    onSurfaceVariant = WarmSepia,
    surfaceContainerLow = VellumCream,
    surfaceContainer = SoftLinen,
    surfaceContainerHigh = WarmOatmeal,
    outline = WarmSepia,
    outlineVariant = ParchmentOutline,
    error = CrimsonSeal,
    onError = ParchmentWhite
)

private val DarkColorScheme = darkColorScheme(
    primary = LuminousSage,
    onPrimary = DeepObsidianPine,
    primaryContainer = DarkPineContainer,
    onPrimaryContainer = SoftMintText,
    secondary = HearthAmber,
    onSecondary = DeepTerracottaText,
    secondaryContainer = DarkEmberContainer,
    onSecondaryContainer = WarmPeachText,
    tertiary = LanternGold,
    onTertiary = DeepBrassText,
    tertiaryContainer = DarkGoldContainer,
    onTertiaryContainer = SoftGoldText,
    background = DeepObsidianPine,
    onBackground = MoonlightCream,
    surface = DarkTimberSurface,
    onSurface = MoonlightCream,
    surfaceVariant = AgedSlateSurface,
    onSurfaceVariant = MutedVellum,
    surfaceContainerLow = DarkTimberSurface,
    surfaceContainer = AgedSlateSurface,
    surfaceContainerHigh = AgedSlateSurface,
    outline = MutedVellum,
    outlineVariant = DarkSlateOutline,
    error = SoftRoseError,
    onError = DeepTerracottaText
)

val LoreweaverShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(32.dp)
)

@Composable
fun LoreweaverTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme

    MaterialTheme(
        colorScheme = colorScheme,
        typography = LoreweaverTypography,
        shapes = LoreweaverShapes,
        content = content
    )
}
