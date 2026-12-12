package com.luwaklieuk.tunnel.ui.home.components

import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.luwaklieuk.tunnel.ui.home.HomeUiState
import com.luwaklieuk.tunnel.ui.theme.LuwakTokens

/**
 * Bagian bawah Home, sesuai referensi:
 * dua opsi di tengah dengan tanda X (belum aktif),
 * lalu pill "Current Tunnel Mode: SSH Over Websocket • Port: 443" di tengah.
 */
@Composable
fun HomeOptions(
    state: HomeUiState,
    onToggleCustomDns: () -> Unit,
    onToggleLogOverlay: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Di referensi opsi ini tampil sebagai kotak X, bukan checkbox tercentang.
            // Klik mengubah state; tampilan X = false, centang = true.
            // maxLines=1 + 12sp: di layar 360dp kedua opsi harus muat
            // sebaris — dulu "Log Panel Overlay" terpotong dua baris.
            Text(
                if (state.customDnsEnabled) "☑ Custom DNS (Cloudflare)" else "☒ Custom DNS (Cloudflare)",
                color = LuwakTokens.White, fontSize = 12.sp,
                maxLines = 1,
                modifier = Modifier.clickable { onToggleCustomDns() }
            )
            Text(
                if (state.logOverlayEnabled) "☑ Log Panel Overlay" else "☒ Log Panel Overlay",
                color = LuwakTokens.White, fontSize = 12.sp,
                maxLines = 1,
                modifier = Modifier.clickable { onToggleLogOverlay() }
            )
        }
        Box(
            modifier = Modifier
                .padding(top = 12.dp)
                .border(1.dp, LuwakTokens.CardBorder, RoundedCornerShape(16.dp))
                .padding(horizontal = 12.dp, vertical = 8.dp)
        ) {
            // Satu baris: 12sp + maxLines=1. Di 13sp teks ini
            // membungkus dua baris di HP user (360dp).
            Text(
                "Current Tunnel Mode: ${state.selectedMode.engineName} • Port: ${state.displayPort}",
                color = LuwakTokens.Muted,
                fontSize = 12.sp,
                maxLines = 1,
                softWrap = false
            )
        }
    }
}
