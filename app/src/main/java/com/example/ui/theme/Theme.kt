package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val LixdoraDarkColorScheme = darkColorScheme(
    primary = ElectricViolet,
    onPrimary = Color.White,
    primaryContainer = DeepVioletContainer,
    onPrimaryContainer = SoftLavender,
    secondary = NeonVioletGlow,
    onSecondary = ObsidianBlack,
    secondaryContainer = PlumElevated,
    onSecondaryContainer = SoftLavender,
    tertiary = OrchidPink,
    onTertiary = ObsidianBlack,
    background = ObsidianBlack,
    onBackground = TextPrimary,
    surface = MidnightSurface,
    onSurface = TextPrimary,
    surfaceVariant = PlumSurface,
    onSurfaceVariant = TextSecondary,
    surfaceContainerLowest = ObsidianBlack,
    surfaceContainerLow = MidnightSurface,
    surfaceContainer = PlumSurface,
    surfaceContainerHigh = PlumElevated,
    outline = PlumBorder,
    outlineVariant = Color(0xFF251B3A),
    error = ErrorRose,
    onError = ObsidianBlack
)

val LixdoraShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun LixdoraTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = LixdoraDarkColorScheme,
        typography = LixdoraTypography,
        shapes = LixdoraShapes,
        content = content
    )
}
