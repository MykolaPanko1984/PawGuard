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

private val LightColorScheme = lightColorScheme(
    primary = ForestGreen,
    onPrimary = Color.White,
    primaryContainer = MintMist,
    onPrimaryContainer = ForestGreenDark,
    secondary = Terracotta,
    onSecondary = Color.White,
    secondaryContainer = TerracottaLight,
    onSecondaryContainer = TerracottaDark,
    tertiary = OchreGold,
    onTertiary = Color.White,
    tertiaryContainer = OchreLight,
    onTertiaryContainer = Color(0xFF4A3100),
    background = WarmParchment,
    onBackground = InkCharcoal,
    surface = Color.White,
    onSurface = InkCharcoal,
    surfaceVariant = WarmSand,
    onSurfaceVariant = InkMuted,
    outline = WarmSandStrong,
    outlineVariant = Color(0xFFEBE4D9),
    error = StatusStreetRed,
    onError = Color.White,
    errorContainer = StatusStreetBg,
    onErrorContainer = Color(0xFF7A1414)
)

private val DarkColorScheme = darkColorScheme(
    primary = SoftSage,
    onPrimary = ForestGreenDark,
    primaryContainer = ForestGreen,
    onPrimaryContainer = MintMist,
    secondary = Color(0xFFF19978),
    onSecondary = Color(0xFF4E1B08),
    secondaryContainer = TerracottaDark,
    onSecondaryContainer = TerracottaLight,
    tertiary = Color(0xFFF3C35F),
    onTertiary = Color(0xFF3E2900),
    tertiaryContainer = Color(0xFF6B4800),
    onTertiaryContainer = OchreLight,
    background = DarkPineBackground,
    onBackground = CreamText,
    surface = DarkPineSurface,
    onSurface = CreamText,
    surfaceVariant = DarkPineContainer,
    onSurfaceVariant = MutedSageText,
    outline = Color(0xFF354A40),
    outlineVariant = Color(0xFF283931),
    error = Color(0xFFFF8A80),
    onError = Color(0xFF5F0A0A),
    errorContainer = Color(0xFF7B1B1B),
    onErrorContainer = StatusStreetBg
)

val PawGuardShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(32.dp)
)

@Composable
fun PawGuardTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme
    MaterialTheme(
        colorScheme = colorScheme,
        typography = PawGuardTypography,
        shapes = PawGuardShapes,
        content = content
    )
}
