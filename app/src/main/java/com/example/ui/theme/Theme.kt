package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val FolioDarkColorScheme = darkColorScheme(
    primary = ChampagneAccent,
    onPrimary = ChampagneOnAccent,
    primaryContainer = ChampagneContainer,
    onPrimaryContainer = ChampagneOnContainer,
    secondary = SageSecondary,
    onSecondary = CharcoalBackground,
    secondaryContainer = SageContainer,
    onSecondaryContainer = SageOnContainer,
    tertiary = ClayTertiary,
    onTertiary = CharcoalBackground,
    tertiaryContainer = ClayContainer,
    onTertiaryContainer = ClayOnContainer,
    background = CharcoalBackground,
    onBackground = AlabasterPrimary,
    surface = CharcoalSurface,
    onSurface = AlabasterPrimary,
    surfaceVariant = CharcoalSurfaceCard,
    onSurfaceVariant = SlateSecondary,
    surfaceContainerLowest = CharcoalBackground,
    surfaceContainerLow = CharcoalSurface,
    surfaceContainer = CharcoalSurfaceCard,
    surfaceContainerHigh = CharcoalSurfaceElevated,
    surfaceContainerHighest = CharcoalSurfaceHighest,
    outline = CharcoalBorderStrong,
    outlineVariant = CharcoalBorderSubtle,
    error = MutedError,
    onError = MutedOnError,
    errorContainer = MutedErrorContainer,
    onErrorContainer = AlabasterPrimary
)

private val FolioLightColorScheme = lightColorScheme(
    primary = BronzeAccent,
    onPrimary = WarmPaperSurface,
    primaryContainer = BronzeContainer,
    onPrimaryContainer = InkPrimary,
    secondary = SageSecondary,
    onSecondary = InkPrimary,
    background = WarmPaperBackground,
    onBackground = InkPrimary,
    surface = WarmPaperSurface,
    onSurface = InkPrimary,
    surfaceVariant = WarmPaperCard,
    onSurfaceVariant = InkSecondary,
    outlineVariant = ColorTokens.LightBorder
)

private object ColorTokens {
    val LightBorder = androidx.compose.ui.graphics.Color(0xFFE0DDD5)
}

val FolioShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun FolioTheme(
    darkTheme: Boolean = true,
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) FolioDarkColorScheme else FolioLightColorScheme

    MaterialTheme(
        colorScheme = colorScheme,
        typography = FolioTypography,
        shapes = FolioShapes,
        content = content
    )
}
