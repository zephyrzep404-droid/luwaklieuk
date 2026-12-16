package com.luwaklieuk.tunnel.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

// Nilai mengikuti LuwakTokens (mock: latar navy-hampir-
// hitam, kartu navy, aksen cyan/pink). Konstanta lama
// dipertahankan namanya; isinya disamakan dengan token.
val NavyBackground = LuwakTokens.Background
val CardBackground = LuwakTokens.Card
val CardBorder = LuwakTokens.CardBorder
val CyanAccent = LuwakTokens.Cyan
val PinkAccent = LuwakTokens.Pink
val TextMuted = LuwakTokens.Muted

private val LuwakDarkColors = darkColorScheme(
    primary = CyanAccent,
    // Teks di atas tombol primer cyan WAJIB gelap — bawaan
    // Material (ungu gelap) di atas cyan terang kurang
    // kontras, sama seperti temuan chip 0.1.13.
    onPrimary = LuwakTokens.OnCyan,
    primaryContainer = LuwakTokens.InnerCardTintCyan,
    onPrimaryContainer = LuwakTokens.White,
    secondary = PinkAccent,
    onSecondary = LuwakTokens.OnPink,
    secondaryContainer = LuwakTokens.InnerCardTintPink,
    onSecondaryContainer = LuwakTokens.White,
    background = NavyBackground,
    onBackground = Color.White,
    surface = CardBackground,
    onSurface = Color.White,
    surfaceVariant = LuwakTokens.InnerCard,
    onSurfaceVariant = LuwakTokens.White,
    outline = LuwakTokens.CardBorder,
    outlineVariant = LuwakTokens.CardBorder,
    error = LuwakTokens.Danger,
    onError = LuwakTokens.OnCyan
)

// Radius seragam gaya mock untuk komponen Material bawaan
// (dialog, menu, field): chip/tombol 14, kartu 20.
private val LuwakShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(LuwakTokens.FieldRadius),
    medium = RoundedCornerShape(LuwakTokens.ButtonRadius),
    large = RoundedCornerShape(LuwakTokens.CardRadius),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun LuwaklieukTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = LuwakDarkColors,
        shapes = LuwakShapes,
        content = content
    )
}
