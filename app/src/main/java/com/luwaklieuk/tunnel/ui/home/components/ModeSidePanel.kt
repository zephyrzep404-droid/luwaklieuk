package com.luwaklieuk.tunnel.ui.home.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.GenericShape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.luwaklieuk.tunnel.core.TunnelMode
import com.luwaklieuk.tunnel.ui.i18n.tr
import com.luwaklieuk.tunnel.ui.theme.LuwakTokens
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * Tab MODE tepi kanan + panel mode geser (0.1.114,
 * mock disetujui conk, pilihan panah 5 + panel 4):
 * tombol MODE kanan atas pindah
 * jadi tab kecil tipis nempel tepi kanan, ujung luar
 * dipangkas miring, transparan kaca. disentuh/diklik
 * tab muncul jelas gradien merah-cyan; sesudah panel
 * ditutup dan tab tidak dipakai lagi ±3 detik, tab
 * otomatis memudar transparan lagi. Panel putih
 * transparan geser keluar-masuk dari kanan: tarik tab
 * ke kiri membuka, tarik panel ke kanan menutup,
 * lepas di tengah meluncur ke posisi terdekat; ketuk
 * tab/area gelap juga bisa. Isi 12 mode yang sama,
 * ketuk mode = editor mode itu (jalur sama, terkunci
 * saat CONNECTED lewat selectMode di MainActivity).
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
    val panelWidth = 222.dp
    val density = LocalDensity.current
    val panelWidthPx = with(density) { panelWidth.toPx() }
    val panelOffset = remember { Animatable(panelWidthPx) }
    var dragging by remember { mutableStateOf(false) }
    var awake by remember { mutableStateOf(true) }
    val scope = rememberCoroutineScope()

    // Panel meluncur mengikuti state expanded (ketuk
    // tab/scrim/baris mode), kecuali sedang ditarik.
    LaunchedEffect(expanded, panelWidthPx) {
        if (!dragging) {
            panelOffset.animateTo(if (expanded) 0f else panelWidthPx)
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
        targetValue = if (awake || expanded) 1f else 0.25f,
        label = "tabModeAlpha"
    )
    val dragState = rememberDraggableState { delta ->
        scope.launch {
            panelOffset.snapTo(
                (panelOffset.value + delta).coerceIn(0f, panelWidthPx)
            )
        }
    }
    fun settle() {
        dragging = false
        val open = panelOffset.value < panelWidthPx / 2f
        onExpandedChange(open)
        scope.launch {
            panelOffset.animateTo(if (open) 0f else panelWidthPx)
        }
        if (!open) awake = true
    }

    Box(modifier = modifier.fillMaxSize()) {
        // Area gelap saat panel terbuka/tertarik.
        if (panelOffset.value < panelWidthPx - 1f) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Color.Black.copy(
                            alpha = 0.35f *
                                (1f - panelOffset.value / panelWidthPx)
                        )
                    )
                    .clickable {
                        awake = true
                        onExpandedChange(false)
                    }
            )
        }
        // Tab MODE kecil tipis nempel tepi kanan.
        val tabShape = GenericShape { size, _ ->
            moveTo(0f, 0f)
            lineTo(size.width, size.height * 0.12f)
            lineTo(size.width, size.height * 0.88f)
            lineTo(0f, size.height)
            close()
        }
        Column(
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .padding(end = 2.dp)
                .width(16.dp)
                .height(84.dp)
                .graphicsLayer { alpha = tabAlpha }
                .clip(tabShape)
                .background(
                    if (awake || expanded) {
                        Brush.verticalGradient(
                            listOf(
                                LuwakTokens.Pink.copy(alpha = 0.75f),
                                LuwakTokens.Cyan.copy(alpha = 0.75f)
                            )
                        )
                    } else {
                        Brush.verticalGradient(
                            listOf(
                                Color.White.copy(alpha = 0.06f),
                                Color.White.copy(alpha = 0.06f)
                            )
                        )
                    },
                    tabShape
                )
                .border(
                    1.dp,
                    LuwakTokens.Gold.copy(alpha = 0.7f),
                    tabShape
                )
                .draggable(
                    state = dragState,
                    orientation = Orientation.Horizontal,
                    onDragStarted = {
                        dragging = true
                        awake = true
                    },
                    onDragStopped = { settle() }
                )
                .clickable {
                    awake = true
                    onExpandedChange(!expanded)
                }
                .semantics {
                    contentDescription =
                        tr("Pilih mode tunneling")
                }
                .padding(vertical = 6.dp),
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
        // Panel MODE putih transparan dari kanan.
        Column(
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .offset { IntOffset(panelOffset.value.roundToInt(), 0) }
                .width(panelWidth)
                .fillMaxHeight()
                .background(Color.White.copy(alpha = 0.86f))
                .draggable(
                    state = dragState,
                    orientation = Orientation.Horizontal,
                    onDragStarted = {
                        dragging = true
                        awake = true
                    },
                    onDragStopped = { settle() }
                )
                .padding(horizontal = 12.dp, vertical = 14.dp)
        ) {
            Text(
                tr("MODE"),
                color = Color(0xFF10202C),
                fontSize = 13.sp,
                fontWeight = FontWeight.ExtraBold,
                maxLines = 1,
                softWrap = false
            )
            Spacer(Modifier.height(4.dp))
            Text(
                if (isConnected) {
                    tr("Terkunci saat CONNECTED.")
                } else {
                    tr("Ketuk mode untuk membuka editornya.")
                },
                color = Color(0xFF445566),
                fontSize = 10.sp,
                maxLines = 2
            )
            Spacer(Modifier.height(6.dp))
            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
            ) {
                for (mode in TunnelMode.entries) {
                    val selected = mode == selectedMode
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                awake = true
                                onExpandedChange(false)
                                onModeSelected(mode)
                            }
                            .padding(horizontal = 3.dp, vertical = 7.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment =
                                Alignment.CenterVertically
                        ) {
                            Text(
                                if (mode.engineReady) {
                                    mode.chipLabel()
                                } else {
                                    mode.chipLabel() + " •"
                                },
                                color = if (selected) {
                                    Color(0xFF9A6A00)
                                } else {
                                    Color(0xFF10202C)
                                },
                                fontSize = 12.sp,
                                fontWeight = if (selected) {
                                    FontWeight.ExtraBold
                                } else {
                                    FontWeight.Bold
                                },
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            if (selected) {
                                Text(
                                    tr("AKTIF"),
                                    color = Color(0xFF9A6A00),
                                    fontSize = 8.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }
                        Text(
                            tr(mode.modeUse()),
                            color = Color(0xFF445566),
                            fontSize = 10.sp,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    HorizontalDivider(
                        color = Color.Black.copy(alpha = 0.12f)
                    )
                }
            }
            Spacer(Modifier.height(6.dp))
            Text(
                tr("Tarik panel ke kanan untuk menutup."),
                color = Color(0xFF445566),
                fontSize = 10.sp
            )
        }
    }
}
