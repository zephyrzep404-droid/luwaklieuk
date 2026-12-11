package com.luwaklieuk.tunnel.ui.theme

import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

/**
 * Design token Home — semua angka & warna menu awal ada di sini.
 * Komponen TIDAK BOLEH hardcode warna/ukuran sendiri.
 * Kalau mau ganti tampilan, ubah di sini saja.
 */
object LuwakTokens {
    // Warna
    val Background = Color(0xFF0A1628)
    val Card = Color(0xFF12233D)
    val CardBorder = Color(0xFF2A4A6B)
    val Cyan = Color(0xFF00E5FF)
    val Pink = Color(0xFFFF2D78)
    val Danger = Color(0xFFFF6B6B)
    val Muted = Color(0xFF8FA8C0)
    val White = Color.White

    // Gradient tombol CONNECT — cyan -> pink, sesuai referensi
    val ConnectGradient = Brush.horizontalGradient(listOf(Cyan, Pink))

    // Ukuran
    val ScreenPadding = 16.dp
    val CardPadding = 16.dp
    val CardRadius = 16.dp
    val CardSpacing = 16.dp
    val ConnectHeight = 64.dp
    val ConnectRadius = 32.dp
}
