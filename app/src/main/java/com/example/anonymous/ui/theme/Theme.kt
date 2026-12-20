package com.example.anonymous.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

@Immutable
data class StatusColors(
    val online: Color,
    val connecting: Color,
    val offline: Color
)

val LocalStatusColors = staticCompositionLocalOf {
    StatusColors(StatusOnlineDark, StatusBusyDark, StatusOfflineDark)
}

private val DarkColorScheme = darkColorScheme(
    primary = Ink,
    onPrimary = CharcoalBackground,
    primaryContainer = InkContainer,
    onPrimaryContainer = Ink,

    secondary = Color(0xFFAFC2D4),
    onSecondary = Color(0xFF142430),
    secondaryContainer = Color(0xFF22333E),
    onSecondaryContainer = Color(0xFFD3E3EE),

    tertiary = Color(0xFFC3CBD6),
    onTertiary = Color(0xFF171C22),
    tertiaryContainer = Color(0xFF2E3742),
    onTertiaryContainer = Color(0xFFE4E9EF),

    error = StatusOfflineDark,
    onError = Color(0xFF370501),
    errorContainer = Color(0xFF5C1A13),
    onErrorContainer = Color(0xFFFFDAD3),

    background = CharcoalBackground,
    onBackground = TextPrimary,
    surface = CharcoalBackground,
    onSurface = TextPrimary,
    surfaceVariant = CharcoalSurfaceHigh,
    onSurfaceVariant = TextSecondary,

    outline = CharcoalOutline,
    outlineVariant = CharcoalOutlineVariant,
    scrim = Color.Black,
    surfaceTint = Color.Transparent,

    inverseSurface = TextPrimary,
    inverseOnSurface = CharcoalSurfaceLow,
    inversePrimary = InkDeep,

    surfaceDim = CharcoalBackground,
    surfaceBright = CharcoalSurfaceHighest,
    surfaceContainerLowest = Color(0xFF070A0E),
    surfaceContainerLow = CharcoalSurfaceLow,
    surfaceContainer = CharcoalSurface,
    surfaceContainerHigh = CharcoalSurfaceHigh,
    surfaceContainerHighest = CharcoalSurfaceHighest
)

private val LightColorScheme = lightColorScheme(
    primary = InkDeep,
    onPrimary = Color.White,
    primaryContainer = InkDeepContainer,
    onPrimaryContainer = InkDeep,

    secondary = Color(0xFF3E6076),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFD3E3EE),
    onSecondaryContainer = Color(0xFF142430),

    tertiary = Color(0xFF4A545F),
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFE6EAEF),
    onTertiaryContainer = Color(0xFF171C22),

    error = StatusOfflineLight,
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
    surfaceTint = Color.Transparent,

    inverseSurface = LightTextPrimary,
    inverseOnSurface = LightBackground,
    inversePrimary = Ink,

    surfaceDim = Color(0xFFD9DBDD),
    surfaceBright = LightBackground,
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color(0xFFF6F8FA),
    surfaceContainer = Color(0xFFF0F3F6),
    surfaceContainerHigh = Color(0xFFEAEEF2),
    surfaceContainerHighest = Color(0xFFE3E8ED)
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
    val statusColors = if (darkTheme) {
        StatusColors(StatusOnlineDark, StatusBusyDark, StatusOfflineDark)
    } else {
        StatusColors(StatusOnlineLight, StatusBusyLight, StatusOfflineLight)
    }
    CompositionLocalProvider(LocalStatusColors provides statusColors) {
        MaterialTheme(
            colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme,
            typography = Typography,
            shapes = AppShapes,
            content = content
        )
    }
}