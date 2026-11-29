package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val PrismDarkColorScheme = darkColorScheme(
    primary = PrismPurple,
    onPrimary = ObsidianBase,
    primaryContainer = PrismPurpleContainer,
    onPrimaryContainer = PrismPurpleBright,
    secondary = DevSky,
    onSecondary = ObsidianBase,
    secondaryContainer = DevSkyContainer,
    onSecondaryContainer = DevSky,
    tertiary = DevEmerald,
    onTertiary = ObsidianBase,
    tertiaryContainer = DevEmeraldContainer,
    onTertiaryContainer = DevEmerald,
    background = ObsidianBase,
    onBackground = InkPrimary,
    surface = CharcoalSurface,
    onSurface = InkPrimary,
    surfaceVariant = GraphitePanel,
    onSurfaceVariant = InkSecondary,
    surfaceContainerLowest = ObsidianBase,
    surfaceContainerLow = CharcoalSurface,
    surfaceContainer = GraphitePanel,
    surfaceContainerHigh = GraphiteElevated,
    surfaceContainerHighest = GraphiteHover,
    outline = HairlineBorder,
    outlineVariant = SubtleDivider,
    error = DevCoral,
    onError = ObsidianBase,
    errorContainer = DevCoralContainer,
    onErrorContainer = DevCoral
)

private val PrismShapes = Shapes(
    extraSmall = RoundedCornerShape(4.dp),
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(12.dp),
    large = RoundedCornerShape(16.dp),
    extraLarge = RoundedCornerShape(22.dp)
)

@Composable
fun PrismBrowserTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = PrismDarkColorScheme,
        typography = PrismTypography,
        shapes = PrismShapes,
        content = content
    )
}
