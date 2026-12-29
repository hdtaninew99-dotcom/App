package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val LightColorScheme = lightColorScheme(
    primary = ForestPrimary,
    onPrimary = Color.White,
    primaryContainer = MintContainer,
    onPrimaryContainer = ForestPrimaryDark,
    secondary = LeafAccent,
    onSecondary = Color.White,
    secondaryContainer = MintSurface,
    onSecondaryContainer = ForestPrimary,
    tertiary = LimeAccent,
    onTertiary = ForestPrimaryDark,
    background = SoftSageBackground,
    onBackground = TextPrimary,
    surface = CanvasWhite,
    onSurface = TextPrimary,
    surfaceVariant = MintSurface,
    onSurfaceVariant = TextSecondary,
    outline = CardBorder,
    outlineVariant = Color(0xFFE7EFEA),
    error = StatusAbsent,
    onError = Color.White,
    errorContainer = StatusAbsentBg,
    onErrorContainer = StatusAbsent
)

private val DarkColorScheme = darkColorScheme(
    primary = LimeAccent,
    onPrimary = ForestPrimaryDark,
    primaryContainer = ForestPrimaryLight,
    onPrimaryContainer = Color.White,
    secondary = LeafAccent,
    onSecondary = Color.White,
    secondaryContainer = DarkSurfaceVariant,
    onSecondaryContainer = LimeAccent,
    background = DarkSurface,
    onBackground = DarkOnSurface,
    surface = DarkSurfaceVariant,
    onSurface = DarkOnSurface,
    surfaceVariant = Color(0xFF1A3527),
    onSurfaceVariant = DarkOnSurfaceMuted,
    outline = DarkOutline,
    outlineVariant = Color(0xFF1E3A2A),
    error = Color(0xFFFCA5A5),
    onError = Color(0xFF450A0A)
)

val AppShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun HdTaniAttendanceTheme(
    darkTheme: Boolean = false,
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme
    MaterialTheme(
        colorScheme = colorScheme,
        typography = AppTypography,
        shapes = AppShapes,
        content = content
    )
}
