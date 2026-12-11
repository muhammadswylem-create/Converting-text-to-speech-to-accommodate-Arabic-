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

private val SakinDarkColorScheme = darkColorScheme(
    primary = DarkEmeraldPrimary,
    onPrimary = DarkOnPrimary,
    primaryContainer = DarkEmeraldContainer,
    onPrimaryContainer = DarkOnEmeraldContainer,
    secondary = GoldBright,
    onSecondary = Color(0xFF281D04),
    secondaryContainer = DarkGoldContainer,
    onSecondaryContainer = DarkOnGoldContainer,
    tertiary = EmeraldLight,
    background = DarkBackground,
    onBackground = Color(0xFFEAF2F1),
    surface = DarkSurface,
    onSurface = Color(0xFFEAF2F1),
    surfaceVariant = DarkSurfaceVariant,
    onSurfaceVariant = Color(0xFFB5C7C6),
    outline = DarkOutline,
    error = Color(0xFFF2B8B5),
    errorContainer = Color(0xFF8C1D18)
)

private val SakinLightColorScheme = lightColorScheme(
    primary = EmeraldPrimary,
    onPrimary = Color.White,
    primaryContainer = EmeraldContainer,
    onPrimaryContainer = OnEmeraldContainer,
    secondary = GoldSecondary,
    onSecondary = Color.White,
    secondaryContainer = GoldContainer,
    onSecondaryContainer = OnGoldContainer,
    tertiary = EmeraldLight,
    background = ParchmentBackground,
    onBackground = Color(0xFF142121),
    surface = ParchmentSurface,
    onSurface = Color(0xFF142121),
    surfaceVariant = ParchmentSurfaceVariant,
    onSurfaceVariant = Color(0xFF475757),
    outline = OutlineWarm,
    error = ErrorRed,
    errorContainer = ErrorContainerLight
)

val SakinShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun SakinTtsTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) SakinDarkColorScheme else SakinLightColorScheme

    MaterialTheme(
        colorScheme = colorScheme,
        typography = SakinTypography,
        shapes = SakinShapes,
        content = content
    )
}
