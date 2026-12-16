package com.luwaklieuk.tunnel.ui.tools

import com.luwaklieuk.tunnel.ui.i18n.tr

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.viewmodel.compose.viewModel
import com.luwaklieuk.tunnel.ui.home.components.goldCornerLines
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
                // Per-app VPN drawer 0.1.66: langsung buka
                // pilihan aplikasi, bukan halaman generik.
                ToolsAction.PER_APP_VPN -> showAppPicker = true
                else -> viewModel.runAction(initialAction)
            }
            onActionConsumed()
        }
    }

    if (showAppPicker) {
        AppPickerScreen(
            modifier = modifier,
            perAppVpnEnabled = state.perAppVpnEnabled,
            onTogglePerAppVpn = viewModel::togglePerAppVpn,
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
        // Judul "Tools" ada di header MainActivity, tidak diulang.
        state.notice?.let {
            Text(
                it,
                color = LuwakTokens.Cyan,
                fontSize = 13.sp,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(LuwakTokens.ChipRadius))
                    .background(LuwakTokens.InnerCardTintCyan)
                    .goldCornerLines(LuwakTokens.ChipRadius)
                    .padding(horizontal = 14.dp, vertical = 10.dp)
            )
        }

        // ------------------------------------------------------- Per-app VPN ---
        ToggleToolButton(
            enabled = state.perAppVpnEnabled,
            onLabel = "Per-app VPN: ON — ketuk untuk OFF",
            offLabel = "Per-app VPN: OFF — ketuk untuk ON",
            onClick = viewModel::togglePerAppVpn
        )
        if (state.perAppVpnEnabled && state.selectedAppCount == 0) {
            // ON tapi kosong membingungkan: semua aplikasi tetap lewat VPN.
            Text(
                tr("⚠ Belum ada aplikasi dipilih — semua aplikasi lewat VPN. Ketuk Pilih Aplikasi."),
                color = LuwakTokens.Gold, fontSize = 12.sp
            )
        } else {
            Text(
                tr("Kalau OFF, daftar aplikasi di bawah diabaikan — semua aplikasi lewat VPN."),
                color = LuwakTokens.Muted, fontSize = 12.sp
            )
        }
        OutlinedButton(
            onClick = { showAppPicker = true },
            shape = RoundedCornerShape(LuwakTokens.ButtonRadius),
            border = BorderStroke(1.dp, LuwakTokens.Cyan),
            colors = ButtonDefaults.outlinedButtonColors(
                contentColor = LuwakTokens.Cyan
            ),
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
        ) {
            Text(
                "${tr("Pilih Aplikasi")} (${state.selectedAppCount} ${tr("dipilih")})",
                maxLines = 1, softWrap = false
            )
        }

        // -------------------------------------------------- Hotspot lokal ---
        ToggleToolButton(
            enabled = state.hotspotEnabled,
            onLabel = "Hotspot Lokal: ON — ketuk untuk OFF",
            offLabel = "Hotspot Lokal: OFF — ketuk untuk ON",
            onClick = {
                if (state.hotspotEnabled) viewModel.stopHotspot() else requestHotspot()
            }
        )
        Text(
            tr("Perangkat lain bisa terhubung ke SSID ini — internet TIDAK dibagikan."),
            color = LuwakTokens.Muted, fontSize = 12.sp
        )
        if (state.hotspotEnabled) {
            state.hotspotSsid?.let {
                Text(tr("SSID: $it"), color = LuwakTokens.White, fontSize = 14.sp)
            }
            state.hotspotPassword?.let {
                Text(tr("Password: $it"), color = LuwakTokens.White, fontSize = 14.sp)
            }
        }

        // ------------------------------------------------- Pengukuran nyata ---
        // Belum dicek: label ajakan ketuk; sesudah dicek: hasil nyata tampil.
        ToolButton(
            "Ping Host" + (state.lastPingMs?.let { " — ${it}ms" }
                ?: " · ${tr("ketuk untuk cek")}"),
            viewModel::runPing
        )
        ToolButton(
            if (state.lastIp == "—") "${tr("Cek IP Publik")} · ${tr("ketuk untuk cek")}"
            else "${tr("Cek IP Publik")} — ${state.lastIp}",
            viewModel::checkIp
        )
        ToolButton(
            if (state.lastDns == "—") "${tr("Tes DNS")} · ${tr("ketuk untuk cek")}"
            else "${tr("Tes DNS")} — ${state.lastDns}",
            viewModel::testDns
        )
        ToolButton("Bersihkan Cache Aplikasi Ini", viewModel::clearCache)
    }
}

/** Tombol toggle Tools: ON = isi cyan + teks gelap
 * (kontras tinggi, tanpa garis emas seperti tombol
 * CONNECT), OFF = kartu InnerCard + garis emas sudut
 * (0.1.65) + teks putih. Radius/tinggi seragam dengan
 * tombol lain. */
@Composable
private fun ToggleToolButton(
    enabled: Boolean,
    onLabel: String,
    offLabel: String,
    onClick: () -> Unit
) {
    if (enabled) {
        Button(
            onClick = onClick,
            shape = RoundedCornerShape(LuwakTokens.ButtonRadius),
            colors = ButtonDefaults.buttonColors(
                containerColor = LuwakTokens.Cyan,
                contentColor = LuwakTokens.OnCyan
            ),
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp)
        ) {
            Text(
                onLabel,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis
            )
        }
    } else {
        OutlinedButton(
            onClick = onClick,
            shape = RoundedCornerShape(LuwakTokens.ButtonRadius),
            border = null,
            colors = ButtonDefaults.outlinedButtonColors(
                containerColor = LuwakTokens.InnerCard,
                contentColor = LuwakTokens.White
            ),
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp)
                .goldCornerLines(LuwakTokens.ButtonRadius)
        ) {
            Text(
                offLabel,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/** Tombol pengukuran Tools: kartu InnerCard + garis emas
 * sudut (0.1.65, border lama diganti), 1 baris ellipsis. */
@Composable
private fun ToolButton(label: String, onClick: () -> Unit) {
    OutlinedButton(
        onClick = onClick,
        shape = RoundedCornerShape(LuwakTokens.ButtonRadius),
        border = null,
        colors = ButtonDefaults.outlinedButtonColors(
            containerColor = LuwakTokens.InnerCard,
            contentColor = LuwakTokens.White
        ),
        modifier = Modifier
            .fillMaxWidth()
            .height(48.dp)
            .goldCornerLines(LuwakTokens.ButtonRadius)
    ) {
        Text(
            label,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis
        )
    }
}
