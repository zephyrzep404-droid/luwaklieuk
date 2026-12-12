package com.luwaklieuk.tunnel.ui.home.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.ShowChart
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.luwaklieuk.tunnel.BuildConfig
import com.luwaklieuk.tunnel.core.TunnelMode
import com.luwaklieuk.tunnel.core.logo.LuwakLogoData
import com.luwaklieuk.tunnel.ui.theme.LuwakTokens

/**
 * Navigation drawer Luwaklieuk, meniru menu samping HTTP Custom
 * (contoh yang dikirim user):
 * - Header: logo luwak + "Luwaklieuk" + "2026 © bhod team"
 *   + versi dari BuildConfig (mis. "v0.1.2 (3)").
 * - Baris "Luwak Cloud" (untuk sekarang membuka Config/Import).
 * - Judul teal "Koneksi": SSH (bisa dibuka-tutup, isinya 4
 *   sub-mode SSH) lalu V2Ray, Psiphon, OpenVPN, UDP Custom,
 *   SlowDNS, Shadowsocks, WireGuard, Hysteria2 — masing-masing
 *   dengan ikon huruf di kotak, seperti HTTP Custom.
 * - Judul teal "Utilitas": Luwak Cloud, Pencari IP, Auto Ping,
 *   Share Net — membuka layar Tools (dan langsung menjalankan
 *   alat yang dipilih).
 * Klik mode mengganti mode aktif (lewat HomeViewModel) lalu
 * drawer tertutup sendiri. Lebar drawer ~68% layar.
 */
@Composable
fun LuwakDrawerContent(
    selectedMode: TunnelMode,
    sshExpanded: Boolean,
    onToggleSshExpanded: () -> Unit,
    onModeSelected: (TunnelMode) -> Unit,
    onLuwakCloudClick: () -> Unit,
    onCheckIpClick: () -> Unit,
    onAutoPingClick: () -> Unit,
    onShareNetClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxHeight()
            .fillMaxWidth(0.68f)
            .background(LuwakTokens.Card)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 20.dp)
    ) {
        // Header drawer: logo + nama + tim + versi.
        Row(verticalAlignment = Alignment.CenterVertically) {
            val logoBitmap = remember { LuwakLogoData.imageBitmap() }
            Image(
                bitmap = logoBitmap,
                contentDescription = "Logo Luwaklieuk",
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(56.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .border(1.dp, Brush.linearGradient(listOf(LuwakTokens.Cyan, LuwakTokens.Pink)), RoundedCornerShape(12.dp))
            )
            Column(modifier = Modifier.padding(start = 12.dp)) {
                Text("Luwaklieuk", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = LuwakTokens.White)
                Text("2026 © bhod team", fontSize = 12.sp, color = LuwakTokens.Muted)
                Text("v${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})", fontSize = 12.sp, color = LuwakTokens.Muted)
            }
        }
        Spacer(Modifier.height(16.dp))
        DrawerRow(icon = Icons.Filled.Cloud, label = "Luwak Cloud", onClick = onLuwakCloudClick)
        Spacer(Modifier.height(8.dp))
        HorizontalDivider(color = LuwakTokens.CardBorder)
        Spacer(Modifier.height(12.dp))

        // Koneksi — semua mode tunneling (panel tint cyan samar).
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(LuwakTokens.CardTintCyan, RoundedCornerShape(12.dp))
        ) {
            Column {
        Text("Koneksi", color = LuwakTokens.Cyan, fontSize = 12.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(8.dp))
        // SSH: baris utama yang bisa dibuka-tutup.
        val sshModes = listOf(
            TunnelMode.SSH_DIRECT, TunnelMode.SSH_WEBSOCKET,
            TunnelMode.SSH_SSL_TLS, TunnelMode.SSH_PAYLOAD
        )
        val sshSelected = selectedMode in sshModes
        DrawerLetterRow(
            letter = "S",
            label = "SSH",
            selected = sshSelected,
            trailingIcon = if (sshExpanded) Icons.Filled.KeyboardArrowUp else Icons.Filled.KeyboardArrowDown,
            onClick = onToggleSshExpanded
        )
        if (sshExpanded) {
            sshModes.forEach { mode ->
                DrawerSubModeRow(
                    mode = mode,
                    selected = mode == selectedMode,
                    onClick = { onModeSelected(mode) }
                )
            }
        }
        listOf(
            TunnelMode.V2RAY, TunnelMode.PSIPHON, TunnelMode.OPEN_VPN,
            TunnelMode.UDP_CUSTOM, TunnelMode.SLOW_DNS, TunnelMode.SHADOWSOCKS,
            TunnelMode.WIREGUARD, TunnelMode.HYSTERIA2
        ).forEach { mode ->
            DrawerLetterRow(
                letter = mode.label.first().toString(),
                label = mode.label,
                selected = mode == selectedMode,
                onClick = { onModeSelected(mode) }
            )
        }
            }
        }

        Spacer(Modifier.height(12.dp))
        HorizontalDivider(color = LuwakTokens.CardBorder)
        Spacer(Modifier.height(12.dp))

        // Utilitas — membuka layar Tools (panel tint pink samar).
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(LuwakTokens.CardTintPink, RoundedCornerShape(12.dp))
        ) {
            Column {
        Text("Utilitas", color = LuwakTokens.Cyan, fontSize = 12.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(8.dp))
        DrawerRow(icon = Icons.Filled.Cloud, label = "Luwak Cloud", onClick = onLuwakCloudClick)
        DrawerRow(icon = Icons.Filled.MyLocation, label = "Pencari IP", onClick = onCheckIpClick)
        DrawerRow(icon = Icons.Filled.ShowChart, label = "Auto Ping", onClick = onAutoPingClick)
        DrawerRow(icon = Icons.Filled.Wifi, label = "Share Net", onClick = onShareNetClick)
            }
        }
    }
}

/** Baris drawer dengan ikon Material (Utilitas + Luwak Cloud). */
@Composable
private fun DrawerRow(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 10.dp)
    ) {
        Icon(icon, contentDescription = null, tint = LuwakTokens.Muted, modifier = Modifier.size(24.dp))
        Text(label, color = LuwakTokens.White, fontSize = 15.sp, modifier = Modifier.padding(start = 16.dp))
    }
}

/** Baris mode dengan ikon huruf di kotak (gaya HTTP Custom). */
@Composable
private fun DrawerLetterRow(
    letter: String,
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    trailingIcon: ImageVector? = null,
    modifier: Modifier = Modifier
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .background(
                if (selected) LuwakTokens.InnerCard else LuwakTokens.Card,
                RoundedCornerShape(8.dp)
            )
            .padding(horizontal = 8.dp, vertical = 10.dp)
    ) {
        Box(
            modifier = Modifier
                .size(32.dp)
                .border(1.dp, LuwakTokens.CardBorder, RoundedCornerShape(6.dp)),
            contentAlignment = Alignment.Center
        ) {
            Text(letter, color = if (selected) LuwakTokens.Cyan else LuwakTokens.Muted, fontSize = 14.sp, fontWeight = FontWeight.Bold)
        }
        Text(
            label,
            color = if (selected) LuwakTokens.Cyan else LuwakTokens.White,
            fontSize = 15.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
            modifier = Modifier
                .weight(1f)
                .padding(start = 12.dp)
        )
        trailingIcon?.let {
            Icon(it, contentDescription = null, tint = LuwakTokens.Muted, modifier = Modifier.size(20.dp))
        }
    }
}

/** Sub-mode SSH (menjorok ke dalam, dengan nomor port). */
@Composable
private fun DrawerSubModeRow(
    mode: TunnelMode,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .background(
                if (selected) LuwakTokens.InnerCard else LuwakTokens.Card,
                RoundedCornerShape(8.dp)
            )
            .padding(start = 48.dp, end = 8.dp, top = 8.dp, bottom = 8.dp)
    ) {
        Text(
            "• ${mode.label}",
            color = if (selected) LuwakTokens.Cyan else LuwakTokens.White,
            fontSize = 14.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
            modifier = Modifier.weight(1f)
        )
        Spacer(Modifier.width(8.dp))
        Text("Port ${mode.defaultPort}", color = LuwakTokens.Muted, fontSize = 12.sp)
    }
}
