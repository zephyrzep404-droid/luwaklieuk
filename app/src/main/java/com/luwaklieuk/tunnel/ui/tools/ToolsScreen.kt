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
import androidx.compose.ui.graphics.Color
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
 * Hotspot, izin runtime diminta dulu sebelum menyalakan:
 * NEARBY_WIFI_DEVICES di Android 13+ (target API 33+ memang
 * mewajibkan itu untuk startLocalOnlyHotspot), ACCESS_FINE_LOCATION
 * hanya di Android 12 ke bawah.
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
    // 0.1.72: alat yang dipilih dari drawer membuka
    // halaman FOKUS alat itu saja (judul, penjelasan,
    // hasil sendiri, tombol jalankan lagi) — bukan
    // halaman utilitas generik yang sama untuk semua.
    // null = daftar semua utilitas.
    var focusedAction by remember {
        mutableStateOf<ToolsAction?>(null)
    }

    // Izin runtime hotspot — wajib untuk startLocalOnlyHotspot
    // (SSID/password info sensitif). Android 13+ (API 33):
    // NEARBY_WIFI_DEVICES, karena aplikasi target API 33+ tidak
    // lagi boleh memakai izin lokasi untuk hotspot lokal.
    // Android 8-12: ACCESS_FINE_LOCATION (di manifest dibatasi
    // maxSdkVersion 32). Konstanta NEARBY_WIFI_DEVICES hanya
    // berupa string yang di-inline compiler, aman dirujuk di
    // perangkat lama selama cabang API-nya tidak dijalankan.
    // Kalau ditolak, ViewModel memberi pesan jelas.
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
        val permission =
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                Manifest.permission.NEARBY_WIFI_DEVICES
            } else {
                Manifest.permission.ACCESS_FINE_LOCATION
            }
        if (ContextCompat.checkSelfPermission(
                context, permission
            ) == PackageManager.PERMISSION_GRANTED
        ) {
            viewModel.startHotspot()
        } else {
            hotspotPermissionLauncher.launch(permission)
        }
    }

    LaunchedEffect(initialAction) {
        if (initialAction != null) {
            focusedAction = initialAction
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

    val focused = focusedAction
    if (focused != null &&
        focused != ToolsAction.PER_APP_VPN
    ) {
        FocusedToolContent(
            action = focused,
            state = state,
            onRunAgain = {
                when (focused) {
                    ToolsAction.PING -> viewModel.runPing()
                    ToolsAction.CHECK_IP -> viewModel.checkIp()
                    ToolsAction.TEST_DNS -> viewModel.testDns()
                    ToolsAction.CLEAR_CACHE ->
                        viewModel.clearCache()
                    ToolsAction.HOTSPOT ->
                        if (state.hotspotEnabled) {
                            viewModel.stopHotspot()
                        } else {
                            requestHotspot()
                        }
                    ToolsAction.PER_APP_VPN -> Unit
                }
            },
            onShowAll = { focusedAction = null },
            modifier = modifier
        )
        return
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(
                start = 16.dp, end = 16.dp,
                top = 16.dp, bottom = 24.dp
            ),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Judul "Tools" ada di header MainActivity, tidak diulang.
        // Hasil rinci tiap alat tampil sekali di kartu notice
        // ini; tombolnya cukup label + hasil ringkas (0.1.68:
        // "ketuk untuk cek" yang berulang dihapus).
        state.notice?.let {
            Text(
                it,
                color = LuwakTokens.White,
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
        when {
            state.perAppVpnEnabled && state.selectedAppCount == 0 ->
                // ON tapi kosong membingungkan: semua tetap lewat VPN.
                Text(
                    tr("⚠ Belum ada aplikasi dipilih — semua aplikasi lewat VPN. Ketuk Pilih Aplikasi."),
                    color = LuwakTokens.Danger, fontSize = 12.sp
                )
            !state.perAppVpnEnabled ->
                Text(
                    tr("Kalau OFF, daftar aplikasi di bawah diabaikan — semua aplikasi lewat VPN."),
                    color = LuwakTokens.White, fontSize = 12.sp
                )
            // ON + ada pilihan: tanpa teks tambahan, jumlahnya
            // sudah terbaca di tombol Pilih Aplikasi.
            else -> Unit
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

        // ------------------------------------------------- Tes jaringan ---
        // Urutan sama dengan UTILITAS di drawer. Hasil ringkas
        // di tombol, rincian (via tunnel / sebab gagal) di
        // kartu notice di atas.
        ToolsSectionTitle("TES JARINGAN")
        ToolButton(
            "Ping Host" + (state.lastPingMs?.let { " — ${it}ms" } ?: ""),
            viewModel::runPing
        )
        ToolButton(
            if (state.lastIp == "—") tr("Cek IP Publik")
            else "${tr("Cek IP Publik")} — ${state.lastIp}",
            viewModel::checkIp
        )
        ToolButton(
            // lastDns rinci ("DNS 1.1.1.1 OK • 12ms") tampil di
            // notice; tombol cukup OK/Gagal supaya tidak dobel
            // "Tes DNS — DNS ...".
            when {
                state.lastDns == "—" -> tr("Tes DNS")
                state.lastDns.contains("gagal", ignoreCase = true) ->
                    "${tr("Tes DNS")} — Gagal"
                else -> "${tr("Tes DNS")} — OK"
            },
            viewModel::testDns
        )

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
            // JUJUR (startLocalOnlyHotspot): hanya jaringan
            // lokal, internet maupun tunnel TIDAK dibagikan.
            tr("Hotspot lokal saja: perangkat lain bisa terhubung ke SSID ini, tapi internet & tunnel TIDAK dibagikan."),
            color = LuwakTokens.White, fontSize = 12.sp
        )
        if (state.hotspotEnabled) {
            state.hotspotSsid?.let {
                Text(tr("SSID: $it"), color = LuwakTokens.White, fontSize = 14.sp)
            }
            state.hotspotPassword?.let {
                Text(tr("Password: $it"), color = LuwakTokens.White, fontSize = 14.sp)
            }
        }

        ToolButton("Bersihkan Cache Aplikasi Ini", viewModel::clearCache)
    }
}

/** Judul kelompok kecil di halaman Utilitas. */
@Composable
private fun ToolsSectionTitle(title: String) {
    Text(
        tr(title),
        color = LuwakTokens.Gold,
        fontSize = 12.sp,
        fontWeight = FontWeight.Bold,
        maxLines = 1,
        softWrap = false
    )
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
            // 0.1.82: keadaan ON gradasi merah-cyan kayak
            // CONNECT + outline emas + teks putih.
            border = BorderStroke(1.dp, LuwakTokens.Gold),
            colors = ButtonDefaults.buttonColors(
                containerColor = Color.Transparent,
                contentColor = LuwakTokens.White
            ),
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp)
                .background(
                    LuwakTokens.ConnectGradient,
                    RoundedCornerShape(LuwakTokens.ButtonRadius)
                )
        ) {
            Text(
                tr(onLabel),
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
                tr(offLabel),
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
            tr(label),
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/**
 * Halaman fokus satu utilitas (0.1.72): tiap alat tampil
 * dengan judul, penjelasan apa yang diukur, kartu hasil
 * SENDIRI, dan tombol jalankan lagi — Ping Host, Cek IP
 * Publik, Tes DNS, Hotspot Lokal, Bersihkan Cache tidak
 * lagi terasa halaman yang sama. Hasil dibaca dari field
 * per-alat di ToolsUiState, bukan notice bersama.
 */
@Composable
private fun FocusedToolContent(
    action: ToolsAction,
    state: ToolsUiState,
    onRunAgain: () -> Unit,
    onShowAll: () -> Unit,
    modifier: Modifier = Modifier
) {
    val title = when (action) {
        ToolsAction.PING -> "Ping Host"
        ToolsAction.CHECK_IP -> "Cek IP Publik"
        ToolsAction.TEST_DNS -> "Tes DNS"
        ToolsAction.HOTSPOT -> "Hotspot Lokal"
        ToolsAction.CLEAR_CACHE -> "Bersihkan Cache Aplikasi"
        ToolsAction.PER_APP_VPN -> "Per-app VPN"
    }
    val description = when (action) {
        ToolsAction.PING ->
            "Mengukur ping ICMP ke host server konfig aktif " +
                "(atau 1.1.1.1 bila belum ada konfig). " +
                "Hasilnya waktu tempuh dalam ms."
        ToolsAction.CHECK_IP ->
            "Menampilkan IP publik + provider yang terlihat " +
                "internet saat ini — lewat tunnel bila " +
                "terhubung, jaringan asli bila tidak."
        ToolsAction.TEST_DNS ->
            "Mengirim query DNS nyata ke server DNS. " +
                "Hasilnya OK/gagal + waktu jawab dalam ms."
        ToolsAction.HOTSPOT ->
            "Hotspot lokal saja: perangkat lain bisa " +
                "terhubung ke SSID ini, tapi internet & " +
                "tunnel TIDAK dibagikan."
        ToolsAction.CLEAR_CACHE ->
            "Menghapus cache aplikasi Luwaklieuk ini saja. " +
                "Hasilnya berapa KB yang dibebaskan."
        ToolsAction.PER_APP_VPN -> ""
    }
    val running = when (action) {
        ToolsAction.PING -> state.pingRunning
        ToolsAction.CHECK_IP -> state.ipRunning
        ToolsAction.TEST_DNS -> state.dnsRunning
        ToolsAction.CLEAR_CACHE -> state.cacheRunning
        else -> false
    }
    val result = when (action) {
        ToolsAction.PING -> state.pingResult
        ToolsAction.CHECK_IP -> state.ipResult
        ToolsAction.TEST_DNS -> state.dnsResult
        ToolsAction.CLEAR_CACHE -> state.cacheResult
        ToolsAction.HOTSPOT -> state.notice
        ToolsAction.PER_APP_VPN -> null
    }
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(
                start = 16.dp, end = 16.dp,
                top = 16.dp, bottom = 24.dp
            ),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            tr(title),
            color = LuwakTokens.Gold,
            fontSize = 18.sp,
            fontWeight = FontWeight.Bold
        )
        Text(
            tr(description),
            color = LuwakTokens.White,
            fontSize = 13.sp
        )
        // Kartu hasil alat ini saja.
        Text(
            result ?: tr("Belum dijalankan — ketuk tombol di bawah."),
            color = LuwakTokens.White,
            fontSize = 15.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(LuwakTokens.ChipRadius))
                .background(LuwakTokens.InnerCardTintCyan)
                .goldCornerLines(LuwakTokens.ChipRadius)
                .padding(horizontal = 14.dp, vertical = 12.dp)
        )
        if (action == ToolsAction.HOTSPOT &&
            state.hotspotEnabled
        ) {
            state.hotspotSsid?.let {
                Text(
                    tr("SSID: $it"),
                    color = LuwakTokens.White,
                    fontSize = 14.sp
                )
            }
            state.hotspotPassword?.let {
                Text(
                    tr("Password: $it"),
                    color = LuwakTokens.White,
                    fontSize = 14.sp
                )
            }
        }
        Button(
            onClick = onRunAgain,
            enabled = !running,
            shape = RoundedCornerShape(LuwakTokens.ButtonRadius),
            border = BorderStroke(1.dp, LuwakTokens.Gold),
            colors = ButtonDefaults.buttonColors(
                containerColor = Color.Transparent,
                contentColor = LuwakTokens.White,
                disabledContainerColor = Color.Transparent,
                disabledContentColor = LuwakTokens.White
            ),
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .then(
                    if (running) {
                        Modifier.background(
                            LuwakTokens.InnerCard,
                            RoundedCornerShape(LuwakTokens.ButtonRadius)
                        )
                    } else {
                        Modifier.background(
                            LuwakTokens.ConnectGradient,
                            RoundedCornerShape(LuwakTokens.ButtonRadius)
                        )
                    }
                )
        ) {
            Text(
                tr(
                    when {
                        running -> "Berjalan…"
                        action == ToolsAction.HOTSPOT &&
                            state.hotspotEnabled ->
                            "Matikan Hotspot Lokal"
                        action == ToolsAction.HOTSPOT ->
                            "Nyalakan Hotspot Lokal"
                        result == null -> "Jalankan"
                        else -> "Jalankan Lagi"
                    }
                ),
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                softWrap = false
            )
        }
        OutlinedButton(
            onClick = onShowAll,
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
                tr("Lihat Semua Utilitas"),
                maxLines = 1,
                softWrap = false
            )
        }
    }
}
