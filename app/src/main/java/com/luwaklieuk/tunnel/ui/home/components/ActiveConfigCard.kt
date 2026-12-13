package com.luwaklieuk.tunnel.ui.home.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.luwaklieuk.tunnel.core.TunnelMode
import com.luwaklieuk.tunnel.ui.home.HomeUiState
import com.luwaklieuk.tunnel.ui.theme.LuwakTokens

/**
 * Kartu KONFIG AKTIF ringkas (redesign 0.1.4, mockup user):
 * label kecil "KONFIG AKTIF", teks besar mode aktif, baris
 * kecil nama config + server, ikon refresh di kanan yang
 * membuka Config/Daftar Server (ganti config).
 * Tanpa config impor: jujur "Belum ada config" — tidak ada
 * config contoh.
 */
@Composable
fun ActiveConfigCard(
    state: HomeUiState,
    onChangeConfigClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val config = state.config
    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(LuwakTokens.CardGradientCyanToPink, RoundedCornerShape(LuwakTokens.CardRadius))
            .border(1.dp, LuwakTokens.Cyan, RoundedCornerShape(LuwakTokens.CardRadius))
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                "KONFIG AKTIF",
                color = LuwakTokens.Cyan,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                softWrap = false
            )
            Text(
                text = if (config == null) "Belum ada config" else state.selectedMode.label,
                color = LuwakTokens.White,
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = if (config == null) {
                    "Import file .lwk / .hc / .dark atau isi manual"
                } else {
                    val expired = config.expiredInDays?.let { " • Expired: ${it}d" } ?: ""
                    "${config.fileName} • ${config.serverHost}:${config.serverPort}$expired"
                },
                color = LuwakTokens.Muted,
                fontSize = 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(CircleShape)
                .clickable(onClick = onChangeConfigClick),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                Icons.Filled.Refresh,
                contentDescription = "Ganti config (Daftar Server)",
                tint = LuwakTokens.Cyan,
                modifier = Modifier.size(26.dp)
            )
        }
    }
}

/** Label chip mode di Home — versi pendek dari TunnelMode.label
 * ("SSH + Websocket" -> "SSH Websocket") supaya muat di chip
 * kecil 3 kolom. */
fun TunnelMode.chipLabel(): String = when (this) {
    TunnelMode.SSH_DIRECT -> "SSH Direct"
    TunnelMode.SSH_WEBSOCKET -> "SSH Websocket"
    TunnelMode.SSH_SSL_TLS -> "SSH SSL/TLS"
    TunnelMode.SSH_PAYLOAD -> "SSH Payload"
    TunnelMode.V2RAY -> "V2Ray"
    TunnelMode.UDP_CUSTOM -> "UDP Custom"
    TunnelMode.SLOW_DNS -> "SlowDNS"
    TunnelMode.OPEN_VPN -> "OpenVPN"
    TunnelMode.PSIPHON -> "Psiphon"
    TunnelMode.SHADOWSOCKS -> "Shadowsocks"
    TunnelMode.WIREGUARD -> "WireGuard"
    TunnelMode.HYSTERIA2 -> "Hysteria2"
}
