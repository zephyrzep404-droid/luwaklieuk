package com.luwaklieuk.tunnel.ui.home.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.luwaklieuk.tunnel.core.mode.TunnelStats
import com.luwaklieuk.tunnel.ui.theme.LuwakTokens
import java.util.Locale

/**
 * Kartu Statistik Data di Home: kecepatan download/upload
 * live + total data sesi koneksi ini, dari counter native
 * hev lewat TunnelLogBus.stats (polling 1 detik di service).
 *
 * JUJUR: kalau [stats] null (belum terhubung, atau
 * tun2socks native tidak jalan sehingga tidak ada counter),
 * semua angka tampil "—" — tidak ada angka contoh.
 */
@Composable
fun StatsCard(
    stats: TunnelStats?,
    isConnected: Boolean,
    modifier: Modifier = Modifier
) {
    SectionCard(
        title = "STATISTIK DATA",
        modifier = modifier,
        backgroundBrush = LuwakTokens.CardGradientPinkToCyan
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text("↓ Download", color = LuwakTokens.Cyan, fontSize = 13.sp, fontWeight = FontWeight.Bold)
            Text(
                text = stats?.let { "${formatBytes(it.downloadBytesPerSec)}/s" } ?: "—",
                color = LuwakTokens.White,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text("Total download sesi ini", color = LuwakTokens.Muted, fontSize = 12.sp)
            Text(
                text = stats?.let { formatBytes(it.totalDownloadBytes) } ?: "—",
                color = LuwakTokens.Muted,
                fontSize = 12.sp
            )
        }
        Spacer(Modifier.height(6.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text("↑ Upload", color = LuwakTokens.Pink, fontSize = 13.sp, fontWeight = FontWeight.Bold)
            Text(
                text = stats?.let { "${formatBytes(it.uploadBytesPerSec)}/s" } ?: "—",
                color = LuwakTokens.White,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text("Total upload sesi ini", color = LuwakTokens.Muted, fontSize = 12.sp)
            Text(
                text = stats?.let { formatBytes(it.totalUploadBytes) } ?: "—",
                color = LuwakTokens.Muted,
                fontSize = 12.sp
            )
        }
        if (stats == null) {
            Spacer(Modifier.height(6.dp))
            Text(
                text = if (isConnected) {
                    "Statistik tidak tersedia — tun2socks native tidak jalan"
                } else {
                    "Belum terhubung"
                },
                color = LuwakTokens.Muted,
                fontSize = 12.sp
            )
        }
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
