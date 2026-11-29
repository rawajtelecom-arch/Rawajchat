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

private val DarkColorScheme = darkColorScheme(
    primary = ElectricTeal,
    onPrimary = MidnightNavy,
    primaryContainer = TealContainerDark,
    onPrimaryContainer = TealContainerLight,
    secondary = WarmCoral,
    onSecondary = Color.White,
    secondaryContainer = CoralContainerDark,
    onSecondaryContainer = CoralContainerLight,
    tertiary = AmberGold,
    onTertiary = MidnightNavy,
    background = MidnightNavy,
    onBackground = InkLight,
    surface = MidnightSurface,
    onSurface = InkLight,
    surfaceVariant = MidnightSurfaceHigh,
    onSurfaceVariant = InkLightMuted,
    outline = MidnightOutline,
    error = ErrorCrimson,
    onError = Color.White
)

private val LightColorScheme = lightColorScheme(
    primary = DeepTeal,
    onPrimary = Color.White,
    primaryContainer = TealContainerLight,
    onPrimaryContainer = Color(0xFF00201C),
    secondary = WarmCoral,
    onSecondary = Color.White,
    secondaryContainer = CoralContainerLight,
    onSecondaryContainer = Color(0xFF3E1003),
    tertiary = AmberGold,
    onTertiary = InkDark,
    background = MistBackground,
    onBackground = InkDark,
    surface = MistSurface,
    onSurface = InkDark,
    surfaceVariant = MistSurfaceVariant,
    onSurfaceVariant = InkMuted,
    outline = MistOutline,
    error = ErrorCrimson,
    onError = Color.White
)

val RawjShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun RawjChatTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme

    MaterialTheme(
        colorScheme = colorScheme,
        typography = RawjTypography,
        shapes = RawjShapes,
        content = content
    )
}
