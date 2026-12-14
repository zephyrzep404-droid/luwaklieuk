package com.luwaklieuk.tunnel.ui.home.components

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.luwaklieuk.tunnel.core.TunnelMode
import com.luwaklieuk.tunnel.core.V2RayProtocol
import com.luwaklieuk.tunnel.core.V2RayTransport
import com.luwaklieuk.tunnel.ui.home.HomeUiState
import com.luwaklieuk.tunnel.ui.theme.LuwakTokens

/**
 * SEMUA 12 mode tunneling tampil di depan Home sebagai chip
 * kecil rapat 3 kolom x 4 baris (redesign 0.1.4, permintaan
 * user — dulu mode hanya di drawer). Chip terpilih menyala
 * cyan dengan teks gelap. Ketuk chip (0.1.29) langsung
 * membuka editor manual mode itu (MainActivity): mode sama
 * dengan config aktif = edit config aktif; beda = editor
 * config BARU mode chip, config aktif tidak diubah diam-diam.
 * Mode kerangka yang tersisa tetap bisa dipilih tapi
 * CONNECT gagal jujur sampai engine-nya dibuat.
 */
@Composable
fun ModeChipsGrid(
    selectedMode: TunnelMode,
    onModeSelected: (TunnelMode) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(
                LuwakTokens.CardGradientPinkToCyan,
                RoundedCornerShape(LuwakTokens.CardRadius)
            )
            .border(
                1.dp,
                LuwakTokens.AccentGradient,
                RoundedCornerShape(LuwakTokens.CardRadius)
            )
            .padding(LuwakTokens.CardPadding)
    ) {
        Text(
            "MODE TUNNELING",
            color = LuwakTokens.Cyan,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            softWrap = false
        )
        Spacer(Modifier.height(8.dp))
        TunnelMode.entries.chunked(3).forEach { rowModes ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                rowModes.forEach { mode ->
                    ModeChip(
                        label = mode.chipLabel(),
                        engineReady = mode.engineReady,
                        selected = mode == selectedMode,
                        onClick = { onModeSelected(mode) },
                        modifier = Modifier.weight(1f)
                    )
                }
                // Baris terakhir selalu 3 (12 mode), tapi jaga
                // lebar chip tetap sama kalau jumlah berubah.
                repeat(3 - rowModes.size) {
                    Spacer(Modifier.weight(1f))
                }
            }
            Spacer(Modifier.height(8.dp))
        }
        Text(
            "• = engine menyusul, CONNECT gagal jujur",
            color = LuwakTokens.Muted,
            fontSize = 11.sp
        )
        // Panduan chip->editor (0.1.29): user bingung mencari
        // mode/metode SNI — sebut jalurnya persis di bawah chip.
        Text(
            "Ketuk chip mode = buka editor mode itu. Cari SNI? " +
                "Chip SSH TLS/SNI, atau metode TLS/SNI di editor " +
                "(Lanjutan > Metode Gabungan) — field SNI tampil " +
                "di bagian inti editor bila TLS aktif.",
            color = LuwakTokens.Cyan,
            fontSize = 11.sp
        )
    }
}

@Composable
private fun ModeChip(
    label: String,
    engineReady: Boolean,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    // Gaya mock: chip terpilih isi cyan + teks GELAP
    // (OnCyan, kontras tinggi — bukan pink/putih di atas
    // cyan); tidak terpilih slate InnerCard + teks putih.
    // Tinggi seragam ChipHeight, radius ChipRadius.
    Box(
        modifier = modifier
            .height(LuwakTokens.ChipHeight)
            .clip(RoundedCornerShape(LuwakTokens.ChipRadius))
            .then(
                if (selected) {
                    Modifier.background(LuwakTokens.ConnectGradient)
                } else {
                    Modifier.background(LuwakTokens.InnerCard)
                }
            )
            .then(
                if (selected) {
                    Modifier.border(
                        2.dp,
                        LuwakTokens.AccentGradient,
                        RoundedCornerShape(LuwakTokens.ChipRadius)
                    )
                } else {
                    Modifier.border(
                        1.dp,
                        LuwakTokens.CardBorderTintCyan,
                        RoundedCornerShape(LuwakTokens.ChipRadius)
                    )
                }
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 2.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            if (engineReady) label else "$label •",
            color = LuwakTokens.White,
            // 11sp (dulu 12sp): label terpanjang "SSH Websocket"
            // terpotong jadi "SSH Websock..." di HP user pada
            // 0.1.4. 11sp + padding horizontal 2dp + jarak antar
            // chip 6dp membuat teks utuh muat di layar 360dp
            // tanpa memendekkan label.
            fontSize = 11.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center
        )
    }
}

/**
 * Kartu ringkasan config aktif di bawah chip mode (0.1.9,
 * mockup disetujui user): baris label-nilai adaptif per
 * mode (detail/detail2 dari HomeViewModel.setActiveConfig),
 * Custom IP bila ada. Khusus Hysteria2: Server, SNI, dan
 * Obfs bila ada — Payload tidak relevan untuk mode itu.
 * Nilai obfs sampai ke sini lewat detail2 (label "Obfs",
 * nilai hysteriaObfsType) karena TunnelConfig ringkasan
 * tidak membawa field hysteria*; HomeViewModel yang
 * mengisinya. Config kosong (belum ada config atau host
 * kosong) menampilkan teks jelas, bukan baris "—" yang
 * membingungkan.
 */
@Composable
fun ConfigSummary(
    state: HomeUiState,
    modifier: Modifier = Modifier
) {
    val config = state.config
    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(
                LuwakTokens.CardGradientCyanToPink,
                RoundedCornerShape(LuwakTokens.CardRadius)
            )
            .border(
                1.dp,
                LuwakTokens.AccentGradient,
                RoundedCornerShape(LuwakTokens.CardRadius)
            )
            .padding(LuwakTokens.CardPadding)
    ) {
        Text(
            "Ringkasan Konfig Aktif",
            color = LuwakTokens.Cyan,
            fontSize = 14.sp,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(Modifier.height(6.dp))
        if (config == null ||
            (config.serverHost.isBlank() &&
                config.mode != TunnelMode.PSIPHON)
        ) {
            Text(
                "Belum ada konfig aktif — ketuk chip mode di atas untuk " +
                            "buat manual, atau impor lewat drawer",
                color = LuwakTokens.Muted,
                fontSize = 13.sp
            )
        } else {
            SummaryRow("Mode konfig", config.mode.label, valueColor = LuwakTokens.Cyan)
            if (config.methodText.isNotBlank()) {
                SummaryDivider()
                SummaryRow(
                    "Metode",
                    config.methodText +
                        if (config.sshModeText.isNotBlank() &&
                            config.mode in setOf(
                                TunnelMode.SSH_DIRECT,
                                TunnelMode.SSH_WEBSOCKET,
                                TunnelMode.SSH_SSL_TLS,
                                TunnelMode.SSH_PAYLOAD,
                                TunnelMode.SLOW_DNS
                            )
                        ) {
                            " • SSH " + config.sshModeText
                        } else {
                            ""
                        },
                    maxLines = 2
                )
            }
            SummaryDivider()
            SummaryRow(
                "Server",
                if (config.serverHost.isBlank()) {
                    "server entry kustom"
                } else {
                    "${config.serverHost}:${state.displayPort}"
                }
            )
            if (config.mode == TunnelMode.HYSTERIA2) {
                SummaryDivider()
                SummaryRow("SNI", config.sni.ifBlank { "—" })
                // Obfs hanya bila config memang memakainya;
                // nilainya datang lewat detail/detail2 berlabel
                // "Obfs" (lihat doc di atas).
                val obfs = when {
                    config.detailLabel == "Obfs" -> config.detailValue
                    config.detail2Label == "Obfs" -> config.detail2Value
                    else -> ""
                }
                if (obfs.isNotBlank() && obfs != "—") {
                    SummaryDivider()
                    SummaryRow("Obfs", obfs)
                }
            } else {
                if (config.detailLabel.isNotBlank()) {
                    SummaryDivider()
                    SummaryRow(config.detailLabel, config.detailValue, maxLines = 2)
                }
                if (config.detail2Label.isNotBlank()) {
                    SummaryDivider()
                    SummaryRow(config.detail2Label, config.detail2Value, maxLines = 2)
                }
            }
            if (config.customIp.isNotBlank()) {
                SummaryDivider()
                // 0.1.12: Custom IP benar-benar jadi alamat TCP
                // tujuan di 4 mode SSH (SshSocketConnector);
                // mode lain belum memakainya — labelnya beda
                // supaya tidak mengklaim lebih dari kenyataan.
                val isSsh = config.mode in setOf(
                    TunnelMode.SSH_DIRECT, TunnelMode.SSH_WEBSOCKET,
                    TunnelMode.SSH_SSL_TLS, TunnelMode.SSH_PAYLOAD
                )
                SummaryRow(
                    if (isSsh) "Custom IP (alamat TCP SSH)"
                    else "Custom IP (belum dipakai mode ini)",
                    config.customIp
                )
            }
            if (config.proxyHost.isNotBlank()) {
                SummaryDivider()
                // Proxy HTTP CONNECT hanya jalan di mode SSH;
                // mode lain me-log pengabaiannya saat CONNECT.
                val isSshProxy = config.mode in setOf(
                    TunnelMode.SSH_DIRECT, TunnelMode.SSH_WEBSOCKET,
                    TunnelMode.SSH_SSL_TLS, TunnelMode.SSH_PAYLOAD
                )
                SummaryRow(
                    if (isSshProxy) "Proxy (HTTP CONNECT SSH)"
                    else "Proxy (belum dipakai mode ini)",
                    "${config.proxyHost}:${config.proxyPort}"
                )
            }
            if (!config.mode.engineReady) {
                Spacer(Modifier.height(6.dp))
                Text(
                    "Engine mode ini menyusul — CONNECT akan gagal jujur.",
                    color = LuwakTokens.Pink,
                    fontSize = 12.sp
                )
            }
        }
    }
}

@Composable
private fun SummaryRow(
    label: String,
    value: String,
    maxLines: Int = 1,
    valueColor: Color = LuwakTokens.White
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp)
    ) {
        Text(
            label,
            color = LuwakTokens.Muted,
            fontSize = 13.sp,
            modifier = Modifier.weight(1f)
        )
        Text(
            value,
            color = valueColor,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = maxLines,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.End,
            modifier = Modifier.weight(1.4f)
        )
    }
}

@Composable
private fun SummaryDivider() {
    HorizontalDivider(color = LuwakTokens.CardBorder)
}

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
        Text("Protokol V2Ray:", color = LuwakTokens.White, fontSize = 13.sp)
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
        Text("Transport:", color = LuwakTokens.White, fontSize = 13.sp)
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
    }
}

/** Chip sub-pilihan V2Ray: terpilih isi cyan + teks
 * gelap (sama seperti chip mode/editor), tidak terpilih
 * slate + teks putih. Radius ChipRadius. */
@Composable
private fun OptionChip(label: String, selected: Boolean, onClick: () -> Unit) {
    OutlinedButton(
        onClick = onClick,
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

/** Label chip mode di Home — versi pendek dari TunnelMode.label
 * ("SSH + Websocket" -> "SSH Websocket") supaya muat di chip
 * kecil 3 kolom. Dulu di ActiveConfigCard.kt; kartu itu dihapus
 * di 0.1.5 (permintaan user), label chip pindah ke sini. */
fun TunnelMode.chipLabel(): String = when (this) {
    TunnelMode.SSH_DIRECT -> "SSH Direct"
    TunnelMode.SSH_WEBSOCKET -> "SSH Websocket"
    TunnelMode.SSH_SSL_TLS -> "SSH TLS/SNI"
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
