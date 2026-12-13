package com.luwaklieuk.tunnel.ui.home.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.sp
import com.luwaklieuk.tunnel.core.mode.TunnelStats
import com.luwaklieuk.tunnel.ui.theme.LuwakTokens
import java.util.Locale

/**
 * Statistik kecil di bawah CONNECT (redesign 0.1.4): satu
 * baris kecepatan Download/Upload + satu baris total sesi,
 * rata tengah — dulu kartu STATISTIK DATA besar.
 *
 * JUJUR: kalau [stats] null (belum terhubung, atau
 * tun2socks native tidak jalan sehingga tidak ada counter),
 * angka tampil "—" — tidak ada angka contoh.
 */
@Composable
fun StatsCard(
    stats: TunnelStats?,
    isConnected: Boolean,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = if (stats != null) {
                "Download ${formatBytes(stats.downloadBytesPerSec)}/s • " +
                    "Upload ${formatBytes(stats.uploadBytesPerSec)}/s"
            } else {
                "Download — • Upload —"
            },
            color = LuwakTokens.Muted,
            fontSize = 13.sp,
            maxLines = 1,
            softWrap = false,
            textAlign = TextAlign.Center
        )
        Text(
            text = when {
                stats != null ->
                    "Total sesi: ↓ ${formatBytes(stats.totalDownloadBytes)} • " +
                        "↑ ${formatBytes(stats.totalUploadBytes)}"
                isConnected -> "Statistik tidak tersedia — tun2socks native tidak jalan"
                else -> "Belum terhubung"
            },
            color = LuwakTokens.Muted,
            fontSize = 12.sp,
            maxLines = 1,
            softWrap = false,
            textAlign = TextAlign.Center
        )
    }
}

/** Format byte manusiawi: B / KB / MB / GB, 1 angka desimal. */
private fun formatBytes(bytes: Long): String {
    if (bytes < 1024) return "$bytes B"
    val kb = bytes / 1024.0
    if (kb < 1024) return String.format(Locale.US, "%.1f KB", kb)
    val mb = kb / 1024.0
    if (mb < 1024) return String.format(Locale.US, "%.1f MB", mb)
    val gb = mb / 1024.0
    return String.format(Locale.US, "%.2f GB", gb)
}
