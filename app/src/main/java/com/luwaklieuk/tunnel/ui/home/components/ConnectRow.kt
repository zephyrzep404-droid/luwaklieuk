package com.luwaklieuk.tunnel.ui.home.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.luwaklieuk.tunnel.core.mode.ConnectionState
import com.luwaklieuk.tunnel.core.mode.InternetProof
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
 *
 * 0.1.68 (mock user): pill status dan tombol CONNECT
 * SERASI — keduanya latar gradien merah-cyan yang sama,
 * garis emas PENUH melingkari.
 *
 * 0.1.76 (A2 + audit kontras): titik kecil di pill
 * BERWARNA mengikuti status (hijau connected, emas/kuning
 * connecting/disconnecting, merah disconnected) dan teks
 * putih tebal ber-shadow di gradien yang digelapkan
 * (emas di ujung cyan hanya 1,46:1). Status tetap
 * terbaca dari kata statusnya, bukan warna saja.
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
        // Pill status: latar gradien merah-cyan + garis emas
        // penuh + titik status berwarna + teks putih,
        // persis tombol CONNECT di kanan.
        Box(
            modifier = Modifier
                .weight(1f)
                .height(LuwakTokens.ConnectHeight)
                .clip(RoundedCornerShape(LuwakTokens.ConnectRadius))
                .background(LuwakTokens.ConnectGradient)
                .border(
                    2.dp,
                    LuwakTokens.Gold,
                    RoundedCornerShape(LuwakTokens.ConnectRadius)
                ),
            contentAlignment = Alignment.Center
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(10.dp)
                        .clip(CircleShape)
                        .background(
                            when (state.connectionState) {
                                ConnectionState.CONNECTED ->
                                    if (state.internetProof ==
                                        InternetProof.VERIFIED
                                    ) {
                                        LuwakTokens.Green
                                    } else {
                                        LuwakTokens.Gold
                                    }
                                ConnectionState.CONNECTING,
                                ConnectionState.DISCONNECTING ->
                                    LuwakTokens.Gold
                                ConnectionState.DISCONNECTED ->
                                    LuwakTokens.Danger
                            }
                        )
                        .border(1.dp, Color.White, CircleShape)
                )
                Column {
                Text(
                    text = state.statusText,
                    color = LuwakTokens.White,
                    fontWeight = FontWeight.Bold,
                    style = TextStyle(
                        shadow = Shadow(
                            color = Color.Black.copy(alpha = 0.55f),
                            offset = Offset(0f, 1f),
                            blurRadius = 3f
                        )
                    ),
                    // "DISCONNECTED" harus utuh muat separuh
                    // lebar layar 360dp bersama titiknya.
                    fontSize = 13.sp,
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier.padding(start = 7.dp)
                )
                // Legenda titik emas (audit v0.2.32): teks
                // CONNECTED tetap polos, subteks kecil yang
                // menjelaskan internet belum terbukti.
                if (state.connectionState ==
                        ConnectionState.CONNECTED &&
                    state.internetProof !=
                        InternetProof.VERIFIED
                ) {
                    Text(
                        text = "internet belum terbukti",
                        color = LuwakTokens.Gold,
                        fontSize = 10.sp,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.padding(start = 7.dp)
                    )
                }
                }
            }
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
