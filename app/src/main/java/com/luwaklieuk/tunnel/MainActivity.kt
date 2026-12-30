package com.luwaklieuk.tunnel

import com.luwaklieuk.tunnel.ui.theme.LuwakIcons

import android.Manifest
import android.app.Activity
import android.content.ClipData
import android.content.ComponentName
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.net.VpnService
import android.os.Build
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Bundle
import android.view.View
import android.view.ViewGroup
import android.provider.OpenableColumns
import android.service.quicksettings.TileService
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.rememberDrawerState
import androidx.compose.material3.Scaffold
import androidx.compose.foundation.background
import androidx.compose.foundation.selection.selectable
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.lifecycle.viewmodel.compose.viewModel
import com.luwaklieuk.tunnel.core.CrashLog
import com.luwaklieuk.tunnel.core.SessionSecretFiles
import com.luwaklieuk.tunnel.core.LogCompactor
import com.luwaklieuk.tunnel.core.LogSanitizer
import com.luwaklieuk.tunnel.core.settings.AppSettingsStore
import com.luwaklieuk.tunnel.service.LuwakTileService
import com.luwaklieuk.tunnel.ui.config.ConfigEditorForm
import com.luwaklieuk.tunnel.ui.config.ConfigScreen
import com.luwaklieuk.tunnel.ui.config.ExportScreen
import com.luwaklieuk.tunnel.core.LogKind
import com.luwaklieuk.tunnel.core.TunnelMode
import com.luwaklieuk.tunnel.core.LogLine
import com.luwaklieuk.tunnel.core.config.ImportIntent
import com.luwaklieuk.tunnel.core.config.LuwakConfig
import com.luwaklieuk.tunnel.core.config.ServerListStore
import com.luwaklieuk.tunnel.core.mode.TunnelLogBus
import com.luwaklieuk.tunnel.ui.about.GuideScreen
import com.luwaklieuk.tunnel.ui.about.LicensesScreen
import com.luwaklieuk.tunnel.ui.feedback.FeedbackScreen
import com.luwaklieuk.tunnel.ui.settings.AutoPingSettingsScreen
import com.luwaklieuk.tunnel.ui.settings.SecurityConnectionScreen
import com.luwaklieuk.tunnel.ui.settings.LogSettingsScreen
import com.luwaklieuk.tunnel.ui.settings.SettingsScreen
import com.luwaklieuk.tunnel.core.tools.PerAppVpnStore
import com.luwaklieuk.tunnel.service.LuwakVpnService
import com.luwaklieuk.tunnel.ui.tools.ToolsViewModel
import com.luwaklieuk.tunnel.ui.config.ConfigViewModel
import com.luwaklieuk.tunnel.ui.config.QrBitmap
import com.luwaklieuk.tunnel.core.config.QrConfigCodec
import com.journeyapps.barcodescanner.ScanContract
import com.journeyapps.barcodescanner.ScanOptions
import com.luwaklieuk.tunnel.ui.home.HomeScreen
import com.luwaklieuk.tunnel.ui.home.components.LuwakDrawerContent
import com.luwaklieuk.tunnel.ui.home.components.NebulaBackground
import com.luwaklieuk.tunnel.ui.home.components.SplashScreen
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import com.luwaklieuk.tunnel.ui.theme.LuwakTokens
import com.luwaklieuk.tunnel.ui.home.HomeViewModel
import com.luwaklieuk.tunnel.ui.theme.AppThemeChoice
import com.luwaklieuk.tunnel.ui.theme.LuwakThemeState
import com.luwaklieuk.tunnel.ui.theme.LuwaklieukTheme
import com.luwaklieuk.tunnel.ui.tools.ToolsAction
import com.luwaklieuk.tunnel.ui.tools.ToolsScreen
import com.luwaklieuk.tunnel.ui.i18n.AppLanguage
import com.luwaklieuk.tunnel.ui.i18n.LuwakI18n
import com.luwaklieuk.tunnel.ui.i18n.tr

/**
 * Layar yang bisa dibuka dari Home. Navigasi bawah
 * Home/Config/Logs/Tools DIHAPUS di 0.1.5 (permintaan user,
 * polos) — tidak ada NavController, cukup state layar ini:
 * - CONFIG: drawer Daftar Server + tombol Impor Konfig
 *   (setelah file dipilih).
 * - CONFIG_EDITOR (0.1.12, diperluas 0.1.29): editor manual
 *   langsung — drawer Buat Konfig Baru (editor kosong) dan
 *   ketuk chip mode Home (mode sama dengan config aktif =
 *   edit config aktif; beda/belum ada config = editor config
 *   BARU mode chip, config aktif tidak diubah diam-diam).
 *   Target editor di editorKey. Batal/back kembali ke HOME
 *   (layar asal); simpan berhasil ke CONFIG (banner hasil +
 *   daftar).
 * - TOOLS: drawer UTILITAS/PENGATURAN.
 * - Log: tab LOG di Home (bukan layar terpisah lagi).
 *   Halaman Notifikasi yatim dihapus total 0.1.67.
 * Back Android / tombol kembali di layar selain HOME selalu
 * kembali ke HOME.
 */
enum class Screen {
    HOME, CONFIG, CONFIG_EDITOR, TOOLS, SETTINGS,
    LICENSES, GUIDE, AUTO_PING_SETTINGS, FEEDBACK, SECURITY, EXPORT, LOG_SETTINGS
}

/**
 * MainActivity — wiring SEMUA tombol. Tanpa navigasi bawah
 * (0.1.5): satu state [Screen], Home layar utama.
 * - Drawer: Daftar Server -> ConfigScreen; Buat Konfig
 *   Baru -> editor kosong langsung (CONFIG_EDITOR);
 * - Mode di drawer garis tiga (0.2.31): ketuk mode
 *   membuka editor mode itu (CONFIG_EDITOR + editorKey)
 *   — sama dengan config aktif = edit config aktif,
 *   beda = config baru mode itu. Terkunci saat
 *   connecting/connected/disconnecting
 *   (HomeViewModel.selectMode false).
 *   UTILITAS -> ToolsScreen + alat langsung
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
 * - Back Android dari Config/Tools -> Home;
 *   dari editor/AppPicker -> layar asalnya (BackHandler
 *   di form/picker itu sendiri, 0.1.12).
 * - Toggle drawer DNS Cloudflare + Panel Log Mini
 *   persisten (AppSettingsStore, default OFF): dibaca
 *   saat buka, ditulis tiap berubah — tanpa mengubah
 *   HomeViewModel, sinkronisasi di sini.
 * - Ekspor Log tab LOG -> file .txt (CreateDocument,
 *   pola ekspor konfig yang sama).
 * - Tile QS: status mengikuti koneksi; ketuk membuka
 *   app (LuwakTileService, bukan toggle pura-pura).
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

    /** Laporan crash pembukaan sebelumnya, menunggu
     * HomeViewModel siap lalu diarahkan ke LOG Home
     * (0.1.67; dulu ke halaman Notifikasi yang kini
     * dihapus). Diisi sekali di onCreate. */
    private var pendingCrashReport: String? = null

    /**
     * v0.3.43 startup dipersingkat: inisialisasi berat
     * (dekripsi daftar server, pembersihan file sesi,
     * baca laporan crash) jalan di thread latar selama
     * splash tampil, bukan sebelum frame pertama.
     * Gerbang splash menunggu ini selesai (batas paksa
     * 4 detik) supaya ConfigViewModel tidak membaca
     * daftar kosong sebelum init selesai.
     */
    private val heavyInitDone = mutableStateOf(false)

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        // File config diketuk saat aplikasi sudah terbuka:
        // antrekan untuk jalur import yang sama.
        ImportIntent.uriFrom(intent)?.let { pendingImportUri.value = it }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        // 0.1.39 isolasi crash startup: saved-state dari
        // versi lama (task recents sesudah install-over,
        // enum Screen Serializable 0.1.29 vs saver String
        // sekarang) TIDAK direstore — tipe yang tidak cocok
        // di rememberSaveable bisa crash sebelum splash.
        // Harga jujurnya: rotasi me-reset layar ke Home.
        super.onCreate(null)
        // 0.2.4: Force Dark Android dimatikan. Tema
        // aplikasi sudah gelap sendiri; panel MODE
        // putih transparan di HP mode gelap dibalik
        // paksa jadi gelap + teks gelap jadi putih
        // (screenshot conk v0.2.2), tidak sama mock.
        if (Build.VERSION.SDK_INT >= 29) {
            window.decorView.isForceDarkAllowed = false
        }
        LuwakI18n.language = runCatching { AppLanguage.valueOf(AppSettingsStore.readAppLanguage(this)) }.getOrDefault(AppLanguage.SYSTEM)
        // Tema 0.2.14: muat pilihan + terapkan palet sebelum
        // setContent supaya frame pertama langsung tema benar.
        LuwakThemeState.choice = runCatching { AppThemeChoice.valueOf(AppSettingsStore.readAppTheme(this)) }.getOrDefault(AppThemeChoice.DARK)
        val systemNight = (resources.configuration.uiMode and android.content.res.Configuration.UI_MODE_NIGHT_MASK) == android.content.res.Configuration.UI_MODE_NIGHT_YES
        LuwakTokens.applyTheme(LuwakThemeState.resolve(systemNight))
        // Aplikasi dibuka dari ketukan file config: antrekan
        // URI-nya; komposisi memprosesnya begitu ViewModel siap.
        pendingImportUri.value = ImportIntent.uriFrom(intent)
        // v0.3.43: inisialisasi berat ditunda ke thread
        // latar selama splash tampil, supaya frame splash
        // hidup muncul secepat mungkin dan latar statis
        // rumus sesingkat mungkin (keluhan conk latar
        // buram terasa ~1 detik). Isinya sama persis
        // dengan yang dulu jalan sebelum setContent:
        // daftar server (dekripsi AES-GCM Keystore),
        // pembersihan sisa YAML sesi berkredensial
        // (point 9 audit v0.2.44; file sesi hidup tidak
        // disentuh bila tunnel CONNECTED), dan laporan
        // crash pembukaan sebelumnya untuk LOG Home.
        // Gerbang splash di setContent menunggu
        // heavyInitDone (batas paksa 4 detik) sebelum
        // komposisi menu + ViewModel dibuat, jadi
        // ConfigViewModel tetap membaca daftar yang
        // sudah termuat, bukan daftar kosong.
        Thread {
            runCatching {
                ServerListStore.init(applicationContext)
            }
            if (TunnelLogBus.connectionState.value ==
                com.luwaklieuk.tunnel.core.mode.ConnectionState.DISCONNECTED
            ) {
                runCatching {
                    SessionSecretFiles.cleanupStale(applicationContext)
                }
            }
            val crashReport = runCatching {
                CrashLog.consume(applicationContext)?.take(4000)
            }.getOrNull()
            runOnUiThread {
                pendingCrashReport = crashReport
                heavyInitDone.value = true
            }
        }.start()
        // 0.1.39: V2RayCore.init TIDAK lagi di onCreate.
        // Init itu memuat native lib Go (libgojni) — crash
        // native di sana membunuh proses sebelum splash dan
        // melewati handler Java. LuwakVpnService sudah
        // memanggil init yang sama sebelum engine jalan,
        // jadi CONNECT tidak kehilangan apa pun.
        setContent {
            LuwaklieukTheme {
                // v0.3.43 gerbang splash versi Bodhi di
                // AWAL komposisi: frame pertama hanya
                // splash hidup (logo + ring + rumus +
                // judul membesar), komposisi menu dan
                // pembuatan ViewModel ditunda sampai
                // splash selesai. Dulu semua state,
                // launcher, dan ViewModel dibuat dulu
                // sebelum cabang splash digambar, jadi
                // latar statis rumus terasa ~1 detik.
                // Menu masuk sesudah timer 2,4 detik DAN
                // inisialisasi latar selesai; batas paksa
                // 4 detik supaya splash tidak menggantung
                // bila init macet (perilaku lama bila init
                // gagal: daftar kosong + peringatan jujur).
                var splashTimerDone by remember {
                    mutableStateOf(false)
                }
                var splashForceDone by remember {
                    mutableStateOf(false)
                }
                LaunchedEffect(Unit) {
                    delay(2400)
                    splashTimerDone = true
                }
                LaunchedEffect(Unit) {
                    delay(4000)
                    splashForceDone = true
                }
                val heavyInitReady by heavyInitDone
                if (!splashForceDone &&
                    !(splashTimerDone && heavyInitReady)
                ) {
                    SplashScreen()
                } else {
                // rememberSaveable: rotasi tidak melempar user
                // balik ke Home. Disimpan sebagai NAMA String
                // (0.1.34), bukan enum Serializable: saved
                // state dari versi lama (task recents sesudah
                // install-over) yang namanya tidak dikenal
                // versi ini jatuh aman ke HOME, bukan crash
                // saat restore.
                var screen by rememberSaveable(
                    stateSaver = Saver<Screen, String>(
                        save = { it.name },
                        restore = { name ->
                            Screen.entries.firstOrNull {
                                it.name == name
                            } ?: Screen.HOME
                        }
                    )
                ) { mutableStateOf(Screen.HOME) }
                // 0.2.33 item 5: editor internal tab
                // Konfig terbuka -> bar bawah sembunyi.
                var configEditorOpen by rememberSaveable {
                    mutableStateOf(false)
                }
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
                LaunchedEffect(Unit) {
                    pendingCrashReport?.let { report ->
                        homeViewModel.onPreviousCrash(report)
                        pendingCrashReport = null
                    }
                }
                LaunchedEffect(configState.activeConfig) {
                    homeViewModel.setActiveConfig(configState.activeConfig)
                    toolsViewModel.setServerHost(configState.activeConfig?.serverHost)
                    toolsViewModel.setDnsServer(configState.activeConfig?.dnsServer)
                }
                val snackbarHostState = remember { SnackbarHostState() }
                val context = LocalContext.current

                val scope = rememberCoroutineScope()

                // Persistensi toggle drawer (0.1.12): state
                // tampil milik HomeViewModel (default OFF),
                // AppSettingsStore hanya menyimpan. Saat
                // komposisi pertama, samakan ViewModel ke
                // nilai tersimpan (toggle hanya kalau beda;
                // notice toggle dibersihkan supaya tidak ada
                // snackbar sambutan). Sesudah itu setiap
                // perubahan toggle ditulis balik. Bendera
                // restored mencegah efek tulis menimpa nilai
                // tersimpan dengan default OFF sebelum restore.
                var togglesRestored by remember { mutableStateOf(false) }
                LaunchedEffect(Unit) {
                  runCatching {
                    if (AppSettingsStore.readCustomDnsEnabled(context) !=
                        homeState.customDnsEnabled
                    ) {
                        homeViewModel.toggleCustomDns()
                    }
                    if (AppSettingsStore.readLogPanelMiniEnabled(context) !=
                        homeState.logOverlayEnabled
                    ) {
                        homeViewModel.toggleLogOverlay()
                    }
                    homeViewModel.setLogSettings(
                        AppSettingsStore.readLogSettings(context)
                    )
                    homeViewModel.clearNotice()
                  }
                    togglesRestored = true
                }
                LaunchedEffect(
                    homeState.customDnsEnabled,
                    homeState.logOverlayEnabled,
                    togglesRestored
                ) {
                    if (togglesRestored) {
                        AppSettingsStore.saveCustomDnsEnabled(
                            context, homeState.customDnsEnabled
                        )
                        AppSettingsStore.saveLogPanelMiniEnabled(
                            context, homeState.logOverlayEnabled
                        )
                    }
                }

                // Tile QS mengikuti status koneksi nyata:
                // minta sistem memanggil onStartListening
                // tile lagi tiap status berubah (API 24+,
                // sama dengan minSdk).
                LaunchedEffect(homeState.isConnected) {
                    TileService.requestListeningState(
                        context,
                        ComponentName(context, LuwakTileService::class.java)
                    )
                }

                // Alat Tools yang dipilih dari drawer Home
                // (Pencari IP / Auto Ping / Share Net): dijalankan
                // sekali saat layar Tools dibuka, lalu dibersihkan.
                var toolsAction by remember { mutableStateOf<ToolsAction?>(null) }

                // 0.1.72: satu halaman Konfig gabungan.
                // Judulnya "Konfig"; khusus dari utilitas
                // Ping Semua Server judulnya tetap itu
                // supaya hasil ping jelas beda dari sekadar
                // membuka daftar.
                var configTitle by remember { mutableStateOf("Konfig") }
                // 0.2.74: aksi tombol konfig dari drawer.
                var pendingConfigAction by remember {
                    mutableStateOf<String?>(null)
                }
                var toolsTitle by remember { mutableStateOf("Utilitas") }

                // Target editor manual (0.1.29): "new" = drawer
                // Buat Konfig Baru (mode default editor),
                // "new:<MODE>" = config BARU mode chip Home,
                // "edit:<id>" = edit entri itu (config aktif
                // dari chip mode yang sama). rememberSaveable:
                // rotasi tidak kehilangan target editor.
                var editorKey by rememberSaveable {
                    mutableStateOf("new")
                }

                // Drawer universal 0.1.77 (permintaan conk):
                // menu geser garis tiga bisa dibuka dari
                // halaman mana pun — tombol menu di header
                // tiap halaman + geser tepi kiri layar.
                // Dulu drawer hanya milik Home, jadi dari
                // halaman lain harus pulang dulu.
                val drawerState = rememberDrawerState(
                    initialValue = DrawerValue.Closed
                )
                fun openDrawer() {
                    scope.launch { drawerState.open() }
                }
                fun drawerAction(action: () -> Unit) {
                    scope.launch { drawerState.close() }
                    action()
                }

                // Navigasi induk 0.2.32 (mock audit item
                // 5/6/15): back ke layar induk/asal, bukan
                // selalu Beranda. subParentName = layar asal
                // sub-halaman terakhir dibuka (drawer dari
                // Beranda = HOME, dari Pengaturan =
                // SETTINGS, Per-app dari Pengaturan =
                // SETTINGS). Layar tab akar induknya tetap
                // HOME; Ekspor induknya Konfig; editor
                // induknya Beranda (dibuka chip/drawer).
                var subParentName by rememberSaveable {
                    mutableStateOf(Screen.HOME.name)
                }
                // Perubahan belum disimpan di sub-halaman
                // wajib-Simpan (Auto Ping / Log) dilaporkan
                // layarnya sendiri; back/tab/drawer keluar
                // dari sana wajib dialog dulu (item 15).
                var autoPingDirty by remember {
                    mutableStateOf(false)
                }
                var logSettingsDirty by remember {
                    mutableStateOf(false)
                }
                // 0.2.36 batch 3 (audit ulang item 7/15 +
                // sisa 15/35 lama): draft editor (drawer
                // + internal Konfig), ekspor, feedback,
                // dan Per-app juga wajib dialog buang
                // saat keluar lewat back/header/tab/
                // drawer — dulu hilang diam-diam.
                var editorDirty by remember {
                    mutableStateOf(false)
                }
                var configEditorDirty by remember {
                    mutableStateOf(false)
                }
                var exportDirty by remember {
                    mutableStateOf(false)
                }
                var feedbackDirty by remember {
                    mutableStateOf(false)
                }
                var perAppDirty by remember {
                    mutableStateOf(false)
                }
                // Naik sesudah Buang: draft saveable lama
                // tidak balik saat form dibuka lagi.
                var draftResetSignal by rememberSaveable {
                    mutableStateOf(0)
                }
                var pendingEditorKey by remember {
                    mutableStateOf<String?>(null)
                }
                var pendingDiscardTarget by remember {
                    mutableStateOf<Screen?>(null)
                }
                var pendingDiscardOrigin by remember {
                    mutableStateOf(Screen.HOME)
                }
                fun parentScreen(): Screen {
                    val origin = Screen.entries.firstOrNull {
                        it.name == subParentName
                    } ?: Screen.HOME
                    val originIsTabRoot = origin == Screen.HOME ||
                        origin == Screen.CONFIG ||
                        origin == Screen.TOOLS ||
                        origin == Screen.SETTINGS
                    return when (screen) {
                        Screen.HOME -> Screen.HOME
                        Screen.CONFIG, Screen.SETTINGS,
                        Screen.CONFIG_EDITOR -> Screen.HOME
                        Screen.EXPORT -> Screen.CONFIG
                        Screen.TOOLS ->
                            if (originIsTabRoot &&
                                origin != Screen.TOOLS
                            ) {
                                origin
                            } else {
                                Screen.HOME
                            }
                        Screen.AUTO_PING_SETTINGS,
                        Screen.SECURITY,
                        Screen.LOG_SETTINGS,
                        Screen.LICENSES, Screen.GUIDE,
                        Screen.FEEDBACK ->
                            if (originIsTabRoot) {
                                origin
                            } else {
                                Screen.SETTINGS
                            }
                    }
                }
                fun isDirtySubScreen(): Boolean =
                    (screen == Screen.AUTO_PING_SETTINGS &&
                        autoPingDirty) ||
                        (screen == Screen.LOG_SETTINGS &&
                            logSettingsDirty) ||
                        (screen == Screen.CONFIG_EDITOR &&
                            editorDirty) ||
                        (screen == Screen.CONFIG &&
                            configEditorDirty) ||
                        (screen == Screen.EXPORT &&
                            exportDirty) ||
                        (screen == Screen.FEEDBACK &&
                            feedbackDirty) ||
                        (screen == Screen.TOOLS &&
                            perAppDirty)
                fun requestNavigate(
                    target: Screen,
                    origin: Screen
                ) {
                    if (target == screen) return
                    if (isDirtySubScreen()) {
                        pendingDiscardTarget = target
                        pendingDiscardOrigin = origin
                    } else {
                        subParentName = origin.name
                        screen = target
                    }
                }
                // Buka sub-halaman: asal = layar sekarang.
                fun navigateSub(target: Screen) {
                    requestNavigate(target, screen)
                }
                // Back/header kembali: ke induk, bukan
                // selalu Beranda.
                fun goBack() {
                    val parent = parentScreen()
                    requestNavigate(parent, parent)
                }
                // Ketuk tab bawah: akar baru, asal direset.
                fun navigateTab(target: Screen) {
                    requestNavigate(target, Screen.HOME)
                }
                // Tutup editor drawer: kotor = dialog
                // buang (konfirmasi menyinkronkan chip
                // mode), bersih = langsung pulang+sync.
                fun closeEditorToHome() {
                    if (editorDirty) {
                        requestNavigate(
                            Screen.HOME, Screen.HOME
                        )
                    } else {
                        homeViewModel
                            .syncSelectedModeToActive()
                        screen = Screen.HOME
                    }
                }

                // Chip mode -> editor mode itu (0.1.29; chip
                // pindah ke drawer 0.1.84, pensil Home tetap
                // jalur ini). selectMode false = terkunci
                // koneksi, editor tidak dibuka. Mode sama
                // dengan config aktif = edit config aktif;
                // beda atau belum ada config = editor config
                // BARU mode chip (simpan = entri baru, aktif
                // hanya sesuai toggle editor).
                fun openModeEditor(mode: TunnelMode) {
                    if (homeViewModel.selectMode(mode)) {
                        val activeId =
                            configState.activeConfigId
                        val newEditorKey = if (
                            configState.activeConfig?.mode ==
                                mode && activeId != null
                        ) {
                            "edit:$activeId"
                        } else {
                            "new:${mode.name}"
                        }
                        // Editor kotor + ganti mode dari
                        // drawer: draft lama wajib dialog
                        // buang dulu, tidak tertimpa diam.
                        if (screen == Screen.CONFIG_EDITOR &&
                            editorDirty &&
                            newEditorKey != editorKey
                        ) {
                            pendingEditorKey = newEditorKey
                            pendingDiscardTarget =
                                Screen.CONFIG_EDITOR
                            pendingDiscardOrigin = Screen.HOME
                            return
                        }
                        editorKey = newEditorKey
                        // Lewat requestNavigate supaya
                        // perubahan belum disimpan di
                        // sub-halaman tidak hilang diam-diam.
                        navigateSub(Screen.CONFIG_EDITOR)
                    }
                }

                // Back Android: drawer terbuka = tutup drawer
                // dulu; layar lain kembali ke induknya
                // (0.2.32 item 6, bukan selalu Beranda).
                // Di Home sendiri back berperilaku bawaan
                // (keluar). Editor/AppPicker punya
                // BackHandler anak sendiri yang jalan duluan.
                BackHandler(
                    enabled = drawerState.isOpen ||
                        screen != Screen.HOME
                ) {
                    if (drawerState.isOpen) {
                        scope.launch { drawerState.close() }
                    } else {
                        goBack()
                    }
                }

                // Dialog buang perubahan belum disimpan
                // (item 15): back/tab/drawer keluar dari
                // Auto Ping / Pengaturan Log yang kotor.
                pendingDiscardTarget?.let { target ->
                    AlertDialog(
                        onDismissRequest = {
                            pendingDiscardTarget = null
                            if (pendingEditorKey != null) {
                                pendingEditorKey = null
                                homeViewModel
                                    .syncSelectedModeToActive()
                            }
                        },
                        title = {
                            Text(tr("Buang perubahan?"))
                        },
                        text = {
                            Text(
                                tr(
                                    "Perubahan yang belum " +
                                        "disimpan akan dibuang. " +
                                        "Nilai tersimpan " +
                                        "sebelumnya tidak diubah."
                                )
                            )
                        },
                        confirmButton = {
                            TextButton(onClick = {
                                pendingDiscardTarget = null
                                if (screen ==
                                    Screen.CONFIG_EDITOR
                                ) {
                                    homeViewModel
                                        .syncSelectedModeToActive()
                                }
                                pendingEditorKey?.let {
                                    editorKey = it
                                }
                                pendingEditorKey = null
                                draftResetSignal++
                                editorDirty = false
                                configEditorDirty = false
                                exportDirty = false
                                feedbackDirty = false
                                perAppDirty = false
                                autoPingDirty = false
                                logSettingsDirty = false
                                subParentName =
                                    pendingDiscardOrigin.name
                                screen = target
                            }) {
                                Text(
                                    tr("Buang"),
                                    color = LuwakTokens.Danger
                                )
                            }
                        },
                        dismissButton = {
                            TextButton(onClick = {
                                pendingDiscardTarget = null
                                if (pendingEditorKey != null) {
                                    pendingEditorKey = null
                                    homeViewModel
                                        .syncSelectedModeToActive()
                                }
                            }) {
                                Text(tr("Tetap di sini"))
                            }
                        }
                    )
                }

                // Salin log BENARAN ke clipboard sistem: semua baris
                // log sebagai teks dipisah "\n", lalu notice jumlah
                // baris lewat HomeViewModel.
                fun copyLogsToClipboard() {
                    val logs = homeState.logs
                    // Sanitasi (0.1.83): host/SNI/IP/username
                    // disamarkan sebelum masuk clipboard.
                    val text = LogSanitizer.sanitize(
                        LogCompactor.fullDisplay(logs)
                            .joinToString("\n") { it.displayText }
                    )
                    val clipboard =
                        context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    clipboard.setPrimaryClip(
                        ClipData.newPlainText("Luwaklieuk logs", text)
                    )
                    homeViewModel.onLogsCopied(logs.size)
                }

                // Ekspor Log (0.1.12): semua baris log tab LOG
                // ke file .txt lewat dialog simpan sistem —
                // pola persis ekspor konfig di bawah
                // (CreateDocument, tanpa izin storage).
                // Isi = displayText yang sama dengan yang
                // tampil/disalin. Hasil dilaporkan snackbar
                // langsung (HomeViewModel tidak punya notice
                // generik dan file itu milik worker lain).
                var pendingLogExport by remember { mutableStateOf<String?>(null) }
                val logExportLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.CreateDocument("text/plain")
                ) { uri ->
                    val text = pendingLogExport
                    pendingLogExport = null
                    if (uri == null && text != null) {
                        // Temuan 12: batal simpan tidak
                        // diam saja.
                        scope.launch {
                            snackbarHostState
                                .currentSnackbarData?.dismiss()
                            snackbarHostState.showSnackbar(
                                tr(
                                    "Simpan log dibatalkan — " +
                                        "tidak ada file tertulis"
                                )
                            )
                        }
                    }
                    if (uri != null && text != null) {
                        val written = runCatching {
                            context.contentResolver.openOutputStream(uri, "wt")?.use { out ->
                                out.write(text.toByteArray(Charsets.UTF_8))
                            } ?: error("output stream kosong")
                        }.isSuccess
                        val lineCount = if (text.isEmpty()) 0
                            else text.count { it == '\n' } + 1
                        scope.launch {
                            snackbarHostState.currentSnackbarData?.dismiss()
                            snackbarHostState.showSnackbar(
                                tr(if (written) {
                                    "Log diekspor ($lineCount baris)"
                                } else {
                                    "Ekspor log gagal — file tidak tertulis"
                                })
                            )
                        }
                    }
                }
                fun exportLogs() {
                    val logs = homeState.logs
                    if (logs.isEmpty()) return
                    pendingLogExport = LogSanitizer.sanitize(
                        LogCompactor.fullDisplay(logs)
                            .joinToString("\n") { it.displayText }
                    )
                    val stamp = SimpleDateFormat(
                        "yyyyMMdd-HHmmss", Locale.US
                    ).format(Date())
                    logExportLauncher.launch("luwaklieuk-log-$stamp.txt")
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
                        ?: "konfig-impor"
                    // Batas ukuran impor (0.1.83): file konfig
                    // sah jauh di bawah 2 MB; lebih besar =
                    // ditolak jujur, tidak dibaca habis ke RAM.
                    val bytes = runCatching {
                        context.contentResolver.openInputStream(uri)?.use { input ->
                            val limit = 2 * 1024 * 1024
                            val buffer = ByteArray(limit + 1)
                            var total = 0
                            while (total <= limit) {
                                val read = input.read(
                                    buffer, total, buffer.size - total
                                )
                                if (read < 0) break
                                total += read
                            }
                            if (total > limit) null
                            else buffer.copyOf(total)
                        }
                    }.getOrNull()
                    if (bytes == null) {
                        configViewModel.importFile(name, ByteArray(0))
                        configTitle = "Konfig"
                        screen = Screen.CONFIG
                        return
                    }
                    configViewModel.importFile(name, bytes)
                    configTitle = "Konfig"
                    screen = Screen.CONFIG
                }

                val importLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.GetContent()
                ) { uri ->
                    if (uri != null) importFromUri(uri)
                }

                // QR konfig 0.2.23: pindai kamera / QR dari
                // gambar masuk jalur impor yang sama; buat QR
                // dari ekspor .lwk polos/terkunci yang sama,
                // simpan PNG lewat dialog simpan sistem.
                var qrBitmap by remember {
                    mutableStateOf<Bitmap?>(null)
                }
                var qrTitle by remember { mutableStateOf("") }
                var qrLocked by remember { mutableStateOf(false) }
                var qrPngName by remember {
                    mutableStateOf("luwaklieuk-qr.png")
                }
                var qrError by remember { mutableStateOf("") }
                fun showQr(pending: Pair<String, String>?, locked: Boolean) {
                    if (pending == null) return
                    val content = QrConfigCodec.encode(pending.second)
                    val bitmap = content?.let { QrBitmap.make(it) }
                    if (content == null || bitmap == null) {
                        qrError = "Isi konfig terlalu besar untuk " +
                            "satu QR — pakai ekspor file .lwk, " +
                            "atau pendekkan teks promo lalu coba lagi."
                        return
                    }
                    qrBitmap = bitmap
                    qrLocked = locked
                    qrTitle = pending.first.removeSuffix(".lwk") +
                        if (locked) " (terkunci)" else ""
                    qrPngName = pending.first
                        .removeSuffix(".lwk") + "-qr.png"
                }
                val qrPngLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.CreateDocument(
                        "image/png"
                    )
                ) { uri ->
                    val bitmap = qrBitmap
                    if (bitmap != null) {
                        // Temuan 12: hasil simpan PNG QR
                        // dulu dilaporkan "Konfig
                        // diekspor" dan batal simpan diam.
                        val message = if (uri == null) {
                            "Simpan PNG QR dibatalkan — " +
                                "tidak ada file tertulis"
                        } else {
                            val written = runCatching {
                                context.contentResolver
                                    .openOutputStream(uri, "wt")
                                    ?.use { out ->
                                        bitmap.compress(
                                            Bitmap.CompressFormat.PNG,
                                            100, out
                                        )
                                    } ?: error(
                                        "output stream kosong"
                                    )
                            }.isSuccess
                            val actualName = runCatching {
                                context.contentResolver.query(
                                    uri,
                                    arrayOf(
                                        OpenableColumns
                                            .DISPLAY_NAME
                                    ),
                                    null, null, null
                                )?.use { cursor ->
                                    if (cursor.moveToFirst()) {
                                        cursor.getString(0)
                                    } else {
                                        null
                                    }
                                }
                            }.getOrNull()
                                ?.takeIf { it.isNotBlank() }
                                ?: qrPngName
                            if (written) {
                                "PNG QR tersimpan: $actualName"
                            } else {
                                "Simpan PNG QR gagal — " +
                                    "file tidak tertulis"
                            }
                        }
                        scope.launch {
                            snackbarHostState
                                .currentSnackbarData?.dismiss()
                            snackbarHostState
                                .showSnackbar(tr(message))
                        }
                    }
                }
                // Pulihkan cadangan 0.2.24: pilih file
                // cadangan (batas 10 MB), bytes diteruskan ke
                // ConfigViewModel yang memvalidasi penanda,
                // kata sandi, dan pilihan gabung/timpa.
                val restoreLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.GetContent()
                ) { uri ->
                    if (uri != null) {
                        val name = runCatching {
                            context.contentResolver.query(
                                uri,
                                arrayOf(OpenableColumns.DISPLAY_NAME),
                                null, null, null
                            )?.use { cursor ->
                                if (cursor.moveToFirst()) {
                                    cursor.getString(0)
                                } else {
                                    null
                                }
                            }
                        }.getOrNull()?.takeIf { it.isNotBlank() }
                            ?: "cadangan.lwk"
                        val bytes = runCatching {
                            context.contentResolver
                                .openInputStream(uri)?.use { input ->
                                    val limit =
                                        com.luwaklieuk.tunnel.core.config.ConfigBackup.MAX_BACKUP_BYTES
                                    val buffer = ByteArray(limit + 1)
                                    var total = 0
                                    while (total <= limit) {
                                        val read = input.read(
                                            buffer, total,
                                            buffer.size - total
                                        )
                                        if (read < 0) break
                                        total += read
                                    }
                                    if (total > limit) null
                                    else buffer.copyOf(total)
                                }
                        }.getOrNull()
                        if (bytes == null) {
                            configViewModel.reportImportFailure(
                                "File cadangan terlalu besar " +
                                    "(maksimum 10 MB) atau tidak " +
                                    "terbaca — pulihkan ditolak."
                            )
                        } else {
                            configViewModel.restoreBackupFile(
                                name, bytes
                            )
                        }
                        configTitle = "Konfig"
                        screen = Screen.CONFIG
                    }
                }
                val scanQrLauncher = rememberLauncherForActivityResult(
                    contract = ScanContract()
                ) { result ->
                    val contents = result.contents
                    if (!contents.isNullOrBlank()) {
                        configViewModel.importQrText(contents)
                        configTitle = "Konfig"
                        screen = Screen.CONFIG
                    }
                }
                val qrImageLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.GetContent()
                ) { uri ->
                    if (uri != null) {
                        val bitmap = runCatching {
                            val bounds = BitmapFactory.Options().apply {
                                inJustDecodeBounds = true
                            }
                            context.contentResolver
                                .openInputStream(uri)?.use { input ->
                                    BitmapFactory.decodeStream(
                                        input, null, bounds
                                    )
                                }
                            var sample = 1
                            while (
                                bounds.outWidth / sample > 4096 ||
                                bounds.outHeight / sample > 4096
                            ) {
                                sample *= 2
                            }
                            val options = BitmapFactory.Options().apply {
                                inSampleSize = sample
                            }
                            context.contentResolver
                                .openInputStream(uri)?.use { input ->
                                    BitmapFactory.decodeStream(
                                        input, null, options
                                    )
                                }
                        }.getOrNull()
                        val text = bitmap?.let { QrBitmap.decode(it) }
                        if (text.isNullOrBlank()) {
                            configViewModel.reportImportFailure(
                                "Tidak ada QR terbaca di gambar " +
                                    "itu — pilih gambar QR yang " +
                                    "jelas, tidak terpotong, dan " +
                                    "tidak terlalu kecil."
                            )
                        } else {
                            configViewModel.importQrText(text)
                        }
                        configTitle = "Konfig"
                        screen = Screen.CONFIG
                    }
                }
                if (qrError.isNotBlank()) {
                    AlertDialog(
                        onDismissRequest = { qrError = "" },
                        title = { Text(tr("QR tidak dibuat")) },
                        text = { Text(qrError) },
                        confirmButton = {
                            TextButton(onClick = { qrError = "" }) {
                                Text(tr("Tutup"))
                            }
                        }
                    )
                }
                qrBitmap?.let { bitmap ->
                    AlertDialog(
                        onDismissRequest = { qrBitmap = null },
                        title = { Text(tr("QR Konfig")) },
                        text = {
                            Column(
                                horizontalAlignment =
                                    Alignment.CenterHorizontally
                            ) {
                                Image(
                                    bitmap = bitmap.asImageBitmap(),
                                    contentDescription =
                                        tr("QR konfig Luwaklieuk"),
                                    modifier = Modifier.size(260.dp)
                                )
                                Text(
                                    qrTitle,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 13.sp
                                )
                                Text(
                                    tr(
                                        "Pindai dari halaman Konfig " +
                                            "di HP lain, atau simpan " +
                                            "PNG-nya. "
                                    ) + tr(
                                        if (qrLocked) {
                                            "QR ini terkunci kata sandi. " +
                                                "Penerima harus tahu kata " +
                                                "sandinya. Jangan bagikan " +
                                                "kata sandi di tempat " +
                                                "yang sama."
                                        } else {
                                            "QR ini tanpa kata sandi dan " +
                                                "berisi kredensial utuh. " +
                                                "Siapa pun yang memindai " +
                                                "bisa memakai konfig ini."
                                        }
                                    ),
                                    fontSize = 12.sp
                                )
                            }
                        },
                        confirmButton = {
                            TextButton(onClick = {
                                qrPngLauncher.launch(qrPngName)
                            }) { Text(tr("Simpan PNG")) }
                        },
                        dismissButton = {
                            TextButton(onClick = { qrBitmap = null }) {
                                Text(tr("Tutup"))
                            }
                        }
                    )
                }

                // Import dari intent buka-file (onCreate/
                // onNewIntent mengisi pendingImportUri): proses
                // sekali lewat jalur yang sama, lalu kosongkan
                // supaya rotasi/rekomposisi tidak mengimpor ulang.
                val pendingUri by pendingImportUri
                var confirmImportUri by remember {
                    mutableStateOf<Uri?>(null)
                }
                LaunchedEffect(pendingUri) {
                    val uri = pendingUri ?: return@LaunchedEffect
                    pendingImportUri.value = null
                    // Konfirmasi impor tap-file (0.1.83): file
                    // dari aplikasi lain tidak langsung jadi
                    // konfig aktif tanpa persetujuan user.
                    confirmImportUri = uri
                }
                confirmImportUri?.let { uriToImport ->
                    // Temuan 11: dialog menyebut nama
                    // file yang diketuk, bukan generik.
                    val importFileName = remember(uriToImport) {
                        runCatching {
                            context.contentResolver.query(
                                uriToImport,
                                arrayOf(
                                    OpenableColumns.DISPLAY_NAME
                                ),
                                null, null, null
                            )?.use { cursor ->
                                if (cursor.moveToFirst()) {
                                    cursor.getString(0)
                                } else {
                                    null
                                }
                            }
                        }.getOrNull()
                            ?.takeIf { it.isNotBlank() }
                            ?: uriToImport.lastPathSegment
                                ?.substringAfterLast('/')
                            ?: "konfig-impor"
                    }
                    AlertDialog(
                        onDismissRequest = { confirmImportUri = null },
                        title = { Text(tr("Impor konfig ini?")) },
                        text = {
                            Text(
                                tr("File:") +
                                    " \"$importFileName\"\n\n" +
                                    tr(
                                        "File yang kamu ketuk akan diimpor " +
                                            "dan dijadikan konfig aktif. " +
                                            "Pastikan sumbernya kamu percaya."
                                    )
                            )
                        },
                        confirmButton = {
                            TextButton(onClick = {
                                confirmImportUri = null
                                importFromUri(uriToImport)
                            }) { Text(tr("Impor")) }
                        },
                        dismissButton = {
                            TextButton(
                                onClick = { confirmImportUri = null }
                            ) { Text(tr("Batal")) }
                        }
                    )
                }

                // Ekspor Konfig: config aktif -> file .lwk lewat
                // dialog simpan sistem (ACTION_CREATE_DOCUMENT,
                // tanpa izin storage baru). Isi JSON disiapkan
                // HomeViewModel.exportConfig (sudah termasuk
                // peringatan kredensial); di sini hanya menulis
                // bytes ke URI pilihan user dan melaporkan hasil.
                var pendingExport by remember { mutableStateOf<Pair<String, String>?>(null) }
                // Temuan 12: launcher simpan yang sama
                // dipakai ekspor konfig DAN cadangan
                // semua — jenisnya dicatat supaya hasil
                // cadangan tidak dilaporkan "Konfig
                // diekspor".
                var pendingExportIsBackup by remember {
                    mutableStateOf(false)
                }
                val exportLauncher = rememberLauncherForActivityResult(
                    // application/octet-stream supaya dialog
                    // simpan tidak menambah .json di belakang
                    // nama .lwk (0.1.74).
                    contract = ActivityResultContracts.CreateDocument(
                        "application/octet-stream"
                    )
                ) { uri ->
                    val pending = pendingExport
                    val isBackup = pendingExportIsBackup
                    pendingExport = null
                    pendingExportIsBackup = false
                    if (pending != null && uri == null) {
                        // Temuan 12: batal simpan dikabarkan
                        // dengan label yang benar.
                        if (isBackup) {
                            configViewModel.reportBackupResult(
                                written = false,
                                fileName = pending.first,
                                cancelled = true
                            )
                        } else {
                            scope.launch {
                                snackbarHostState
                                    .currentSnackbarData
                                    ?.dismiss()
                                snackbarHostState.showSnackbar(
                                    tr(
                                        "Simpan ekspor konfig " +
                                            "dibatalkan — tidak " +
                                            "ada file tertulis"
                                    )
                                )
                            }
                        }
                    }
                    if (uri != null && pending != null) {
                        val written = runCatching {
                            context.contentResolver.openOutputStream(uri, "wt")?.use { out ->
                                out.write(pending.second.toByteArray(Charsets.UTF_8))
                            } ?: error("output stream kosong")
                        }.isSuccess
                        val actualName = runCatching {
                            context.contentResolver.query(
                                uri,
                                arrayOf(OpenableColumns.DISPLAY_NAME),
                                null, null, null
                            )?.use { cursor ->
                                if (cursor.moveToFirst()) {
                                    cursor.getString(0)
                                } else {
                                    null
                                }
                            }
                        }.getOrNull()?.takeIf { it.isNotBlank() }
                            ?: pending.first
                        if (isBackup) {
                            // Cadangan: banner halaman
                            // Konfig, label cadangan —
                            // bukan "Konfig diekspor".
                            configViewModel.reportBackupResult(
                                written = written,
                                fileName = actualName
                            )
                        } else {
                            homeViewModel.onExportResult(
                                written, actualName
                            )
                        }
                    }
                }
                // Konfirmasi ekspor (audit 0.1.10): file .lwk
                // berisi kredensial plaintext; peringatan harus
                // berupa dialog yang tidak bisa terlewat, bukan
                // snackbar yang tertutup dialog simpan sistem.
                var showExportConfirm by remember { mutableStateOf(false) }
                var pendingPlainPromo by remember {
                    mutableStateOf<String?>(null)
                }
                var pendingPlainExpiry by remember {
                    mutableStateOf<Long?>(null)
                }
                var pendingPlainFileName by remember {
                    mutableStateOf<String?>(null)
                }
                var pendingPlainIsQr by remember {
                    mutableStateOf(false)
                }
                fun exportConfig() { navigateSub(Screen.EXPORT) }
                if (homeState.insecureConfirmPending) {
                    // Dialog peringatan keamanan tampil-
                    // sekali (0.2.6 mock sertifikat conk;
                    // batch 42 point 4 konfig tanpa
                    // enkripsi ikut dialog ini): keterangan
                    // jelas, centang jangan tanya lagi untuk
                    // konfig ini, Batal tidak menyimpan.
                    var dontAskAgain by remember {
                        mutableStateOf(false)
                    }
                    AlertDialog(
                        onDismissRequest = {
                            homeViewModel.dismissInsecureConfirm()
                        },
                        title = {
                            Text(
                                tr(
                                    "Peringatan keamanan " +
                                        "konfig"
                                )
                            )
                        },
                        text = {
                            Column(
                                modifier = Modifier
                                    .heightIn(max = 420.dp)
                                    .verticalScroll(
                                        rememberScrollState()
                                    )
                            ) {
                                Text(
                                    homeState.insecureReasons
                                        .joinToString("\n\n") +
                                        "\n\nTetap CONNECT?"
                                )
                                Row(
                                    verticalAlignment =
                                        Alignment.CenterVertically,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(top = 12.dp)
                                ) {
                                    Checkbox(
                                        checked = dontAskAgain,
                                        onCheckedChange = {
                                            dontAskAgain = it
                                        }
                                    )
                                    Column {
                                        Text(
                                            tr(
                                                "Jangan tanya lagi " +
                                                    "untuk konfig ini"
                                            ),
                                            fontWeight =
                                                FontWeight.Bold
                                        )
                                        Text(
                                            tr(
                                                "Dialog ini tidak " +
                                                    "muncul lagi untuk " +
                                                    "konfig yang sama. " +
                                                    "Konfig baru tetap " +
                                                    "ditanya. Pilihan " +
                                                    "ini bisa direset " +
                                                    "di Keamanan & " +
                                                    "Koneksi."
                                            ),
                                            fontSize = 12.sp
                                        )
                                    }
                                }
                            }
                        },
                        confirmButton = {
                            TextButton(onClick = {
                                homeViewModel
                                    .confirmInsecureConnect(
                                        dontAskAgain
                                    )
                            }) { Text(tr("Tetap CONNECT")) }
                        },
                        dismissButton = {
                            TextButton(onClick = {
                                homeViewModel.dismissInsecureConfirm()
                            }) { Text(tr("Batal")) }
                        }
                    )
                }
                if (showExportConfirm) {
                    AlertDialog(
                        onDismissRequest = { showExportConfirm = false },
                        title = {
                            Text(
                                if (pendingPlainIsQr) {
                                    tr("Buat QR tanpa kata sandi?")
                                } else {
                                    tr("Ekspor konfig?")
                                }
                            )
                        },
                        text = {
                            Text(
                                // Temuan 11: sebut konfig +
                                // file/QR yang akan dibuat.
                                (configState.activeConfig
                                    ?.let { cfg ->
                                        tr("Konfig:") +
                                            " \"${cfg.name}\" " +
                                            "(${cfg.mode.label})\n"
                                    } ?: "") +
                                    (pendingPlainFileName
                                        ?.let { name ->
                                            tr("File:") +
                                                " \"$name\"\n"
                                        } ?: "") +
                                    "\n" +
                                    if (pendingPlainIsQr) {
                                        tr(
                                            "QR ini tanpa kata sandi dan " +
                                                "berisi kredensial utuh. " +
                                                "Siapa pun yang memindai " +
                                                "bisa memakai konfig ini. " +
                                                "Lanjut?"
                                        )
                                    } else {
                                        tr(
                                            "Hasil ekspor tanpa kata sandi berisi kredensial " +
                                                "(kata sandi/UUID/private key/payload) apa adanya dan terbaca " +
                                                "siapa pun yang membukanya. " +
                                                "Simpan dan bagikan hanya ke orang yang " +
                                                "kamu percaya. Lanjut?"
                                        )
                                    }
                            )
                        },
                        confirmButton = {
                            TextButton(onClick = {
                                showExportConfirm = false
                                val pending = homeViewModel.exportConfig(
                                    pendingPlainPromo,
                                    pendingPlainExpiry,
                                    pendingPlainFileName
                                )
                                if (pending != null) {
                                    if (pendingPlainIsQr) {
                                        showQr(pending, locked = false)
                                    } else {
                                        pendingExport = pending
                                        pendingExportIsBackup =
                                            false
                                        exportLauncher.launch(pending.first)
                                    }
                                }
                                pendingPlainIsQr = false
                            }) {
                                Text(
                                    if (pendingPlainIsQr) {
                                        tr("Lanjut buat QR")
                                    } else {
                                        tr("Lanjut ekspor")
                                    }
                                )
                            }
                        },
                        dismissButton = {
                            TextButton(onClick = { showExportConfirm = false }) {
                                Text(tr("Batal"))
                            }
                        }
                    )
                }

                // Impor file terkunci (0.1.48): minta kata sandi.
                if (configState.pendingLockedName != null) {
                    var unlockPassword by remember { mutableStateOf("") }
                    AlertDialog(
                        onDismissRequest = {
                            configViewModel.cancelPendingImport()
                        },
                        title = { Text(tr("Konfig terkunci")) },
                        text = {
                            Column {
                                Text(
                                    tr("File:") + " \"" +
                                        configState
                                            .pendingLockedName +
                                        "\"\n\n" +
                                        tr(
                                            "File ini terkunci kata sandi. " +
                                                "Masukkan kata sandi dari " +
                                                "pembuat konfig."
                                        )
                                )
                                androidx.compose.material3.OutlinedTextField(
                                    value = unlockPassword,
                                    onValueChange = {
                                        unlockPassword = it
                                    },
                                    label = { Text(tr("Kata sandi")) },
                                    visualTransformation =
                                        androidx.compose.ui.text.input
                                            .PasswordVisualTransformation(),
                                    keyboardOptions =
                                        androidx.compose.foundation.text
                                            .KeyboardOptions(
                                                keyboardType =
                                                    androidx.compose.ui.text
                                                        .input.KeyboardType
                                                        .Password
                                            ),
                                    singleLine = true
                                )
                            }
                        },
                        confirmButton = {
                            TextButton(onClick = {
                                configViewModel
                                    .unlockPendingImport(unlockPassword)
                            }) { Text(tr("Buka")) }
                        },
                        dismissButton = {
                            TextButton(onClick = {
                                configViewModel.cancelPendingImport()
                            }) { Text(tr("Batal")) }
                        }
                    )
                }

                // Impor dedup (0.1.95, permintaan conk):
                // akun/server sama dengan entri lama —
                // tanya perbarui lama atau tambah baru,
                // tidak ada yang hilang diam-diam.
                if (configState.pendingDuplicateName != null) {
                    AlertDialog(
                        onDismissRequest = {
                            configViewModel
                                .cancelDuplicateImport()
                        },
                        title = {
                            Text(tr("Konfig sudah ada"))
                        },
                        text = {
                            Text(
                                tr("Konfig masuk:") + " \"" +
                                    configState
                                        .pendingDuplicateName +
                                    "\"\n" +
                                    tr("Sudah ada di daftar:") +
                                    " \"" +
                                    (configState
                                        .pendingDuplicateExistingName
                                        ?: configState
                                            .pendingDuplicateName) +
                                    "\"\n\n" +
                                    tr(
                                        "Akun/server kedua konfig " +
                                            "itu sama. Perbarui " +
                                            "yang lama, atau tambah " +
                                            "sebagai konfig baru?"
                                    )
                            )
                        },
                        confirmButton = {
                            TextButton(onClick = {
                                configViewModel
                                    .resolveDuplicateImport(true)
                            }) { Text(tr("Tambah Baru")) }
                        },
                        dismissButton = {
                            TextButton(onClick = {
                                configViewModel
                                    .resolveDuplicateImport(false)
                            }) { Text(tr("Perbarui Lama")) }
                        }
                    )
                }

                // CONNECT -> (Android 13+) minta izin notifikasi
                // runtime dulu, lalu izin VpnService.prepare, lalu
                // jalankan LuwakVpnService. Urutannya disengaja
                // satu-satu: dua dialog sistem bersamaan saling
                // menimpa. POST_NOTIFICATIONS sudah dideklarasikan
                // di manifest sejak lama tapi tidak pernah diminta,
                // jadi di Android 13+ notifikasi status FGS tidak
                // tampil di laci notifikasi. Ditolak pun CONNECT
                // TETAP jalan (tunnel tidak boleh bergantung pada
                // izin notifikasi) — hanya notifikasinya yang
                // tidak tampil, dan itu dicatat jujur di LOG.
                // Android <= 12 tidak punya izin ini: langsung
                // lanjut tanpa dialog apa pun.
                var pendingConfig by remember { mutableStateOf<LuwakConfig?>(null) }
                var pendingNotifConfig by remember { mutableStateOf<LuwakConfig?>(null) }
                val prepareLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.StartActivityForResult()
                ) { result ->
                    val config = pendingConfig
                    pendingConfig = null
                    if (result.resultCode == Activity.RESULT_OK && config != null) {
                        startVpnService(config)
                    } else if (config != null) {
                        TunnelLogBus.emit(LogLine("Connection failed: izin VPN ditolak", LogKind.PINK))
                        TunnelLogBus.setConnected(false)
                    } else {
                        // pendingConfig dikosongkan disconnect: user
                        // membatalkan saat dialog izin tampil — jangan
                        // start, jangan log "ditolak".
                        TunnelLogBus.setConnected(false)
                    }
                }
                // Lanjut ke izin VPN / start service. Dipakai jalur
                // langsung (izin notifikasi sudah ada / Android
                // lama) dan callback izin notifikasi (diberi
                // maupun ditolak).
                fun proceedConnect(config: LuwakConfig) {
                    val prepareIntent = VpnService.prepare(context)
                    if (prepareIntent == null) {
                        startVpnService(config)
                    } else {
                        pendingConfig = config
                        prepareLauncher.launch(prepareIntent)
                    }
                }
                val notificationPermissionLauncher =
                    rememberLauncherForActivityResult(
                        contract = ActivityResultContracts.RequestPermission()
                    ) { granted ->
                        val config = pendingNotifConfig
                        pendingNotifConfig = null
                        if (config == null) {
                            // Dibatalkan disconnect saat dialog
                            // tampil: jangan start apa pun.
                            TunnelLogBus.setConnected(false)
                        } else {
                            if (!granted) {
                                TunnelLogBus.emit(
                                    LogLine(
                                        "Izin notifikasi ditolak: tunnel tetap jalan, " +
                                            "notifikasi status tidak tampil",
                                        LogKind.NORMAL
                                    )
                                )
                            }
                            proceedConnect(config)
                        }
                    }
                LaunchedEffect(Unit) {
                    homeViewModel.connectRequest.collect { config ->
                        // Konstanta POST_NOTIFICATIONS hanya string
                        // inline; cabang API 33+ yang menjaganya
                        // tidak diminta di Android lama.
                        val needsNotificationPermission =
                            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                                ContextCompat.checkSelfPermission(
                                    context, Manifest.permission.POST_NOTIFICATIONS
                                ) != PackageManager.PERMISSION_GRANTED
                        if (needsNotificationPermission) {
                            pendingNotifConfig = config
                            notificationPermissionLauncher.launch(
                                Manifest.permission.POST_NOTIFICATIONS
                            )
                        } else {
                            proceedConnect(config)
                        }
                    }
                }
                LaunchedEffect(Unit) {
                    homeViewModel.disconnectRequest.collect {
                        pendingConfig = null
                        pendingNotifConfig = null
                        // ACTION_STOP dikirim sebagai intent, BUKAN
                        // stopService (0.1.28): bila service sudah
                        // berhenti sendiri (gagal/putus dari luar)
                        // tapi UI masih DISCONNECTING, stopService
                        // tidak memanggil onDestroy siapa pun dan
                        // konfirmasi DISCONNECTED tidak pernah
                        // datang (watchdog 10 detik di tes 0.1.23).
                        // startService membangunkan service sebentar
                        // untuk mengonfirmasi berhenti lalu stopSelf;
                        // service yang sedang jalan menerima intent
                        // yang sama. App sedang di foreground saat
                        // user mengetuk, jadi startService sah;
                        // fallback stopService bila sistem menolak.
                        val stopIntent = Intent(
                            context, LuwakVpnService::class.java
                        ).apply {
                            action = LuwakVpnService.ACTION_STOP
                        }
                        try {
                            context.startService(stopIntent)
                        } catch (_: Exception) {
                            context.stopService(
                                Intent(context, LuwakVpnService::class.java)
                            )
                        }
                        // Jangan setConnected(false) di sini: status
                        // DISCONNECTING sampai service konfirmasi
                        // DISCONNECTED (watchdog ViewModel 10 dtk
                        // tetap jadi jaring pengaman terakhir).
                    }
                }

                homeState.notice?.let { notice ->
                    // v0.3.32: di Beranda keterangan tampil
                    // di bar atas tombol CONNECT (bukan
                    // Snackbar menimpa tombol); layar lain
                    // tetap Snackbar seperti sebelumnya.
                    LaunchedEffect(notice, screen) {
                        if (screen == Screen.HOME) {
                            delay(4000)
                        } else {
                            snackbarHostState.showSnackbar(tr(notice))
                        }
                        homeViewModel.clearNotice()
                    }
                }

                // v0.3.43: gerbang splash pindah ke awal
                // komposisi setContent (sebelum ViewModel
                // dibuat) supaya frame splash hidup muncul
                // secepat mungkin. Blok menu di bawah ini
                // hanya dikomposisi sesudah splash selesai.
                run {
                NebulaBackground {
                ModalNavigationDrawer(
                    drawerState = drawerState,
                    gesturesEnabled = true,
                    drawerContent = {
                        LuwakDrawerContent(
                            selectedMode = homeState.selectedMode,
                            isConnected = homeState.isConnected,
                            // 0.2.33 item 8: helper + chip
                            // mode terkunci juga saat
                            // CONNECTING/DISCONNECTING.
                            modeLocked = homeState.isConnected ||
                                homeState.isBusy,
                            onModeSelected = { mode ->
                                drawerAction { openModeEditor(mode) }
                            },
                            onConfigAction = { action ->
                                drawerAction {
                                    configTitle = "Konfig"
                                    navigateTab(Screen.CONFIG)
                                    pendingConfigAction = action
                                }
                            }
                        )
                    }
                ) {
                Scaffold(
                    modifier = Modifier.fillMaxSize(),
                    containerColor = Color.Transparent,
                    snackbarHost = { SnackbarHost(snackbarHostState) },
                    bottomBar = {
                        // 0.2.32 item 5: bar bawah sembunyi
                        // di editor (ketuk tab tidak lagi
                        // membuang isian editor diam-diam);
                        // di sub-halaman tab induknya menyala.
                        if (screen != Screen.CONFIG_EDITOR &&
                            !(screen == Screen.CONFIG &&
                                configEditorOpen)) {
                        // 0.2.31 (A1 mock conk): bar ramping
                        // 58dp, ikon 20dp, pil aktif
                        // 46x26dp — tidak makan tempat.
                        // Batch 3 point 15: label tab
                        // 10,5sp -> 11,5sp + ellipsis.
                        Column(modifier = Modifier.fillMaxWidth().background(LuwakTokens.Card)) {
                            Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(LuwakTokens.Gold.copy(alpha = 0.35f)))
                            Row(modifier = Modifier.fillMaxWidth().height(58.dp)) {
                                val tabs = listOf(
                                    Triple(Screen.HOME, "Beranda", LuwakIcons.Home),
                                    Triple(Screen.CONFIG, "Konfig", LuwakIcons.List),
                                    Triple(Screen.TOOLS, "Utilitas", LuwakIcons.Apps),
                                    Triple(Screen.SETTINGS, "Pengaturan", LuwakIcons.Tune)
                                )
                                val selectedTab = when (screen) {
                                    Screen.HOME, Screen.CONFIG,
                                    Screen.TOOLS, Screen.SETTINGS ->
                                        screen
                                    Screen.CONFIG_EDITOR,
                                    Screen.EXPORT -> Screen.CONFIG
                                    else -> parentScreen().takeIf {
                                        it == Screen.HOME ||
                                            it == Screen.CONFIG ||
                                            it == Screen.TOOLS ||
                                            it == Screen.SETTINGS
                                    } ?: Screen.SETTINGS
                                }
                                tabs.forEach { (target, label, icon) ->
                                    val selected = selectedTab == target
                                    Column(
                                        // Batch 3 point 14: tab
                                        // selectable berperan Tab
                                        // (keadaan terpilih
                                        // diumumkan TalkBack) dan
                                        // semantics anak digabung
                                        // — dulu ikon ber-content-
                                        // Description sama dengan
                                        // label sehingga label tab
                                        // terbaca dobel. Tinggi
                                        // 58dp sudah >= 48dp.
                                        modifier = Modifier.weight(1f).height(58.dp).selectable(selected = selected, role = Role.Tab) {
                                            // Judul/aksi hanya
                                            // direset bila benar
                                            // pindah; dialog buang
                                            // yang dibatalkan tidak
                                            // mengubah judul layar
                                            // yang masih terbuka.
                                            if (!isDirtySubScreen()) {
                                                if (target == Screen.CONFIG) configTitle = "Konfig"
                                                if (target == Screen.TOOLS) { toolsAction = null; toolsTitle = "Utilitas" }
                                            }
                                            navigateTab(target)
                                        },
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.Center
                                    ) {
                                        Box(
                                            modifier = Modifier.width(46.dp).height(26.dp)
                                                .clip(RoundedCornerShape(99.dp))
                                                .background(if (selected) LuwakTokens.InnerCard else Color.Transparent),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(icon, contentDescription = null, tint = if (selected) LuwakTokens.Gold else LuwakTokens.Muted, modifier = Modifier.size(20.dp))
                                        }
                                        Text(tr(label), fontSize = 11.5.sp, color = if (selected) LuwakTokens.Gold else LuwakTokens.Muted, fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                                    }
                                }
                            }
                        }
                        }
                    }
                ) { innerPadding ->
                    val modifier = Modifier.padding(innerPadding)
                    when (screen) {
                        Screen.HOME -> HomeScreen(
                            state = homeState,
                            onToggleConnection = homeViewModel::toggleConnection,
                            onMenuClick = ::openDrawer,
                            onRefreshIp = homeViewModel::refreshIpManually,
                            onHomeVisible = homeViewModel::onHomeVisible,
                            // Pensil kartu status -> editor
                            // mode konfig aktif (jalur chip
                            // mode yang sama; chip-nya sendiri
                            // pindah ke drawer 0.1.84).
                            onModeSelected = ::openModeEditor,
                            onCopyLogs = ::copyLogsToClipboard,
                            onClearLogs = homeViewModel::clearLogs,
                            onExportLogs = ::exportLogs,
                            onSelectV2RayProtocol = homeViewModel::selectV2RayProtocol,
                            onSelectV2RayTransport = homeViewModel::selectV2RayTransport,
                            onToggleTls = homeViewModel::toggleTls,
                            onToggleReality = homeViewModel::toggleReality,
                            onHideLogPanel =
                                homeViewModel::toggleLogOverlay,
                            onToggleCustomDns =
                                homeViewModel::toggleCustomDns,
                            onToggleHomeCard =
                                homeViewModel::toggleHomeCard,
                            onHideHomeCard =
                                homeViewModel::hideHomeCard,
                            onHomeCardOrderChange =
                                homeViewModel::setHomeCardOrder,
                            onEditPromo = ::exportConfig,
                            modifier = modifier
                        )
                        // Config + Tools dibungkus header kembali
                        // yang terlihat (tanpa navigasi bawah,
                        // user harus selalu punya jalan pulang ke
                        // Home selain tombol back Android).
                        Screen.CONFIG -> Column(modifier = modifier.fillMaxSize()) {
                            ScreenHeader(configTitle, onBackClick = { goBack() }, onMenuClick = ::openDrawer)
                            ConfigScreen(
                                onImportClick = { importLauncher.launch("*/*") },
                                onExportClick = ::exportConfig,
                                onScanQrClick = {
                                    scanQrLauncher.launch(
                                        ScanOptions()
                                            .setDesiredBarcodeFormats(
                                                ScanOptions.QR_CODE
                                            )
                                            .setPrompt(
                                                "Arahkan kamera ke QR konfig"
                                            )
                                            .setBeepEnabled(false)
                                            .setOrientationLocked(false)
                                    )
                                },
                                onQrImageClick = {
                                    qrImageLauncher.launch("image/*")
                                },
                                onBackupSaveClick = { name, content ->
                                    pendingExport = name to content
                                    pendingExportIsBackup = true
                                    exportLauncher.launch(name)
                                },
                                onRestoreClick = {
                                    restoreLauncher.launch("*/*")
                                },
                                onBackToHome = { goBack() },
                                pendingAction = pendingConfigAction,
                                onPendingActionConsumed = {
                                    pendingConfigAction = null
                                },
                                onAddConfigClick = ::openDrawer,
                                onEditorOpenChanged = {
                                    configEditorOpen = it
                                },
                                onEditorDirtyChanged = {
                                    configEditorDirty = it
                                },
                                draftResetKey =
                                    draftResetSignal,
                                modifier = Modifier.weight(1f),
                                viewModel = configViewModel
                            )
                        }
                        // Editor manual langsung (0.1.12 drawer
                        // Buat Konfig Baru; 0.1.29 chip mode
                        // Home). Target dari editorKey:
                        // edit:<id> = edit entri itu (config
                        // aktif dari chip mode sama), new:<MODE>
                        // = config BARU mode chip, new = editor
                        // kosong drawer. Batal/back (BackHandler
                        // di form) -> HOME + chip dikembalikan ke
                        // mode config aktif; simpan berhasil ->
                        // CONFIG supaya banner hasil + entri di
                        // daftar langsung terlihat.
                        Screen.CONFIG_EDITOR -> Column(
                            modifier = modifier.fillMaxSize()
                        ) {
                            val editId = editorKey
                                .removePrefix("edit:")
                                .takeIf { editorKey.startsWith("edit:") }
                            val editEntry = editId?.let { id ->
                                configState.servers.firstOrNull {
                                    it.id == id
                                }
                            }
                            val newMode = editorKey
                                .removePrefix("new:")
                                .takeIf { editorKey.startsWith("new:") }
                                ?.let { name ->
                                    TunnelMode.entries.firstOrNull {
                                        it.name == name
                                    }
                                }
                            ScreenHeader(
                                when {
                                    editEntry != null ->
                                        "Edit Konfig Aktif"
                                    newMode != null ->
                                        "Buat Konfig ${newMode.label}"
                                    else -> "Buat Konfig Baru"
                                },
                                onBackClick = {
                                    closeEditorToHome()
                                },
                                onMenuClick = ::openDrawer
                            )
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxWidth()
                                    .padding(16.dp)
                                    .verticalScroll(rememberScrollState())
                            ) {
                                when {
                                    editId != null &&
                                        editEntry == null -> Text(
                                        "Konfig yang mau diedit sudah " +
                                            "tidak ada di daftar " +
                                            "server. Kembali ke Beranda, " +
                                            "lalu pilih konfig lain " +
                                            "di Daftar Server.",
                                        color = LuwakTokens.Danger,
                                        fontSize = 14.sp
                                    )
                                    editEntry != null ->
                                        ConfigEditorForm(
                                            initial = editEntry.config,
                                            initiallyActive =
                                                editEntry.id ==
                                                    configState
                                                        .activeConfigId,
                                            editorNote =
                                                "Mengedit konfig aktif " +
                                                    "(${editEntry.config.mode.label}) " +
                                                    "— simpan memperbarui " +
                                                    "entri ini.",
                                            onCancel = {
                                                closeEditorToHome()
                                            },
                                            onDirtyChanged = {
                                                editorDirty = it
                                            },
                                            draftResetKey =
                                                draftResetSignal,
                                            onSave = { config, makeActive ->
                                                val saved = configViewModel
                                                    .updateConfig(
                                                        editEntry.id,
                                                        config,
                                                        makeActive
                                                    )
                                                if (saved) {
                                                    configTitle = "Konfig"
                                                    screen = Screen.CONFIG
                                                }
                                                saved
                                            }
                                        )
                                    else -> ConfigEditorForm(
                                        initial = null,
                                        initiallyActive = false,
                                        initialMode = newMode,
                                        editorNote = if (newMode != null) {
                                            val active = configState
                                                .activeConfig
                                            if (active != null) {
                                                "Konfig BARU mode " +
                                                    "${newMode.label}. " +
                                                    "Konfig aktif " +
                                                    "(${active.mode.label}) " +
                                                    "tidak diubah — " +
                                                    "simpan = entri baru, " +
                                                    "jadi aktif hanya " +
                                                    "bila toggle 'Jadikan " +
                                                    "konfig aktif' di " +
                                                    "bawah ON."
                                            } else {
                                                "Konfig BARU mode " +
                                                    "${newMode.label} — " +
                                                    "belum ada konfig " +
                                                    "aktif; konfig ini " +
                                                    "jadi aktif bila " +
                                                    "toggle 'Jadikan " +
                                                    "konfig aktif' ON."
                                            }
                                        } else {
                                            null
                                        },
                                        onCancel = {
                                            closeEditorToHome()
                                        },
                                        onDirtyChanged = {
                                            editorDirty = it
                                        },
                                        draftResetKey =
                                            draftResetSignal,
                                        onSave = { config, makeActive ->
                                            val saved = configViewModel
                                                .addManualConfig(
                                                    config, makeActive
                                                )
                                            if (saved) {
                                                // Disimpan tanpa
                                                // dijadikan aktif:
                                                // chip kembali ke
                                                // mode config aktif
                                                // supaya CONNECT
                                                // tidak terblokir.
                                                if (!makeActive) {
                                                    homeViewModel
                                                        .syncSelectedModeToActive()
                                                }
                                                configTitle = "Konfig"
                                                screen = Screen.CONFIG
                                            }
                                            saved
                                        }
                                    )
                                }
                            }
                        }
                        Screen.TOOLS -> Column(modifier = modifier.fillMaxSize()) {
                            ScreenHeader(toolsTitle, onBackClick = { goBack() }, onMenuClick = ::openDrawer)
                            ToolsScreen(
                                modifier = Modifier.weight(1f),
                                initialAction = toolsAction,
                                onActionConsumed = { toolsAction = null },
                                onShowAllUtilities = {
                                    toolsTitle = "Utilitas"
                                },
                                // Per-app dari Pengaturan:
                                // tutup/simpan pulang ke
                                // Pengaturan, judul benar.
                                // Bypass dialog: tutup hanya
                                // sesudah Simpan/dialog buang
                                // di pemilih sendiri.
                                onPerAppClosed = {
                                    perAppDirty = false
                                    toolsTitle = "Utilitas"
                                    screen = parentScreen()
                                },
                                onPerAppDirtyChanged = {
                                    perAppDirty = it
                                }
                            )
                        }
                        // Pengaturan berkelompok 0.2.32
                        // (item 4): KONEKSI/TAMPILAN/LOG &
                        // NOTIFIKASI/TENTANG di SettingsScreen;
                        // sub-halaman lewat callback yang sama
                        // dengan drawer, asal tercatat supaya
                        // back pulang ke Pengaturan (item 6).
                        Screen.SETTINGS -> Column(modifier = modifier.fillMaxSize()) {
                            ScreenHeader("Pengaturan", onBackClick = { goBack() }, onMenuClick = ::openDrawer)
                            SettingsScreen(
                                customDnsEnabled = homeState.customDnsEnabled,
                                onToggleCustomDns = homeViewModel::toggleCustomDns,
                                logOverlayEnabled = homeState.logOverlayEnabled,
                                onToggleLogOverlay = homeViewModel::toggleLogOverlay,
                                homeCardsHidden = homeState.homeCardsHidden,
                                onToggleHomeCard = homeViewModel::toggleHomeCard,
                                onAutoPingSettingsClick = { navigateSub(Screen.AUTO_PING_SETTINGS) },
                                onSecurityClick = { navigateSub(Screen.SECURITY) },
                                onLogSettingsClick = { navigateSub(Screen.LOG_SETTINGS) },
                                // Per-app satu pintu utama dari
                                // Pengaturan (item 35); back dari
                                // Utilitas pulang ke Pengaturan.
                                onPerAppVpnClick = { toolsAction = ToolsAction.PER_APP_VPN; toolsTitle = "Per-app VPN"; navigateSub(Screen.TOOLS) },
                                onLicensesClick = { navigateSub(Screen.LICENSES) },
                                onGuideClick = { navigateSub(Screen.GUIDE) },
                                onFeedbackClick = { navigateSub(Screen.FEEDBACK) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                        // Pengaturan Auto Ping (0.1.31) dari
                        // drawer PENGATURAN.
                        Screen.AUTO_PING_SETTINGS -> Column(
                            modifier = modifier.fillMaxSize()
                        ) {
                            ScreenHeader(
                                "Auto Ping",
                                onBackClick = { goBack() },
                                onMenuClick = ::openDrawer
                            )
                            AutoPingSettingsScreen(
                                onSaved = {},
                                modifier = Modifier.weight(1f),
                                onDirtyChanged = {
                                    autoPingDirty = it
                                }
                            )
                        }
                        // Keamanan & Koneksi 0.1.47 dari drawer
                        // PENGATURAN (kill switch, sambung ulang,
                        // keep-alive, enkripsi, riwayat).
                        // Ekspor Konfig 0.1.48: promo HTML,
                        // masa berlaku WIB, Tampil/Private,
                        // terkunci kata sandi / polos.
                        Screen.EXPORT -> Column(
                            modifier = modifier.fillMaxSize()
                        ) {
                            ScreenHeader(
                                "Ekspor Konfig",
                                // 0.1.72: Ekspor dibuka dari
                                // halaman Konfig, kembali ke
                                // sana (bukan Home).
                                onBackClick = {
                                    configTitle = "Konfig"
                                    goBack()
                                },
                                onMenuClick = ::openDrawer
                            )
                            ExportScreen(
                                config = configState.activeConfig,
                                onExportLocked = { pw, promo, expiry, visible, fileName ->
                                    homeViewModel.exportLockedConfig(
                                        pw, promo, expiry, visible,
                                        fileName
                                    ) { pending ->
                                        if (pending != null) {
                                            pendingExport = pending
                                            pendingExportIsBackup = false
                                            exportLauncher.launch(
                                                pending.first
                                            )
                                        }
                                    }
                                },
                                onExportPlain = { promo, expiry, fileName ->
                                    pendingPlainPromo = promo
                                    pendingPlainExpiry = expiry
                                    pendingPlainFileName = fileName
                                    pendingPlainIsQr = false
                                    showExportConfirm = true
                                },
                                onQrPlain = { promo, expiry, fileName ->
                                    pendingPlainPromo = promo
                                    pendingPlainExpiry = expiry
                                    pendingPlainFileName = fileName
                                    pendingPlainIsQr = true
                                    showExportConfirm = true
                                },
                                onQrLocked = { pw, promo, expiry, visible, fileName ->
                                    homeViewModel.exportLockedConfig(
                                        pw, promo, expiry, visible,
                                        fileName
                                    ) { pending ->
                                        showQr(pending, locked = true)
                                    }
                                },
                                modifier = Modifier.weight(1f),
                                onDirtyChanged = {
                                    exportDirty = it
                                }
                            )
                        }
                        // Pengaturan Log 0.1.50 dari drawer
                        // PENGATURAN.
                        Screen.LOG_SETTINGS -> Column(
                            modifier = modifier.fillMaxSize()
                        ) {
                            ScreenHeader(
                                "Pengaturan Log",
                                onBackClick = { goBack() },
                                onMenuClick = ::openDrawer
                            )
                            LogSettingsScreen(
                                onSaved = { saved ->
                                    homeViewModel.setLogSettings(saved)
                                },
                                modifier = Modifier.weight(1f),
                                onDirtyChanged = {
                                    logSettingsDirty = it
                                }
                            )
                        }
                        Screen.SECURITY -> Column(
                            modifier = modifier.fillMaxSize()
                        ) {
                            ScreenHeader(
                                "Keamanan & Koneksi",
                                onBackClick = { goBack() },
                                onMenuClick = ::openDrawer
                            )
                            SecurityConnectionScreen(
                                modifier = Modifier.weight(1f)
                            )
                        }
                        // Lisensi & Tentang dari drawer TENTANG
                        // (atribusi OpenVPN3 MPL-2.0 dll).
                        Screen.LICENSES -> LicensesScreen(
                            onBackClick = { goBack() },
                            onMenuClick = ::openDrawer,
                            modifier = modifier
                        )
                        Screen.GUIDE -> GuideScreen(
                            onBackClick = { goBack() },
                            onMenuClick = ::openDrawer,
                            modifier = modifier
                        )
                        // Kritik & Saran (0.1.33) dari drawer
                        // TENTANG: form email ke pengembang.
                        // Nilai sensitif config aktif diteruskan
                        // HANYA untuk menyaring log yang user
                        // setujui disertakan (checkbox default
                        // OFF di form) — nilai itu sendiri tidak
                        // pernah masuk teks kiriman.
                        Screen.FEEDBACK -> FeedbackScreen(
                            activeModeLabel =
                                homeState.selectedMode.label,
                            recentLogLines = homeState.logs.map {
                                it.displayText
                            },
                            sensitiveValues =
                                configState.activeConfig?.let { cfg ->
                                    // Batch 5 (temuan 14):
                                    // dilengkapi proxy +
                                    // kredensialnya, payload,
                                    // shortId, pin, JSON/
                                    // profil mentah, resolver,
                                    // dan
                                    // kredensial SOCKS lokal.
                                    // Nilai ini HANYA untuk
                                    // menyaring, tidak pernah
                                    // masuk teks kiriman.
                                    listOf(
                                        cfg.sshUsername,
                                        cfg.sshPassword,
                                        cfg.payload,
                                        cfg.serverHost,
                                        cfg.proxyHost,
                                        cfg.proxyUsername,
                                        cfg.proxyPassword,
                                        cfg.sni,
                                        cfg.customIp,
                                        cfg.localSocksUser,
                                        cfg.localSocksPass,
                                        cfg.v2rayUuid,
                                        cfg.v2rayPassword,
                                        cfg.v2rayHost,
                                        cfg.v2rayPath,
                                        cfg.v2rayServiceName,
                                        cfg.v2rayRealityPublicKey,
                                        cfg.v2rayRealityShortId,
                                        cfg.v2rayWireguardPrivateKey,
                                        cfg.v2rayWireguardPublicKey,
                                        cfg.v2rayWireguardPresharedKey,
                                        cfg.dnsttServerName,
                                        cfg.dnsttPublicKey,
                                        cfg.dnsttUdpDnsHost,
                                        cfg.slowDnsResolver,
                                        cfg.hysteriaAuth,
                                        cfg.hysteriaObfsPassword,
                                        cfg.hysteriaPinSha256,
                                        cfg.rawV2rayJson,
                                        cfg.rawOvpnConfig,
                                        cfg.ssPlugin,
                                        cfg.udpGwHost,
                                        cfg.wireguardAddress
                                    )
                                } ?: emptyList(),
                            onBackClick = { goBack() },
                            onMenuClick = ::openDrawer,
                            modifier = modifier,
                            onDirtyChanged = {
                                feedbackDirty = it
                            },
                            draftResetKey = draftResetSignal
                        )
                    }
                }
                }
                }
                }
                }
            }
        }
        // 0.2.7: penolakan Force Dark per-view sesudah
        // setContent. Atribut tema terbukti ada di APK
        // v0.2.5/v0.2.6 dan decorView sudah ditolak,
        // tapi panel putih di HP conk tetap dibalik
        // gelap; dugaan tersisa OEM hanya menghormati
        // penolakan pada view Compose-nya sendiri.
        if (Build.VERSION.SDK_INT >= 29) {
            disableForceDarkRecursive(window.decorView)
        }
    }

    private fun disableForceDarkRecursive(view: View) {
        if (Build.VERSION.SDK_INT >= 29) {
            view.isForceDarkAllowed = false
        }
        if (view is ViewGroup) {
            for (i in 0 until view.childCount) {
                disableForceDarkRecursive(view.getChildAt(i))
            }
        }
    }

    private fun startVpnService(config: LuwakConfig) {
        val intent = LuwakVpnService.intent(this, config)
        // Per-app VPN 3 mode: snapshot mode + daftar
        // diteruskan ke service; berlaku sesi CONNECT ini.
        val split = PerAppVpnStore.readSelection(this)
        intent.putExtra("splitMode", split.mode.name)
        intent.putStringArrayListExtra(
            "splitApps", ArrayList(split.packages)
        )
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
    modifier: Modifier = Modifier,
    onMenuClick: () -> Unit = {}
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 4.dp)
    ) {
        // Menu geser universal 0.1.77: garis tiga di
        // semua halaman, di samping panah kembali.
        IconButton(onClick = onMenuClick) {
            Icon(
                LuwakIcons.Menu,
                contentDescription = tr("Buka menu"),
                tint = LuwakTokens.Cyan,
                modifier = Modifier.size(24.dp)
            )
        }
        IconButton(onClick = onBackClick) {
            Icon(
                LuwakIcons.ArrowBack,
                contentDescription = tr("Kembali ke Beranda"),
                tint = LuwakTokens.Cyan,
                modifier = Modifier.size(24.dp)
            )
        }
        Text(
            tr(title),
            fontSize = LuwakTokens.TitleSize,
            fontWeight = FontWeight.Bold,
            // Judul halaman emas (0.1.79).
            color = LuwakTokens.Gold,
            maxLines = 1,
            softWrap = false,
            // Batch 3 point 15: judul panjang
            // terpotong ellipsis rapi, bukan
            // meluber keluar header.
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .weight(1f)
                .padding(start = 4.dp)
        )
    }
}
