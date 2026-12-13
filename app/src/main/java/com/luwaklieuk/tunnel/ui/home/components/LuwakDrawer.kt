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
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.FileUpload
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.List
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Share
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
import androidx.compose.ui.graphics.Brush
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
 * - MENU: Luwak Cloud, Daftar Server, Buat/Edit Konfig,
 *   Impor Konfig, Ekspor Konfig.
 * - PENGATURAN: Custom DNS (toggle), Log Panel Overlay
 *   (toggle), Per-app VPN, Hotspot.
 * - UTILITAS: Pencari IP, Auto Ping, Share Net, Ping,
 *   Check IP, Test DNS, Clear Cache.
 * Semua item bekerja: toggle mengubah state Home yang sama
 * seperti dulu, item lain membuka Config/Tools dan langsung
 * menjalankan alatnya (MainActivity + ToolsAction).
 */
@Composable
fun LuwakDrawerContent(
    customDnsEnabled: Boolean,
    onToggleCustomDns: () -> Unit,
    logOverlayEnabled: Boolean,
    onToggleLogOverlay: () -> Unit,
    onLuwakCloudClick: () -> Unit,
    onServerListClick: () -> Unit,
    onCreateEditConfigClick: () -> Unit,
    onImportClick: () -> Unit,
    onExportClick: () -> Unit,
    onPerAppVpnClick: () -> Unit,
    onHotspotClick: () -> Unit,
    onCheckIpClick: () -> Unit,
    onAutoPingClick: () -> Unit,
    onShareNetClick: () -> Unit,
    onPingClick: () -> Unit,
    onTestDnsClick: () -> Unit,
    onClearCacheClick: () -> Unit,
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
                    .clip(RoundedCornerShape(12.dp))
                    .border(1.dp, Brush.linearGradient(listOf(LuwakTokens.Cyan, LuwakTokens.Pink)), RoundedCornerShape(12.dp))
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
        DrawerRow(Icons.Filled.Cloud, "Luwak Cloud", onLuwakCloudClick)
        DrawerRow(Icons.Filled.List, "Daftar Server", onServerListClick)
        // Editor config manual ada di layar Config (0.1.5);
        // item ini jalan masuknya sejak navigasi bawah dihapus.
        DrawerRow(Icons.Filled.Edit, "Buat/Edit Konfig", onCreateEditConfigClick)
        DrawerRow(Icons.Filled.FileDownload, "Impor Konfig", onImportClick)
        DrawerRow(Icons.Filled.FileUpload, "Ekspor Konfig", onExportClick)

        Spacer(Modifier.height(12.dp))
        HorizontalDivider(color = LuwakTokens.CardBorder)
        Spacer(Modifier.height(12.dp))

        DrawerSectionTitle("PENGATURAN")
        DrawerToggleRow(
            icon = Icons.Filled.Language,
            label = "Custom DNS",
            checked = customDnsEnabled,
            onToggle = onToggleCustomDns
        )
        DrawerToggleRow(
            icon = Icons.Filled.Description,
            label = "Log Panel Overlay",
            checked = logOverlayEnabled,
            onToggle = onToggleLogOverlay
        )
        DrawerRow(Icons.Filled.Apps, "Per-app VPN", onPerAppVpnClick)
        DrawerRow(Icons.Filled.Wifi, "Hotspot", onHotspotClick)

        Spacer(Modifier.height(12.dp))
        HorizontalDivider(color = LuwakTokens.CardBorder)
        Spacer(Modifier.height(12.dp))

        DrawerSectionTitle("UTILITAS")
        DrawerRow(Icons.Filled.MyLocation, "Pencari IP", onCheckIpClick)
        DrawerRow(Icons.Filled.ShowChart, "Auto Ping", onAutoPingClick)
        DrawerRow(Icons.Filled.Share, "Share Net", onShareNetClick)
        DrawerRow(Icons.Filled.Speed, "Ping", onPingClick)
        DrawerRow(Icons.Filled.Public, "Check IP", onCheckIpClick)
        DrawerRow(Icons.Filled.Dns, "Test DNS", onTestDnsClick)
        DrawerRow(Icons.Filled.Delete, "Clear Cache", onClearCacheClick)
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
            .clickable(onClick = onClick)
            .padding(vertical = 10.dp)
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
            .clickable(onClick = onToggle)
            .padding(vertical = 4.dp)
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
                checkedTrackColor = LuwakTokens.Cyan
            )
        )
    }
}
