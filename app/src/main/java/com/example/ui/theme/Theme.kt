package com.example.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val GeminIslandColorScheme = lightColorScheme(
    primary = MeadowEmerald,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFD7F4E4),
    onPrimaryContainer = PineInk,
    secondary = SkyAzure,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFD9EFFB),
    onSecondaryContainer = PineInk,
    tertiary = SunGold,
    onTertiary = PineInk,
    background = SunWarmCream,
    onBackground = PineInk,
    surface = HudSurface,
    onSurface = PineInk,
    surfaceVariant = HudSurfaceTinted,
    onSurfaceVariant = PineMuted,
    outline = MeadowOutline,
    error = CoralAlert,
    onError = Color.White
)

private val GeminIslandShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp)
)

@Composable
fun GeminIslandTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = GeminIslandColorScheme,
        typography = AppTypography,
        shapes = GeminIslandShapes,
        content = content
    )
}
