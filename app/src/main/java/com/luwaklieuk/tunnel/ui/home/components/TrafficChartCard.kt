package com.luwaklieuk.tunnel.ui.home.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.luwaklieuk.tunnel.ui.home.HomeUiState
import com.luwaklieuk.tunnel.ui.i18n.tr
import com.luwaklieuk.tunnel.ui.theme.LuwakTokens

/**
 * Grafik trafik garis gelombang (0.1.52, minimalis
 * 0.1.54 mock disetujui): download EMAS wajib, upload
 * merah. Kolom bisa buka-tutup panah ⌄/⌃ (persisten di
 * HomeScreen). Isi hanya keterangan warna + IP: sebelum
 * connect IP provider sendiri, sesudah connect IP hasil
 * config/tunnel. Data statistik TUN nyata, bukan karangan.
 */
@Composable
fun TrafficChartCard(
    state: HomeUiState,
    expanded: Boolean,
    onToggleExpanded: () -> Unit,
    onRefreshIp: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    // Riwayat di holder proses (0.1.58): grafik tidak
    // kosong lagi sesudah balik dari halaman lain.
    val downHistory = TrafficHistory.down
    val upHistory = TrafficHistory.up
    val stats = state.stats
    LaunchedEffect(stats, state.isConnected) {
        if (!state.isConnected) {
            downHistory.clear()
            upHistory.clear()
        } else if (stats != null) {
            downHistory.add(stats.downloadBytesPerSec)
            upHistory.add(stats.uploadBytesPerSec)
            while (downHistory.size > 60) downHistory.removeAt(0)
            while (upHistory.size > 60) upHistory.removeAt(0)
        }
    }
    // IP + provider (0.1.72 provider tampil lagi, revisi
    // C1): sebelum connect jaringan asli, sesudah connect
    // tunnel. Provider kosong = tidak ditampilkan.
    fun providerSuffix(provider: String?): String =
        provider?.takeIf { it.isNotBlank() }
            ?.let { " · $it" } ?: ""
    val ipLine = if (state.isConnected) {
        when {
            state.tunnelIp == null -> "📍 IP: mengecek…"
            state.tunnelIp.isEmpty() -> "📍 IP: gagal dicek" +
                (state.tunnelIpError?.let { " ($it)" } ?: "")
            else -> "📍 IP: ${state.tunnelIp}" +
                providerSuffix(state.tunnelProvider)
        }
    } else {
        when {
            state.localIp == null -> "📍 IP: mengecek…"
            state.localIp.isEmpty() -> "📍 IP: gagal dicek" +
                (state.localIpError?.let { " ($it)" } ?: "")
            else -> "📍 IP: ${state.localIp}" +
                providerSuffix(state.localProvider)
        }
    }
    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(
                LuwakTokens.InnerCard,
                RoundedCornerShape(LuwakTokens.ChipRadius)
            )
            .goldCornerLines(LuwakTokens.ChipRadius)
            .padding(horizontal = 10.dp, vertical = 5.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { onToggleExpanded() },
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = tr("Trafik"),
                color = LuwakTokens.White,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = if (expanded) "⌃" else "⌄",
                color = LuwakTokens.Cyan,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold
            )
        }
        if (expanded) {
            Spacer(Modifier.height(4.dp))
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp)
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
                fun drawLine(
                    values: List<Long>,
                    color: androidx.compose.ui.graphics.Color
                ) {
                    if (values.size < 2) return
                    val stepX = size.width / 59f
                    val path = Path()
                    values.forEachIndexed { index, value ->
                        val x = size.width -
                            (values.size - 1 - index) * stepX
                        val y = size.height -
                            (value.toFloat() / maxValue) *
                            (size.height - 8f) - 4f
                        if (index == 0) {
                            path.moveTo(x, y)
                        } else {
                            path.lineTo(x, y)
                        }
                    }
                    drawPath(path, color, style = Stroke(width = 3f))
                }
                drawLine(downHistory, LuwakTokens.Gold)
                drawLine(upHistory, LuwakTokens.Pink)
            }
            Spacer(Modifier.height(4.dp))
            Text(
                text = tr("↓ Download (emas) · ↑ Upload (merah)"),
                color = LuwakTokens.Muted,
                fontSize = 10.sp,
                maxLines = 1,
                softWrap = false
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = ipLine,
                    color = LuwakTokens.Muted,
                    fontSize = 10.sp,
                    maxLines = 1,
                    softWrap = false,
                    overflow = androidx.compose.ui.text.style
                        .TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                // Refresh IP manual (0.1.68): sebelum
                // connect cek IP provider, sesudah connect
                // minta service cek ulang IP config.
                Text(
                    text = if (state.ipRefreshing) {
                        tr("↻ Mengecek…")
                    } else {
                        tr("↻ Refresh IP")
                    },
                    color = LuwakTokens.Cyan,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier.clickable {
                        if (!state.ipRefreshing) onRefreshIp()
                    }
                )
            }
        }
    }
}

/** Riwayat grafik selama proses hidup; dibersihkan
 * saat disconnect oleh LaunchedEffect di kartu. */
private object TrafficHistory {
    val down = mutableStateListOf<Long>()
    val up = mutableStateListOf<Long>()
}
