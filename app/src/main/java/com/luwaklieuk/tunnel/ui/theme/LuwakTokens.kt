package com.luwaklieuk.tunnel.ui.theme

import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

/**
 * Design token Home — semua angka & warna menu awal ada di sini.
 * Komponen TIDAK BOLEH hardcode warna/ukuran sendiri.
 * Warna diambil dari gambar referensi: navy gelap, cyan, pink.
 */
object LuwakTokens {
    val Background = Color(0xFF0A1628)
    val Card = Color(0xFF12233D)
    val InnerCard = Color(0xFF1A2F4D)
    val CardBorder = Color(0xFF2A4A6B)
    val Cyan = Color(0xFF00E5FF)
    val Pink = Color(0xFFFF2D78)
    val PinkBorder = Color(0xFF8A2A5A)
    val Danger = Color(0xFFFF6B6B)
    val Muted = Color(0xFF8FA8C0)
    val White = Color.White
    val LogBackground = Color(0xFF0B1A2E)
    val NebulaCyan = Color(0xFF00E5FF).copy(alpha = 0.18f)
    val NebulaPink = Color(0xFFFF2D78).copy(alpha = 0.15f)

    // Tint kartu SAMAR (campuran 8% cyan/pink ke warna dasar navy).
    // Tetap gelap supaya teks putih/muted kontras aman; hanya
    // membedakan kartu satu sama lain secara halus.
    // Active Configuration + Log = cyan, Mode Tunneling = pink.
    val CardTintCyan = Color(0xFF11334D) // Card + 8% Cyan
    val CardTintPink = Color(0xFF252442) // Card + 8% Pink
    val CardBorderTintCyan = Color(0xFF275677) // CardBorder + 8% Cyan
    val CardBorderTintPink = Color(0xFF3B486C) // CardBorder + 8% Pink
    val InnerCardTintCyan = Color(0xFF183E5B) // InnerCard + 8% Cyan
    val InnerCardTintPink = Color(0xFF2C2F50) // InnerCard + 8% Pink
    val LogBackgroundTintCyan = Color(0xFF0A2A3F) // LogBackground + 8% Cyan

    // Gradien cyan <-> merah/pink DI DALAM kartu (revisi 2026-12-12):
    // warna merah + cyan di mockup sebelumnya hanya terasa di
    // pojok-pojok layar (glow nebula). Sekarang tint-nya membaur
    // ke dalam kartu menu di tengah: gradien halus menyilang kartu,
    // cyan di satu sisi membaur ke pink/merah di sisi lain, di atas
    // dasar navy yang sama — tetap gelap supaya teks terbaca.
    // Active Configuration + Log: cyan kiri -> pink kanan.
    // Mode Tunneling: pink kiri -> cyan kanan (kebalikan).
    val CardGradientCyanToPink = Brush.horizontalGradient(
        listOf(Color(0xFF0F3A52), Color(0xFF12233D), Color(0xFF2A2144))
    )
    val CardGradientPinkToCyan = Brush.horizontalGradient(
        listOf(Color(0xFF2A2144), Color(0xFF12233D), Color(0xFF0F3A52))
    )
    val InnerGradientCyanToPink = Brush.horizontalGradient(
        listOf(Color(0xFF14394F), Color(0xFF1A2F4D), Color(0xFF2E2348))
    )
    val InnerGradientPinkToCyan = Brush.horizontalGradient(
        listOf(Color(0xFF2E2348), Color(0xFF1A2F4D), Color(0xFF14394F))
    )
    val LogGradientCyanToPink = Brush.horizontalGradient(
        listOf(Color(0xFF0C2E44), Color(0xFF0B1A2E), Color(0xFF241A33))
    )

    // Glow splash screen: radial lembut di belakang logo — cyan dari
    // satu sisi, pink/merah dari sisi lain, logo + teks tetap jelas.
    val SplashGlowCyan = Color(0xFF00E5FF).copy(alpha = 0.30f)
    val SplashGlowPink = Color(0xFFFF2D78).copy(alpha = 0.28f)
    val SplashRingGradient = Brush.sweepGradient(
        listOf(Cyan, Pink, Cyan)
    )

    val ConnectGradient = Brush.horizontalGradient(listOf(Cyan, Pink))

    val ScreenPadding = 16.dp
    val CardPadding = 16.dp
    val CardRadius = 16.dp
    val CardSpacing = 16.dp
    val ConnectHeight = 64.dp
    val ConnectRadius = 32.dp
}
