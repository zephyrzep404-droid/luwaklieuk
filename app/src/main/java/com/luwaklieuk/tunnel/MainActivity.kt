package com.luwaklieuk.tunnel

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.net.VpnService
import android.os.Build
import android.os.Bundle
import android.provider.OpenableColumns
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.Scaffold
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.TextButton
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.viewmodel.compose.viewModel
import com.luwaklieuk.tunnel.ui.config.ConfigScreen
import com.luwaklieuk.tunnel.core.LogKind
import com.luwaklieuk.tunnel.core.LogLine
import com.luwaklieuk.tunnel.core.config.ImportIntent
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
import com.luwaklieuk.tunnel.ui.theme.LuwaklieukTheme
import com.luwaklieuk.tunnel.ui.tools.ToolsAction
import com.luwaklieuk.tunnel.ui.tools.ToolsScreen

/**
 * Layar yang bisa dibuka dari Home. Navigasi bawah
 * Home/Config/Logs/Tools DIHAPUS di 0.1.5 (permintaan user,
 * polos) — tidak ada NavController, cukup state layar ini:
 * - CONFIG: drawer (Luwak Cloud/Daftar Server/Buat-Edit
 *   Konfig) + tombol Impor Konfig (setelah file dipilih).
 * - TOOLS: drawer UTILITAS/PENGATURAN + titik tiga header.
 * - NOTIFICATIONS: titik tiga header.
 * - Log: tab LOG di Home (bukan layar terpisah lagi).
 * Back Android / tombol kembali di layar selain HOME selalu
 * kembali ke HOME.
 */
enum class Screen { HOME, CONFIG, TOOLS, NOTIFICATIONS }

/**
 * MainActivity — wiring SEMUA tombol. Tanpa navigasi bawah
 * (0.1.5): satu state [Screen], Home layar utama.
 * - Header Share: teks dari HomeViewModel.shareText() dibuka
 *   lewat chooser Android (ACTION_SEND). Titik tiga:
 *   Notifikasi (NotificationsScreen) + Tools (ToolsScreen).
 * - Drawer: Config/Daftar Server/Buat-Edit Konfig ->
 *   ConfigScreen; UTILITAS -> ToolsScreen + alat langsung
 *   jalan; Impor/Ekspor sama seperti tombol di Home.
 * - Import File: file picker (GetContent) ATAU intent buka
 *   file dari aplikasi lain (ImportIntent.uriFrom di
 *   onCreate/onNewIntent) -> jalur yang SAMA: baca bytes ->
 *   ConfigViewModel.importFile(nama, bytes) (deteksi format,
 *   simpan ke Daftar Server, jadikan aktif, notice jujur di
 *   layar Config) -> buka layar Config.
 * - Copy Log: ClipboardManager + ClipData (MainActivity),
 *   notice jumlah baris lewat HomeViewModel.onLogsCopied.
 * - Notice dari Home tampil sebagai Snackbar, lalu dibersihkan.
 * - Back Android dari Config/Tools/Notifikasi -> Home.
 */
class MainActivity : ComponentActivity() {

    /**
     * URI file config dari intent buka-file (ketuk .hc/.ehi/
     * .dark/.lwk di file manager / aplikasi chat), menunggu
     * diproses komposisi lewat jalur import yang sama dengan
     * file picker. Diisi di onCreate + onNewIntent dari
     * ImportIntent.uriFrom(intent); null = tidak ada import
     * tertunda. State di Activity (bukan remember) supaya
     * intent baru saat aplikasi sudah jalan ikut terproses.
     */
    private val pendingImportUri = mutableStateOf<Uri?>(null)

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        // File config diketuk saat aplikasi sudah terbuka:
        // antrekan untuk jalur import yang sama.
        ImportIntent.uriFrom(intent)?.let { pendingImportUri.value = it }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Aplikasi dibuka dari ketukan file config: antrekan
        // URI-nya; komposisi memprosesnya begitu ViewModel siap.
        pendingImportUri.value = ImportIntent.uriFrom(intent)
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
                var screen by remember { mutableStateOf(Screen.HOME) }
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
                // sekali saat layar Tools dibuka, lalu dibersihkan.
                var toolsAction by remember { mutableStateOf<ToolsAction?>(null) }

                // Back Android dari layar selain Home kembali ke
                // Home (bukan keluar aplikasi). Di Home sendiri
                // back berperilaku bawaan (keluar).
                BackHandler(enabled = screen != Screen.HOME) {
                    screen = Screen.HOME
                }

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

                // SATU jalur import untuk file picker DAN intent
                // buka-file: baca bytes lewat contentResolver,
                // nama file dari DISPLAY_NAME (fallback segmen
                // terakhir URI), lalu ConfigViewModel.importFile
                // yang mendeteksi format (ConfigDetector),
                // menyimpan ke Daftar Server, menjadikan aktif,
                // dan memberi notice jujur (termasuk config
                // terkunci .ehi/.dark yang tidak bisa dibaca).
                // Gagal baca bytes = ByteArray kosong diteruskan
                // supaya kegagalannya dilaporkan jujur di layar
                // Config, bukan diam-diam tidak terjadi apa-apa.
                fun importFromUri(uri: Uri) {
                    val name = runCatching {
                        context.contentResolver.query(
                            uri,
                            arrayOf(OpenableColumns.DISPLAY_NAME),
                            null, null, null
                        )?.use { cursor ->
                            if (cursor.moveToFirst()) cursor.getString(0) else null
                        }
                    }.getOrNull()?.takeIf { it.isNotBlank() }
                        ?: uri.lastPathSegment?.substringAfterLast('/')
                        ?: "imported.hc"
                    val bytes = runCatching {
                        context.contentResolver.openInputStream(uri)?.readBytes()
                    }.getOrNull() ?: ByteArray(0)
                    configViewModel.importFile(name, bytes)
                    screen = Screen.CONFIG
                }

                val importLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.GetContent()
                ) { uri ->
                    if (uri != null) importFromUri(uri)
                }

                // Import dari intent buka-file (onCreate/
                // onNewIntent mengisi pendingImportUri): proses
                // sekali lewat jalur yang sama, lalu kosongkan
                // supaya rotasi/rekomposisi tidak mengimpor ulang.
                val pendingUri by pendingImportUri
                LaunchedEffect(pendingUri) {
                    val uri = pendingUri ?: return@LaunchedEffect
                    pendingImportUri.value = null
                    importFromUri(uri)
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
                // Konfirmasi ekspor (audit 0.1.10): file .lwk
                // berisi kredensial plaintext; peringatan harus
                // berupa dialog yang tidak bisa terlewat, bukan
                // snackbar yang tertutup dialog simpan sistem.
                var showExportConfirm by remember { mutableStateOf(false) }
                fun exportConfig() { showExportConfirm = true }
                if (showExportConfirm) {
                    AlertDialog(
                        onDismissRequest = { showExportConfirm = false },
                        title = { Text("Ekspor konfig?") },
                        text = {
                            Text(
                                "File .lwk hasil ekspor berisi kredensial " +
                                    "(password/UUID/private key) apa adanya. " +
                                    "Simpan dan bagikan hanya ke orang yang " +
                                    "kamu percaya. Lanjut?"
                            )
                        },
                        confirmButton = {
                            TextButton(onClick = {
                                showExportConfirm = false
                                val pending = homeViewModel.exportConfig()
                                if (pending != null) {
                                    pendingExport = pending
                                    exportLauncher.launch(pending.first)
                                }
                            }) { Text("Lanjut ekspor") }
                        },
                        dismissButton = {
                            TextButton(onClick = { showExportConfirm = false }) {
                                Text("Batal")
                            }
                        }
                    )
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
                    snackbarHost = { SnackbarHost(snackbarHostState) }
                ) { innerPadding ->
                    val modifier = Modifier.padding(innerPadding)
                    when (screen) {
                        Screen.HOME -> HomeScreen(
                            state = homeState,
                            onToggleConnection = homeViewModel::toggleConnection,
                            onModeSelected = homeViewModel::selectMode,
                            onToggleCustomDns = homeViewModel::toggleCustomDns,
                            onToggleLogOverlay = homeViewModel::toggleLogOverlay,
                            onImportClick = { importLauncher.launch("*/*") },
                            onExportClick = ::exportConfig,
                            onShareClick = ::shareConfig,
                            onNotificationsClick = { screen = Screen.NOTIFICATIONS },
                            // Titik tiga > Tools membuka layar
                            // Tools (dulu tab Tools; navigasi
                            // bawah dihapus 0.1.5).
                            onTuneClick = { screen = Screen.TOOLS },
                            onToggleAutoScroll = homeViewModel::toggleAutoScroll,
                            onCopyLogs = ::copyLogsToClipboard,
                            onClearLogs = homeViewModel::clearLogs,
                            onSelectV2RayProtocol = homeViewModel::selectV2RayProtocol,
                            onSelectV2RayTransport = homeViewModel::selectV2RayTransport,
                            onToggleTls = homeViewModel::toggleTls,
                            onToggleReality = homeViewModel::toggleReality,
                            onNavigateToConfig = { screen = Screen.CONFIG },
                            onNavigateToTools = { action ->
                                toolsAction = action
                                screen = Screen.TOOLS
                            },
                            onOpenTools = { screen = Screen.TOOLS },
                            modifier = modifier
                        )
                        // Config + Tools dibungkus header kembali
                        // yang terlihat (tanpa navigasi bawah,
                        // user harus selalu punya jalan pulang ke
                        // Home selain tombol back Android).
                        // Notifikasi sudah punya tombol kembali
                        // sendiri di layarnya.
                        Screen.CONFIG -> Column(modifier = modifier.fillMaxSize()) {
                            ScreenHeader("Konfig", onBackClick = { screen = Screen.HOME })
                            ConfigScreen(
                                onImportClick = { importLauncher.launch("*/*") },
                                onBackToHome = { screen = Screen.HOME },
                                modifier = Modifier.weight(1f),
                                viewModel = configViewModel
                            )
                        }
                        Screen.TOOLS -> Column(modifier = modifier.fillMaxSize()) {
                            ScreenHeader("Utilitas", onBackClick = { screen = Screen.HOME })
                            ToolsScreen(
                                modifier = Modifier.weight(1f),
                                initialAction = toolsAction,
                                onActionConsumed = { toolsAction = null }
                            )
                        }
                        Screen.NOTIFICATIONS -> NotificationsScreen(
                            onBackClick = { screen = Screen.HOME },
                            modifier = modifier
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

/**
 * Header layar Config/Tools: panah kembali + judul layar
 * ("Config"/"Tools"), satu baris, seluruhnya bisa diketuk
 * untuk pulang ke Home. Judul TIDAK diulang di isi layar
 * (dulu "← Home" + judul dobel membingungkan user, 0.1.8).
 * Back Android juga kembali ke Home (BackHandler).
 */
@Composable
private fun ScreenHeader(
    title: String,
    onBackClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onBackClick)
            .padding(horizontal = 16.dp, vertical = 12.dp)
    ) {
        Icon(
            Icons.AutoMirrored.Filled.ArrowBack,
            contentDescription = "Kembali ke Home",
            tint = LuwakTokens.Cyan,
            modifier = Modifier.size(24.dp)
        )
        Text(
            title,
            fontSize = 18.sp,
            fontWeight = FontWeight.Bold,
            color = LuwakTokens.White,
            maxLines = 1,
            softWrap = false,
            modifier = Modifier.padding(start = 12.dp)
        )
    }
}
