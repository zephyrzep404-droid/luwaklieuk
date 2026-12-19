package com.luwaklieuk.tunnel.ui.home.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.luwaklieuk.tunnel.R
import com.luwaklieuk.tunnel.core.TunnelMode
import com.luwaklieuk.tunnel.core.settings.AppSettingsStore
import com.luwaklieuk.tunnel.ui.i18n.tr
import com.luwaklieuk.tunnel.ui.theme.LuwakTokens
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * Tab MODE + panel mode geser (0.1.114, dikoreksi
 * 0.1.115 persis mock-koreksi-v0114 pilihan conk):
 * tab kecil tipis transparan di KANAN ATAS (tanda
 * hijau, bukan tengah kanan), disentuh muncul jelas
 * gradien merah-cyan; sesudah panel ditutup dan tab
 * tidak dipakai lagi ±3 detik, tab otomatis memudar
 * transparan lagi. Panel PUTIH transparan sempit
 * (64% lebar layar) geser keluar-masuk dari kanan:
 * garis merah tipis di sisi kiri, judul PILIH MODE
 * emas tua, tiap mode ikon lingkaran logo + nama +
 * keterangan satu baris, daftar bergaris emas tipis,
 * mode aktif kotak garis emas. Tarik tab ke kiri
 * membuka, tarik panel ke kanan menutup, lepas di
 * tengah meluncur ke posisi terdekat; ketuk tab/area
 * gelap juga bisa. Isi 12 mode yang sama, ketuk mode
 * = editor mode itu (jalur sama, terkunci saat
 * CONNECTED lewat selectMode di MainActivity).
 */
@Composable
fun ModeSidePanel(
    selectedMode: TunnelMode,
    expanded: Boolean,
    onExpandedChange: (Boolean) -> Unit,
    onModeSelected: (TunnelMode) -> Unit,
    isConnected: Boolean,
    modifier: Modifier = Modifier
) {
    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        // Panel ringkas 54% lebar layar nempel kanan
        // (0.2.2, mock batch v021 disetujui conk).
        val panelWidth = maxWidth * 0.62f
        val density = LocalDensity.current
        val panelWidthPx = with(density) { panelWidth.toPx() }
        val panelOffset = remember { Animatable(panelWidthPx) }
        var dragging by remember { mutableStateOf(false) }
        var awake by remember { mutableStateOf(true) }
        val scope = rememberCoroutineScope()

        // Panel meluncur mengikuti state expanded
        // (ketuk tab/scrim/baris mode), kecuali
        // sedang ditarik.
        LaunchedEffect(expanded, panelWidthPx) {
            if (!dragging) {
                panelOffset.animateTo(
                    if (expanded) 0f else panelWidthPx
                )
            }
        }
        // Auto-transparan: panel tertutup + tab tidak
        // dipakai ±3 detik = tab memudar lagi.
        LaunchedEffect(expanded, awake) {
            if (!expanded && awake) {
                delay(3000)
                awake = false
            }
        }
        val tabAlpha by animateFloatAsState(
            targetValue = if (awake || expanded) 1f else 0.32f,
            label = "tabModeAlpha"
        )
        fun settle() {
            dragging = false
            val open = panelOffset.value < panelWidthPx / 2f
            onExpandedChange(open)
            scope.launch {
                panelOffset.animateTo(
                    if (open) 0f else panelWidthPx
                )
            }
            if (!open) awake = true
        }
        val dragModifier = Modifier.pointerInput(panelWidthPx) {
            detectHorizontalDragGestures(
                onDragStart = {
                    dragging = true
                    awake = true
                },
                onDragEnd = { settle() },
                onDragCancel = { settle() }
            ) { change, dragAmount ->
                change.consume()
                scope.launch {
                    panelOffset.snapTo(
                        (panelOffset.value + dragAmount)
                            .coerceIn(0f, panelWidthPx)
                    )
                }
            }
        }

        // Area gelap saat panel terbuka/tertarik.
        if (panelOffset.value < panelWidthPx - 1f) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Color.Black.copy(
                            alpha = 0.35f *
                                (1f - panelOffset.value /
                                    panelWidthPx)
                        )
                    )
                    .clickable {
                        awake = true
                        onExpandedChange(false)
                    }
            )
        }
        // Logo MODE melayang 0.2.1 (mock koreksi v0.2.0):
        // logo lingkaran + pil teks MODE di bawahnya,
        // posisi awal bekas pil Status OK agak ke atas.
        // Ketuk = panel terbuka; seret = pindah bebas ke
        // area mana saja di Home (dibatasi tepi layar,
        // posisi tersimpan); idle +-3 detik logo+teks
        // memudar transparan, disentuh jelas lagi.
        // Ketuk vs seret dibedakan detector: ketuk tidak
        // melewati ambang seret, seret mengonsumsi gerak
        // sehingga klik tidak ikut jalan (tidak dobel).
        val floatContext = LocalContext.current
        val floatWidthPx = with(density) { 54.dp.toPx() }
        val floatHeightPx = with(density) { 64.dp.toPx() }
        val containerWidthPx = with(density) { maxWidth.toPx() }
        val containerHeightPx = with(density) { maxHeight.toPx() }
        var floatX by remember { mutableFloatStateOf(-1f) }
        var floatY by remember { mutableFloatStateOf(-1f) }
        LaunchedEffect(containerWidthPx, containerHeightPx) {
            if (floatX < 0f && containerWidthPx > 0f) {
                val saved = AppSettingsStore
                    .readModeFloatPos(floatContext)
                if (saved != null) {
                    floatX = saved.first / 1000f *
                        containerWidthPx
                    floatY = saved.second / 1000f *
                        containerHeightPx
                } else {
                    floatX = containerWidthPx - floatWidthPx -
                        with(density) { 10.dp.toPx() }
                    floatY = with(density) { 54.dp.toPx() }
                }
            }
        }
        val shownX = floatX.coerceIn(
            0f,
            (containerWidthPx - floatWidthPx).coerceAtLeast(0f)
        )
        val shownY = floatY.coerceIn(
            0f,
            (containerHeightPx - floatHeightPx)
                .coerceAtLeast(0f)
        )
        Box(
            modifier = Modifier
                .align(Alignment.TopStart)
                .offset {
                    IntOffset(
                        shownX.roundToInt(),
                        shownY.roundToInt()
                    )
                }
                .width(54.dp)
                .height(64.dp)
                .graphicsLayer {
                    alpha = if (floatX < 0f) 0f else tabAlpha
                }
                .pointerInput(
                    containerWidthPx, containerHeightPx
                ) {
                    detectDragGestures(
                        onDragStart = { awake = true },
                        onDragEnd = {
                            awake = true
                            if (containerWidthPx > 0f &&
                                containerHeightPx > 0f
                            ) {
                                AppSettingsStore.saveModeFloatPos(
                                    floatContext,
                                    (floatX / containerWidthPx *
                                        1000f).roundToInt(),
                                    (floatY / containerHeightPx *
                                        1000f).roundToInt()
                                )
                            }
                        },
                        onDragCancel = { awake = true }
                    ) { change, dragAmount ->
                        change.consume()
                        awake = true
                        floatX = (floatX + dragAmount.x)
                            .coerceIn(
                                0f,
                                (containerWidthPx -
                                    floatWidthPx)
                                    .coerceAtLeast(0f)
                            )
                        floatY = (floatY + dragAmount.y)
                            .coerceIn(
                                0f,
                                (containerHeightPx -
                                    floatHeightPx)
                                    .coerceAtLeast(0f)
                            )
                    }
                }
                .clickable {
                    awake = true
                    onExpandedChange(!expanded)
                }
                .semantics {
                    contentDescription =
                        tr("Pilih mode tunneling")
                },
            contentAlignment = Alignment.TopCenter
        ) {
            Image(
                painter = painterResource(R.drawable.luwak_logo),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .background(Color.Black, CircleShape)
                    .border(2.dp, LuwakTokens.Gold, CircleShape)
            )
            Text(
                text = "MODE",
                color = LuwakTokens.White,
                fontSize = 8.5.sp,
                fontWeight = FontWeight.Black,
                letterSpacing = 1.6.sp,
                maxLines = 1,
                softWrap = false,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .clip(RoundedCornerShape(99.dp))
                    .background(
                        Brush.horizontalGradient(
                            listOf(
                                Color(0xFFB91C1C),
                                Color(0xFF0E7490)
                            )
                        ),
                        RoundedCornerShape(99.dp)
                    )
                    .border(
                        1.dp,
                        LuwakTokens.Gold,
                        RoundedCornerShape(99.dp)
                    )
                    .padding(horizontal = 8.dp, vertical = 1.dp)
            )
        }
        // Panel MODE PUTIH transparan persis mock
        // (pilihan eksplisit conk 0.2.2): gradien
        // putih alpha 0,78 -> krem 0,66, garis merah
        // 3dp di sisi kiri, Home samar di belakangnya.
        // Tinggi DIPANGKAS mengikuti isi: berakhir
        // tidak lama sesudah mode terakhir, sudut
        // bawah membulat + garis bawah emas tipis,
        // bukan setinggi layar; layar pendek scroll
        // internal dengan max-height.
        Column(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .offset {
                    IntOffset(
                        panelOffset.value.roundToInt(),
                        64.dp.roundToPx()
                    )
                }
                .width(panelWidth)
                .heightIn(max = 640.dp)
                .graphicsLayer {
                    shadowElevation = 18.dp.toPx()
                    shape = RoundedCornerShape(
                        bottomStart = 18.dp
                    )
                    clip = false
                }
                .clip(
                    RoundedCornerShape(
                        bottomStart = 18.dp
                    )
                )
                .background(
                    Brush.verticalGradient(
                        listOf(
                            Color(0xFFFDF8E8).copy(alpha = 0.985f),
                            Color(0xFFFAF0D6).copy(alpha = 0.97f)
                        )
                    )
                )
                .drawBehind {
                    drawLine(
                        color = Color(0xFFD9A521)
                            .copy(alpha = 0.35f),
                        start = Offset(0.5.dp.toPx(), 0f),
                        end = Offset(0.5.dp.toPx(), size.height),
                        strokeWidth = 1.dp.toPx()
                    )
                    drawLine(
                        color = Color(0xFFD9A521)
                            .copy(alpha = 0.55f),
                        start = Offset(0f, size.height - 1.dp.toPx()),
                        end = Offset(size.width, size.height - 1.dp.toPx()),
                        strokeWidth = 1.5.dp.toPx()
                    )
                }
                .then(dragModifier)
                .padding(
                    start = 10.dp, end = 10.dp,
                    top = 14.dp, bottom = 12.dp
                )
        ) {
            Text(
                tr("PILIH MODE"),
                color = Color(0xFF8A5A08),
                fontSize = 13.sp,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = 2.sp,
                maxLines = 1,
                softWrap = false,
                modifier = Modifier
                    .align(Alignment.CenterHorizontally)
            )
            Spacer(Modifier.height(3.dp))
            Text(
                tr(
                    "Ketuk mode buat editornya · geser kanan " +
                        "buat menutup · terkunci saat CONNECTED"
                ),
                color = Color(0xFF5B6B7A),
                fontSize = 9.5.sp,
                lineHeight = 13.sp,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(8.dp))
            // 0.2.4: TANPA weight, weight(1f) membuat
            // kolom panel setinggi layar walau isi
            // pendek (screenshot conk kepotong di
            // Psiphon). Tinggi mengikuti isi, scroll
            // hanya kalau layar pendek.
            // 0.2.5: tanpa weight sama sekali, tinggi
            // kolom mengikuti isi (terpangkas sesudah
            // Hysteria2); batas 640dp di kolom luar
            // membuat scroll hanya di layar pendek.
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
            ) {
                val groups = listOf(
                    "SSH" to listOf(
                        TunnelMode.SSH_DIRECT,
                        TunnelMode.SSH_WEBSOCKET,
                        TunnelMode.SSH_SSL_TLS,
                        TunnelMode.SSH_PAYLOAD
                    ),
                    "LAINNYA" to listOf(
                        TunnelMode.V2RAY,
                        TunnelMode.UDP_CUSTOM,
                        TunnelMode.SLOW_DNS,
                        TunnelMode.OPEN_VPN,
                        TunnelMode.PSIPHON,
                        TunnelMode.SHADOWSOCKS,
                        TunnelMode.WIREGUARD,
                        TunnelMode.HYSTERIA2
                    )
                )
                for ((groupLabel, groupModes) in groups) {
                    Text(
                        tr(groupLabel),
                        color = Color(0xFFA41623),
                        fontSize = 9.sp,
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = 2.sp,
                        modifier = Modifier.padding(
                            start = 4.dp, top = 8.dp,
                            bottom = 3.dp
                        )
                    )
                for (mode in groupModes) {
                    val selected = mode == selectedMode
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 40.dp)
                            .then(
                                if (
                                    mode == TunnelMode.UDP_CUSTOM ||
                                    mode == TunnelMode.PSIPHON
                                ) {
                                    Modifier.graphicsLayer {
                                        alpha = 0.45f
                                    }
                                } else {
                                    Modifier
                                }
                            )
                            .then(
                                if (selected) {
                                    Modifier
                                        .background(
                                            Color(0xFFF2C14E)
                                                .copy(alpha = 0.16f)
                                        )
                                        .border(
                                            2.dp,
                                            Color(0xFFD9A521)
                                        )
                                } else {
                                    Modifier.border(
                                        2.dp, Color.Transparent
                                    )
                                }
                            )
                            .clickable {
                                awake = true
                                onExpandedChange(false)
                                onModeSelected(mode)
                            }
                            .semantics {
                                contentDescription = if (selected) {
                                    tr("Mode aktif")
                                } else {
                                    mode.panelLabel()
                                }
                            }
                            .padding(
                                horizontal = 6.dp,
                                vertical = 4.dp
                            ),
                        verticalAlignment =
                            Alignment.CenterVertically
                    ) {
                        // Ikon lingkaran gradien merah-cyan
                        // garis emas + logo, seperti mock.
                        Box(
                            modifier = Modifier
                                .size(26.dp)
                                .clip(CircleShape)
                                .background(
                                    Brush.linearGradient(
                                        listOf(
                                            Color(0xFFB91C1C),
                                            Color(0xFF0E7490)
                                        )
                                    )
                                )
                                .border(
                                    1.dp,
                                    LuwakTokens.Gold,
                                    CircleShape
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Image(
                                painter = painterResource(
                                    R.drawable.luwak_logo
                                ),
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(22.dp)
                                    .clip(CircleShape)
                            )
                        }
                        Spacer(Modifier.width(7.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                mode.panelLabel(),
                                color = if (
                                    mode == TunnelMode.UDP_CUSTOM ||
                                    mode == TunnelMode.PSIPHON
                                ) {
                                    Color(0xFF16222E)
                                        .copy(alpha = 0.45f)
                                } else {
                                    Color(0xFF16222E)
                                },
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                tr(mode.panelUse()),
                                color = Color(0xFF5B6B7A),
                                fontSize = 9.sp,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        if (selected) {
                            Text(
                                tr("AKTIF"),
                                color = Color(0xFF8A5A08),
                                fontSize = 8.5.sp,
                                fontWeight = FontWeight.ExtraBold,
                                maxLines = 1,
                                softWrap = false,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(99.dp))
                                    .border(
                                        1.dp,
                                        Color(0xFFD9A521),
                                        RoundedCornerShape(99.dp)
                                    )
                                    .padding(
                                        horizontal = 5.dp,
                                        vertical = 1.dp
                                    )
                            )
                        }
                    }
                    HorizontalDivider(
                        color = Color(0xFFB8860B)
                            .copy(alpha = 0.18f)
                    )
                }
                }
            }
        }
    }
}

/** Nama mode di panel, persis mock pilihan conk
 * (bukan label chip pendek Home). */
private fun TunnelMode.panelLabel(): String = when (this) {
    TunnelMode.SSH_DIRECT -> "SSH Direct"
    TunnelMode.SSH_WEBSOCKET -> "SSH Websocket"
    TunnelMode.SSH_SSL_TLS -> "SSH SSL/TLS"
    TunnelMode.SSH_PAYLOAD -> "SSH Payload"
    TunnelMode.V2RAY -> "V2Ray"
    TunnelMode.UDP_CUSTOM -> "UDP Custom"
    TunnelMode.SLOW_DNS -> "SlowDNS"
    TunnelMode.OPEN_VPN -> "OpenVPN"
    TunnelMode.PSIPHON -> "Psiphon"
    TunnelMode.SHADOWSOCKS -> "Shadowsocks"
    TunnelMode.WIREGUARD -> "WireGuard"
    TunnelMode.HYSTERIA2 -> "Hysteria2"
}

/** Keterangan satu baris di panel, persis mock,
 * tetap jujur soal yang belum tersedia. */
private fun TunnelMode.panelUse(): String = when (this) {
    TunnelMode.SSH_DIRECT -> "SSH langsung"
    TunnelMode.SSH_WEBSOCKET -> "SSH lewat WebSocket"
    TunnelMode.SSH_SSL_TLS -> "TLS + SNI (stunnel)"
    TunnelMode.SSH_PAYLOAD -> "Payload custom"
    TunnelMode.V2RAY -> "VMess/VLESS/Trojan dll"
    TunnelMode.UDP_CUSTOM -> "Belum tersedia"
    TunnelMode.SLOW_DNS -> "SSH lewat DNS"
    TunnelMode.OPEN_VPN -> "Profil .ovpn"
    TunnelMode.PSIPHON -> "Belum tersedia"
    TunnelMode.SHADOWSOCKS -> "Proxy Shadowsocks"
    TunnelMode.WIREGUARD -> "Tunnel WireGuard"
    TunnelMode.HYSTERIA2 -> "UDP cepat + obfs"
}
