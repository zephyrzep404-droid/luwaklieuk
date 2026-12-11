package com.luwaklieuk.tunnel.ui.home.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.luwaklieuk.tunnel.ui.theme.LuwakTokens

/**
 * Tombol CONNECT — satu-satunya tombol aksi utama di Home.
 * Gradient & ukuran diambil dari LuwakTokens, bukan hardcode di sini.
 * onClick hanya membalik UI state; belum memanggil VPN.
 */
@Composable
fun ConnectButton(
    buttonText: String,
    isConnected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Button(
        onClick = onClick,
        modifier = modifier
            .fillMaxWidth()
            .height(LuwakTokens.ConnectHeight),
        shape = RoundedCornerShape(LuwakTokens.ConnectRadius),
        colors = ButtonDefaults.buttonColors(containerColor = Color.Transparent)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    LuwakTokens.ConnectGradient,
                    RoundedCornerShape(LuwakTokens.ConnectRadius)
                ),
            contentAlignment = Alignment.Center
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    buttonText,
                    fontWeight = FontWeight.Bold,
                    fontSize = 18.sp,
                    color = Color.White
                )
                Text("Tap to Tunnel", fontSize = 12.sp, color = Color.White)
            }
        }
    }
    // isConnected sengaja dipakai pemanggil untuk teks & status,
    // bukan untuk logika di dalam tombol ini.
    @Suppress("UNUSED_VARIABLE")
    val unused = isConnected
}
