package com.luwaklieuk.tunnel.ui.tools

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.viewmodel.compose.viewModel
import com.luwaklieuk.tunnel.ui.theme.LuwakTokens

/**
 * Halaman Tools — semua tombol melakukan pengukuran/aksi nyata
 * lewat ToolsViewModel (Ping, Check IP, Test DNS, Clear Cache,
 * Per-app VPN, Hotspot Lokal).
 *
 * initialAction: kalau halaman dibuka dari drawer Home dengan
 * satu alat dipilih (Pencari IP / Auto Ping / Share Net), alat
 * itu langsung dijalankan sekali saat halaman muncul. Untuk
 * Hotspot, izin lokasi runtime diminta dulu sebelum menyalakan.
 */
@Composable
fun ToolsScreen(
    modifier: Modifier = Modifier,
    viewModel: ToolsViewModel = viewModel(),
    initialAction: ToolsAction? = null,
    onActionConsumed: () -> Unit = {}
) {
    val context = LocalContext.current
    val state by viewModel.uiState.collectAsState()
    var showAppPicker by remember { mutableStateOf(false) }

    // Izin lokasi runtime — wajib untuk startLocalOnlyHotspot (SSID/password
    // adalah info sensitif lokasi). Kalau ditolak, ViewModel memberi pesan jelas.
    val hotspotPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) viewModel.startHotspot() else viewModel.onHotspotPermissionDenied()
    }

    fun requestHotspot() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
            // ViewModel memberi pesan jelas: Android 7 tidak didukung.
            viewModel.startHotspot()
            return
        }
        if (ContextCompat.checkSelfPermission(
                context, Manifest.permission.ACCESS_FINE_LOCATION
            ) == PackageManager.PERMISSION_GRANTED
        ) {
            viewModel.startHotspot()
        } else {
            hotspotPermissionLauncher.launch(Manifest.permission.ACCESS_FINE_LOCATION)
        }
    }

    LaunchedEffect(initialAction) {
        if (initialAction != null) {
            when (initialAction) {
                ToolsAction.HOTSPOT -> requestHotspot()
                else -> viewModel.runAction(initialAction)
            }
            onActionConsumed()
        }
    }

    if (showAppPicker) {
        AppPickerScreen(
            modifier = modifier,
            onClose = { showAppPicker = false },
            onSaved = {
                viewModel.refreshSelectedAppCount()
                showAppPicker = false
            }
        )
        return
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("Tools", fontSize = 22.sp, fontWeight = FontWeight.Bold, color = LuwakTokens.White)
        state.notice?.let { Text(it, color = LuwakTokens.Cyan, fontSize = 13.sp) }

        // ------------------------------------------------------- Per-app VPN ---
        Button(onClick = viewModel::togglePerAppVpn, modifier = Modifier.fillMaxWidth()) {
            Text(if (state.perAppVpnEnabled) "Per-app VPN: ON — ketuk untuk OFF" else "Per-app VPN: OFF — ketuk untuk ON")
        }
        Text(
            "Kalau OFF, daftar aplikasi di bawah diabaikan — semua aplikasi lewat VPN.",
            color = LuwakTokens.Muted, fontSize = 12.sp
        )
        OutlinedButton(
            onClick = { showAppPicker = true },
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("Pilih Aplikasi (Per-app VPN)")
        }
        Text(
            "${state.selectedAppCount} aplikasi dipilih — kosong = semua aplikasi lewat VPN",
            color = LuwakTokens.Muted, fontSize = 12.sp
        )

        // -------------------------------------------------- Hotspot lokal ---
        Button(
            onClick = {
                if (state.hotspotEnabled) viewModel.stopHotspot() else requestHotspot()
            },
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(if (state.hotspotEnabled) "Hotspot Lokal: ON — ketuk untuk OFF" else "Hotspot Lokal: OFF — ketuk untuk ON")
        }
        Text(
            "Hotspot Lokal — perangkat lain bisa terhubung ke SSID ini, " +
                "tidak membagikan internet.",
            color = LuwakTokens.Muted, fontSize = 12.sp
        )
        if (state.hotspotEnabled) {
            state.hotspotSsid?.let {
                Text("SSID: $it", color = LuwakTokens.White, fontSize = 14.sp)
            }
            state.hotspotPassword?.let {
                Text("Password: $it", color = LuwakTokens.White, fontSize = 14.sp)
            }
        }

        // ------------------------------------------------- Pengukuran nyata ---
        OutlinedButton(onClick = viewModel::runPing, modifier = Modifier.fillMaxWidth()) {
            Text("Ping Test" + (state.lastPingMs?.let { " — ${it}ms" } ?: ""))
        }
        OutlinedButton(onClick = viewModel::checkIp, modifier = Modifier.fillMaxWidth()) {
            Text("Check IP — ${state.lastIp}")
        }
        OutlinedButton(onClick = viewModel::testDns, modifier = Modifier.fillMaxWidth()) {
            Text("Test DNS — ${state.lastDns}")
        }
        OutlinedButton(onClick = viewModel::clearCache, modifier = Modifier.fillMaxWidth()) {
            Text("Clear Cache")
        }
    }
}
