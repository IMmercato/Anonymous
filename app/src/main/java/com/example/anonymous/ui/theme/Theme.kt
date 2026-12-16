package com.example.anonymous.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val DarkColorScheme = darkColorScheme(
    primary = Emerald,
    onPrimary = Color(0xFF00331F),
    primaryContainer = EmeraldContainer,
    onPrimaryContainer = Mint,

    secondary = Color(0xFFAFC2D4),
    onSecondary = Color(0xFF142430),
    secondaryContainer = Color(0xFF22333E),
    onSecondaryContainer = Color(0xFFD3E3EE),

    tertiary = Color(0xFFC7BFF2),
    onTertiary = Color(0xFF1D1740),
    tertiaryContainer = Color(0xFF2C2849),
    onTertiaryContainer = Color(0xFFE2DEFF),

    error = StatusRed,
    onError = Color(0xFF3B0904),
    errorContainer = Color(0xFF5C1810),
    onErrorContainer = Color(0xFFFFD9D2),

    background = CharcoalBackground,
    onBackground = TextPrimary,
    surface = CharcoalBackground,
    onSurface = TextPrimary,
    surfaceVariant = CharcoalSurfaceHigh,
    onSurfaceVariant = TextSecondary,

    outline = CharcoalOutline,
    outlineVariant = CharcoalOutlineVariant,
    scrim = Color.Black,

    inverseSurface = TextPrimary,
    inverseOnSurface = CharcoalSurfaceLow,
    inversePrimary = EmeraldDeep,

    surfaceDim = CharcoalBackground,
    surfaceBright = CharcoalSurfaceHighest,
    surfaceContainerLowest = Color(0xFF090D12),
    surfaceContainerLow = CharcoalSurfaceLow,
    surfaceContainer = CharcoalSurface,
    surfaceContainerHigh = CharcoalSurfaceHigh,
    surfaceContainerHighest = CharcoalSurfaceHighest
)

private val LightColorScheme = lightColorScheme(
    primary = EmeraldDeep,
    onPrimary = Color.White,
    primaryContainer = EmeraldContainerLight,
    onPrimaryContainer = MintDeep,

    secondary = Color(0xFF3E6076),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFD3E3EE),
    onSecondaryContainer = Color(0xFF142430),

    tertiary = Color(0xFF4C4477),
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFE2DEFF),
    onTertiaryContainer = Color(0xFF1D1740),

    error = Color(0xFFB3261E),
    onError = Color.White,
    errorContainer = Color(0xFFF9DEDC),
    onErrorContainer = Color(0xFF410E0B),

    background = LightBackground,
    onBackground = LightTextPrimary,
    surface = LightSurface,
    onSurface = LightTextPrimary,
    surfaceVariant = LightSurfaceVariant,
    onSurfaceVariant = LightTextSecondary,

    outline = Color(0xFF74818F),
    outlineVariant = Color(0xFFDDE3E8),
    scrim = Color.Black,

    inverseSurface = LightTextPrimary,
    inverseOnSurface = LightSurface,
    inversePrimary = Emerald,

    surfaceDim = Color(0xFFD9DBDD),
    surfaceBright = LightSurface,
    surfaceContainerLowest = Color(0xFFF4F6F8),
    surfaceContainerLow = Color(0xFFFAFBFC),
    surfaceContainer = Color(0xFFF0F2F4),
    surfaceContainerHigh = Color(0xFFEAEDF0),
    surfaceContainerHighest = Color(0xFFE4E8EB)
)

private val AppShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun AnonymousTheme(
    darkTheme: Boolean = true,
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme,
        typography = Typography,
        shapes = AppShapes,
        content = content
    )
}