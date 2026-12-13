package com.luwaklieuk.tunnel

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.VpnService
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.List
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.viewmodel.compose.viewModel
import com.luwaklieuk.tunnel.ui.config.ConfigScreen
import com.luwaklieuk.tunnel.core.LogKind
import com.luwaklieuk.tunnel.core.LogLine
import com.luwaklieuk.tunnel.core.config.LuwakConfig
import com.luwaklieuk.tunnel.core.config.ServerListStore
import com.luwaklieuk.tunnel.core.mode.TunnelLogBus
import com.luwaklieuk.tunnel.core.notifications.NotificationStore
import com.luwaklieuk.tunnel.ui.notifications.NotificationsScreen
import com.luwaklieuk.tunnel.core.tools.PerAppVpnStore
import com.luwaklieuk.tunnel.core.v2ray.V2RayCore
import com.luwaklieuk.tunnel.service.LuwakVpnService
import com.luwaklieuk.tunnel.ui.tools.ToolsViewModel
import com.luwaklieuk.tunnel.ui.config.ConfigViewModel
import com.luwaklieuk.tunnel.ui.home.HomeScreen
import com.luwaklieuk.tunnel.ui.home.components.NebulaBackground
import com.luwaklieuk.tunnel.ui.home.components.SplashScreen
import kotlinx.coroutines.delay
import com.luwaklieuk.tunnel.ui.theme.LuwakTokens
import com.luwaklieuk.tunnel.ui.home.HomeViewModel
import com.luwaklieuk.tunnel.ui.logs.LogsScreen
import com.luwaklieuk.tunnel.ui.theme.LuwaklieukTheme
import com.luwaklieuk.tunnel.ui.tools.ToolsAction
import com.luwaklieuk.tunnel.ui.tools.ToolsScreen

enum class BottomTab(val label: String, val icon: ImageVector) {
    HOME("Home", Icons.Filled.Home),
    CONFIG("Config", Icons.Filled.Description),
    LOGS("Logs", Icons.Filled.List),
    TOOLS("Tools", Icons.Filled.Build)
}

/**
 * MainActivity — wiring SEMUA tombol.
 * - Bottom nav: pindah tab (semua tab sekarang berisi layar nyata).
 * - Header Share: teks dari HomeViewModel.shareText() dibuka lewat
 *   chooser Android (ACTION_SEND). Bell: buka layar daftar
 *   notifikasi (NotificationsScreen). Tune: pindah ke tab Tools.
 * - Edit/Import: pindah ke tab Config.
 * - Import File: file picker (GetContent) -> baca bytes ->
 *   ConfigViewModel.importFile(nama, bytes) -> pindah ke Config.
 * - Copy Log: ClipboardManager + ClipData (MainActivity), notice
 *   jumlah baris lewat HomeViewModel.onLogsCopied.
 * - Notice dari Home tampil sebagai Snackbar, lalu dibersihkan.
 */
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Notifikasi di dalam aplikasi: muat daftar tersimpan
        // (SharedPreferences) sebelum UI pertama tampil.
        NotificationStore.init(applicationContext)
        // Daftar server (multi-config): muat daftar tersimpan
        // (SharedPreferences) sebelum UI pertama tampil.
        ServerListStore.init(applicationContext)
        // V2Ray core: init SEKALI (idempotent — LuwakVpnService
        // juga memanggilnya sebagai pengaman). Kegagalan di sini
        // TIDAK menghentikan aplikasi: engine akan gagal dengan
        // jujur saat CONNECT dan menulis alasannya ke log.
        runCatching { V2RayCore.init(applicationContext) }
        setContent {
            LuwaklieukTheme {
                var tab by remember { mutableStateOf(BottomTab.HOME) }
                val homeViewModel: HomeViewModel = viewModel()
                val configViewModel: ConfigViewModel = viewModel()
                // Instance Activity yang sama dengan yang dipakai
                // ToolsScreen (viewModel() default) — jadi host/DNS
                // yang diisi di sini langsung dipakai Ping/Test DNS.
                val toolsViewModel: ToolsViewModel = viewModel()
                val homeState by homeViewModel.uiState.collectAsState()
                val configState by configViewModel.uiState.collectAsState()

                // Config impor (.lwk/.hc/.dtunnel) / manual diteruskan
                // ke HomeViewModel supaya CONNECT memakai akun asli.
                // Sekaligus ke ToolsViewModel: Ping pakai serverHost
                // config, Test DNS pakai dnsServer config (null kalau
                // belum ada config -> default 1.1.1.1 di Tools).
                LaunchedEffect(configState.activeConfig) {
                    homeViewModel.setActiveConfig(configState.activeConfig)
                    toolsViewModel.setServerHost(configState.activeConfig?.serverHost)
                    toolsViewModel.setDnsServer(configState.activeConfig?.dnsServer)
                }
                val snackbarHostState = remember { SnackbarHostState() }
                val context = LocalContext.current

                // Alat Tools yang dipilih dari drawer Home
                // (Pencari IP / Auto Ping / Share Net): dijalankan
                // sekali saat tab Tools dibuka, lalu dibersihkan.
                var toolsAction by remember { mutableStateOf<ToolsAction?>(null) }

                // Layar daftar notifikasi (dari ikon Bell): mengganti
                // konten Scaffold sampai tombol kembali ditekan.
                var showNotifications by remember { mutableStateOf(false) }

                // Share BENARAN: teks dari HomeViewModel.shareText()
                // (nama config + mode + host:port, TANPA kredensial)
                // dibuka lewat chooser Android. Kalau belum ada
                // config, shareText() sudah memberi notice.
                fun shareConfig() {
                    val text = homeViewModel.shareText() ?: return
                    val sendIntent = Intent(Intent.ACTION_SEND).apply {
                        type = "text/plain"
                        putExtra(Intent.EXTRA_TEXT, text)
                    }
                    startActivity(Intent.createChooser(sendIntent, "Bagikan config"))
                }

                // Salin log BENARAN ke clipboard sistem: semua baris
                // log sebagai teks dipisah "\n", lalu notice jumlah
                // baris lewat HomeViewModel.
                fun copyLogsToClipboard() {
                    val logs = homeState.logs
                    val text = logs.joinToString("\n") { it.displayText }
                    val clipboard =
                        context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    clipboard.setPrimaryClip(
                        ClipData.newPlainText("Luwaklieuk logs", text)
                    )
                    homeViewModel.onLogsCopied(logs.size)
                }

                val importLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.GetContent()
                ) { uri ->
                    if (uri != null) {
                        val bytes = context.contentResolver.openInputStream(uri)?.readBytes() ?: ByteArray(0)
                        val name = uri.lastPathSegment?.substringAfterLast('/') ?: "imported.hc"
                        configViewModel.importFile(name, bytes)
                        tab = BottomTab.CONFIG
                    }
                }

                // Ekspor Konfig: config aktif -> file .lwk lewat
                // dialog simpan sistem (ACTION_CREATE_DOCUMENT,
                // tanpa izin storage baru). Isi JSON disiapkan
                // HomeViewModel.exportConfig (sudah termasuk
                // peringatan kredensial); di sini hanya menulis
                // bytes ke URI pilihan user dan melaporkan hasil.
                var pendingExport by remember { mutableStateOf<Pair<String, String>?>(null) }
                val exportLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.CreateDocument("application/json")
                ) { uri ->
                    val pending = pendingExport
                    pendingExport = null
                    if (uri != null && pending != null) {
                        val written = runCatching {
                            context.contentResolver.openOutputStream(uri)?.use { out ->
                                out.write(pending.second.toByteArray(Charsets.UTF_8))
                            } ?: error("output stream kosong")
                        }.isSuccess
                        homeViewModel.onExportResult(written, pending.first)
                    }
                }
                fun exportConfig() {
                    val pending = homeViewModel.exportConfig() ?: return
                    pendingExport = pending
                    exportLauncher.launch(pending.first)
                }

                // CONNECT -> minta izin VpnService.prepare, lalu jalankan LuwakVpnService.
                var pendingConfig by remember { mutableStateOf<LuwakConfig?>(null) }
                val prepareLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.StartActivityForResult()
                ) { result ->
                    val config = pendingConfig
                    pendingConfig = null
                    if (result.resultCode == Activity.RESULT_OK && config != null) {
                        startVpnService(config)
                    } else {
                        TunnelLogBus.emit(LogLine("Connection failed: izin VPN ditolak", LogKind.PINK))
                        TunnelLogBus.setConnected(false)
                    }
                }
                LaunchedEffect(Unit) {
                    homeViewModel.connectRequest.collect { config ->
                        val prepareIntent = VpnService.prepare(context)
                        if (prepareIntent == null) {
                            startVpnService(config)
                        } else {
                            pendingConfig = config
                            prepareLauncher.launch(prepareIntent)
                        }
                    }
                }
                LaunchedEffect(Unit) {
                    homeViewModel.disconnectRequest.collect {
                        context.stopService(Intent(context, LuwakVpnService::class.java))
                        TunnelLogBus.setConnected(false)
                    }
                }

                homeState.notice?.let { notice ->
                    LaunchedEffect(notice) {
                        snackbarHostState.showSnackbar(notice)
                        homeViewModel.clearNotice()
                    }
                }

                // Splash screen (seperti HTTP Custom): tampil
                // sebentar (~0.9 detik, dipersingkat atas
                // permintaan user) saat aplikasi pertama dibuka,
                // lalu masuk ke menu Home.
                var showSplash by remember { mutableStateOf(true) }
                LaunchedEffect(Unit) {
                    delay(900)
                    showSplash = false
                }
                if (showSplash) {
                    SplashScreen()
                } else {
                NebulaBackground {
                Scaffold(
                    modifier = Modifier.fillMaxSize(),
                    containerColor = Color.Transparent,
                    snackbarHost = { SnackbarHost(snackbarHostState) },
                    bottomBar = {
                        NavigationBar(
                            containerColor = LuwakTokens.Background
                        ) {
                            BottomTab.entries.forEach { item ->
                                NavigationBarItem(
                                    selected = tab == item,
                                    onClick = { tab = item },
                                    label = { Text(item.label) },
                                    icon = { Icon(item.icon, contentDescription = item.label) },
                                    colors = NavigationBarItemDefaults.colors(
                                        selectedIconColor = LuwakTokens.Cyan,
                                        selectedTextColor = LuwakTokens.Cyan,
                                        unselectedIconColor = LuwakTokens.Muted,
                                        unselectedTextColor = LuwakTokens.Muted,
                                        indicatorColor = LuwakTokens.InnerCard
                                    )
                                )
                            }
                        }
                    }
                ) { innerPadding ->
                    val modifier = Modifier.padding(innerPadding)
                    if (showNotifications) {
                        NotificationsScreen(
                            onBackClick = { showNotifications = false },
                            modifier = modifier
                        )
                    } else when (tab) {
                        BottomTab.HOME -> HomeScreen(
                            state = homeState,
                            onToggleConnection = homeViewModel::toggleConnection,
                            onModeSelected = homeViewModel::selectMode,
                            onToggleCustomIp = homeViewModel::toggleCustomIp,
                            onToggleCustomDns = homeViewModel::toggleCustomDns,
                            onToggleLogOverlay = homeViewModel::toggleLogOverlay,
                            onImportClick = { importLauncher.launch("*/*") },
                            onExportClick = ::exportConfig,
                            onShareClick = ::shareConfig,
                            onNotificationsClick = { showNotifications = true },
                            // Tune SUDAH pindah ke tab Tools (audit
                            // sebelumnya salah soal ini — lihat
                            // baris ini: langsung set tab, bukan
                            // notice dari ViewModel).
                            onTuneClick = { tab = BottomTab.TOOLS },
                            onToggleAutoScroll = homeViewModel::toggleAutoScroll,
                            onCopyLogs = ::copyLogsToClipboard,
                            onClearLogs = homeViewModel::clearLogs,
                            onSelectV2RayProtocol = homeViewModel::selectV2RayProtocol,
                            onSelectV2RayTransport = homeViewModel::selectV2RayTransport,
                            onToggleTls = homeViewModel::toggleTls,
                            onToggleReality = homeViewModel::toggleReality,
                            onNavigateToConfig = { tab = BottomTab.CONFIG },
                            onNavigateToTools = { action ->
                                toolsAction = action
                                tab = BottomTab.TOOLS
                            },
                            onOpenTools = { tab = BottomTab.TOOLS },
                            modifier = modifier
                        )
                        BottomTab.CONFIG -> ConfigScreen(
                            onImportClick = { importLauncher.launch("*/*") },
                            modifier = modifier,
                            viewModel = configViewModel
                        )
                        BottomTab.LOGS -> LogsScreen(
                            logs = homeState.logs,
                            autoScrollEnabled = homeState.autoScrollEnabled,
                            onClearLogs = homeViewModel::clearLogs,
                            onCopyLogs = ::copyLogsToClipboard,
                            onToggleAutoScroll = homeViewModel::toggleAutoScroll,
                            modifier = modifier
                        )
                        BottomTab.TOOLS -> ToolsScreen(
                            modifier = modifier,
                            initialAction = toolsAction,
                            onActionConsumed = { toolsAction = null }
                        )
                    }
                }
                }
                }
            }
        }
    }

    private fun startVpnService(config: LuwakConfig) {
        val intent = LuwakVpnService.intent(this, config)
        // Per-app VPN: daftar aplikasi hanya diteruskan kalau
        // toggle-nya ON (status tersimpan di SharedPreferences).
        // Toggle OFF atau daftar kosong = semua aplikasi lewat VPN.
        if (PerAppVpnStore.readEnabled(this)) {
            val packages = PerAppVpnStore.readSelectedPackages(this)
            if (packages.isNotEmpty()) {
                intent.putStringArrayListExtra("allowedApps", ArrayList(packages))
            }
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            startForegroundService(intent)
        } else {
            @Suppress("DEPRECATION")
            startService(intent)
        }
    }
}
