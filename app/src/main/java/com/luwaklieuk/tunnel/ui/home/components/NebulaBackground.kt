package com.luwaklieuk.tunnel.ui.home.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.luwaklieuk.tunnel.ui.theme.LuwakTokens

/**
 * Nebula di gambar referensi: glow cyan di kiri bawah,
 * glow pink di kanan bawah, di atas background navy gelap.
 * Dipakai di MainActivity, di belakang Scaffold, supaya
 * glow-nya tetap di tempat saat konten Home di-scroll.
 *
 * Revisi 2026-12-12: glow pojok DIKURANGI dominasinya (alpha
 * token diturunkan + ukuran diperkecil) — warna merah + cyan
 * sekarang membaur ke DALAM kartu-kartu menu lewat gradien
 * (lihat LuwakTokens.CardGradient*), bukan cuma di pojok.
 */
@Composable
fun NebulaBackground(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(LuwakTokens.Background)
    ) {
        Box(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .size(300.dp)
                .background(
                    Brush.radialGradient(
                        listOf(LuwakTokens.NebulaCyan, Color.Transparent)
                    )
                )
        )
        Box(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .size(300.dp)
                .background(
                    Brush.radialGradient(
                        listOf(LuwakTokens.NebulaPink, Color.Transparent)
                    )
                )
        )
        content()
    }
}
