package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val MyMinerDarkColorScheme =
  darkColorScheme(
    primary = EmeraldPrimary,
    onPrimary = GraphiteBlack,
    primaryContainer = EmeraldContainer,
    onPrimaryContainer = EmeraldOnContainer,
    secondary = EmeraldBright,
    onSecondary = GraphiteBlack,
    secondaryContainer = CharcoalElevated,
    onSecondaryContainer = TextPrimary,
    tertiary = AmberWarning,
    onTertiary = GraphiteBlack,
    tertiaryContainer = AmberContainer,
    onTertiaryContainer = AmberOnContainer,
    background = GraphiteBlack,
    onBackground = TextPrimary,
    surface = CharcoalSurface,
    onSurface = TextPrimary,
    surfaceVariant = CharcoalElevated,
    onSurfaceVariant = TextSecondary,
    surfaceContainerLowest = GraphiteBlack,
    surfaceContainerLow = CharcoalSurface,
    surfaceContainer = CharcoalSurface,
    surfaceContainerHigh = CharcoalElevated,
    surfaceContainerHighest = CharcoalBorder,
    outline = CharcoalBorder,
    outlineVariant = CharcoalBorder,
    error = CrimsonError,
    onError = GraphiteBlack,
    errorContainer = CrimsonContainer,
    onErrorContainer = CrimsonOnContainer,
  )

val MyMinerShapes =
  Shapes(
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(18.dp),
    extraLarge = RoundedCornerShape(24.dp),
  )

@Composable
fun MyMinerTheme(content: @Composable () -> Unit) {
  // Intentionally always dark graphite theme per product spec.
  MaterialTheme(
    colorScheme = MyMinerDarkColorScheme,
    typography = MyMinerTypography,
    shapes = MyMinerShapes,
    content = content,
  )
}
