package com.paisaflow.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable

private val PaisaFlowColorScheme = darkColorScheme(
    primary = EmeraldPrimary,
    onPrimary = TextOnEmerald,
    primaryContainer = EmeraldDepth,
    onPrimaryContainer = TextPrimary,
    secondary = CyanAccent,
    onSecondary = ObsidianBg,
    tertiary = AmberAccent,
    background = ObsidianBg,
    onBackground = TextPrimary,
    surface = SurfaceElevated,
    onSurface = TextPrimary,
    surfaceVariant = SurfaceCard,
    onSurfaceVariant = TextSecondary,
    error = CoralExpense,
    onError = TextPrimary,
    outline = BorderSubtle
)

@Composable
fun PaisaFlowTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = PaisaFlowColorScheme,
        typography = PaisaFlowTypography,
        content = content
    )
}
