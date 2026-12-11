package com.luwaklieuk.tunnel.ui.home.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.luwaklieuk.tunnel.core.TunnelMode
import com.luwaklieuk.tunnel.core.V2RayProtocol
import com.luwaklieuk.tunnel.core.V2RayTransport
import com.luwaklieuk.tunnel.ui.home.HomeUiState
import com.luwaklieuk.tunnel.ui.theme.LuwakTokens

/**
 * Kartu Mode Tunneling — SEMUA mode HTTP Custom (12 chip).
 * Gear "⚙" BISA DIKLIK: membuka/menutup panel Custom IP
 * (server, port, payload, SNI). Kalau mode V2Ray dipilih,
 * muncul sub-pilihan protokol (VMess/VLESS/Trojan/dll),
 * transport (RAW/WebSocket/gRPC/dll), dan toggle TLS/REALITY.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TunnelModeCard(
    state: HomeUiState,
    onModeSelected: (TunnelMode) -> Unit,
    onToggleCustomIp: () -> Unit,
    onToggleCustomIpSettings: () -> Unit,
    onSelectV2RayProtocol: (V2RayProtocol) -> Unit,
    onSelectV2RayTransport: (V2RayTransport) -> Unit,
    onToggleTls: () -> Unit,
    onToggleReality: () -> Unit,
    modifier: Modifier = Modifier
) {
    SectionCard(title = "MODE TUNNELING", modifier = modifier) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(LuwakTokens.InnerCard, RoundedCornerShape(12.dp))
                .border(1.dp, LuwakTokens.CardBorder, RoundedCornerShape(12.dp))
                .padding(8.dp)
        ) {
            Column {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = state.customIpEnabled, onCheckedChange = { onToggleCustomIp() })
                    Text("Custom IP: ${state.config.customIp}", color = LuwakTokens.Muted, fontSize = 13.sp, modifier = Modifier.weight(1f))
                    Text(
                        text = if (state.showCustomIpSettings) "⚙ ▲" else "⚙ ⌄",
                        color = LuwakTokens.Cyan, fontSize = 16.sp,
                        modifier = Modifier.clickable { onToggleCustomIpSettings() }.padding(8.dp)
                    )
                }
                if (state.showCustomIpSettings) {
                    Spacer(Modifier.height(8.dp))
                    Text("Server: ${state.config.serverHost}:${state.config.serverPort}", color = LuwakTokens.White, fontSize = 13.sp)
                    Text("SNI: ${state.config.sni}", color = LuwakTokens.White, fontSize = 13.sp)
                    Text("Payload: ${state.config.payload}", color = LuwakTokens.Muted, fontSize = 12.sp)
                }
                Spacer(Modifier.height(8.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    TunnelMode.entries.forEach { mode ->
                        val selected = mode == state.selectedMode
                        OutlinedButton(
                            onClick = { onModeSelected(mode) },
                            border = androidx.compose.foundation.BorderStroke(
                                1.dp,
                                if (selected) LuwakTokens.Cyan else LuwakTokens.PinkBorder
                            ),
                            colors = ButtonDefaults.outlinedButtonColors(
                                contentColor = if (selected) LuwakTokens.Cyan else LuwakTokens.White
                            )
                        ) {
                            Text(mode.label, fontSize = 13.sp)
                        }
                    }
                }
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
