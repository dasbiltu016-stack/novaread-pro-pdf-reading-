package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val NovaLightColorScheme = lightColorScheme(
    primary = IndigoInk,
    onPrimary = CreamPaper,
    primaryContainer = Color(0xFFDEE4F2),
    onPrimaryContainer = IndigoInk,
    secondary = BurnishedGold,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFF6E7CE),
    onSecondaryContainer = Color(0xFF4A2E07),
    tertiary = SageLeaf,
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFD9EAE0),
    onTertiaryContainer = Color(0xFF143521),
    background = CreamPaper,
    onBackground = EspressoText,
    surface = CreamPaper,
    onSurface = EspressoText,
    surfaceVariant = CreamSurface,
    onSurfaceVariant = MutedTaupe,
    surfaceContainerLow = CreamCard,
    surfaceContainer = CreamSurface,
    surfaceContainerHigh = Color(0xFFEBE2D3),
    outline = SoftHairline,
    outlineVariant = SoftHairline,
    error = TerracottaAccent
)

private val NovaDarkColorScheme = darkColorScheme(
    primary = WarmGoldBright,
    onPrimary = IndigoInk,
    primaryContainer = IndigoSlate,
    onPrimaryContainer = NightText,
    secondary = WarmGoldBright,
    onSecondary = IndigoInk,
    secondaryContainer = Color(0xFF3D2E18),
    onSecondaryContainer = WarmGoldBright,
    tertiary = Color(0xFF81C784),
    onTertiary = Color(0xFF0E2918),
    background = NightBg,
    onBackground = NightText,
    surface = NightBg,
    onSurface = NightText,
    surfaceVariant = NightSurface,
    onSurfaceVariant = NightMuted,
    surfaceContainerLow = NightSurface,
    surfaceContainer = NightSurface,
    surfaceContainerHigh = NightSurfaceHigh,
    outline = NightHairline,
    outlineVariant = NightHairline,
    error = Color(0xFFEF9A9A)
)

val NovaShapes = Shapes(
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun NovaReadTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) NovaDarkColorScheme else NovaLightColorScheme
    MaterialTheme(
        colorScheme = colorScheme,
        typography = AppTypography,
        shapes = NovaShapes,
        content = content
    )
}
