package com.luwaklieuk.tunnel.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val NavyBackground = Color(0xFF0A1628)
val CardBackground = Color(0xFF12233D)
val CardBorder = Color(0xFF2A4A6B)
val CyanAccent = Color(0xFF00E5FF)
val PinkAccent = Color(0xFFFF2D78)
val TextMuted = Color(0xFF8FA8C0)

private val LuwakDarkColors = darkColorScheme(
    primary = CyanAccent,
    secondary = PinkAccent,
    background = NavyBackground,
    surface = CardBackground,
    onBackground = Color.White,
    onSurface = Color.White
)

@Composable
fun LuwaklieukTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = LuwakDarkColors, content = content)
}
