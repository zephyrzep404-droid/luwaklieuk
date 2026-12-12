package com.luwaklieuk.tunnel.ui.home.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.luwaklieuk.tunnel.core.TunnelMode
import com.luwaklieuk.tunnel.core.V2RayProtocol
import com.luwaklieuk.tunnel.core.V2RayTransport
import com.luwaklieuk.tunnel.ui.home.HomeUiState
import com.luwaklieuk.tunnel.ui.theme.LuwakTokens

/**
 * Kartu Mode Tunneling.
 *
 * Mode dipilih lewat navigation drawer (ikon garis 3 di header),
 * bukan lagi 12 chip di kartu ini — chip-chip itu membuat kartu
 * sangat panjang dan Home jadi penuh. Kartu ini sekarang hanya
 * menampilkan: mode aktif + port, baris Custom IP, dan ringkasan
 * config (Server, SNI, Payload) yang selalu terlihat — dulu
 * ketiganya tersembunyi di balik gear "⚙", dan gear itu sekarang
 * dihapus (tidak ada lagi tombol tanpa fungsi).
 * Kalau mode V2Ray dipilih, muncul sub-pilihan protokol
 * (VMess/VLESS/Trojan/dll), transport (RAW/WebSocket/gRPC/dll),
 * dan toggle TLS/REALITY.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TunnelModeCard(
    state: HomeUiState,
    onToggleCustomIp: () -> Unit,
    onSelectV2RayProtocol: (V2RayProtocol) -> Unit,
    onSelectV2RayTransport: (V2RayTransport) -> Unit,
    onToggleTls: () -> Unit,
    onToggleReality: () -> Unit,
    modifier: Modifier = Modifier
) {
    SectionCard(
        title = "MODE TUNNELING",
        modifier = modifier,
        background = LuwakTokens.CardTintPink,
        border = LuwakTokens.CardBorderTintPink,
        backgroundBrush = LuwakTokens.CardGradientPinkToCyan
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(LuwakTokens.InnerGradientPinkToCyan, RoundedCornerShape(12.dp))
                .border(1.dp, LuwakTokens.CardBorderTintPink, RoundedCornerShape(12.dp))
                .padding(12.dp)
        ) {
            Column {
                // Mode aktif + port — pilih mode lain lewat drawer.
                // Port: port config impor kalau ada, kalau belum —
                // port default mode yang dipilih.
                // SATU Text beranotasi (bukan dua Text dalam Row):
                // dulu angka port membungkus sendirian ke baris
                // kedua di HP user.
                Text(
                    buildAnnotatedString {
                        withStyle(SpanStyle(color = LuwakTokens.Muted)) {
                            append("Mode aktif: ")
                        }
                        withStyle(
                            SpanStyle(
                                color = LuwakTokens.Cyan,
                                fontWeight = FontWeight.Bold
                            )
                        ) {
                            append("${state.selectedMode.label} • Port ${state.displayPort}")
                        }
                    },
                    fontSize = 13.sp,
                    maxLines = 1,
                    softWrap = false
                )
                Spacer(Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = state.customIpEnabled, onCheckedChange = { onToggleCustomIp() })
                    // Tanpa config impor tidak ada IP contoh — dulu di
                    // sini tampil "14.25.88 (Tunnel) (Telkomsel, ID)"
                    // dari gambar referensi.
                    Text("Custom IP: ${state.config?.customIp?.ifBlank { null } ?: "—"}", color = LuwakTokens.Muted, fontSize = 13.sp, modifier = Modifier.weight(1f))
                }
                Spacer(Modifier.height(8.dp))
                Text("Server: ${state.config?.serverHost?.ifBlank { null }?.let { "$it:${state.displayPort}" } ?: "—"}", color = LuwakTokens.White, fontSize = 13.sp)
                Text("SNI: ${state.config?.sni?.ifBlank { null } ?: "—"}", color = LuwakTokens.White, fontSize = 13.sp)
                Text("Payload: ${state.config?.payload?.ifBlank { null } ?: "—"}", color = LuwakTokens.Muted, fontSize = 12.sp)
                if (state.selectedMode == TunnelMode.V2RAY) {
                    Spacer(Modifier.height(8.dp))
                    Text("V2Ray Protocol:", color = LuwakTokens.White, fontSize = 13.sp)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        V2RayProtocol.entries.forEach { p ->
                            OutlinedButton(
                                onClick = { onSelectV2RayProtocol(p) },
                                colors = ButtonDefaults.outlinedButtonColors(
                                    contentColor = if (p == state.v2rayProtocol) LuwakTokens.Cyan else LuwakTokens.White
                                )
                            ) { Text(p.label, fontSize = 12.sp) }
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Text("Transport:", color = LuwakTokens.White, fontSize = 13.sp)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        V2RayTransport.entries.forEach { t ->
                            OutlinedButton(
                                onClick = { onSelectV2RayTransport(t) },
                                colors = ButtonDefaults.outlinedButtonColors(
                                    contentColor = if (t == state.v2rayTransport) LuwakTokens.Cyan else LuwakTokens.White
                                )
                            ) { Text(t.label, fontSize = 12.sp) }
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = onToggleTls) { Text("TLS: ${if (state.tlsEnabled) "ON" else "OFF"}", fontSize = 12.sp) }
                        OutlinedButton(onClick = onToggleReality) { Text("REALITY: ${if (state.realityEnabled) "ON" else "OFF"}", fontSize = 12.sp) }
                    }
                }
            }
        }
    }
}
