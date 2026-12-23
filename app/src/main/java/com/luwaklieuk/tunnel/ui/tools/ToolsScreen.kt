package com.luwaklieuk.tunnel.ui.tools

import com.luwaklieuk.tunnel.ui.i18n.tr

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.viewmodel.compose.viewModel
import com.luwaklieuk.tunnel.core.tools.LoadBalanceStrategy
import com.luwaklieuk.tunnel.core.tools.IpRenewEngine
import com.luwaklieuk.tunnel.core.tools.IpRenewLogic
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.TextButton
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.border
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
    onActionConsumed: () -> Unit = {},
    onShowAllUtilities: () -> Unit = {},
    // 0.2.36 batch 3 (sisa item 15/35 lama): Per-app
    // dibuka dari Pengaturan, jadi tutup/simpan pulang
    // ke Pengaturan (bukan mendarat daftar Utilitas
    // berjudul Per-app VPN); kotornya dilaporkan ke
    // MainActivity untuk dialog buang header/tab/drawer.
    onPerAppClosed: () -> Unit = {},
    onPerAppDirtyChanged: (Boolean) -> Unit = {}
) {
    val context = LocalContext.current
    val state by viewModel.uiState.collectAsState()
    var showAppPicker by remember { mutableStateOf(false) }
    // 0.2.28: dialog pilih profil Load Balance (true=A).
    var lbPickerForA by remember { mutableStateOf<Boolean?>(null) }
    // 0.1.72: alat yang dipilih dari drawer membuka
    // halaman FOKUS alat itu saja (judul, penjelasan,
    // hasil sendiri, tombol jalankan lagi) — bukan
    // halaman utilitas generik yang sama untuk semua.
    // null = daftar semua utilitas.
    var focusedAction by remember {
        mutableStateOf<ToolsAction?>(null)
    }
    // 0.2.32: rahasia tampil tersamar dulu (item 40),
    // detail Ganti IP dilipat (item 34), notice hasil
    // alat auto-scroll + jam + ✕ (item 14).
    var showHotspotPassword by remember { mutableStateOf(false) }
    var showShareCode by remember { mutableStateOf(false) }
    var showIpRenewDetail by remember { mutableStateOf(false) }
    val toolsScrollState = rememberScrollState()
    var noticeTime by remember { mutableStateOf<String?>(null) }
    // Balik dari Pengaturan/role asisten = status Asisten
    // Digital + Load Balance dibaca ulang (item 34).
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.refreshIpRenew()
                viewModel.refreshLoadBalance()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }
    LaunchedEffect(state.notice) {
        if (state.notice != null) {
            noticeTime = java.text.SimpleDateFormat(
                "HH:mm:ss", java.util.Locale.getDefault()
            ).format(java.util.Date())
            toolsScrollState.animateScrollTo(0)
        } else {
            noticeTime = null
        }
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

    LaunchedEffect(Unit) {
        // Hasil lama dibersihkan saat masuk halaman.
        viewModel.clearNotice()
        viewModel.refreshLoadBalance()
        viewModel.refreshIpRenew()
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
            initialSplitMode = state.splitMode,
            onClose = {
                showAppPicker = false
                onPerAppClosed()
            },
            onSaved = {
                viewModel.refreshSelectedAppCount()
                viewModel.refreshSplitMode()
                showAppPicker = false
                onPerAppClosed()
            },
            onDirtyChanged = onPerAppDirtyChanged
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
                        if (state.hotspotEnabled ||
                            state.hotspotStarting
                        ) {
                            viewModel.stopHotspot()
                        } else {
                            requestHotspot()
                        }
                    ToolsAction.PER_APP_VPN -> Unit
                }
            },
            onShowAll = {
                focusedAction = null
                // Judul header ikut kembali ke Utilitas,
                // bukan nama alat fokus sebelumnya.
                onShowAllUtilities()
            },
            modifier = modifier
        )
        return
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(toolsScrollState)
            .padding(
                start = 12.dp, end = 12.dp,
                top = 12.dp, bottom = 20.dp
            ),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // Judul "Tools" ada di header MainActivity, tidak diulang.
        // Hasil rinci tiap alat tampil sekali di kartu notice
        // ini; tombolnya cukup label + hasil ringkas (0.1.68:
        // "ketuk untuk cek" yang berulang dihapus).
        state.notice?.let { notice ->
            Row(
                verticalAlignment = Alignment.Top,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(LuwakTokens.ChipRadius))
                    .background(LuwakTokens.InnerCardTintCyan)
                    .goldCornerLines(LuwakTokens.ChipRadius)
                    .padding(horizontal = 12.dp, vertical = 8.dp)
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        tr(notice),
                        color = LuwakTokens.White,
                        fontSize = 12.sp
                    )
                    noticeTime?.let { jam ->
                        Text(
                            jam,
                            color = LuwakTokens.Muted,
                            fontSize = 10.sp
                        )
                    }
                }
                Text(
                    "✕",
                    color = LuwakTokens.Cyan,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier
                        .clickable { viewModel.clearNotice() }
                        .padding(start = 8.dp)
                )
            }
        }

        // Daftar server gagal dibaca/dekripsi: tampil
        // kosong WAJIB dengan peringatan (batch 5
        // kelompok C), bukan diam-diam seperti memang
        // belum ada konfig.
        state.serverListWarning?.let { warning ->
            Text(
                tr(warning),
                color = LuwakTokens.Pink,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(
                        RoundedCornerShape(
                            LuwakTokens.ChipRadius
                        )
                    )
                    .background(LuwakTokens.InnerCard)
                    .border(
                        1.dp,
                        LuwakTokens.Pink,
                        RoundedCornerShape(
                            LuwakTokens.ChipRadius
                        )
                    )
                    .padding(
                        horizontal = 12.dp,
                        vertical = 8.dp
                    )
            )
        }

        // 0.2.33 item 35: seksi Per-app VPN dihapus
        // dari Utilitas — satu pintu di Pengaturan.
        // Jalur initialAction PER_APP_VPN tetap ada
        // untuk pintu Pengaturan itu.

        // ------------------------------------------------- Tes jaringan ---
        // Urutan sama dengan UTILITAS di drawer. Hasil ringkas
        // di kanan baris, rincian (via tunnel / sebab gagal)
        // di kartu notice di atas.
        ToolsSectionTitle("TES JARINGAN")
        ToolsGroupCard {
            ToolActionRow(
                label = "Ping Host",
                caption = "ICMP ke host aktif / 1.1.1.1.",
                value = if (state.pingRunning) {
                    "berjalan…"
                } else {
                    state.lastPingMs?.let { "${it}ms" }
                },
                enabled = !state.pingRunning,
                onClick = viewModel::runPing
            )
            ToolRowDivider()
            ToolActionRow(
                label = "Cek IP Publik",
                caption = "IP + provider terlihat kini.",
                value = when {
                    state.ipRunning -> "berjalan…"
                    state.lastIp == "—" -> tr("Cek")
                    else -> state.lastIp
                },
                enabled = !state.ipRunning,
                onClick = viewModel::checkIp
            )
            ToolRowDivider()
            ToolActionRow(
                label = "Tes DNS",
                caption = "Query DNS nyata: OK/gagal + ms.",
                // lastDns rinci tampil di notice; baris cukup
                // OK/Gagal supaya tidak dobel.
                value = when {
                    state.dnsRunning -> "berjalan…"
                    state.lastDns == "—" -> null
                    state.lastDns.contains(
                        "gagal", ignoreCase = true
                    ) -> "Gagal"
                    else -> "OK"
                },
                enabled = !state.dnsRunning,
                onClick = viewModel::testDns
            )
        }

        // -------------------------------------------------- Hotspot lokal ---
        ToolsSectionTitle("HOTSPOT LOKAL")
        ToolsGroupCard {
            ToolSwitchRow(
                label = "Hotspot Lokal",
                // JUJUR (startLocalOnlyHotspot): hanya jaringan
                // lokal, internet maupun tunnel TIDAK
                // dibagikan. Di daftar cukup baris inti ini;
                // teks penuhnya tetap di halaman fokus
                // Hotspot (drawer langsung ke sana).
                caption = if (
                    Build.VERSION.SDK_INT <
                        Build.VERSION_CODES.O
                ) {
                    // H1 point 20: batas disebut jujur.
                    "Tidak bisa jalan di Android 7 — " +
                        "hotspot lokal butuh Android 8+."
                } else if (state.hotspotStarting) {
                    "Sedang dinyalakan… ketuk lagi untuk " +
                        "membatalkan."
                } else {
                    "Internet & tunnel TIDAK dibagikan. " +
                        "Butuh izin Wi-Fi terdekat " +
                        "(Android 13+) atau lokasi " +
                        "(Android 12 ke bawah)."
                },
                checked = state.hotspotEnabled ||
                    state.hotspotStarting,
                onToggle = {
                    if (state.hotspotEnabled ||
                        state.hotspotStarting
                    ) {
                        viewModel.stopHotspot()
                    } else {
                        requestHotspot()
                    }
                }
            )
            if (state.hotspotEnabled) {
                state.hotspotSsid?.let {
                    Text(
                        tr("SSID: $it"),
                        color = LuwakTokens.White,
                        fontSize = 12.sp,
                        modifier = Modifier.padding(top = 4.dp)
                    )
                }
                state.hotspotPassword?.let { password ->
                    SecretRow(
                        label = "Kata sandi",
                        value = password,
                        visible = showHotspotPassword,
                        onToggleVisible = {
                            showHotspotPassword =
                                !showHotspotPassword
                        }
                    )
                }
            }
        }


        // -------------------------------------- Load Balance (0.2.28) ---
        ToolsSectionTitle("LOAD BALANCE")
        ToolsGroupCard {
            ToolSwitchRow(
                label = "Load Balance",
                caption = when (state.loadBalance.strategy) {
                    LoadBalanceStrategy.FAILOVER ->
                        "Failover A→B: Profil A dulu, " +
                            "gagal → Profil B sekali."
                    LoadBalanceStrategy.FASTEST ->
                        "Tercepat dulu: ping terakhir " +
                            "lebih kecil dicoba dulu, " +
                            "gagal → profil lain sekali."
                    LoadBalanceStrategy.ALTERNATE ->
                        "Bergantian: giliran A/B tiap " +
                            "CONNECT, gagal → profil " +
                            "lain sekali."
                },
                checked = state.loadBalance.enabled,
                onToggle = {
                    viewModel.setLoadBalanceEnabled(
                        !state.loadBalance.enabled
                    )
                }
            )
            ToolRowDivider()
            ToolActionRow(
                label = "Profil A",
                caption = "Ketuk untuk pilih dari daftar.",
                value = state.loadBalance.profileAId
                    ?.let { state.profileNames[it] }
                    ?: "belum dipilih",
                onClick = { lbPickerForA = true }
            )
            ToolRowDivider()
            ToolActionRow(
                label = "Profil B",
                caption = "Ketuk untuk pilih dari daftar.",
                value = state.loadBalance.profileBId
                    ?.let { state.profileNames[it] }
                    ?: "belum dipilih",
                onClick = { lbPickerForA = false }
            )
            StrategyChips(
                selected = state.loadBalance.strategy,
                onSelect = viewModel::setLoadBalanceStrategy
            )
            Text(
                tr(
                    "Jujur: dua profil tidak jalan " +
                        "bersamaan — satu dicoba dulu " +
                        "sesuai strategi di atas, gagal " +
                        "baru profil lain dicoba sekali."
                ),
                color = LuwakTokens.Muted,
                fontSize = 11.sp,
                modifier = Modifier.padding(top = 4.dp)
            )
        }

        // ------------------------------------ Bagikan Tunnel (0.2.28) ---
        ToolsSectionTitle("BAGIKAN TUNNEL")
        ToolsGroupCard {
            ToolSwitchRow(
                label = "Bagikan Tunnel",
                caption = "Proxy SOCKS5 berkode akses " +
                    "lewat tunnel aktif.",
                checked = state.shareEnabled,
                onToggle = viewModel::toggleShareTunnel
            )
            Text(
                tr(
                    "Butuh CONNECTED dulu (OpenVPN tidak " +
                        "bisa). Siapa pun di jaringan yang " +
                        "sama yang tahu kode ini bisa " +
                        "memakai tunnel dan kuota akunmu — " +
                        "matikan sesudah dipakai."
                ),
                color = LuwakTokens.Muted,
                fontSize = 11.sp,
                modifier = Modifier.padding(top = 4.dp)
            )
            if (state.shareEnabled) {
                Text(
                    tr(
                        "Alamat proxy SOCKS5: " +
                            "${state.shareAddress ?: "—"}" +
                            ":${state.sharePort}"
                    ),
                    color = LuwakTokens.White,
                    fontSize = 12.sp,
                    modifier = Modifier.padding(top = 4.dp)
                )
                state.shareCode?.let { code ->
                    SecretRow(
                        label = "Nama pengguna & kata sandi",
                        value = code,
                        visible = showShareCode,
                        onToggleVisible = {
                            showShareCode = !showShareCode
                        }
                    )
                }
            }
        }

        // --------------------------------------- Diagnostik (0.2.28) ---
        ToolsSectionTitle("DIAGNOSTIK")
        ToolsGroupCard {
            ToolActionRow(
                label = "Diagnostik",
                caption = "Jaringan, tunnel, IP, DNS, " +
                    "ping, izin — satu layar.",
                value = when {
                    state.diagnosticsRunning -> "berjalan…"
                    state.diagnosticsCheckedAtMs != null ->
                        "Cek ulang"
                    else -> "Jalankan"
                },
                enabled = !state.diagnosticsRunning,
                onClick = viewModel::runDiagnostics
            )
            state.diagnosticsCheckedAtMs?.let { checkedAt ->
                Text(
                    tr(
                        "Dicek pada " +
                            java.text.SimpleDateFormat(
                                "HH:mm:ss",
                                java.util.Locale
                                    .getDefault()
                            ).format(
                                java.util.Date(checkedAt)
                            ) +
                            " — hasil di bawah keadaan saat " +
                            "itu, bisa basi sesudah " +
                            "jaringan/tunnel berubah. " +
                            "Ketuk Cek ulang untuk keadaan " +
                            "sekarang."
                    ),
                    color = LuwakTokens.Muted,
                    fontSize = 11.sp,
                    modifier = Modifier.padding(top = 4.dp)
                )
            }
            state.diagnosticsLines.forEach { line ->
                Text(
                    line,
                    color = LuwakTokens.White,
                    fontSize = 12.sp,
                    modifier = Modifier.padding(top = 3.dp)
                )
            }
        }

        // ----------------------- Ganti IP (0.2.66) ---
        ToolsSectionTitle("GANTI IP")
        ToolsGroupCard {
            Text(
                tr(
                    "Dapatkan IP seluler baru lewat Mode " +
                        "Pesawat sebentar."
                ),
                color = LuwakTokens.Muted,
                fontSize = 11.sp,
                modifier = Modifier.padding(top = 4.dp)
            )
            Text(
                tr(
                    "IP seluler: " +
                        (state.ipRenewCellularIp
                            ?: "tidak terdeteksi")
                ),
                color = LuwakTokens.White,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(top = 6.dp)
            )
            Text(
                tr(state.ipRenewStatus),
                color = if (state.ipRenewStatus == "Siap.") {
                    LuwakTokens.Cyan
                } else {
                    LuwakTokens.Muted
                },
                fontSize = 12.sp
            )
            Text(
                tr(state.ipRenewAssistant),
                color = LuwakTokens.White,
                fontSize = 12.sp,
                modifier = Modifier.padding(top = 4.dp)
            )
            ToolRowDivider()
            ToolActionRow(
                label = "Ganti IP sekarang",
                caption = "Satu percobaan Mode Pesawat " +
                    "3 detik lewat sesi asisten, hasil " +
                    "disebut apa adanya.",
                value = if (state.ipRenewRunning) {
                    "berjalan…"
                } else {
                    "Jalankan"
                },
                enabled = !state.ipRenewRunning,
                onClick = viewModel::renewIpNow
            )
            ToolRowDivider()
            ToolActionRow(
                label = "Atur aplikasi asisten digital",
                caption = "Pilih Luwaklieuk sebagai asisten " +
                    "digital. Memilihnya menggantikan " +
                    "asisten lama lo.",
                value = if (state.ipRenewAssistant.contains(
                        "aktif sebagai"
                    )
                ) {
                    "Aktif"
                } else {
                    "Atur"
                },
                onClick = {
                    runCatching {
                        context.startActivity(
                            IpRenewEngine
                                .assistantSettingsIntent(context)
                        )
                    }.onFailure {
                        viewModel.refreshIpRenew()
                    }
                }
            )
            ToolRowDivider()
            ToolActionRow(
                label = "Buka Pengaturan Mode Pesawat",
                caption = "Jalur manual bila HP menolak " +
                    "cara otomatis.",
                value = "Buka",
                onClick = {
                    runCatching {
                        context.startActivity(
                            IpRenewEngine
                                .airplaneSettingsIntent()
                        )
                    }
                }
            )
            state.ipRenew.lastResult?.let { result ->
                Text(
                    tr("Hasil terakhir: $result"),
                    color = LuwakTokens.White,
                    fontSize = 12.sp,
                    modifier = Modifier.padding(top = 6.dp)
                )
            }
        }

        ToolsSectionTitle("GANTI IP OTOMATIS SAAT KONEKSI MACET")
        ToolsGroupCard {
            ToolSwitchRow(
                label = "SlowDNS (SSH dan Xray)",
                caption = "Kelompok SlowDNS saja.",
                checked = state.ipRenew.autoSlowDns,
                onToggle = {
                    viewModel.setIpRenewAuto(
                        com.luwaklieuk.tunnel.core.tools
                            .IpRenewGroup.SLOW_DNS,
                        !state.ipRenew.autoSlowDns
                    )
                }
            )
            ToolRowDivider()
            ToolSwitchRow(
                label = "SSH tanpa SlowDNS",
                caption = "SSH Direct/Websocket/SSL-TLS/Payload.",
                checked = state.ipRenew.autoSsh,
                onToggle = {
                    viewModel.setIpRenewAuto(
                        com.luwaklieuk.tunnel.core.tools
                            .IpRenewGroup.SSH,
                        !state.ipRenew.autoSsh
                    )
                }
            )
            ToolRowDivider()
            ToolSwitchRow(
                label = "Xray tanpa SlowDNS",
                caption = "Mode V2Ray saja.",
                checked = state.ipRenew.autoXray,
                onToggle = {
                    viewModel.setIpRenewAuto(
                        com.luwaklieuk.tunnel.core.tools
                            .IpRenewGroup.XRAY,
                        !state.ipRenew.autoXray
                    )
                }
            )
            Text(
                tr(
                    "Jika sambung ulang gagal dan jaringan " +
                        "seluler masih macet, Luwaklieuk " +
                        "mencoba Mode Pesawat sebentar, " +
                        "maksimal sekali per 10 menit. " +
                        "Syarat: Sambung Ulang Otomatis " +
                        "aktif, Luwaklieuk dipilih sebagai " +
                        "asisten digital, dan kunci layar " +
                        "dibuka."
                ),
                color = LuwakTokens.Muted,
                fontSize = 11.sp,
                modifier = Modifier.padding(top = 6.dp)
            )
        }

        ToolsSectionTitle("GANTI IP TERJADWAL")
        ToolsGroupCard {
            var scheduleMenuOpen by remember {
                mutableStateOf(false)
            }
            ToolActionRow(
                label = "Ganti IP terjadwal",
                caption = "Ganti IP berkala supaya koneksi " +
                    "tetap lancar. Jadwal boleh bergeser " +
                    "demi baterai, dipasang ulang sesudah " +
                    "HP restart (kecuali force stop).",
                value = if (state.ipRenew.scheduled) {
                    tr(
                        "${state.ipRenew.scheduleMinutes} menit"
                    )
                } else {
                    tr("Mati")
                },
                onClick = { scheduleMenuOpen = true }
            )
            androidx.compose.material3.DropdownMenu(
                expanded = scheduleMenuOpen,
                onDismissRequest = {
                    scheduleMenuOpen = false
                }
            ) {
                IpRenewLogic.scheduleOptions.forEach { minutes ->
                    androidx.compose.material3.DropdownMenuItem(
                        text = {
                            Text(
                                tr(
                                    if (minutes == 0) {
                                        "Mati"
                                    } else {
                                        "$minutes menit"
                                    }
                                )
                            )
                        },
                        onClick = {
                            scheduleMenuOpen = false
                            viewModel.setIpRenewSchedule(minutes)
                        }
                    )
                }
            }
            if (state.ipRenew.scheduled &&
                state.ipRenew.nextAtMs > 0L
            ) {
                Text(
                    tr(
                        "Percobaan berikutnya sekitar " +
                            java.text.SimpleDateFormat(
                                "HH:mm",
                                java.util.Locale.getDefault()
                            ).format(
                                java.util.Date(
                                    state.ipRenew.nextAtMs
                                )
                            ) +
                            " (boleh bergeser demi baterai)."
                    ),
                    color = LuwakTokens.Muted,
                    fontSize = 11.sp,
                    modifier = Modifier.padding(top = 4.dp)
                )
            }
            Text(
                tr(
                    "Risiko: memilih Luwaklieuk sebagai " +
                        "asisten menggantikan asisten lama " +
                        "lo. Kunci layar harus dibuka untuk " +
                        "percobaan otomatis. Koneksi putus " +
                        "sesaat dan tunnel reconnect. IP " +
                        "baru tidak dijamin berbeda, " +
                        "tergantung operator. Mikrofon " +
                        "tidak pernah direkam."
                ),
                color = LuwakTokens.Muted,
                fontSize = 11.sp,
                modifier = Modifier.padding(top = 6.dp)
            )
            Text(
                tr(
                    if (showIpRenewDetail) "Tutup rincian"
                    else "Baca rincian"
                ),
                color = LuwakTokens.Cyan,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier
                    .clickable {
                        showIpRenewDetail = !showIpRenewDetail
                    }
                    .padding(vertical = 4.dp)
            )
            if (showIpRenewDetail) {
                Text(
                    tr(
                        "Penjelasan izin: Android tidak " +
                            "mengizinkan aplikasi biasa " +
                            "mengubah Mode Pesawat. " +
                            "Luwaklieuk mendaftar sebagai " +
                            "asisten digital (Android 7-9 " +
                            "lewat pengaturan aplikasi " +
                            "asistif, Android 10+ juga bisa " +
                            "lewat dialog peran sistem), " +
                            "lalu meminta sistem menyalakan " +
                            "Mode Pesawat sesaat lewat sesi " +
                            "asisten dan memeriksa nilai " +
                            "sistem + IP seluler sesudahnya. " +
                            "Bila HP menolak atau kunci " +
                            "layar terkunci, hasilnya " +
                            "disebut gagal jujur dan lo " +
                            "diarahkan ke pengaturan manual " +
                            "— tidak pura-pura berhasil. " +
                            "Izin mikrofon di manifest " +
                            "syarat pendaftaran asisten; " +
                            "tidak pernah diminta dan " +
                            "mikrofon tidak pernah direkam."
                    ),
                    color = LuwakTokens.Muted,
                    fontSize = 11.sp
                )
            }
        }

        // ---------------------------------------------------------- Cache ---
        ToolsSectionTitle("CACHE")
        ToolsGroupCard {
            ToolActionRow(
                label = "Bersihkan Cache",
                caption = "Cache Luwaklieuk saja, hasil KB.",
                value = if (state.cacheRunning) {
                    "berjalan…"
                } else {
                    tr("Bersihkan")
                },
                enabled = !state.cacheRunning,
                onClick = viewModel::clearCache
            )
        }

        // --------------------------------- Tile Quick Settings ---
        // Penjelasan saja (batch 5 kelompok C): tile QS
        // selama ini tidak dijelaskan di mana pun.
        ToolsSectionTitle("TILE QUICK SETTINGS")
        ToolsGroupCard {
            Text(
                tr(
                    "Luwaklieuk punya tile di panel Quick " +
                        "Settings (panel geser dari atas " +
                        "layar). Tile tidak terpasang " +
                        "otomatis — tambahkan sendiri lewat " +
                        "Edit panel Quick Settings, cari " +
                        "Luwaklieuk."
                ),
                color = LuwakTokens.White,
                fontSize = 12.sp,
                modifier = Modifier.padding(vertical = 4.dp)
            )
            Text(
                tr(
                    "Ketuk tile hanya MEMBUKA aplikasi, " +
                        "bukan CONNECT/DISCONNECT — izin " +
                        "VPN dari sistem dan pilihan " +
                        "konfig/mode ada di dalam aplikasi, " +
                        "jadi tile tidak pura-pura jadi " +
                        "tombol toggle. Warna tile (dan " +
                        "tulisannya di Android 10+) " +
                        "mengikuti status nyata: " +
                        "aktif = terhubung, tidak aktif = " +
                        "terputus."
                ),
                color = LuwakTokens.Muted,
                fontSize = 11.sp,
                modifier = Modifier.padding(bottom = 4.dp)
            )
        }
    }

    // Dialog pilih profil Load Balance dari daftar server.
    lbPickerForA?.let { forA ->
        AlertDialog(
            onDismissRequest = { lbPickerForA = null },
            title = {
                Text(
                    tr(
                        if (forA) "Pilih Profil A"
                        else "Pilih Profil B"
                    )
                )
            },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(
                        rememberScrollState()
                    )
                ) {
                    if (state.profileNames.isEmpty()) {
                        Text(
                            tr(
                                "Daftar konfig kosong — " +
                                    "impor konfig dulu."
                            )
                        )
                    }
                    state.profileNames.entries
                        .sortedBy { it.value }
                        .forEach { (id, name) ->
                            val otherId = if (forA) {
                                state.loadBalance.profileBId
                            } else {
                                state.loadBalance.profileAId
                            }
                            val currentId = if (forA) {
                                state.loadBalance.profileAId
                            } else {
                                state.loadBalance.profileBId
                            }
                            val isOther = id == otherId
                            val suffix = when {
                                isOther && forA ->
                                    " (sudah Profil B)"
                                isOther ->
                                    " (sudah Profil A)"
                                id == currentId ->
                                    " (terpilih)"
                                else -> ""
                            }
                            Text(
                                name + suffix,
                                color = if (isOther) {
                                    LuwakTokens.Muted
                                } else {
                                    LuwakTokens.White
                                },
                                fontSize = 14.sp,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable(enabled = !isOther) {
                                        viewModel
                                            .setLoadBalanceProfile(
                                                forA, id
                                            )
                                        lbPickerForA = null
                                    }
                                    .padding(vertical = 10.dp)
                            )
                        }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = { lbPickerForA = null }
                ) { Text(tr("Batal")) }
            }
        )
    }

}

/** Judul kelompok kecil di halaman Utilitas. */
@Composable
private fun ToolsSectionTitle(title: String) {
    Text(
        tr(title),
        color = LuwakTokens.Gold,
        fontSize = 11.sp,
        fontWeight = FontWeight.Bold,
        maxLines = 1,
        softWrap = false
    )
}

/** Kartu kelompok Utilitas (0.1.96): garis emas memudar
 * hanya di kartu, baris di dalam dipisah garis tipis —
 * pola yang sama dengan drawer/konfig ringkas. */
@Composable
private fun ToolsGroupCard(
    content: @Composable () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(LuwakTokens.ChipRadius))
            .background(LuwakTokens.Card)
            .goldCornerLines(LuwakTokens.ChipRadius)
            .padding(horizontal = 12.dp, vertical = 6.dp)
    ) {
        content()
    }
}

@Composable
private fun ToolRowDivider() {
    HorizontalDivider(
        color = LuwakTokens.Muted.copy(alpha = 0.18f)
    )
}

/** Nama + keterangan kegunaan satu baris abu-abu. */
@Composable
private fun ToolRowTexts(
    label: String,
    caption: String,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier) {
        Text(
            tr(label),
            color = LuwakTokens.White,
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            tr(caption),
            color = LuwakTokens.Muted,
            fontSize = 11.sp,
            // 0.2.17: caption keselamatan terbaca penuh.
            maxLines = 3,
            softWrap = true
        )
    }
}

/** Baris toggle Utilitas: switch yang sama dengan di
 * Pilih Aplikasi, nilai ON/OFF tertulis di kanan supaya
 * status terbaca sebagai teks, bukan warna saja. */
@Composable
private fun ToolSwitchRow(
    label: String,
    caption: String,
    checked: Boolean,
    onToggle: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 44.dp)
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        ToolRowTexts(
            label = label,
            caption = caption,
            modifier = Modifier.weight(1f)
        )
        Text(
            if (checked) "ON" else "OFF",
            color = if (checked) {
                LuwakTokens.Cyan
            } else {
                LuwakTokens.Muted
            },
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(end = 8.dp)
        )
        Switch(
            checked = checked,
            onCheckedChange = { onToggle() },
            colors = SwitchDefaults.colors(
                checkedThumbColor = LuwakTokens.White,
                checkedTrackColor = LuwakTokens.Cyan,
                uncheckedThumbColor = LuwakTokens.Muted,
                uncheckedTrackColor = LuwakTokens.Card,
                uncheckedBorderColor = LuwakTokens.CardBorder
            )
        )
    }
}

/** Baris aksi Utilitas: ketuk menjalankan alatnya, hasil
 * ringkas (nilai) di kanan + penanda ›. */
@Composable
private fun ToolActionRow(
    label: String,
    caption: String,
    value: String?,
    enabled: Boolean = true,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 44.dp)
            .clickable(enabled = enabled) { onClick() }
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        ToolRowTexts(
            label = label,
            caption = caption,
            modifier = Modifier.weight(1f)
        )
        if (value != null) {
            Text(
                value,
                color = if (enabled) {
                    LuwakTokens.Cyan
                } else {
                    LuwakTokens.Muted
                },
                fontSize = 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .widthIn(max = 110.dp)
                    .padding(end = 4.dp)
            )
        }
        Text(
            "›",
            color = LuwakTokens.Muted,
            fontSize = 16.sp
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
    var showPassword by remember { mutableStateOf(false) }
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
                start = 12.dp, end = 12.dp,
                top = 12.dp, bottom = 20.dp
            ),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            tr(title),
            color = LuwakTokens.Gold,
            fontSize = 16.sp,
            fontWeight = FontWeight.Bold
        )
        // Penjelasan abu-abu ringkas; teks hotspot di sini
        // tetap penuh (drawer membuka halaman ini langsung).
        Text(
            tr(description),
            color = LuwakTokens.Muted,
            fontSize = 12.sp
        )
        // Kartu hasil alat ini saja.
        Text(
            result?.let { tr(it) } ?: tr("Belum dijalankan — ketuk tombol di bawah."),
            color = LuwakTokens.White,
            fontSize = 14.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(LuwakTokens.ChipRadius))
                .background(LuwakTokens.InnerCardTintCyan)
                .goldCornerLines(LuwakTokens.ChipRadius)
                .padding(horizontal = 12.dp, vertical = 10.dp)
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
            state.hotspotPassword?.let { password ->
                SecretRow(
                    label = "Kata sandi",
                    value = password,
                    visible = showPassword,
                    onToggleVisible = {
                        showPassword = !showPassword
                    }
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
                contentColor = LuwakTokens.OnConnectGradient,
                disabledContainerColor = Color.Transparent,
                disabledContentColor = LuwakTokens.White
            ),
            modifier = Modifier
                .fillMaxWidth()
                .height(40.dp)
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
                            state.hotspotStarting ->
                            "Batalkan Hotspot Lokal"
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
                .height(40.dp)
        ) {
            Text(
                tr("Lihat Semua Utilitas"),
                maxLines = 1,
                softWrap = false
            )
        }
    }
}

/** Chip strategi Load Balance (0.2.28): terpilih gradasi
 * merah-cyan + garis emas, sama pola chip editor. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun StrategyChips(
    selected: LoadBalanceStrategy,
    onSelect: (LoadBalanceStrategy) -> Unit
) {
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier.padding(top = 6.dp)
    ) {
        LoadBalanceStrategy.entries.forEach { strategy ->
            val isSelected = strategy == selected
            Text(
                tr(strategy.label),
                color = if (isSelected) {
                    LuwakTokens.OnConnectGradient
                } else {
                    LuwakTokens.White
                },
                fontSize = 11.sp,
                softWrap = true,
                fontWeight = if (isSelected) {
                    FontWeight.Bold
                } else {
                    FontWeight.Normal
                },
                modifier = Modifier
                    .clip(
                        RoundedCornerShape(
                            LuwakTokens.ChipRadius
                        )
                    )
                    .then(
                        if (isSelected) {
                            Modifier.background(
                                LuwakTokens.ConnectGradient
                            )
                        } else {
                            Modifier.background(
                                LuwakTokens.InnerCard
                            )
                        }
                    )
                    .border(
                        1.dp,
                        if (isSelected) {
                            LuwakTokens.Gold
                        } else {
                            LuwakTokens.CardBorder
                        },
                        RoundedCornerShape(
                            LuwakTokens.ChipRadius
                        )
                    )
                    .clickable { onSelect(strategy) }
                    .padding(
                        horizontal = 10.dp, vertical = 6.dp
                    )
            )
        }
    }
}

/** Rahasia (password hotspot / kode Bagikan Tunnel):
 * tersamar •••••• dulu, ketuk Lihat untuk tampil,
 * Salin menyalin nilai aslinya (item 40). */
@Composable
private fun SecretRow(
    label: String,
    value: String,
    visible: Boolean,
    onToggleVisible: () -> Unit
) {
    val context = LocalContext.current
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 4.dp)
    ) {
        Text(
            tr(label) + ": " +
                if (visible) value else "••••••",
            color = LuwakTokens.White,
            fontSize = 12.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        Text(
            tr(if (visible) "Sembunyikan" else "Lihat"),
            color = LuwakTokens.Cyan,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier
                .clickable { onToggleVisible() }
                .padding(horizontal = 6.dp, vertical = 4.dp)
        )
        Text(
            tr("Salin"),
            color = LuwakTokens.Cyan,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier
                .clickable {
                    val clipboard = context.getSystemService(
                        Context.CLIPBOARD_SERVICE
                    ) as ClipboardManager
                    clipboard.setPrimaryClip(
                        ClipData.newPlainText(label, value)
                    )
                }
                .padding(horizontal = 6.dp, vertical = 4.dp)
        )
    }
}
