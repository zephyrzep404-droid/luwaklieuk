package com.luwaklieuk.tunnel.ui.home

import androidx.compose.foundation.Image
import androidx.compose.ui.res.painterResource
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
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
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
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
import com.luwaklieuk.tunnel.ui.home.components.ConnectButton
import com.luwaklieuk.tunnel.ui.home.components.DnsCloudflareRow
import com.luwaklieuk.tunnel.ui.home.components.HomeStatusLine
import com.luwaklieuk.tunnel.ui.home.components.JalurConfigCard
import com.luwaklieuk.tunnel.ui.home.components.TrafficRingkasCard
import com.luwaklieuk.tunnel.core.TunnelConfig
import com.luwaklieuk.tunnel.ui.config.renderPromoHtml
import com.luwaklieuk.tunnel.ui.home.components.ModeChipsGrid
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
    onNetworkChanged: (Network?, Boolean, Boolean, Boolean) -> Unit =
        { _, _, _, _ -> },
    onHideLogPanel: () -> Unit = {},
    onToggleCustomDns: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    // Panel 12 chip mode dari tombol kanan atas (0.1.86).
    var modeExpanded by remember { mutableStateOf(false) }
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
    // Banner Promosi bisa dilipat (0.1.89, persisten).
    var bannerExpanded by remember {
        mutableStateOf(
            AppSettingsStore.readHomeBannerExpanded(homeContext)
        )
    }
    // Panel Log Mini bisa dilipat (0.1.111, persisten).
    var logExpanded by remember {
        mutableStateOf(
            AppSettingsStore.readHomeLogExpanded(homeContext)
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
        fun report(
            network: Network?,
            caps: NetworkCapabilities?
        ) {
            // 0.1.110: laporkan apa adanya (validated /
            // captive / internet); state machine di
            // ViewModel yang memutuskan kapan fetch —
            // callback kapabilitas beruntun (bandwidth
            // sinyal berubah) tidak lagi me-reset debounce.
            onNetworkChanged(
                network,
                caps?.hasCapability(
                    NetworkCapabilities.NET_CAPABILITY_VALIDATED
                ) == true,
                caps?.hasCapability(
                    NetworkCapabilities
                        .NET_CAPABILITY_CAPTIVE_PORTAL
                ) == true,
                caps?.hasCapability(
                    NetworkCapabilities.NET_CAPABILITY_INTERNET
                ) == true
            )
        }
        val callback = object :
            ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                val caps = try {
                    connectivity
                        ?.getNetworkCapabilities(network)
                } catch (_: Exception) {
                    null
                }
                report(network, caps)
            }

            override fun onCapabilitiesChanged(
                network: Network,
                networkCapabilities: NetworkCapabilities
            ) {
                report(network, networkCapabilities)
            }

            override fun onLost(network: Network) {
                report(null, null)
            }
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
                onClearLogsClick = onClearLogs,
                modeExpanded = modeExpanded,
                onModeButtonClick = {
                    modeExpanded = !modeExpanded
                }
            )
            if (modeExpanded) {
                Spacer(Modifier.height(6.dp))
                // 12 chip yang PERSIS sama (0.1.86 B1->C1);
                // ketuk chip = editor mode itu jalur yang
                // sama, terkunci saat CONNECTED lewat
                // selectMode di MainActivity.
                ModeChipsGrid(
                    selectedMode = state.selectedMode,
                    onModeSelected = { mode ->
                        modeExpanded = false
                        onModeSelected(mode)
                    },
                    showTitle = false
                )
            }
            // Notice hanya Snackbar (MainActivity) — teks
            // inline lama membuat pesan tampil dobel.
            Spacer(Modifier.height(6.dp))
            // Home ringkas 0.1.111 (mock v3 revisi 2):
            // status satu baris, tombol lebar, kartu
            // Jalur Terpilih + konfig menyatu, DNS
            // Cloudflare terlihat, kartu Trafik.
            HomeStatusLine(state = state)
            Spacer(Modifier.height(6.dp))
            ConnectButton(
                buttonText = state.connectButtonText,
                isConnected = state.isConnected,
                connectionState = state.connectionState,
                onClick = onToggleConnection,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(6.dp))
            JalurConfigCard(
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
            Spacer(Modifier.height(6.dp))
            DnsCloudflareRow(
                enabled = state.customDnsEnabled,
                onToggle = onToggleCustomDns
            )
            Spacer(Modifier.height(6.dp))
            TrafficRingkasCard(
                state = state,
                expanded = trafficExpanded,
                onToggleExpanded = {
                    trafficExpanded = !trafficExpanded
                    AppSettingsStore.saveHomeTrafficExpanded(
                        homeContext, trafficExpanded
                    )
                }
            )
            Spacer(Modifier.height(8.dp))

            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(LuwakTokens.CardSpacing)
            ) {
                // 0.1.89: Banner Promosi tanpa tab
                // PROMO|LOG; judul tengah atas dibungkus
                // kolom, bisa dilipat kayak Trafik.
                BannerPromosiCard(
                    expanded = bannerExpanded,
                    onToggleExpanded = {
                        bannerExpanded = !bannerExpanded
                        AppSettingsStore.saveHomeBannerExpanded(
                            homeContext, bannerExpanded
                        )
                    }
                ) {
                    PromoBody(config = state.config)
                }
                // Log mini default ON (0.1.89) tepat di
                // bawah banner; toggle drawer PENGATURAN
                // menampilkan/menyembunyikannya.
                if (state.logOverlayEnabled) {
                    LogOverlayPanel(
                        expanded = logExpanded,
                        onToggleExpanded = {
                            logExpanded = !logExpanded
                            AppSettingsStore.saveHomeLogExpanded(
                                homeContext, logExpanded
                            )
                        },
                        logs = state.logs,
                        onCopyLogs = onCopyLogs,
                        onClearLogs = onClearLogs,
                        onExportLogs = onExportLogs,
                        onHidePanel = onHideLogPanel
                    )
                }
                val activeMode = state.config?.mode
                if (activeMode != null &&
                    state.selectedMode != activeMode
                ) {
                    Text(
                        "Mode terpilih ${state.selectedMode.label} " +
                            "beda dari konfig aktif " +
                            "(${activeMode.label}). CONNECT tidak " +
                            "jalan dengan mode lain di atas konfig " +
                            "ini \u2014 buka tombol MODE kanan atas, " +
                            "ketuk mode " +
                            "${state.selectedMode.label} untuk buat " +
                            "konfig mode itu di editor, atau ketuk " +
                            "mode ${activeMode.label} untuk " +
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
                Spacer(Modifier.height(24.dp))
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
 * LogOverlayPanel — panel log mini di bawah Banner
 * Promosi (toggle tampil di drawer PENGATURAN), BUKAN
 * overlay sistem: kartu biasa di dalam scroll Home,
 * tanpa izin SYSTEM_ALERT_WINDOW.
 * 0.1.105 (mock disetujui conk): jumlah baris tampil
 * bisa dipilih 5/10/15/20 (tersimpan, scroll di dalam
 * panel), dan switch Auto Ping kanan bawah adalah
 * saklar utama — OFF menghentikan ping sungguhan di
 * service, bukan sekadar mengubah mode.
 * 0.1.106 (mock disetujui conk): tekan lama panel
 * lalu geser kanan/kiri — panel ikut jari dan
 * memudar; lepas melewati 40% lebar panel = panel
 * hilang lewat jalur toggle yang sama dengan drawer
 * (state + tersimpan, switch drawer ikut OFF,
 * nyalakan lagi dari drawer). Lepas sebelum ambang
 * = panel kembali. Selama digeser panel juga miring
 * berputar sedikit mengikuti gerakan (maks ±12°)
 * buat dimain-mainkan, tetap memudar. Long-press
 * mencegah scroll Home dan tombol Salin/Hapus/
 * Ekspor ketarik tak sengaja.
 */
@Composable
private fun LogOverlayPanel(
    expanded: Boolean = true,
    onToggleExpanded: () -> Unit = {},
    logs: List<LogLine>,
    onCopyLogs: () -> Unit = {},
    onClearLogs: () -> Unit = {},
    onExportLogs: () -> Unit = {},
    onHidePanel: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var count by remember {
        mutableStateOf(
            AppSettingsStore.readLogPanelMiniCount(context)
        )
    }
    var countOpen by remember { mutableStateOf(false) }
    var autoPingOn by remember {
        mutableStateOf(
            AppSettingsStore.readAutoPingMasterEnabled(context)
        )
    }
    val lastLogs = logs.takeLast(count)
    // State eksplisit (bukan delegate) supaya lambda
    // pointerInput(Unit) selalu membaca nilai terbaru.
    val dragArmedState = remember { mutableStateOf(false) }
    val dragOffsetState = remember { mutableFloatStateOf(0f) }
    val dragOffsetYState = remember { mutableFloatStateOf(0f) }
    val panelWidthState = remember { mutableIntStateOf(1) }
    val dragArmed = dragArmedState.value
    val dragOffsetX = dragOffsetState.floatValue
    val dragOffsetY = dragOffsetYState.floatValue
    val panelWidthPx = panelWidthState.intValue
    val logScroll = rememberScrollState()
    LaunchedEffect(lastLogs.size, count) {
        logScroll.scrollTo(logScroll.maxValue)
    }
    Column(
        modifier = modifier
            .fillMaxWidth()
            .onSizeChanged { panelWidthState.intValue = it.width.coerceAtLeast(1) }
            .graphicsLayer {
                translationX = dragOffsetX
                translationY = (dragOffsetY * 0.35f)
                    .coerceIn(-60f, 60f)
                rotationZ = (dragOffsetX /
                    panelWidthPx.toFloat() * 14f)
                    .coerceIn(-12f, 12f)
                alpha = (1f - kotlin.math.abs(dragOffsetX) /
                    panelWidthPx.toFloat() * 0.75f)
                    .coerceIn(0.2f, 1f)
            }
            .pointerInput(Unit) {
                detectDragGesturesAfterLongPress(
                    onDragStart = { dragArmedState.value = true },
                    onDragEnd = {
                        val dismiss =
                            kotlin.math.abs(dragOffsetState.floatValue) >
                                panelWidthState.intValue * 0.4f
                        dragArmedState.value = false
                        dragOffsetState.floatValue = 0f
                        dragOffsetYState.floatValue = 0f
                        if (dismiss) onHidePanel()
                    },
                    onDragCancel = {
                        dragArmedState.value = false
                        dragOffsetState.floatValue = 0f
                        dragOffsetYState.floatValue = 0f
                    }
                ) { change, dragAmount ->
                    change.consume()
                    dragOffsetState.floatValue += dragAmount.x
                    dragOffsetYState.floatValue += dragAmount.y
                }
            }
            .semantics {
                contentDescription = tr(
                    "Panel log mini, tekan lama lalu geser " +
                        "untuk menyembunyikan"
                )
            }
            .background(LuwakTokens.CardTintPink, RoundedCornerShape(LuwakTokens.CardRadius))
            .then(
                if (dragArmed) {
                    Modifier.border(
                        1.5.dp, LuwakTokens.Cyan,
                        RoundedCornerShape(LuwakTokens.CardRadius)
                    )
                } else {
                    Modifier
                }
            )
            .goldCornerLines()
            .padding(LuwakTokens.CardPadding)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { onToggleExpanded() },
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
                text = "$count " + tr("TERAKHIR") + " \u25be",
                color = LuwakTokens.White,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                softWrap = false,
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .border(
                        1.dp, LuwakTokens.Cyan,
                        RoundedCornerShape(999.dp)
                    )
                    .clickable { countOpen = !countOpen }
                    .padding(horizontal = 9.dp, vertical = 3.dp)
            )
            Text(
                text = if (expanded) "\u2303" else "\u2304",
                color = LuwakTokens.Cyan,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(start = 6.dp)
            )
        }
        if (expanded) {
        if (countOpen) {
            Spacer(Modifier.height(8.dp))
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = tr("Jumlah tampil:"),
                    color = LuwakTokens.Muted,
                    fontSize = 11.sp,
                    maxLines = 1,
                    softWrap = false
                )
                listOf(5, 10, 15, 20).forEach { option ->
                    val selected = option == count
                    Text(
                        text = option.toString(),
                        color = if (selected) {
                            LuwakTokens.Gold
                        } else {
                            LuwakTokens.White
                        },
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(
                                if (selected) {
                                    LuwakTokens.CardGradientPinkToCyan
                                } else {
                                    Brush.horizontalGradient(
                                        listOf(
                                            LuwakTokens.InnerCard,
                                            LuwakTokens.InnerCard
                                        )
                                    )
                                },
                                RoundedCornerShape(999.dp)
                            )
                            .border(
                                1.dp,
                                if (selected) {
                                    LuwakTokens.Gold
                                } else {
                                    LuwakTokens.CardBorder
                                },
                                RoundedCornerShape(999.dp)
                            )
                            .clickable {
                                count = option
                                countOpen = false
                                AppSettingsStore
                                    .saveLogPanelMiniCount(
                                        context, option
                                    )
                            }
                            .padding(
                                horizontal = 12.dp, vertical = 3.dp
                            )
                    )
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        if (lastLogs.isEmpty()) {
            Text(
                text = tr("Belum ada log"),
                color = LuwakTokens.White,
                fontSize = 12.sp
            )
        } else {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 190.dp)
                    .verticalScroll(logScroll)
            ) {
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
        // Aksi log tetap ada (0.1.89 tab LOG dihapus):
        // salin/hapus/ekspor dari panel mini ini.
        // 0.1.105: switch Auto Ping kanan bawah sebaris.
        Spacer(Modifier.height(6.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            listOf(
                tr("Salin") to onCopyLogs,
                tr("Hapus") to onClearLogs,
                tr("Ekspor") to onExportLogs
            ).forEach { (label, action) ->
                Text(
                    label,
                    color = LuwakTokens.Cyan,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier
                        .clickable { action() }
                        .padding(vertical = 4.dp)
                )
            }
            Spacer(Modifier.weight(1f))
            Text(
                text = "Auto Ping",
                color = LuwakTokens.White,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                softWrap = false
            )
            Switch(
                checked = autoPingOn,
                onCheckedChange = { enabled ->
                    autoPingOn = enabled
                    AppSettingsStore.saveAutoPingMasterEnabled(
                        context, enabled
                    )
                },
                colors = SwitchDefaults.colors(
                    checkedThumbColor = LuwakTokens.Cyan,
                    checkedTrackColor = LuwakTokens.InnerCard,
                    checkedBorderColor = LuwakTokens.Cyan,
                    uncheckedThumbColor = LuwakTokens.Muted,
                    uncheckedTrackColor = LuwakTokens.InnerCard,
                    uncheckedBorderColor = LuwakTokens.CardBorder
                ),
                modifier = Modifier.graphicsLayer(
                    scaleX = 0.82f, scaleY = 0.82f
                )
            )
            Text(
                text = if (autoPingOn) "ON" else "OFF",
                color = if (autoPingOn) {
                    LuwakTokens.Cyan
                } else {
                    LuwakTokens.Muted
                },
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                softWrap = false
            )
        }
        }
    }
}
/**
 * BANNER PROMOSI 0.1.86 (A1, mock disetujui conk): tab
 * PROMO, tab LOG, dan judul PESAN KONFIG lama digabung
 * jadi satu kartu ini — kiri judul emas BANNER PROMOSI,
 * kanan tombol kecil PROMO | LOG. Isi bawah berganti
 * sesuai tab; log tidak hilang.
 */
@Composable
private fun BannerPromosiCard(
    expanded: Boolean,
    onToggleExpanded: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(
                LuwakTokens.CardGradientPinkToCyan,
                RoundedCornerShape(LuwakTokens.CardRadius)
            )
            .goldCornerLines()
            .padding(6.dp)
    ) {
        // Judul tengah atas dibungkus kolom pil garis
        // emas (0.1.89); panah lipat kanan kayak Trafik.
        Box(modifier = Modifier.fillMaxWidth()) {
            Text(
                tr("BANNER PROMOSI"),
                color = LuwakTokens.Gold,
                fontSize = 8.5.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                softWrap = false,
                modifier = Modifier
                    .align(Alignment.Center)
                    .clip(RoundedCornerShape(999.dp))
                    .border(
                        1.dp, LuwakTokens.Gold,
                        RoundedCornerShape(999.dp)
                    )
                    .clickable { onToggleExpanded() }
                    .padding(horizontal = 6.dp, vertical = 1.dp)
            )
            Text(
                text = if (expanded) "\u2303" else "\u2304",
                color = LuwakTokens.Cyan,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .clickable { onToggleExpanded() }
                    .padding(horizontal = 6.dp, vertical = 4.dp)
            )
        }
        if (expanded) {
            Spacer(Modifier.height(3.dp))
            // Pensil edit HTML dihilangkan 0.1.104
            // (mock disetujui conk); edit teks HTML
            // tetap lewat menu Ekspor Konfig.
            content()
        }
    }
}

/**
 * Isi Banner Promosi 0.1.86: bawaan permanen tulisan besar
 * "Luwaklieuk" (pengganti teks kosong lama); banner
 * HTML berwarna dari konfig aktif otomatis menggantikannya
 * (render tersanitasi yang sama dengan pratinjau Ekspor,
 * script tidak pernah jalan, gulir di kolom ini saja).
 * Konfig kedaluwarsa: peringatan merah menggantikan
 * banner supaya tidak menyesatkan.
 */
@Composable
private fun PromoBody(config: TunnelConfig?) {
    val expired = config != null &&
        config.expiresAtEpochMs > 0L &&
        config.expiresAtEpochMs < System.currentTimeMillis()
    when {
        expired -> Text(
            tr(
                "Konfig kedaluwarsa — CONNECT ditolak, " +
                    "hubungi pembuat konfig."
            ),
            color = LuwakTokens.Danger,
            fontSize = 11.5.sp,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 10.dp)
        )
        config == null || config.promoHtml.isBlank() -> Text(
            "Luwaklieuk",
            // 0.1.88 pilihan nomor 2 conk: emas pekat satu
            // warna, bukan gradien emas-putih-cyan.
            color = LuwakTokens.GoldSolid,
            fontSize = 24.sp,
            fontWeight = FontWeight.ExtraBold,
            textAlign = TextAlign.Center,
            maxLines = 1,
            softWrap = false,
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 10.dp)
        )
        else -> Text(
            renderPromoHtml(config.promoHtml),
            color = LuwakTokens.White,
            fontSize = 11.5.sp,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 120.dp)
                .verticalScroll(rememberScrollState())
        )
    }
}
