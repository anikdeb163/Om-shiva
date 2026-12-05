package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val OmShivaLightScheme = lightColorScheme(
    primary = SaffronPrimary,
    onPrimary = Color.White,
    primaryContainer = SaffronContainer,
    onPrimaryContainer = SaffronDark,
    secondary = RoyalBlueAccent,
    onSecondary = Color.White,
    secondaryContainer = RoyalBlueLight,
    onSecondaryContainer = RoyalBlueAccent,
    tertiary = SacredGold,
    onTertiary = Color.White,
    tertiaryContainer = SacredGoldLight,
    onTertiaryContainer = TextPrimary,
    background = IvoryBackground,
    onBackground = TextPrimary,
    surface = CardWhite,
    onSurface = TextPrimary,
    surfaceVariant = WarmCreamSurface,
    onSurfaceVariant = TextSecondary,
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = IvoryBackground,
    surfaceContainer = WarmCreamSurface,
    surfaceContainerHigh = WarmCreamSurface,
    surfaceContainerHighest = SaffronContainer,
    outline = SoftGoldBorder,
    outlineVariant = SoftGoldBorder,
    error = ErrorCrimson,
    onError = Color.White,
    errorContainer = ErrorCrimsonBg,
    onErrorContainer = ErrorCrimson
)

private val OmShivaShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun OmShivaTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = OmShivaLightScheme,
        typography = OmTypography,
        shapes = OmShivaShapes,
        content = content
    )
}
