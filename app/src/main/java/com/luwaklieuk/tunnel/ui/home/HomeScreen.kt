package com.luwaklieuk.tunnel.ui.home

import androidx.compose.foundation.Image
import androidx.compose.ui.res.painterResource
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.luwaklieuk.tunnel.core.LogKind
import com.luwaklieuk.tunnel.core.LogLine
import com.luwaklieuk.tunnel.core.TunnelMode
import com.luwaklieuk.tunnel.core.V2RayProtocol
import com.luwaklieuk.tunnel.core.V2RayTransport
import com.luwaklieuk.tunnel.R
import com.luwaklieuk.tunnel.ui.home.components.goldCornerLines
import com.luwaklieuk.tunnel.ui.home.components.HomeHeader
import com.luwaklieuk.tunnel.ui.home.components.HomeTab
import com.luwaklieuk.tunnel.ui.home.components.LogTabContent
import com.luwaklieuk.tunnel.core.TunnelConfig
import com.luwaklieuk.tunnel.ui.config.renderPromoHtml
import com.luwaklieuk.tunnel.ui.home.components.SshLogTabs
import com.luwaklieuk.tunnel.ui.home.components.StatsCard
import com.luwaklieuk.tunnel.ui.home.components.StatusConnectRow
import com.luwaklieuk.tunnel.ui.home.components.StatusDetailCard
import com.luwaklieuk.tunnel.ui.home.components.TrafficChartCard
import com.luwaklieuk.tunnel.ui.home.components.V2RayOptions
import com.luwaklieuk.tunnel.core.settings.AppSettingsStore
import com.luwaklieuk.tunnel.ui.i18n.tr
import com.luwaklieuk.tunnel.ui.theme.LuwakTokens

/**
 * HomeScreen 0.1.5 — STATELESS kecuali state drawer + tab
 * SSH/LOG. Navigasi bawah Home/Config/Logs/Tools DIHAPUS
 * (permintaan user, polos): Config/Daftar Server lewat
 * drawer + Impor, Tools lewat drawer UTILITAS + titik tiga,
 * Notifikasi lewat titik tiga, log lewat tab LOG.
 *
 * Urutan 0.1.40 (mock connect-atas/home-mode4 disetujui
 * user): di bawah header baris pill status (kiri) + tombol
 * CONNECT (kanan) sejajar sama besar, statistik
 * Download/Upload kecil ramping di bawahnya, lalu tab
 * PROMO|LOG. 0.1.84 (permintaan conk, mock disetujui):
 * 12 chip mode pindah ke menu Mode drawer garis tiga;
 * ruang Home yang kosong jadi kolom PESAN KONFIG — teks
 * promo HTML berwarna dari konfig aktif (render tersanitasi
 * yang sama dengan pratinjau Ekspor, script tidak jalan),
 * sub-pilihan V2Ray tetap tampil kalau mode V2Ray. Impor/
 * Ekspor Konfig TIDAK di Home (ada di drawer + halaman
 * Config). Panel log mini opt-in (toggle drawer) di
 * paling bawah tab PROMO.
 *
 * Drawer garis tiga: MENU satu menu Konfig saja
 * (0.1.72; Tempel/Impor/Ekspor/Daftar di halamannya),
 * PENGATURAN (Auto Ping, Per-app VPN, DNS Cloudflare +
 * Panel Log Mini toggle), UTILITAS (Ping Semua Server,
 * Ping Host, Cek IP Publik, Tes DNS, Hotspot Lokal,
 * Bersihkan Cache), TENTANG (Panduan Token & Proxy, Kritik & Saran,
 * Lisensi & Tentang).
 */
@Composable
fun HomeScreen(
    state: HomeUiState,
    onToggleConnection: () -> Unit,
    onMenuClick: () -> Unit,
    onModeSelected: (TunnelMode) -> Unit,
    onShareClick: () -> Unit,
    onCopySummaryClick: () -> Unit,
    onToggleAutoScroll: () -> Unit,
    onCopyLogs: () -> Unit,
    onClearLogs: () -> Unit,
    onExportLogs: () -> Unit,
    onSelectV2RayProtocol: (V2RayProtocol) -> Unit,
    onSelectV2RayTransport: (V2RayTransport) -> Unit,
    onToggleTls: () -> Unit,
    onToggleReality: () -> Unit,
    onRefreshIp: () -> Unit = {},
    onHomeVisible: () -> Unit = {},
    onNetworkChanged: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    var homeTab by remember { mutableStateOf(HomeTab.SSH) }
    // Buka-tutup kolom Trafik/CONNECTED 0.1.54 (persisten).
    val homeContext = LocalContext.current
    var trafficExpanded by remember {
        mutableStateOf(
            AppSettingsStore.readHomeTrafficExpanded(homeContext)
        )
    }
    var statusExpanded by remember {
        mutableStateOf(
            AppSettingsStore.readHomeStatusExpanded(homeContext)
        )
    }
    // IP otomatis (0.1.68): Home tampil = cek IP sekarang
    // (provider sebelum connect, config sesudah connect);
    // jaringan berubah (Wi-Fi/data/mode pesawat) = cek
    // ulang, IP lama tidak ditampilkan seolah berlaku.
    LaunchedEffect(Unit) { onHomeVisible() }
    DisposableEffect(homeContext) {
        val connectivity = homeContext.getSystemService(
            Context.CONNECTIVITY_SERVICE
        ) as? ConnectivityManager
        val callback = object :
            ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                onNetworkChanged()
            }

            override fun onLost(network: Network) {
                onNetworkChanged()
            }
            // 0.1.72: onCapabilitiesChanged SENGAJA tidak
            // dipakai — callback itu beruntun berkali-kali
            // dan membuat cek IP terasa spam/berkala. Cek
            // IP hanya sekali saat jaringan default benar-
            // benar berganti (onAvailable/onLost), saat
            // buka/connect/disconnect, atau refresh manual.
        }
        try {
            connectivity?.registerDefaultNetworkCallback(callback)
        } catch (_: Exception) {
            // Tanpa callback, cek berkala + refresh manual
            // tetap jalan — bukan alasan Home gagal tampil.
        }
        onDispose {
            try {
                connectivity?.unregisterNetworkCallback(callback)
            } catch (_: Exception) {
            }
        }
    }
        // Watermark logo 0.1.56 (mock disetujui user): emblem
        // luwak emas besar samar di belakang menu awal, merah
        // kiri cyan kanan seperti logo. Aset logo yang sudah
        // ada (drawable luwak_logo), tanpa aset/ukuran baru.
        // Kartu di atasnya semi-transparan dan teks tetap
        // terbaca; watermark tidak menerima sentuhan.
        Box(modifier = Modifier.fillMaxSize()) {
            HomeWatermark()
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(LuwakTokens.ScreenPadding)
        ) {
            HomeHeader(
                state = state,
                onMenuClick = onMenuClick,
                onShareClick = onShareClick,
                onCopySummaryClick = onCopySummaryClick,
                onClearLogsClick = onClearLogs
            )
            // Notice hanya Snackbar (MainActivity) — teks
            // inline lama membuat pesan tampil dobel.
            Spacer(Modifier.height(6.dp))
            // Baris atas 0.1.40: DISCONNECTED kiri, CONNECT
            // kanan, sejajar sama besar; statistik kecil
            // ramping tepat di bawah tombol.
            StatusConnectRow(
                state = state,
                onToggleConnection = onToggleConnection
            )
            Spacer(Modifier.height(6.dp))
            StatsCard(
                stats = state.stats,
                isConnected = state.isConnected
            )
            Spacer(Modifier.height(6.dp))
            // Grafik trafik 0.1.52: gelombang emas/merah,
            // IP + provider otomatis.
            TrafficChartCard(
                state = state,
                expanded = trafficExpanded,
                onToggleExpanded = {
                    trafficExpanded = !trafficExpanded
                    AppSettingsStore.saveHomeTrafficExpanded(
                        homeContext, trafficExpanded
                    )
                }
            )
            Spacer(Modifier.height(6.dp))
            // Kartu status lengkap 0.1.49: IP tunnel, ping,
            // durasi, trafik sesi, sisa masa berlaku.
            StatusDetailCard(
                state = state,
                expanded = statusExpanded,
                onToggleExpanded = {
                    statusExpanded = !statusExpanded
                    AppSettingsStore.saveHomeStatusExpanded(
                        homeContext, statusExpanded
                    )
                },
                onEditClick = {
                    onModeSelected(
                        state.config?.mode ?: state.selectedMode
                    )
                },
                onRefreshIp = onRefreshIp
            )
            Spacer(Modifier.height(8.dp))
            SshLogTabs(selected = homeTab, onSelect = { homeTab = it })
            Spacer(Modifier.height(8.dp))

            when (homeTab) {
                HomeTab.SSH -> Column(
                    modifier = Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(LuwakTokens.CardSpacing)
                ) {
                    // 0.1.84: kolom promo konfig aktif di
                    // ruang bekas chip mode (chip pindah ke
                    // drawer Mode, persis sama).
                    PromoMessageCard(config = state.config)
                    // Mode terpilih beda dari config aktif
                    // (0.1.28): peringatan menetap di Home,
                    // bukan cuma notice sesaat. CONNECT memakai
                    // mode config aktif dan ditolak selama mode
                    // terpilih beda — chip mode sekarang di
                    // drawer Mode (0.1.84).
                    val activeMode = state.config?.mode
                    if (activeMode != null &&
                        state.selectedMode != activeMode
                    ) {
                        Text(
                            "Mode terpilih ${state.selectedMode.label} " +
                                "beda dari konfig aktif " +
                                "(${activeMode.label}). CONNECT tidak " +
                                "jalan dengan mode lain di atas konfig " +
                                "ini — buka menu Mode di drawer garis " +
                                "tiga, ketuk chip " +
                                "${state.selectedMode.label} untuk buat " +
                                "konfig mode itu di editor, atau ketuk " +
                                "chip ${activeMode.label} untuk " +
                                "edit/memakai konfig aktif.",
                            color = LuwakTokens.Danger,
                            fontSize = 12.sp,
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(
                                    LuwakTokens.CardTintPink,
                                    RoundedCornerShape(LuwakTokens.CardRadius)
                                )
                                .goldCornerLines()
                                .padding(LuwakTokens.CardPadding)
                        )
                    }
                    if (state.selectedMode == TunnelMode.V2RAY) {
                        V2RayOptions(
                            state = state,
                            onSelectV2RayProtocol = onSelectV2RayProtocol,
                            onSelectV2RayTransport = onSelectV2RayTransport,
                            onToggleTls = onToggleTls,
                            onToggleReality = onToggleReality
                        )
                    }
                    // Panel log mini opt-in (toggle drawer
                    // PENGATURAN): kartu di dalam Home, BUKAN
                    // overlay sistem, tanpa izin khusus. Di
                    // paling bawah supaya tidak menggeser urutan
                    // utama tab SSH saat dinyalakan.
                    if (state.logOverlayEnabled) {
                        LogOverlayPanel(logs = state.logs)
                    }
                    // Bawah lega/kosong sesuai mockup — panel
                    // log lama di sini sudah pindah ke tab LOG.
                    Spacer(Modifier.height(24.dp))
                }
                HomeTab.LOG -> LogTabContent(
                    logs = state.logs,
                    autoScrollEnabled = state.autoScrollEnabled,
                    onCopyLogs = onCopyLogs,
                    onClearLogs = onClearLogs,
                    onExportLogs = onExportLogs,
                    onToggleAutoScroll = onToggleAutoScroll,
                    modifier = Modifier.weight(1f)
                )
            }
        }
        }
}

/**
 * Watermark Home 0.1.56: gradien merah (kiri) -> latar ->
 * cyan (kanan) sangat samar + emblem luwak emas besar
 * opacity rendah di tengah layar. Murni dekorasi di
 * belakang konten; tidak mengubah urutan/menu apa pun.
 */
@Composable
private fun HomeWatermark() {

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.horizontalGradient(
                    listOf(
                        LuwakTokens.Pink.copy(alpha = 0.13f),
                        LuwakTokens.Background,
                        LuwakTokens.Cyan.copy(alpha = 0.13f)
                    )
                )
            ),
        contentAlignment = Alignment.Center
    ) {
        Image(
            painter = painterResource(R.drawable.luwak_logo),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            alpha = 0.12f,
            modifier = Modifier
                .size(360.dp)
                .clip(CircleShape)
        )
    }
}

/**
 * LogOverlayPanel — panel log mini opt-in di tab SSH (toggle
 * di drawer PENGATURAN), BUKAN overlay sistem: kartu biasa
 * di dalam scroll Home, tanpa izin SYSTEM_ALERT_WINDOW.
 * Menampilkan 5 baris log TERAKHIR dengan timestamp.
 */
@Composable
private fun LogOverlayPanel(
    logs: List<LogLine>,
    modifier: Modifier = Modifier
) {
    val lastLogs = logs.takeLast(5)
    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(LuwakTokens.CardTintPink, RoundedCornerShape(LuwakTokens.CardRadius))
            .goldCornerLines()
            .padding(LuwakTokens.CardPadding)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = tr("PANEL LOG MINI"),
                color = LuwakTokens.Gold,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                softWrap = false
            )
            Text(
                text = tr("5 TERAKHIR"),
                color = LuwakTokens.White,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                softWrap = false
            )
        }
        Spacer(Modifier.height(8.dp))
        if (lastLogs.isEmpty()) {
            Text(
                text = tr("Belum ada log"),
                color = LuwakTokens.White,
                fontSize = 12.sp
            )
        } else {
            lastLogs.forEach { line ->
                val color = when (line.kind) {
                    LogKind.NORMAL -> LuwakTokens.White
                    LogKind.CYAN -> LuwakTokens.Cyan
                    LogKind.PINK -> LuwakTokens.Pink
                    LogKind.GREEN -> LuwakTokens.Green
                }
                Text(
                    line.displayText,
                    color = color,
                    fontSize = 12.sp,
                    fontFamily = FontFamily.Monospace
                )
            }
        }
    }
}

/**
 * Kolom PESAN KONFIG Home 0.1.84 (permintaan conk, mock
 * disetujui): ruang bekas 12 chip mode (pindah ke drawer
 * Mode) diisi teks promo HTML berwarna dari konfig aktif,
 * render tersanitasi yang sama persis dengan pratinjau
 * Ekspor (renderPromoHtml — script tidak pernah jalan).
 * Jujur saat kosong: belum ada konfig / konfig tanpa promo
 * disebut apa adanya, tidak dikarang. Promo panjang gulir
 * di dalam kolom ini saja. Konfig kedaluwarsa ditandai
 * merah (CONNECT memang ditolak jujur).
 */
@Composable
private fun PromoMessageCard(
    config: TunnelConfig?,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(
                LuwakTokens.CardGradientPinkToCyan,
                RoundedCornerShape(LuwakTokens.CardRadius)
            )
            .goldCornerLines()
            .padding(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                tr("PESAN KONFIG"),
                color = LuwakTokens.Gold,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                softWrap = false
            )
            if (config != null) {
                Text(
                    config.fileName,
                    color = LuwakTokens.White,
                    fontSize = 12.sp,
                    maxLines = 1,
                    softWrap = false
                )
            }
        }
        Spacer(Modifier.height(6.dp))
        when {
            config == null -> Text(
                tr(
                    "Belum ada konfig aktif — impor atau buat " +
                        "konfig dulu, pesan promonya tampil di sini."
                ),
                color = LuwakTokens.White,
                fontSize = 13.sp
            )
            config.promoHtml.isBlank() -> Text(
                tr(
                    "Konfig aktif tidak punya teks promo. " +
                        "Pembuat konfig bisa mengisinya di " +
                        "Ekspor Konfig."
                ),
                color = LuwakTokens.White,
                fontSize = 13.sp
            )
            else -> Text(
                renderPromoHtml(config.promoHtml),
                color = LuwakTokens.White,
                fontSize = 14.sp,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 180.dp)
                    .verticalScroll(rememberScrollState())
            )
        }
        if (config != null && config.expiresAtEpochMs > 0L &&
            config.expiresAtEpochMs < System.currentTimeMillis()
        ) {
            Spacer(Modifier.height(6.dp))
            Text(
                tr(
                    "Konfig kedaluwarsa — CONNECT ditolak, " +
                        "hubungi pembuat konfig."
                ),
                color = LuwakTokens.Danger,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold
            )
        }
    }
}
