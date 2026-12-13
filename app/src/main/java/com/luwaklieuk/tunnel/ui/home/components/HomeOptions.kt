package com.luwaklieuk.tunnel.ui.home.components

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
 * Bagian bawah Home: pill "Current Tunnel Mode: SSH Over
 * Websocket • Port: 443" di tengah. Dua checkbox opsi (Custom
 * DNS + Log Panel Overlay) pindah ke ConnectRow mengapit tombol
 * CONNECT (layout disetujui user dari mockup).
 */
@Composable
fun HomeOptions(
    state: HomeUiState,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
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
