package com.luwaklieuk.tunnel.ui.home.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.luwaklieuk.tunnel.ui.home.HomeUiState
import com.luwaklieuk.tunnel.ui.theme.LuwakTokens
import java.util.Locale

/**
 * Grafik trafik garis gelombang (0.1.52, mock disetujui):
 * download EMAS wajib, upload merah, ping/status cyan —
 * warna menu awal. Data dari statistik TUN nyata; belum
 * terhubung/statistik kosong = garis datar + keterangan
 * jujur, bukan gelombang karangan.
 */
@Composable
fun TrafficChartCard(
    state: HomeUiState,
    modifier: Modifier = Modifier
) {
    val downHistory = remember { mutableStateListOf<Long>() }
    val upHistory = remember { mutableStateListOf<Long>() }
    var peakDown by remember { mutableLongStateOf(0L) }
    var peakUp by remember { mutableLongStateOf(0L) }
    val stats = state.stats
    LaunchedEffect(stats, state.isConnected) {
        if (!state.isConnected) {
            downHistory.clear()
            upHistory.clear()
            peakDown = 0L
            peakUp = 0L
        } else if (stats != null) {
            downHistory.add(stats.downloadBytesPerSec)
            upHistory.add(stats.uploadBytesPerSec)
            while (downHistory.size > 60) downHistory.removeAt(0)
            while (upHistory.size > 60) upHistory.removeAt(0)
            if (stats.downloadBytesPerSec > peakDown) {
                peakDown = stats.downloadBytesPerSec
            }
            if (stats.uploadBytesPerSec > peakUp) {
                peakUp = stats.uploadBytesPerSec
            }
        }
    }
    val ipLine = when {
        !state.isConnected -> "📍 IP: — · Provider: —"
        state.tunnelIp == null -> "📍 IP: mengecek… · Provider: mengecek…"
        state.tunnelIp.isEmpty() ->
            "📍 IP: gagal dicek · Provider: gagal dicek"
        else -> "📍 IP: ${state.tunnelIp} · Provider: " +
            (state.tunnelProvider?.takeIf { it.isNotEmpty() }
                ?: "tidak diketahui")
    }
    val pingText = when {
        !state.isConnected || state.lastPingMs == null -> "Ping: —"
        state.lastPingMs < 0L -> "Ping: gagal"
        else -> "Ping: ${state.lastPingMs} ms"
    }
    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(
                LuwakTokens.InnerCard,
                RoundedCornerShape(LuwakTokens.ChipRadius)
            )
            .border(
                1.dp,
                LuwakTokens.CardBorderTintCyan,
                RoundedCornerShape(LuwakTokens.ChipRadius)
            )
            .padding(horizontal = 12.dp, vertical = 10.dp)
    ) {
        Text(
            text = "Trafik",
            color = LuwakTokens.White,
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold
        )
        Spacer(Modifier.height(6.dp))
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(72.dp)
                .background(
                    LuwakTokens.LogBackground,
                    RoundedCornerShape(10.dp)
                )
        ) {
            val maxValue = maxOf(
                downHistory.maxOrNull() ?: 0L,
                upHistory.maxOrNull() ?: 0L,
                1L
            ).toFloat()
            fun drawLine(values: List<Long>, color: androidx.compose.ui.graphics.Color) {
                if (values.size < 2) return
                val stepX = size.width / 59f
                val path = Path()
                values.forEachIndexed { index, value ->
                    val x = size.width - (values.size - 1 - index) * stepX
                    val y = size.height -
                        (value.toFloat() / maxValue) * (size.height - 8f) - 4f
                    if (index == 0) path.moveTo(x, y) else path.lineTo(x, y)
                }
                drawPath(path, color, style = Stroke(width = 3f))
            }
            drawLine(downHistory, LuwakTokens.Gold)
            drawLine(upHistory, LuwakTokens.Pink)
        }
        Spacer(Modifier.height(6.dp))
        Text(
            text = "↓ Download (emas) · ↑ Upload (merah)",
            color = LuwakTokens.Muted,
            fontSize = 11.sp,
            maxLines = 1,
            softWrap = false
        )
        Text(
            text = if (stats != null) {
                "Sekarang ↓ ${formatTrafficBytes(stats.downloadBytesPerSec)}/s" +
                    " ↑ ${formatTrafficBytes(stats.uploadBytesPerSec)}/s" +
                    " · Puncak ↓ ${formatTrafficBytes(peakDown)}/s" +
                    " ↑ ${formatTrafficBytes(peakUp)}/s"
            } else if (state.isConnected) {
                "Statistik tidak tersedia"
            } else {
                "Belum terhubung"
            },
            color = LuwakTokens.Muted,
            fontSize = 11.sp,
            maxLines = 1,
            softWrap = false
        )
        Text(
            text = if (stats != null) {
                "Total sesi ↓ ${formatTrafficBytes(stats.totalDownloadBytes)}" +
                    " · ↑ ${formatTrafficBytes(stats.totalUploadBytes)}" +
                    " · $pingText"
            } else {
                pingText
            },
            color = LuwakTokens.Cyan,
            fontSize = 11.sp,
            maxLines = 1,
            softWrap = false
        )
        Text(
            text = ipLine,
            color = LuwakTokens.Muted,
            fontSize = 11.sp,
            maxLines = 1,
            softWrap = false
        )
    }
}

private fun formatTrafficBytes(bytes: Long): String {
    if (bytes < 1024) return "$bytes B"
    val kb = bytes / 1024.0
    if (kb < 1024) return String.format(Locale.US, "%.1f KB", kb)
    val mb = kb / 1024.0
    if (mb < 1024) return String.format(Locale.US, "%.1f MB", mb)
    return String.format(Locale.US, "%.2f GB", mb / 1024.0)
}
