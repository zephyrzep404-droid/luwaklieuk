package com.luwaklieuk.tunnel.ui.home.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Feedback
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Upload
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.List
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.ShowChart
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.luwaklieuk.tunnel.BuildConfig
import com.luwaklieuk.tunnel.core.logo.LuwakLogoData
import com.luwaklieuk.tunnel.ui.theme.LuwakTokens

/**
 * Navigation drawer Luwaklieuk redesign 0.1.4 (mockup user):
 * mode TIDAK lagi di drawer (semua 12 mode chip di Home).
 * Isi drawer:
 * - Header: logo + LUWAKLIEUK + VPN Tunneling +
 *   "2026 © bhod team" + versi BuildConfig.
 * - MENU (urutan 0.1.40, koreksi user): Daftar Server,
 *   Buat Konfig Baru (langsung editor kosong), Tempel
 *   Link/Akun (ikon clipboard, dialog tempel di halaman
 *   Config), Impor Konfig (panah turun), Ekspor Konfig
 *   (panah naik) — Impor/Ekspor berdekatan.
 * - PENGATURAN: Auto Ping (ping berkala/keep-alive),
 *   Per-app VPN, DNS Cloudflare 1.1.1.1 (toggle), Panel
 *   Log Mini (toggle).
 * - UTILITAS: Ping Semua Server (sekali jalan, tandai
 *   tercepat di Daftar Server — dulu "Auto Ping Server",
 *   diganti nama 0.1.40 supaya tidak dobel arti dengan
 *   Auto Ping pengaturan), Ping Host, Cek IP Publik,
 *   Tes DNS, Hotspot Lokal, Bersihkan Cache.
 * Tema/panel PERSIS v0.1.39 (koreksi user 0.1.41):
 * hanya urutan menu + ikon yang diperbaiki.
 * - TENTANG: Panduan Token & Proxy, Kritik & Saran (form
 *   email ke pengembang, info teknis hanya atas centang
 *   persetujuan, 0.1.33), Lisensi & Tentang (atribusi
 *   OpenVPN3 MPL-2.0 dan komponen pihak ketiga lain,
 *   0.1.20).
 * Audit 0.1.10: item duplikat/menyesatkan dihapus (Luwak
 * Cloud = halaman Config biasa, Pencari IP = Cek IP,
 * Share Net = hotspot lokal tanpa internet). Setiap baris
 * sekarang satu fungsi unik dengan label jujur.
 */
@Composable
fun LuwakDrawerContent(
    customDnsEnabled: Boolean,
    onToggleCustomDns: () -> Unit,
    logOverlayEnabled: Boolean,
    onToggleLogOverlay: () -> Unit,
    autoPingModeLabel: String,
    onAutoPingSettingsClick: () -> Unit,
    onSecurityClick: () -> Unit,
    onServerListClick: () -> Unit,
    onCreateNewConfigClick: () -> Unit,
    onImportClick: () -> Unit,
    onPasteClick: () -> Unit,
    onExportClick: () -> Unit,
    onPerAppVpnClick: () -> Unit,
    onHotspotClick: () -> Unit,
    onCheckIpClick: () -> Unit,
    onAutoPingClick: () -> Unit,
    onPingClick: () -> Unit,
    onTestDnsClick: () -> Unit,
    onClearCacheClick: () -> Unit,
    onLicensesClick: () -> Unit,
    onGuideClick: () -> Unit,
    onFeedbackClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxHeight()
            .fillMaxWidth(0.78f)
            .background(LuwakTokens.Card)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 20.dp)
    ) {
        // Header drawer: logo + nama + subjudul + tim + versi.
        Row(verticalAlignment = Alignment.CenterVertically) {
            val logoBitmap = remember { LuwakLogoData.imageBitmap() }
            Image(
                bitmap = logoBitmap,
                contentDescription = "Logo Luwaklieuk",
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(56.dp)
                    .clip(RoundedCornerShape(LuwakTokens.ChipRadius))
                    .border(1.dp, LuwakTokens.AccentGradient, RoundedCornerShape(LuwakTokens.ChipRadius))
            )
            Column(modifier = Modifier.padding(start = 12.dp)) {
                Text("LUWAKLIEUK", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = LuwakTokens.White, maxLines = 1, softWrap = false)
                Text("VPN Tunneling", fontSize = 13.sp, color = LuwakTokens.Cyan, maxLines = 1, softWrap = false)
                Text("2026 © bhod team", fontSize = 12.sp, color = LuwakTokens.Muted)
                Text("v${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})", fontSize = 12.sp, color = LuwakTokens.Muted)
            }
        }
        Spacer(Modifier.height(16.dp))
        HorizontalDivider(color = LuwakTokens.CardBorder)
        Spacer(Modifier.height(12.dp))

        DrawerSectionTitle("MENU")
        DrawerRow(Icons.Filled.List, "Daftar Server", onServerListClick)
        // 0.1.12: beda nyata dari Daftar Server di atas —
        // langsung membuka editor kosong (MainActivity
        // Screen.CONFIG_EDITOR), bukan halaman daftar.
        // Edit konfig yang sudah ada tetap lewat pensil di
        // baris Daftar Server, jadi labelnya tidak lagi
        // menjanjikan "Edit" dari sini.
        DrawerRow(Icons.Filled.Edit, "Buat Konfig Baru", onCreateNewConfigClick)
        DrawerRow(Icons.Filled.ContentPaste, "Tempel Link/Akun", onPasteClick)
        DrawerRow(Icons.Filled.Download, "Impor Konfig", onImportClick)
        DrawerRow(Icons.Filled.Upload, "Ekspor Konfig", onExportClick)

        Spacer(Modifier.height(12.dp))
        HorizontalDivider(color = LuwakTokens.CardBorder)
        Spacer(Modifier.height(12.dp))

        DrawerSectionTitle("PENGATURAN")
        // Auto Ping 0.1.31: halaman Pengaturan sendiri
        // (mode Nonaktif/Keep-alive/Reset/Agresif, metode
        // STUN/DNS/TCP/HTTP, target + waktu). Label baris
        // menunjukkan mode tersimpan saat ini.
        DrawerRow(
            Icons.Filled.Speed,
            "Auto Ping: $autoPingModeLabel",
            onAutoPingSettingsClick
        )
        // Keamanan & Koneksi 0.1.47: kill switch, sambung
        // ulang otomatis, keep-alive, enkripsi konfig,
        // riwayat koneksi (satu halaman).
        DrawerRow(
            Icons.Filled.Security,
            "Keamanan & Koneksi",
            onSecurityClick
        )
        DrawerRow(
            Icons.Filled.History,
            "Riwayat Koneksi",
            onSecurityClick
        )
        DrawerRow(Icons.Filled.Apps, "Per-app VPN", onPerAppVpnClick)
        DrawerToggleRow(
            icon = Icons.Filled.Language,
            label = "DNS Cloudflare 1.1.1.1",
            checked = customDnsEnabled,
            onToggle = onToggleCustomDns
        )
        DrawerToggleRow(
            icon = Icons.Filled.Description,
            label = "Panel Log Mini",
            checked = logOverlayEnabled,
            onToggle = onToggleLogOverlay
        )

        Spacer(Modifier.height(12.dp))
        HorizontalDivider(color = LuwakTokens.CardBorder)
        Spacer(Modifier.height(12.dp))

        DrawerSectionTitle("UTILITAS")
        // Ping Semua Server (0.1.40): aksi sekali jalan di
        // Daftar Server, BUKAN Auto Ping berkala di
        // PENGATURAN — namanya dibedakan supaya tidak dobel.
        DrawerRow(Icons.Filled.ShowChart, "Ping Semua Server", onAutoPingClick)
        DrawerRow(Icons.Filled.Speed, "Ping Host", onPingClick)
        DrawerRow(Icons.Filled.Public, "Cek IP Publik", onCheckIpClick)
        DrawerRow(Icons.Filled.Dns, "Tes DNS", onTestDnsClick)
        DrawerRow(Icons.Filled.Wifi, "Hotspot Lokal", onHotspotClick)
        DrawerRow(Icons.Filled.Delete, "Bersihkan Cache Aplikasi", onClearCacheClick)

        Spacer(Modifier.height(12.dp))
        HorizontalDivider(color = LuwakTokens.CardBorder)
        Spacer(Modifier.height(12.dp))

        DrawerSectionTitle("TENTANG")
        DrawerRow(
            Icons.Filled.Description,
            "Panduan Token & Proxy",
            onGuideClick
        )
        DrawerRow(
            Icons.Filled.Feedback,
            "Kritik & Saran",
            onFeedbackClick
        )
        DrawerRow(Icons.Filled.Info, "Lisensi & Tentang", onLicensesClick)
    }
}

@Composable
private fun DrawerSectionTitle(title: String) {
    Text(
        title,
        color = LuwakTokens.Pink,
        fontSize = 12.sp,
        fontWeight = FontWeight.Bold,
        maxLines = 1,
        softWrap = false
    )
    Spacer(Modifier.height(4.dp))
}

/** Baris drawer biasa: ikon cyan + label, seluruh baris klik. */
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
            .clip(RoundedCornerShape(LuwakTokens.ButtonRadius))
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 10.dp)
    ) {
        Icon(icon, contentDescription = null, tint = LuwakTokens.Cyan, modifier = Modifier.size(24.dp))
        Text(label, color = LuwakTokens.White, fontSize = 15.sp, modifier = Modifier.padding(start = 16.dp))
    }
}

/** Baris pengaturan dengan toggle Switch yang berfungsi. */
@Composable
private fun DrawerToggleRow(
    icon: ImageVector,
    label: String,
    checked: Boolean,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(LuwakTokens.ButtonRadius))
            .clickable(onClick = onToggle)
            .padding(horizontal = 8.dp, vertical = 4.dp)
    ) {
        Icon(icon, contentDescription = null, tint = LuwakTokens.Cyan, modifier = Modifier.size(24.dp))
        Text(
            label,
            color = LuwakTokens.White,
            fontSize = 15.sp,
            modifier = Modifier
                .weight(1f)
                .padding(start = 16.dp)
        )
        Switch(
            checked = checked,
            onCheckedChange = { onToggle() },
            colors = SwitchDefaults.colors(
                checkedThumbColor = LuwakTokens.White,
                checkedTrackColor = LuwakTokens.Cyan,
                uncheckedThumbColor = LuwakTokens.Muted,
                uncheckedTrackColor = LuwakTokens.InnerCard,
                uncheckedBorderColor = LuwakTokens.CardBorder
            )
        )
    }
}
