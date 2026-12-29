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
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.TextButton
import androidx.compose.material3.Text
import android.content.Context
import android.net.Network
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.zIndex
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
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
import com.luwaklieuk.tunnel.core.LogCompactor
import com.luwaklieuk.tunnel.core.LogKind
import com.luwaklieuk.tunnel.core.LogSanitizer
import com.luwaklieuk.tunnel.core.LogLine
import com.luwaklieuk.tunnel.core.TunnelMode
import com.luwaklieuk.tunnel.core.V2RayProtocol
import com.luwaklieuk.tunnel.core.V2RayTransport
import com.luwaklieuk.tunnel.R
import com.luwaklieuk.tunnel.ui.home.components.goldCornerLines
import com.luwaklieuk.tunnel.ui.home.components.HomeHeader
import com.luwaklieuk.tunnel.ui.home.components.ConnectButton
import com.luwaklieuk.tunnel.ui.home.components.DefaultBannerBackground
import com.luwaklieuk.tunnel.ui.home.components.DefaultBannerLogoArt
import com.luwaklieuk.tunnel.ui.home.components.HtmlBannerFrame
import com.luwaklieuk.tunnel.ui.home.components.CollapseChevron
import com.luwaklieuk.tunnel.ui.home.components.HomeStatusPill
import com.luwaklieuk.tunnel.ui.home.components.JalurConfigCard
import com.luwaklieuk.tunnel.ui.home.components.TrafficRingkasCard
import com.luwaklieuk.tunnel.core.TunnelConfig
import com.luwaklieuk.tunnel.ui.config.promoHtmlHasVisibleText
import com.luwaklieuk.tunnel.ui.config.renderPromoHtml
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.luwaklieuk.tunnel.ui.home.components.V2RayOptions
import com.luwaklieuk.tunnel.BuildConfig
import com.luwaklieuk.tunnel.core.settings.AppSettingsStore
import com.luwaklieuk.tunnel.core.update.UpdateChecker
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import com.luwaklieuk.tunnel.ui.i18n.tr
import com.luwaklieuk.tunnel.ui.update.AutoUpdateDialog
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
    onCopyLogs: () -> Unit,
    onClearLogs: () -> Unit,
    onExportLogs: () -> Unit,
    onSelectV2RayProtocol: (V2RayProtocol) -> Unit,
    onSelectV2RayTransport: (V2RayTransport) -> Unit,
    onToggleTls: () -> Unit,
    onToggleReality: () -> Unit,
    onRefreshIp: () -> Unit = {},
    onHomeVisible: () -> Unit = {},
    onHideLogPanel: () -> Unit = {},
    onToggleCustomDns: () -> Unit = {},
    onToggleHomeCard: (String) -> Unit = {},
    onHideHomeCard: (String) -> Unit = {},
    onHomeCardOrderChange: (List<String>) -> Unit = {},
    onEditPromo: () -> Unit = {},
    modifier: Modifier = Modifier
) {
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
    // Petunjuk seret kartu sekali tampil (audit v0.2.32):
    // tampil sesi pertama saja, lalu ditandai sudah
    // dilihat di prefs yang sama dengan pengaturan Home.
    var showDragHint by remember {
        mutableStateOf(
            !homeContext.getSharedPreferences(
                AppSettingsStore.PREFS_NAME,
                Context.MODE_PRIVATE
            ).getBoolean("home_card_drag_hint_shown_v1", false)
        )
    }
    LaunchedEffect(Unit) {
        if (showDragHint) {
            homeContext.getSharedPreferences(
                AppSettingsStore.PREFS_NAME,
                Context.MODE_PRIVATE
            ).edit()
                .putBoolean("home_card_drag_hint_shown_v1", true)
                .apply()
        }
    }
    // Snackbar Urungkan sesudah kartu disembunyikan
    // dengan seret samping (audit v0.2.32).
    var hiddenCardUndo by remember {
        mutableStateOf<String?>(null)
    }
    LaunchedEffect(hiddenCardUndo) {
        if (hiddenCardUndo != null) {
            delay(5_000L)
            hiddenCardUndo = null
        }
    }
    // IP otomatis (0.1.68): Home tampil = cek IP sekarang
    // (provider sebelum connect, config sesudah connect);
    // jaringan berubah (Wi-Fi/data/mode pesawat) = cek
    // ulang, IP lama tidak ditampilkan seolah berlaku.
    LaunchedEffect(Unit) { onHomeVisible() }
    // Notifikasi update otomatis 0.2.18, diubah
    // 0.2.20 (perintah conk 2026-12-22): cek daftar
    // versi resmi TIAP Home/aplikasi dibuka, tanpa
    // batas 24 jam, lewat jaringan fisik NOT_VPN
    // (+ cermin + cadangan tunnel 0.2.19).
    // Offline/gagal = diam, tidak mengganggu
    // CONNECT. Dialog sekali per versi baru:
    // Download maupun "Nanti" menandai versi itu
    // sudah diberitahukan; versi lebih baru lagi
    // tetap muncul. Manual Cek Update di drawer
    // tetap ada kapan pun.
    var autoUpdate by remember {
        mutableStateOf<UpdateChecker.Latest?>(null)
    }
    LaunchedEffect(Unit) {
        val result = withContext(Dispatchers.IO) {
            UpdateChecker.fetch(homeContext)
        }
        if (result is UpdateChecker.Result.Ok &&
            UpdateChecker.shouldNotify(
                result.latest,
                BuildConfig.VERSION_CODE,
                AppSettingsStore
                    .readUpdateDismissedVersionCode(
                        homeContext
                    )
            )
        ) {
            autoUpdate = result.latest
        }
    }
    // Balik dari Pengaturan Android (ganti SIM) = cek IP
    // ulang (0.2.16), bukan hanya komposisi pertama.
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                onHomeVisible()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }
    // 0.1.112: pemantauan jaringan fisik (NOT_VPN)
    // pindah ke HomeViewModel — callback jaringan
    // default di sini memantau VPN itu sendiri saat
    // CONNECTED, ganti kartu tidak pernah terdeteksi.
        // Watermark logo 0.1.56 (mock disetujui user): emblem
        // luwak emas besar samar di belakang menu awal, merah
        // kiri cyan kanan seperti logo. Aset logo yang sudah
        // ada (drawable luwak_logo), tanpa aset/ukuran baru.
        // Kartu di atasnya semi-transparan dan teks tetap
        // terbaca; watermark tidak menerima sentuhan.
        // 0.2.31: modifier Scaffold dipakai (padding
        // bawah navigasi) — dulu diabaikan, isi Home
        // tertutup bar bawah.
        Box(modifier = modifier.fillMaxSize()) {
            HomeWatermark()
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 12.dp, vertical = 10.dp)
        ) {
            HomeHeader(
                onMenuClick = onMenuClick,
                trailing = { HomeStatusPill(state = state) }
            )
            // Notice hanya Snackbar (MainActivity) — teks
            // inline lama membuat pesan tampil dobel.
            Spacer(Modifier.height(4.dp))
            // Home ringkas 0.1.111 (mock v3 revisi 2):
            // status satu baris, tombol lebar, kartu
            // Jalur Terpilih + konfig menyatu, DNS
            // Cloudflare terlihat, kartu Trafik.
            // Peringatan mode-beda di bawah header
            // (audit v0.2.32; dulu terkubur di bawah
            // tumpukan kartu), teks dipersingkat.
            val activeModeWarning = state.config?.mode
            if (activeModeWarning != null &&
                state.selectedMode != activeModeWarning
            ) {
                Spacer(Modifier.height(4.dp))
                Text(
                    tr(
                        "Mode dipilih " +
                            "${state.selectedMode.label} beda " +
                            "dari konfig aktif " +
                            "(${activeModeWarning.label}). " +
                            "CONNECT ditolak \u2014 ketuk mode " +
                            "${state.selectedMode.label} di " +
                            "drawer untuk buat konfig baru, " +
                            "atau mode " +
                            "${activeModeWarning.label} " +
                            "untuk edit konfig aktif."
                    ),
                    color = LuwakTokens.Danger,
                    fontSize = 12.sp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            LuwakTokens.CardTintPink,
                            RoundedCornerShape(
                                LuwakTokens.CardRadius
                            )
                        )
                        .goldCornerLines()
                        .padding(LuwakTokens.CardPadding)
                )
            }
            if (showDragHint) {
                Spacer(Modifier.height(4.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        tr(
                            "Tekan lama kartu lalu seret " +
                                "naik/turun untuk tukar " +
                                "urutan; seret samping " +
                                "untuk menyembunyikan."
                        ),
                        color = LuwakTokens.Muted,
                        fontSize = 11.sp,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        tr("Mengerti"),
                        color = LuwakTokens.Cyan,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .clickable { showDragHint = false }
                            .padding(
                                horizontal = 8.dp,
                                vertical = 11.dp
                            )
                            .wrapContentHeight(
                                Alignment.CenterVertically
                            )
                    )
                }
            }
            Spacer(Modifier.height(4.dp))
            // Kartu Home 0.2.16: Jalur/Trafik/Banner/Panel
            // Log satu tumpukan di bawah CONNECT. Tekan
            // tahan seret naik/turun tukar urutan (tersimpan),
            // seret samping >40% hilang (toggle drawer
            // sinkron, muncul lagi posisi terakhir).
            val cardHeights = remember {
                mutableStateMapOf<String, Int>()
            }
            var dragCardId by remember {
                mutableStateOf<String?>(null)
            }
            var dragOffsetX by remember {
                mutableFloatStateOf(0f)
            }
            var dragOffsetY by remember {
                mutableFloatStateOf(0f)
            }
            var cardWidthPx by remember {
                mutableIntStateOf(1)
            }
            val spacingPx = with(LocalDensity.current) {
                LuwakTokens.CardSpacing.toPx()
            }
            val visibleCards = state.homeCardOrder.filter {
                it !in state.homeCardsHidden
            }
            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(
                        rememberScrollState(),
                        enabled = dragCardId == null
                    ),
                verticalArrangement = Arrangement.spacedBy(
                    LuwakTokens.CardSpacing
                )
            ) {
                visibleCards.forEach { cardId ->
                    val isDragging = dragCardId == cardId
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .zIndex(if (isDragging) 1f else 0f)
                            .onSizeChanged {
                                cardHeights[cardId] = it.height
                                cardWidthPx =
                                    it.width.coerceAtLeast(1)
                            }
                            .graphicsLayer {
                                if (isDragging) {
                                    translationX = dragOffsetX
                                    translationY = dragOffsetY
                                    rotationZ = (dragOffsetX /
                                        cardWidthPx.toFloat() *
                                        10f).coerceIn(-8f, 8f)
                                    alpha = (1f -
                                        kotlin.math.abs(
                                            dragOffsetX
                                        ) / cardWidthPx.toFloat() *
                                        0.7f).coerceIn(0.25f, 1f)
                                }
                            }
                            .then(
                                if (isDragging) {
                                    Modifier.border(
                                        1.5.dp, LuwakTokens.Cyan,
                                        RoundedCornerShape(
                                            LuwakTokens.CardRadius
                                        )
                                    )
                                } else Modifier
                            )
                            .pointerInput(cardId) {
                                detectDragGesturesAfterLongPress(
                                    onDragStart = {
                                        dragCardId = cardId
                                        dragOffsetX = 0f
                                        dragOffsetY = 0f
                                    },
                                    onDragEnd = {
                                        val dismiss =
                                            kotlin.math.abs(
                                                dragOffsetX
                                            ) > cardWidthPx * 0.4f
                                        dragCardId = null
                                        dragOffsetX = 0f
                                        dragOffsetY = 0f
                                        if (dismiss) {
                                            onHideHomeCard(cardId)
                                            hiddenCardUndo = cardId
                                        }
                                    },
                                    onDragCancel = {
                                        dragCardId = null
                                        dragOffsetX = 0f
                                        dragOffsetY = 0f
                                    }
                                ) { change, dragAmount ->
                                    change.consume()
                                    dragOffsetX += dragAmount.x
                                    dragOffsetY += dragAmount.y
                                    // Tukar urutan saat melewati
                                    // separuh kartu tetangga.
                                    val order =
                                        state.homeCardOrder
                                    val vis = order.filter {
                                        it !in
                                            state.homeCardsHidden
                                    }
                                    val idx = vis.indexOf(cardId)
                                    if (idx >= 0) {
                                        if (dragOffsetY > 0 &&
                                            idx < vis.lastIndex
                                        ) {
                                            val next = vis[idx + 1]
                                            val h = (cardHeights[
                                                next
                                            ] ?: 0) + spacingPx
                                            if (h > 0 &&
                                                dragOffsetY > h / 2
                                            ) {
                                                val full =
                                                    order.toMutableList()
                                                val a =
                                                    full.indexOf(cardId)
                                                val b =
                                                    full.indexOf(next)
                                                full[a] = next
                                                full[b] = cardId
                                                onHomeCardOrderChange(
                                                    full
                                                )
                                                dragOffsetY -= h
                                            }
                                        } else if (dragOffsetY < 0 &&
                                            idx > 0
                                        ) {
                                            val prev = vis[idx - 1]
                                            val h = (cardHeights[
                                                prev
                                            ] ?: 0) + spacingPx
                                            if (h > 0 &&
                                                dragOffsetY < -h / 2
                                            ) {
                                                val full =
                                                    order.toMutableList()
                                                val a =
                                                    full.indexOf(cardId)
                                                val b =
                                                    full.indexOf(prev)
                                                full[a] = prev
                                                full[b] = cardId
                                                onHomeCardOrderChange(
                                                    full
                                                )
                                                dragOffsetY += h
                                            }
                                        }
                                    }
                                }
                            }
                    ) {
                        when (cardId) {
                            "JALUR" -> JalurConfigCard(
                                state = state,
                                expanded = statusExpanded,
                                onToggleExpanded = {
                                    statusExpanded =
                                        !statusExpanded
                                    AppSettingsStore
                                        .saveHomeStatusExpanded(
                                            homeContext,
                                            statusExpanded
                                        )
                                },
                                onEditClick = {
                                    onModeSelected(
                                        state.config?.mode
                                            ?: state.selectedMode
                                    )
                                },
                                onRefreshIp = onRefreshIp
                            )
                            "TRAFIK" -> TrafficRingkasCard(
                                state = state,
                                expanded = trafficExpanded,
                                onToggleExpanded = {
                                    trafficExpanded =
                                        !trafficExpanded
                                    AppSettingsStore
                                        .saveHomeTrafficExpanded(
                                            homeContext,
                                            trafficExpanded
                                        )
                                }
                            )
                            "BANNER" -> BannerPromosiCard(
                                // Koreksi v0.2.51: banner
                                // kosong = aurora latar
                                // seluruh kartu. Banner HTML
                                // / kedaluwarsa tidak.
                                auroraBackground =
                                    (state.config == null ||
                                        state.config.promoHtml
                                            .isBlank()) &&
                                        !(state.config != null &&
                                            state.config
                                                .expiresAtEpochMs >
                                                0L &&
                                            state.config
                                                .expiresAtEpochMs <
                                                System
                                                    .currentTimeMillis()),
                                expanded = bannerExpanded,
                                onEditPromo = onEditPromo,
                                onToggleExpanded = {
                                    bannerExpanded =
                                        !bannerExpanded
                                    AppSettingsStore
                                        .saveHomeBannerExpanded(
                                            homeContext,
                                            bannerExpanded
                                        )
                                }
                            ) {
                                PromoBody(config = state.config)
                            }
                            else -> LogOverlayPanel(
                                expanded = logExpanded,
                                onToggleExpanded = {
                                    logExpanded = !logExpanded
                                    AppSettingsStore
                                        .saveHomeLogExpanded(
                                            homeContext,
                                            logExpanded
                                        )
                                },
                                logs = state.logs,
                                onCopyLogs = onCopyLogs,
                                onClearLogs = onClearLogs,
                                onExportLogs = onExportLogs,
                                onHidePanel = onHideLogPanel
                            )
                        }
                    }
                }
                if (visibleCards.isEmpty()) {
                    // Kartu kosong (sebaiknya audit
                    // ulang): semua kartu disembunyikan
                    // tidak boleh menyisakan ruang kosong
                    // tanpa penjelas/cara mengembalikan.
                    Text(
                        tr(
                            "Semua kartu Beranda " +
                                "disembunyikan — tampilkan " +
                                "lagi lewat Pengaturan › " +
                                "Kartu Beranda."
                        ),
                        color = LuwakTokens.Muted,
                        fontSize = 11.5.sp,
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 12.dp)
                    )
                }
                if (state.selectedMode == TunnelMode.V2RAY) {
                    // Label opsi sementara (audit ulang
                    // nomor 8): chip/toggle di bawah
                    // tidak menulis konfig tersimpan;
                    // diterapkan ke salinan efektif saat
                    // CONNECT, dan Jalur Terpilih sudah
                    // dihitung dari salinan yang sama.
                    // Keadaan yang membuat opsi tidak
                    // dipakai disebut apa adanya.
                    Text(
                        tr("OPSI V2RAY SEMENTARA"),
                        color = LuwakTokens.Gold,
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.Black,
                        modifier = Modifier.padding(
                            horizontal = 2.dp
                        )
                    )
                    val activeMode = state.config?.mode
                    Text(
                        tr(
                            when {
                                state.activeConfigRawV2rayJson ->
                                    "Konfig aktif memakai Raw " +
                                        "JSON — opsi di bawah " +
                                        "diabaikan saat " +
                                        "CONNECT; Jalur " +
                                        "Terpilih tetap " +
                                        "Raw JSON."
                                activeMode == null ->
                                    "Belum ada konfig aktif " +
                                        "— pilihan di bawah " +
                                        "belum dipakai. " +
                                        "Impor/buat konfig " +
                                        "V2Ray dulu; pilihan " +
                                        "ini diterapkan saat " +
                                        "CONNECT dan tidak " +
                                        "tersimpan ke konfig."
                                activeMode !=
                                    TunnelMode.V2RAY ->
                                    "Konfig aktif mode " +
                                        "${activeMode.label} " +
                                        "— opsi di bawah " +
                                        "tidak mengubahnya " +
                                        "dan CONNECT ditolak " +
                                        "selama mode dipilih " +
                                        "beda. Buat/pilih " +
                                        "konfig V2Ray untuk " +
                                        "memakainya."
                                state.v2rayOptionsPending ->
                                    "Pilihan di bawah beda " +
                                        "dari konfig " +
                                        "tersimpan. Jalur " +
                                        "Terpilih sudah " +
                                        "mengikuti pilihan " +
                                        "sementara ini; " +
                                        "diterapkan saat " +
                                        "CONNECT dan tidak " +
                                        "tersimpan ke konfig."
                                else ->
                                    "Pilihan di bawah sama " +
                                        "dengan konfig aktif. " +
                                        "Mengubahnya hanya " +
                                        "berlaku sementara " +
                                        "saat CONNECT dan " +
                                        "tidak tersimpan ke " +
                                        "konfig."
                            }
                        ),
                        color = LuwakTokens.Muted,
                        fontSize = 11.sp,
                        modifier = Modifier.padding(
                            horizontal = 2.dp
                        )
                    )
                    V2RayOptions(
                        state = state,
                        onSelectV2RayProtocol = onSelectV2RayProtocol,
                        onSelectV2RayTransport = onSelectV2RayTransport,
                        onToggleTls = onToggleTls,
                        onToggleReality = onToggleReality
                    )
                }
                Spacer(Modifier.height(12.dp))
            }
            // v0.3.31 (mock conk): tombol CONNECT lama
            // pindah ke bawah Beranda, tepat di atas
            // menu bawah; tampilan tombol tidak diubah.
            // v0.3.32 (mock conk): bar keterangan di
            // atas tombol CONNECT, tidak menimpa
            // tombol. Ruang tetap supaya tombol tidak
            // loncat saat keterangan muncul/hilang.
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 40.dp)
                    .padding(top = 8.dp),
                contentAlignment = Alignment.CenterStart
            ) {
                state.notice?.let { notice ->
                    Text(
                        text = tr(notice),
                        color = LuwakTokens.White,
                        fontSize = 12.sp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(
                                LuwakTokens.InnerCard,
                                RoundedCornerShape(12.dp)
                            )
                            .border(
                                1.dp, LuwakTokens.Gold,
                                RoundedCornerShape(12.dp)
                            )
                            .padding(
                                horizontal = 14.dp,
                                vertical = 10.dp
                            )
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
            ConnectButton(
                connectionState = state.connectionState,
                onClick = onToggleConnection,
                modifier = Modifier.fillMaxWidth()
            )
        }
        // Snackbar Urungkan (audit v0.2.32): overlay
        // bawah Home, hilang sendiri 5 detik; Urungkan
        // menampilkan lagi kartu yang baru disembunyikan
        // lewat toggle yang sama dengan drawer.
        hiddenCardUndo?.let { cardId ->
            Row(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(horizontal = 16.dp, vertical = 12.dp)
                    .background(
                        LuwakTokens.InnerCard,
                        RoundedCornerShape(12.dp)
                    )
                    .border(
                        1.dp, LuwakTokens.Gold,
                        RoundedCornerShape(12.dp)
                    )
                    .padding(start = 14.dp, end = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    tr("Kartu disembunyikan"),
                    color = LuwakTokens.White,
                    fontSize = 12.sp,
                    modifier = Modifier.weight(1f, fill = false)
                )
                TextButton(
                    onClick = {
                        onToggleHomeCard(cardId)
                        hiddenCardUndo = null
                    },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text(
                        tr("Urungkan"),
                        color = LuwakTokens.Cyan,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
        // 0.2.31 (B2 mock conk): logo MODE melayang
        // dihapus; 12 mode pindah ke drawer garis tiga.
        // Batch 3 point 13: dialog update otomatis satu
        // implementasi bersama drawer + Pengaturan
        // (ui/update); onDismiss menandai versi ini
        // sudah diberitahukan untuk semua jalan keluar
        // (Download/Nanti/ketuk luar), sama seperti dulu.
        autoUpdate?.let { latest ->
            AutoUpdateDialog(
                latest = latest,
                onDismiss = {
                    AppSettingsStore
                        .saveUpdateDismissedVersionCode(
                            homeContext,
                            latest.versionCode
                        )
                    autoUpdate = null
                }
            )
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
 * bisa dipilih 25/50/75/100 (tersimpan, scroll di dalam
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
    // v0.2.57 (mock disetujui conk): ketuk area log
    // membuka Log Lengkap hampir layar penuh.
    var logFullOpen by remember { mutableStateOf(false) }
    var autoPingOn by remember {
        mutableStateOf(
            AppSettingsStore.readAutoPingMasterEnabled(context)
        )
    }
    // Log mini ringkas (tambahan conk 0.2.52): hanya
    // teks perlu/jelas yang tampil; log penuh tetap
    // utuh untuk Salin/Ekspor.
    val lastLogs = LogCompactor.miniDisplay(logs)
        .takeLast(count)
    // Panel kosong (sebaiknya audit ulang): aksi log
    // dan pilihan jumlah baris nonaktif sampai ada
    // log nyata. Switch Auto Ping TIDAK ikut mati —
    // itu saklar utama ping, bukan aksi log.
    val hasLogs = logs.isNotEmpty()
    val logScroll = rememberScrollState()
    LaunchedEffect(lastLogs.size, count) {
        logScroll.scrollTo(logScroll.maxValue)
    }
    Column(
        modifier = modifier
            .fillMaxWidth()
            .semantics {
                contentDescription = tr(
                    "Panel log mini, tekan lama lalu geser " +
                        "untuk tukar posisi atau menyembunyikan"
                )
            }
            .goldCornerLines()
            .padding(10.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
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
            // v0.2.57 (mock disetujui conk): kolom
            // kapsul "10 TERAKHIR" dihapus, tinggal
            // teks kecil sejajar judul, tetap bisa
            // diketuk ganti 25/50/75/100.
            Text(
                text = "$count " + tr("terakhir") + " \u25be",
                color = if (hasLogs) {
                    LuwakTokens.Cyan
                } else {
                    LuwakTokens.Muted
                },
                fontSize = 10.5.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                softWrap = false,
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .clickable(enabled = hasLogs) {
                        countOpen = !countOpen
                    }
                    .padding(horizontal = 4.dp, vertical = 14.dp)
            )
            CollapseChevron(
                expanded = expanded,
                modifier = Modifier.padding(start = 6.dp)
            )
        }
        if (expanded) {
        if (countOpen && hasLogs) {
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
                listOf(25, 50, 75, 100).forEach { option ->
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
                            .heightIn(min = 48.dp)
                            .clickable {
                                count = option
                                countOpen = false
                                AppSettingsStore
                                    .saveLogPanelMiniCount(
                                        context, option
                                    )
                            }
                            .padding(
                                horizontal = 12.dp, vertical = 10.dp
                            )
                    )
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        if (lastLogs.isEmpty()) {
            // Log ada tapi semua baris teknis tersaring
            // mini (bukti HP 2026-12-28 OpenVPN): jangan
            // bilang "belum ada log", dan ketuk membuka
            // Log Lengkap yang menampilkan baris aslinya.
            Text(
                text = if (hasLogs) {
                    tr(
                        "Log teknis berjalan — ketuk " +
                            "untuk lihat Log Lengkap."
                    )
                } else {
                    tr(
                        "Belum ada log \u2014 aktivitas " +
                            "koneksi akan tampil di sini. " +
                            "Salin/Hapus/Ekspor aktif " +
                            "sesudah ada log."
                    )
                },
                color = LuwakTokens.Muted,
                fontSize = 11.5.sp,
                modifier = if (hasLogs) {
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .clickable { logFullOpen = true }
                } else {
                    Modifier
                }
            )
        } else {
            // v0.2.57 (mock disetujui conk): teks log
            // dipersempit (11sp, jarak baris rapat)
            // supaya lebih banyak baris ping kelihatan
            // dalam tinggi kartu yang sama; ketuk area
            // log membuka Log Lengkap layar besar.
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 160.dp)
                    .verticalScroll(logScroll)
                    .clickable { logFullOpen = true }
            ) {
                LogLines(lines = lastLogs, fontSizeSp = 11f)
            }
            Text(
                text = tr("Ketuk area log untuk perbesar \u2922"),
                color = LuwakTokens.Muted,
                fontSize = 10.sp,
                maxLines = 1,
                softWrap = false,
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { logFullOpen = true }
                    .padding(top = 2.dp)
            )
        }
        // Aksi log tetap ada (0.1.89 tab LOG dihapus):
        // salin/hapus/ekspor dari panel mini ini.
        // 0.1.105: switch Auto Ping kanan bawah sebaris.
        Spacer(Modifier.height(4.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            listOf(
                tr("Salin") to onCopyLogs,
                tr("Hapus") to onClearLogs,
                tr("Ekspor") to onExportLogs
            ).forEach { (label, action) ->
                Text(
                    label,
                    color = if (hasLogs) {
                        LuwakTokens.Cyan
                    } else {
                        LuwakTokens.Muted
                    },
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .clickable(enabled = hasLogs) {
                            action()
                        }
                        .padding(
                            horizontal = 6.dp, vertical = 11.dp
                        )
                )
            }
            Spacer(Modifier.weight(1f))
            // v0.2.54 (mock disetujui conk): subtitle
            // "saklar utama" dihapus, baris bawah satu
            // garis lurus Auto Ping + saklar + ON/OFF.
            // Fungsi saklar tidak berubah.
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
    // v0.2.57 (mock disetujui conk): Log Lengkap
    // hampir layar penuh dari ketuk area log mini.
    // Pilihan jumlah + Salin/Hapus/Ekspor tetap ada,
    // tombol
    // ✕ atau Back kembali ke Beranda. Isi = baris log
    // ASLI terakhir (tersanitasi tampilan), BUKAN
    // saringan mini — bukti HP 2026-12-28: banjir baris
    // teknis OpenVPN membuat mini DAN dialog kosong
    // padahal log salinan 500 baris ada isinya.
    // v0.2.60: promo HTML tidak lagi tampil di log
    // mini maupun Log Lengkap (perintah conk).
    if (logFullOpen) {
        // Dump sertifikat/IV_*/PUSH_REQUEST berulang
        // diringkas tampilan (keluhan conk 2026-12-28);
        // data log Salin/Ekspor tetap utuh.
        val fullLogs = LogCompactor.fullDisplay(logs)
            .takeLast(count)
        val fullScroll = rememberScrollState()
        LaunchedEffect(fullLogs.size, count) {
            fullScroll.scrollTo(fullScroll.maxValue)
        }
        Dialog(
            onDismissRequest = { logFullOpen = false },
            properties = DialogProperties(
                usePlatformDefaultWidth = false
            )
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(12.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(LuwakTokens.InnerCard)
                    .border(
                        1.dp, LuwakTokens.Gold,
                        RoundedCornerShape(16.dp)
                    )
                    .padding(14.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement =
                        Arrangement.SpaceBetween,
                    verticalAlignment =
                        Alignment.CenterVertically
                ) {
                    Text(
                        text = tr("LOG LENGKAP"),
                        color = LuwakTokens.Gold,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        softWrap = false
                    )
                    Text(
                        text = "\u2715",
                        color = LuwakTokens.White,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .clickable {
                                logFullOpen = false
                            }
                            .padding(
                                horizontal = 10.dp,
                                vertical = 10.dp
                            )
                            .semantics {
                                contentDescription = tr(
                                    "Tutup log lengkap"
                                )
                            }
                    )
                }
                Row(
                    horizontalArrangement =
                        Arrangement.spacedBy(6.dp),
                    verticalAlignment =
                        Alignment.CenterVertically
                ) {
                    Text(
                        text = tr("Jumlah tampil:"),
                        color = LuwakTokens.Muted,
                        fontSize = 11.sp,
                        maxLines = 1,
                        softWrap = false
                    )
                    listOf(25, 50, 75, 100).forEach { option ->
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
                                .clip(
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
                                .heightIn(min = 48.dp)
                                .clickable {
                                    count = option
                                    AppSettingsStore
                                        .saveLogPanelMiniCount(
                                            context, option
                                        )
                                }
                                .padding(
                                    horizontal = 12.dp,
                                    vertical = 10.dp
                                )
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .verticalScroll(fullScroll)
                ) {
                    LogLines(
                        lines = fullLogs,
                        fontSizeSp = 11.5f
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement =
                        Arrangement.spacedBy(6.dp),
                    verticalAlignment =
                        Alignment.CenterVertically
                ) {
                    listOf(
                        tr("Salin") to onCopyLogs,
                        tr("Hapus") to onClearLogs,
                        tr("Ekspor") to onExportLogs
                    ).forEach { (label, action) ->
                        Text(
                            label,
                            color = LuwakTokens.Cyan,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            softWrap = false,
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .clickable { action() }
                                .padding(
                                    horizontal = 8.dp,
                                    vertical = 11.dp
                                )
                        )
                    }
                }
            }
        }
    }
}

/**
 * Baris log tampil (panel mini + Log Lengkap
 * v0.2.57): satu render yang sama supaya isi dan
 * warna tidak beda antara kecil dan besar. Alamat
 * server tidak tampil mentah di layar (audit
 * v0.2.32); Salin/ekspor sanitasi penuh lama.
 */
@Composable
private fun LogLines(
    lines: List<LogLine>,
    fontSizeSp: Float
) {
    lines.forEach { line ->
        val color = when (line.kind) {
            LogKind.NORMAL -> LuwakTokens.White
            LogKind.CYAN -> LuwakTokens.Cyan
            LogKind.PINK -> LuwakTokens.Pink
            LogKind.GREEN -> LuwakTokens.Green
        }
        Text(
            LogSanitizer.sanitizeForDisplay(
                line.displayText
            ),
            color = color,
            fontSize = fontSizeSp.sp,
            lineHeight = (fontSizeSp + 3f).sp,
            fontFamily = FontFamily.Monospace
        )
    }
}
/**
 * BANNER PROMOSI v0.2.81 (mock disetujui conk):
 * ikon pensil DIHAPUS; ketuk seluruh kolom banner
 * (saat terbuka) langsung membuka edit promo HTML
 * konfig aktif di Ekspor Konfig. Banner bawaan:
 * hitam pekat + warna merah/emas/biru cyan samar
 * bergerak + logo bulat besar full emas 3D berputar
 * lambat searah jarum jam, tanpa teks "BANNER
 * PROMOSI"/"Luwaklieuk" di muka banner. Teks kecil
 * putih di BAWAH kolom menjelaskan ketukannya.
 * Banner HTML pengguna tetap tampil apa adanya.
 * Dilipat: pill judul + panah tetap tampil supaya
 * kartu yang tertutup tetap dikenali; ketuk pill /
 * panah membuka lagi. Panah lipat selalu sendiri
 * kanan atas, ketukannya tidak ikut membuka edit.
 */
@Composable
private fun BannerPromosiCard(
    expanded: Boolean,
    onToggleExpanded: () -> Unit,
    onEditPromo: () -> Unit = {},
    modifier: Modifier = Modifier,
    auroraBackground: Boolean = false,
    content: @Composable ColumnScope.() -> Unit
) {
    Column(modifier = modifier.fillMaxWidth()) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(LuwakTokens.CardRadius))
                .goldCornerLines()
                .then(
                    if (expanded) {
                        Modifier
                            .semantics {
                                contentDescription = tr(
                                    if (auroraBackground) {
                                        "Ketuk logo untuk " +
                                            "mengedit banner " +
                                            "promosi"
                                    } else {
                                        "Ketuk banner untuk " +
                                            "mengedit banner " +
                                            "promosi"
                                    }
                                )
                            }
                            .clickable(
                                interactionSource = androidx
                                    .compose.foundation
                                    .interaction
                                    .MutableInteractionSource(),
                                indication = null
                            ) { onEditPromo() }
                    } else {
                        Modifier
                    }
                )
        ) {
            if (auroraBackground) {
                // v0.2.81: hitam pekat diam + warna
                // samar bergerak memenuhi SELURUH
                // kartu, termasuk belakang panah.
                DefaultBannerBackground(
                    Modifier.matchParentSize()
                )
            }
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(
                        horizontal = 11.dp,
                        vertical = if (expanded) 9.dp else 5.dp
                    )
            ) {
                if (!expanded) {
                    // Dilipat: pill judul tengah + panah
                    // kanan, sama seperti kartu lain.
                    Box(modifier = Modifier.fillMaxWidth()) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.Center)
                                .heightIn(min = 48.dp)
                                .clickable { onToggleExpanded() },
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                tr("BANNER PROMOSI"),
                                color = LuwakTokens.Gold,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 2,
                                softWrap = true,
                                textAlign = TextAlign.Center,
                                modifier = Modifier
                                    .clip(
                                        RoundedCornerShape(999.dp)
                                    )
                                    .background(
                                        if (auroraBackground) {
                                            androidx.compose.ui
                                                .graphics.Color.Black
                                                .copy(alpha = 0.55f)
                                        } else {
                                            androidx.compose.ui
                                                .graphics.Color
                                                .Transparent
                                        }
                                    )
                                    .border(
                                        1.dp, LuwakTokens.Gold,
                                        RoundedCornerShape(999.dp)
                                    )
                                    .padding(
                                        horizontal = 10.dp,
                                        vertical = 6.dp
                                    )
                            )
                        }
                        Row(
                            modifier = Modifier
                                .align(Alignment.CenterEnd),
                            verticalAlignment =
                                Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clickable {
                                        onToggleExpanded()
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                CollapseChevron(expanded = false)
                            }
                        }
                    }
                } else {
                    // Terbuka: tanpa teks judul di muka
                    // banner; panah lipat sendiri kanan
                    // atas, area ketuk 40dp, ketukannya
                    // melipat (bukan membuka edit).
                    // v0.2.83: panah lipat overlay kanan
                    // atas (mock), tidak lagi baris 40dp
                    // yang mendorong logo banner turun.
                    Box(modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            content()
                        }
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .size(40.dp)
                                .clickable {
                                    onToggleExpanded()
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            CollapseChevron(expanded = true)
                        }
                    }
                }
            }
        }
        if (expanded) {
            // v0.2.81: keterangan kecil putih di bawah
            // kolom banner (mock conk).
            Text(
                tr(
                    if (auroraBackground) {
                        "Ketuk logo untuk mengedit " +
                            "banner promosi"
                    } else {
                        "Ketuk banner untuk mengedit " +
                            "banner promosi"
                    }
                ),
                color = androidx.compose.ui.graphics.Color.White,
                fontSize = 12.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 6.dp)
            )
        }
    }
}

/**
 * Isi Banner Promosi 0.1.86: bawaan permanen tulisan besar
 * "Luwaklieuk" (pengganti teks kosong lama); banner
 * HTML berwarna dari konfig aktif otomatis menggantikannya
 * (render tersanitasi yang sama dengan pratinjau Ekspor,
 * script tidak pernah jalan). v0.2.60: kartu fleksibel
 * membesar mengikuti isi, tanpa gulir di dalam banner.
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
        config == null || config.promoHtml.isBlank() ->
            // v0.2.81: latar hitam pekat + warna
            // samar bergerak digambar kartu sebagai
            // latar seluruh kartu; di sini logo
            // putarnya saja. Banner HTML di bawah
            // tidak ditimpa latar bawaan.
            // v0.2.81: logo bulat besar full emas 3D
            // berputar searah jarum jam; latar hitam
            // pekat + warna samar digambar kartu.
            DefaultBannerLogoArt()
        else -> HtmlBannerFrame {
            // v0.2.60: teks HTML pembuat konfig apa
            // adanya paling depan, tanpa background;
            // dua garis kecil berjalan di tepi kartu
            // (HtmlBannerFrame). Point 20: promo
            // tag/gambar/script saja dijelaskan jujur
            // (bukan bingkai kosong); teks bisa
            // disalin dengan tekan lama.
            if (!promoHtmlHasVisibleText(config.promoHtml)) {
                Text(
                    tr(
                        "Teks promo konfig ini tidak punya " +
                            "teks yang bisa ditampilkan — " +
                            "hanya tag/gambar/script yang " +
                            "dibuang demi keamanan."
                    ),
                    color = LuwakTokens.Muted,
                    fontSize = 11.5.sp,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth()
                )
            } else {
                // v0.2.60 (mock disetujui conk): kartu
                // fleksibel membesar otomatis mengikuti
                // isi teks HTML — tidak ada batas
                // tinggi, tidak ada gulir di dalam
                // banner, tidak ada teks "⌄ gulir".
                // Panel Log Mini bergeser ke bawah;
                // yang digulir halaman Beranda. Promo
                // sangat panjang = kartu sangat tinggi
                // (akibat langsung pilihan ini).
                SelectionContainer {
                    Text(
                        renderPromoHtml(config.promoHtml),
                        color = LuwakTokens.White,
                        fontSize = 11.5.sp,
                        // v0.2.82: teks promo di tengah
                        // horizontal kolom banner
                        // (vertikal diatur HtmlBannerFrame).
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }
    }
}
