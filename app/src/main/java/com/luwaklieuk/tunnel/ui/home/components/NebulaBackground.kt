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
 * Nebula neon mock: glow cyan kiri + pink kanan di atas
 * DAN bawah, di atas background hampir hitam. Dipakai di
 * MainActivity, di belakang Scaffold, supaya glow tetap di
 * tempat saat konten Home di-scroll.
 *
 * 0.1.30: glow diperkuat lagi (alpha token naik, empat
 * pojok, ukuran besar) — tes user 0.1.29: Home terasa
 * belum berubah seperti mock karena glow lama terlalu
 * samar. Kartu sedikit tembus (LuwakTokens.Card) supaya
 * neon terlihat menembus, teks tetap kontras di atasnya.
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
                .align(Alignment.TopStart)
                .size(380.dp)
                .background(
                    Brush.radialGradient(
                        listOf(LuwakTokens.NebulaCyan, Color.Transparent)
                    )
                )
        )
        Box(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .size(380.dp)
                .background(
                    Brush.radialGradient(
                        listOf(LuwakTokens.NebulaPink, Color.Transparent)
                    )
                )
        )
        Box(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .size(380.dp)
                .background(
                    Brush.radialGradient(
                        listOf(LuwakTokens.NebulaPink, Color.Transparent)
                    )
                )
        )
        Box(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .size(380.dp)
                .background(
                    Brush.radialGradient(
                        listOf(LuwakTokens.NebulaCyan, Color.Transparent)
                    )
                )
        )
        content()
    }
}
