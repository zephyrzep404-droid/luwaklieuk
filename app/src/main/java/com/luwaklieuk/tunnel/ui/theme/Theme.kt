package com.luwaklieuk.tunnel.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

val NavyBackground: Color get() = LuwakTokens.Background
val CardBackground: Color get() = LuwakTokens.Card
val CardBorder: Color get() = LuwakTokens.CardBorder
val CyanAccent: Color get() = LuwakTokens.Cyan
val PinkAccent: Color get() = LuwakTokens.Pink
val TextMuted: Color get() = LuwakTokens.Muted

private val LuwakShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(LuwakTokens.FieldRadius),
    medium = RoundedCornerShape(LuwakTokens.ButtonRadius),
    large = RoundedCornerShape(LuwakTokens.CardRadius),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun LuwaklieukTheme(content: @Composable () -> Unit) {
    val systemDark = isSystemInDarkTheme()
    val resolved = LuwakThemeState.resolve(systemDark)
    // Terapkan palet token; MainActivity juga menerapkan
    // sebelum setContent supaya frame pertama tidak berkedip.
    LaunchedEffect(resolved) { LuwakTokens.applyTheme(resolved) }
    val t = LuwakTokens
    val colors = if (resolved == ResolvedTheme.DARK) {
        darkColorScheme(
            primary = t.Cyan, onPrimary = t.OnCyan,
            primaryContainer = t.InnerCardTintCyan,
            onPrimaryContainer = t.White,
            secondary = t.Pink, onSecondary = t.OnPink,
            secondaryContainer = t.InnerCardTintPink,
            onSecondaryContainer = t.White,
            background = t.Background, onBackground = t.White,
            surface = t.Card, onSurface = t.White,
            surfaceVariant = t.InnerCard, onSurfaceVariant = t.White,
            outline = t.CardBorder, outlineVariant = t.CardBorder,
            error = t.Danger, onError = t.OnCyan
        )
    } else {
        lightColorScheme(
            primary = t.Cyan, onPrimary = t.OnCyan,
            primaryContainer = t.InnerCardTintCyan,
            onPrimaryContainer = t.White,
            secondary = t.Pink, onSecondary = t.OnPink,
            secondaryContainer = t.InnerCardTintPink,
            onSecondaryContainer = t.White,
            background = t.Background, onBackground = t.White,
            surface = t.Card, onSurface = t.White,
            surfaceVariant = t.InnerCard, onSurfaceVariant = t.White,
            outline = t.CardBorder, outlineVariant = t.CardBorder,
            error = t.Danger, onError = Color.White
        )
    }
    MaterialTheme(colorScheme = colors, shapes = LuwakShapes, content = content)
}
