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
        verticalArrangement = Arrangement.spacedBy(6.dp)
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
                caption = "ICMP host aktif / 1.1.1.1",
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
                caption = "IP + provider kini",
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
                caption = "DNS nyata: OK/gagal + ms",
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
            ToolRowDivider()
            // 0.2.68: Tes DNS Aman (DoH) Google +
            // Cloudflare via tunnel, persis mock.
            ToolActionRow(
                label = "Tes DNS Aman (DoH)",
                caption = "Google · Cloudflare via tunnel",
                value = when {
                    state.dohRunning -> "berjalan…"
                    state.lastDoh == "—" -> null
                    else -> state.lastDoh
                },
                enabled = !state.dohRunning,
                onClick = viewModel::testDoh
            )
            ToolRowDivider()
            // 0.2.68: hitungan channel ditolak sesi ini,
            // tanpa host/IP tujuan. Baris info, bukan
            // tombol — ketuk menjalankan Diagnostik.
            val channelRejected by
                com.luwaklieuk.tunnel.core.mode
                    .TunnelLogBus.channelRejectedCount
                    .collectAsState()
            ToolActionRow(
                label = "Channel ditolak sesi ini",
                caption = "Sejak CONNECTED",
                value = "${channelRejected}×",
                enabled = !state.diagnosticsRunning,
                onClick = viewModel::runDiagnostics
            )
            ToolRowDivider()
            // 0.2.71: counter QUIC ditolak cepat sesi
            // ini (mock Chrome reset), tanpa alamat
            // tujuan. Angka dibuang diam-diam tetap ada
            // di Diagnostik. Ketuk = Diagnostik.
            val quicRejected by
                com.luwaklieuk.tunnel.core.mode
                    .TunnelLogBus.quicRejectedCount
                    .collectAsState()
            ToolActionRow(
                label = "UDP 443 / QUIC ditolak cepat sesi ini",
                caption = "Server tanpa UDPGW: " +
                    "Chrome jatuh ke TCP",
                value = "${quicRejected}×",
                enabled = !state.diagnosticsRunning,
                onClick = viewModel::runDiagnostics
            )
            ToolRowDivider()
            // 0.2.71: TCP IPv6 ditolak cepat (AAAA dari
            // DNS aman Chrome), terpisah channel ditolak.
            val tcpIpv6Rejected by
                com.luwaklieuk.tunnel.core.mode
                    .TunnelLogBus.tcpIpv6RejectedCount
                    .collectAsState()
            ToolActionRow(
                label = "TCP IPv6 ditolak cepat sesi ini",
                caption = "Jalur SSH memakai IPv4",
                value = "${tcpIpv6Rejected}×",
                enabled = !state.diagnosticsRunning,
                onClick = viewModel::runDiagnostics
            )
            ToolRowDivider()
            // 0.2.70: Tes HTTPS via tunnel per host.
            ToolActionRow(
                label = "Tes HTTPS via tunnel",
                caption = "TCP 443 beberapa host, " +
                    "OK/reset + ms",
                value = when {
                    state.httpsRunning -> "berjalan…"
                    state.lastHttps == "—" -> null
                    else -> state.lastHttps
                },
                enabled = !state.httpsRunning,
                onClick = viewModel::testHttps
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
"Butuh Android 8+"
                } else if (state.hotspotStarting) {
"Sedang dinyalakan… ketuk = batal"
                } else {
"Internet & tunnel TIDAK dibagikan\n" +
                        "Butuh izin Wi-Fi/lokasi"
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
caption = "Satu profil sekali jalan",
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
                caption = "",
                value = state.loadBalance.profileAId
                    ?.let { state.profileNames[it] }
                    ?: "belum dipilih",
                onClick = { lbPickerForA = true }
            )
            ToolRowDivider()
            ToolActionRow(
                label = "Profil B",
                caption = "",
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
                    when (state.loadBalance.strategy) {
                        LoadBalanceStrategy.FAILOVER ->
                            "Failover: A dulu, gagal → B sekali."
                        LoadBalanceStrategy.FASTEST ->
                            "Tercepat: ping terkecil dulu, " +
                                "gagal → profil lain."
                        LoadBalanceStrategy.ALTERNATE ->
                            "Bergantian: giliran A/B, " +
                                "gagal → profil lain."
                    }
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
caption = "SOCKS5 berkode akses",
                checked = state.shareEnabled,
                onToggle = viewModel::toggleShareTunnel
            )
            Text(
                tr(
"Butuh CONNECTED, bukan OpenVPN. " +
                        "Kode = pakai tunnel + kuotamu. " +
                        "Matikan sesudah pakai."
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
caption = "Jaringan · tunnel · DNS · izin",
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
"Dicek " +
                            java.text.SimpleDateFormat(
                                "HH:mm:ss",
                                java.util.Locale
                                    .getDefault()
                            ).format(
                                java.util.Date(checkedAt)
                            ) +
                            " — bisa basi"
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

        // ------- Ganti IP (0.2.66, padat 0.2.67) ---
        ToolsSectionTitle("GANTI IP")
        ToolsGroupCard {
            val airplaneNow =
                state.ipRenewStatus ==
                    "Mode Pesawat sedang menyala."
            val assistantActive =
                state.ipRenewAssistant.contains("aktif sebagai")
            ToolActionRow(
                label = "IP seluler",
                caption = if (assistantActive) {
                    "Asisten aktif"
                } else {
                    "Asisten belum aktif"
                },
                value = (state.ipRenewCellularIp
                    ?: tr("tidak terdeteksi")) +
                    " · " + tr(state.ipRenewStatus),
                enabled = false,
                showChevron = false,
                onClick = {}
            )
            ToolRowDivider()
            ToolActionRow(
                label = if (airplaneNow &&
                    !state.ipRenewRunning
                ) {
                    "Matikan Mode Pesawat sekarang"
                } else {
                    "Ganti IP sekarang"
                },
                caption = if (airplaneNow &&
                    !state.ipRenewRunning
                ) {
                    "Mode Pesawat sedang menyala"
                } else {
                    "Mode Pesawat sesaat via asisten"
                },
                value = if (state.ipRenewRunning) {
                    "berjalan…"
                } else {
                    "Jalankan"
                },
                enabled = !state.ipRenewRunning,
                onClick = viewModel::renewIpNow
            )
            state.ipRenewProgress?.let { progress ->
                Text(
                    tr(progress),
                    color = LuwakTokens.Cyan,
                    fontSize = 12.sp,
                    modifier = Modifier.padding(top = 4.dp)
                )
            }
            if (state.ipRenewRunning &&
                state.ipRenewCanCancel
            ) {
                Text(
                    tr("Batalkan"),
                    color = LuwakTokens.Pink,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier
                        .clickable {
                            viewModel.cancelIpRenew()
                        }
                        .padding(vertical = 4.dp)
                )
            }
            ToolRowDivider()
            ToolActionRow(
                label = "Atur asisten digital",
                caption = "Menggantikan asisten lama",
                value = if (assistantActive) {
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
                label = "Pengaturan Mode Pesawat",
                caption = "Jalur manual",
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
            ToolsSubTitle("OTOMATIS SAAT MACET")
            ToolSwitchRow(
                label = "SlowDNS",
                caption = "SSH + Xray via SlowDNS",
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
                caption = "Direct/WS/TLS/Payload",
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
                caption = "V2Ray saja",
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
                    "Syarat: sambung ulang otomatis + " +
                        "asisten + layar terbuka. " +
                        "Maks 1×/10 mnt."
                ),
                color = LuwakTokens.Muted,
                fontSize = 11.sp,
                modifier = Modifier.padding(top = 4.dp)
            )
            ToolsSubTitle("TERJADWAL")
            var scheduleMenuOpen by remember {
                mutableStateOf(false)
            }
            ToolActionRow(
                label = "Ganti IP terjadwal",
                caption = "Berkala, boleh bergeser (baterai)",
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
                        "Berikutnya ±" +
                            java.text.SimpleDateFormat(
                                "HH:mm",
                                java.util.Locale.getDefault()
                            ).format(
                                java.util.Date(
                                    state.ipRenew.nextAtMs
                                )
                            )
                    ),
                    color = LuwakTokens.Muted,
                    fontSize = 11.sp,
                    modifier = Modifier.padding(top = 4.dp)
                )
            }
            Text(
                tr(
                    "Koneksi putus sesaat · IP tak " +
                        "dijamin beda · mikrofon tak " +
                        "direkam."
                ),
                color = LuwakTokens.Muted,
                fontSize = 11.sp,
                modifier = Modifier.padding(top = 4.dp)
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
                caption = "Cache Luwaklieuk saja",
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
            ToolRowTexts(
                label = "Tile Quick Settings",
                caption = "Ketuk = buka app, bukan CONNECT\n" +
                    "Tambah manual via Edit panel QS",
                modifier = Modifier.padding(vertical = 4.dp)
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

/** Subjudul kecil di dalam kartu Utilitas (0.2.67). */
@Composable
private fun ToolsSubTitle(title: String) {
    Text(
        tr(title),
        color = LuwakTokens.Gold,
        fontSize = 10.sp,
        fontWeight = FontWeight.Bold,
        maxLines = 1,
        modifier = Modifier.padding(top = 8.dp, bottom = 2.dp)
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
            .padding(horizontal = 12.dp, vertical = 4.dp)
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
        if (caption.isNotEmpty()) Text(
            tr(caption),
            color = LuwakTokens.Muted,
            fontSize = 11.sp,
            // 0.2.67: keterangan padat maks 2 baris.
            maxLines = 2,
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
            .heightIn(min = 40.dp)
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
    showChevron: Boolean = true,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 40.dp)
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
                    .widthIn(max = 150.dp)
                    .padding(end = 4.dp)
            )
        }
        if (showChevron) Text(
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
