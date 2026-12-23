package com.luwaklieuk.tunnel.ui.home.components

import com.luwaklieuk.tunnel.ui.i18n.tr

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.luwaklieuk.tunnel.core.TunnelMode
import com.luwaklieuk.tunnel.core.V2RayProtocol
import com.luwaklieuk.tunnel.core.V2RayTransport
import com.luwaklieuk.tunnel.ui.home.HomeUiState
import com.luwaklieuk.tunnel.ui.theme.LuwakTokens

/**
 * Sub-pilihan V2Ray (protokol, transport, TLS/REALITY) —
 * hanya tampil saat mode V2Ray dipilih, sama seperti dulu
 * di dalam kartu MODE TUNNELING. Pilihan disalin ke config
 * saat CONNECT (HomeViewModel.toggleConnection).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun V2RayOptions(
    state: HomeUiState,
    onSelectV2RayProtocol: (V2RayProtocol) -> Unit,
    onSelectV2RayTransport: (V2RayTransport) -> Unit,
    onToggleTls: () -> Unit,
    onToggleReality: () -> Unit,
    modifier: Modifier = Modifier
) {
    SectionCard(
        title = "V2RAY",
        modifier = modifier,
        background = LuwakTokens.CardTintPink,
        border = LuwakTokens.CardBorderTintPink,
        backgroundBrush = LuwakTokens.CardGradientPinkToCyan
    ) {
        Text(tr("Protokol V2Ray:"), color = LuwakTokens.Gold, fontSize = 13.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(4.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            V2RayProtocol.entries.filter { it != V2RayProtocol.HYSTERIA2 }.forEach { p ->
                OptionChip(
                    label = p.label,
                    selected = p == state.v2rayProtocol,
                    onClick = { onSelectV2RayProtocol(p) }
                )
            }
        }
        Spacer(Modifier.height(8.dp))
        // Transport hanya dibangun VMess/VLESS/Trojan
        // (0.1.68); sub-protokol lain tersimpan saja.
        val streamProtocol = state.v2rayProtocol in setOf(
            V2RayProtocol.VMESS,
            V2RayProtocol.VLESS,
            V2RayProtocol.TROJAN
        )
        Text(
            if (streamProtocol) {
                tr("Transport:")
            } else {
                tr(
                    "Transport (tersimpan saja untuk " +
                        "${state.v2rayProtocol.label}):"
                )
            },
            color = LuwakTokens.Gold, fontSize = 13.sp, fontWeight = FontWeight.Bold
        )
        Spacer(Modifier.height(4.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            V2RayTransport.entries.forEach { t ->
                OptionChip(
                    label = t.label,
                    selected = t == state.v2rayTransport,
                    onClick = { onSelectV2RayTransport(t) }
                )
            }
        }
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OptionChip(
                label = "TLS: ${if (state.tlsEnabled) "ON" else "OFF"}",
                selected = state.tlsEnabled,
                onClick = onToggleTls
            )
            OptionChip(
                label = "REALITY: ${if (state.realityEnabled) "ON" else "OFF"}",
                selected = state.realityEnabled,
                onClick = onToggleReality
            )
        }
        // Kualifikasi 0.1.67: TLS/REALITY hanya dibangun
        // untuk VMess/VLESS/Trojan. Untuk SS/WG/SOCKS5/HTTP
        // chip ini tersimpan saja — jangan klaim aktif.
        if (!streamProtocol) {
            Spacer(Modifier.height(6.dp))
            Text(
                tr(
                    "Transport" +
                    if (state.tlsEnabled ||
                        state.realityEnabled
                    ) {
                        "/TLS/REALITY"
                    } else {
                        ""
                    } +
                    " tersimpan saja untuk " +
                    "${state.v2rayProtocol.label} — hanya " +
                    "VMess/VLESS/Trojan yang memakainya, " +
                        "diabaikan saat connect."
                ),
                color = LuwakTokens.Danger, fontSize = 12.sp
            )
        }
    }
}

/** Chip sub-pilihan V2Ray: terpilih isi cyan + teks
 * gelap (sama seperti chip mode/editor), tidak terpilih
 * slate + teks putih. Radius ChipRadius. */
@Composable
private fun OptionChip(label: String, selected: Boolean, onClick: () -> Unit) {
    OutlinedButton(
        onClick = onClick,
        // Area ketuk chip minimal 44dp (audit v0.2.32).
        modifier = Modifier.heightIn(min = 44.dp),
        shape = RoundedCornerShape(LuwakTokens.ChipRadius),
        border = BorderStroke(
            1.dp,
            if (selected) LuwakTokens.Cyan else LuwakTokens.CardBorder
        ),
        colors = ButtonDefaults.outlinedButtonColors(
            containerColor = if (selected) LuwakTokens.Cyan else LuwakTokens.InnerCard,
            contentColor = if (selected) LuwakTokens.OnCyan else LuwakTokens.White
        )
    ) {
        Text(
            label,
            fontSize = 12.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
            maxLines = 1,
            softWrap = false
        )
    }
}
