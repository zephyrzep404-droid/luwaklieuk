package com.luwaklieuk.tunnel.ui.home.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
        // Panel sempit 64% lebar layar seperti mock.
        val panelWidth = maxWidth * 0.64f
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
            targetValue = if (awake || expanded) 1f else 0.35f,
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
        // Tab MODE kecil tipis di kanan atas (tanda
        // hijau mock koreksi), nempel tepi kanan,
        // sisi kiri membulat tipis.
        val tabShape = RoundedCornerShape(
            topStart = 8.dp, bottomStart = 8.dp,
            topEnd = 0.dp, bottomEnd = 0.dp
        )
        Column(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(top = 64.dp)
                .width(16.dp)
                .graphicsLayer { alpha = tabAlpha }
                .clip(tabShape)
                .background(
                    if (awake || expanded) {
                        Brush.verticalGradient(
                            listOf(
                                Color(0xFFB91C1C),
                                Color(0xFF0E7490)
                            )
                        )
                    } else {
                        Brush.verticalGradient(
                            listOf(
                                Color.White.copy(alpha = 0.14f),
                                Color.White.copy(alpha = 0.14f)
                            )
                        )
                    },
                    tabShape
                )
                .border(
                    1.dp,
                    LuwakTokens.Gold.copy(alpha = 0.55f),
                    tabShape
                )
                .then(dragModifier)
                .clickable {
                    awake = true
                    onExpandedChange(!expanded)
                }
                .semantics {
                    contentDescription =
                        tr("Pilih mode tunneling")
                }
                .padding(vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            for (letter in "MODE") {
                Text(
                    letter.toString(),
                    color = LuwakTokens.White,
                    fontSize = 8.sp,
                    fontWeight = FontWeight.ExtraBold,
                    maxLines = 1,
                    softWrap = false
                )
            }
            Text(
                "◂",
                color = LuwakTokens.Gold,
                fontSize = 8.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                softWrap = false
            )
        }
        // Panel MODE putih transparan persis mock:
        // gradien putih 0,90 -> krem 0,78, garis merah
        // 3dp di sisi kiri, Home samar di belakangnya.
        Column(
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .offset {
                    IntOffset(panelOffset.value.roundToInt(), 0)
                }
                .width(panelWidth)
                .fillMaxHeight()
                .background(
                    Brush.verticalGradient(
                        listOf(
                            Color.White.copy(alpha = 0.92f),
                            Color(0xFFFFF8E1).copy(alpha = 0.82f)
                        )
                    )
                )
                .drawBehind {
                    drawLine(
                        color = Color(0xFFB91C1C),
                        start = Offset(1.5.dp.toPx(), 0f),
                        end = Offset(1.5.dp.toPx(), size.height),
                        strokeWidth = 3.dp.toPx()
                    )
                }
                .then(dragModifier)
                .padding(horizontal = 14.dp, vertical = 16.dp)
        ) {
            // Pegangan kecil di atas seperti mock.
            Box(
                modifier = Modifier
                    .align(Alignment.CenterHorizontally)
                    .width(44.dp)
                    .height(5.dp)
                    .clip(RoundedCornerShape(99.dp))
                    .background(Color(0xFF8A6100).copy(alpha = 0.55f))
            )
            Spacer(Modifier.height(10.dp))
            Text(
                tr("PILIH MODE"),
                color = Color(0xFF8A6100),
                fontSize = 15.sp,
                fontWeight = FontWeight.ExtraBold,
                maxLines = 1,
                softWrap = false
            )
            Spacer(Modifier.height(3.dp))
            Text(
                tr(
                    "Geser panel ini ke kanan buat menutup. " +
                        "Ketuk mode buat editor mode itu. " +
                        "Terkunci saat CONNECTED."
                ),
                color = Color(0xFF43566A),
                fontSize = 11.sp,
                lineHeight = 15.sp
            )
            Spacer(Modifier.height(11.dp))
            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
            ) {
                for (mode in TunnelMode.entries) {
                    val selected = mode == selectedMode
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .then(
                                if (selected) {
                                    Modifier
                                        .background(
                                            Color.White
                                                .copy(alpha = 0.45f)
                                        )
                                        .border(
                                            2.dp,
                                            Color(0xFFB8860B)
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
                                horizontal = 10.dp,
                                vertical = 8.dp
                            ),
                        verticalAlignment =
                            Alignment.CenterVertically
                    ) {
                        // Ikon lingkaran gradien merah-cyan
                        // garis emas + logo, seperti mock.
                        Box(
                            modifier = Modifier
                                .size(28.dp)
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
                                    .size(24.dp)
                                    .clip(CircleShape)
                            )
                        }
                        Spacer(Modifier.width(9.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                mode.panelLabel(),
                                color = Color(0xFF12202E),
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                tr(mode.panelUse()),
                                color = Color(0xFF52687C),
                                fontSize = 10.sp,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    HorizontalDivider(
                        color = Color(0xFFB8860B)
                            .copy(alpha = 0.2f)
                    )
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
    TunnelMode.PSIPHON -> "Menunggu server sendiri"
    TunnelMode.SHADOWSOCKS -> "Plugin belum didukung"
    TunnelMode.WIREGUARD -> "Standalone"
    TunnelMode.HYSTERIA2 -> "UDP + obfs"
}
