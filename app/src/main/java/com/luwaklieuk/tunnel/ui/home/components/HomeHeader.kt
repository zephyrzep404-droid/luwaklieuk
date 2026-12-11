package com.luwaklieuk.tunnel.ui.home.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.luwaklieuk.tunnel.ui.home.HomeUiState
import com.luwaklieuk.tunnel.ui.theme.LuwakTokens

/**
 * Header Home, sesuai gambar referensi:
 * logo (kotak, placeholder huruf L — aset gambar luwak belum ada),
 * judul + subtitle dalam pill, status DISCONNECTED, dan 3 ikon
 * kanan: Share, Notifications, Tune. Ketiganya BEKERJA —
 * Share = notice + log, Notifications = notice, Tune = notice
 * (navigasi ke Tools dilakukan MainActivity).
 */
@Composable
fun HomeHeader(
    state: HomeUiState,
    onShareClick: () -> Unit,
    onNotificationsClick: () -> Unit,
    onTuneClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            // Logo placeholder: kotak rounded cyan gelap + huruf L.
            // TODO: ganti dengan aset logo luwak (drawable) saat aset tersedia.
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .background(LuwakTokens.InnerCard, RoundedCornerShape(12.dp))
                    .border(1.dp, Brush.linearGradient(listOf(LuwakTokens.Cyan, LuwakTokens.Pink)), RoundedCornerShape(12.dp)),
                contentAlignment = Alignment.Center
            ) {
                Text("L", color = LuwakTokens.Cyan, fontWeight = FontWeight.Bold, fontSize = 24.sp)
            }
            Column(modifier = Modifier.padding(start = 12.dp)) {
                Text("Luwaklieuk", fontSize = 24.sp, fontWeight = FontWeight.Bold, color = LuwakTokens.White)
                Text(
                    "Luwaklieuk Tunnel VPN",
                    fontSize = 12.sp,
                    color = LuwakTokens.Muted,
                    modifier = Modifier
                        .background(LuwakTokens.InnerCard, RoundedCornerShape(8.dp))
                        .padding(horizontal = 8.dp, vertical = 2.dp)
                )
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = state.statusText,
                color = if (state.isConnected) LuwakTokens.Cyan else LuwakTokens.Danger,
                fontWeight = FontWeight.Bold,
                fontSize = 12.sp,
                modifier = Modifier
                    .border(1.dp, LuwakTokens.CardBorder, RoundedCornerShape(16.dp))
                    .padding(horizontal = 12.dp, vertical = 6.dp)
            )
            IconButton(onClick = onShareClick) { Icon(Icons.Filled.Share, contentDescription = "Share", tint = LuwakTokens.White) }
            IconButton(onClick = onNotificationsClick) { Icon(Icons.Filled.Notifications, contentDescription = "Notifications", tint = LuwakTokens.White) }
            IconButton(onClick = onTuneClick) { Icon(Icons.Filled.Tune, contentDescription = "Settings", tint = LuwakTokens.White) }
        }
    }
}
