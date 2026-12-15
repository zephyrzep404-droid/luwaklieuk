package com.luwaklieuk.tunnel.ui.home.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.luwaklieuk.tunnel.core.mode.ConnectionState
import com.luwaklieuk.tunnel.ui.home.HomeUiState
import com.luwaklieuk.tunnel.ui.theme.LuwakTokens

/**
 * Baris atas Home 0.1.40 (mock connect-atas): pill status
 * (DISCONNECTED/CONNECTED/...) di KIRI dan tombol
 * CONNECT/DISCONNECT di KANAN, sejajar dan SAMA BESAR —
 * masing-masing separuh lebar (weight 1f), tinggi sama
 * (LuwakTokens.ConnectHeight), teks bold seukuran pill.
 * Pill status pindah ke sini dari baris kedua HomeHeader;
 * header sekarang hanya logo + ikon.
 *
 * File ini dulu berisi ImportExportRow (dihapus 0.1.9) lalu
 * kosong; sekarang dipakai lagi untuk baris ini.
 */
@Composable
fun StatusConnectRow(
    state: HomeUiState,
    onToggleConnection: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Pill status terisi seperti mock: CONNECTED cyan +
        // teks gelap, status lain merah + teks putih.
        val pillBackground: Color = when (state.connectionState) {
            ConnectionState.CONNECTED -> LuwakTokens.Cyan
            ConnectionState.CONNECTING,
            ConnectionState.DISCONNECTING,
            ConnectionState.DISCONNECTED -> LuwakTokens.Pink
        }
        Box(
            modifier = Modifier
                .weight(1f)
                .height(LuwakTokens.ConnectHeight)
                .clip(RoundedCornerShape(LuwakTokens.ConnectRadius))
                .background(pillBackground)
                .border(
                    1.dp,
                    LuwakTokens.AccentGradient,
                    RoundedCornerShape(LuwakTokens.ConnectRadius)
                ),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = state.statusText,
                color = if (state.connectionState == ConnectionState.CONNECTED) {
                    LuwakTokens.OnCyan
                } else {
                    LuwakTokens.OnPink
                },
                fontWeight = FontWeight.Bold,
                // "● DISCONNECTED" (14 karakter) harus utuh
                // muat separuh lebar layar 360dp.
                fontSize = 13.sp,
                maxLines = 1,
                softWrap = false
            )
        }
        ConnectButton(
            buttonText = state.connectButtonText,
            isConnected = state.isConnected,
            connectionState = state.connectionState,
            onClick = onToggleConnection,
            modifier = Modifier.weight(1f)
        )
    }
}
