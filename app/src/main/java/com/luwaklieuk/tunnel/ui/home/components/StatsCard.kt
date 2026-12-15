package com.luwaklieuk.tunnel.ui.home.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.luwaklieuk.tunnel.core.mode.TunnelStats
import com.luwaklieuk.tunnel.ui.theme.LuwakTokens
import java.util.Locale

/**
 * Statistik Download/Upload kecil ramping tepat di bawah
 * baris status+CONNECT (0.1.40, mock home-mode4): dua kotak
 * mini berdampingan, bukan kartu besar di bawah ringkasan
 * seperti dulu. Satu baris kecil total sesi/status di
 * bawahnya.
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
    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            StatColumn(
                label = "↓ Download",
                value = stats?.let { "${formatBytes(it.downloadBytesPerSec)}/s" } ?: "—",
                accent = LuwakTokens.Cyan,
                border = LuwakTokens.CardBorderTintCyan,
                modifier = Modifier.weight(1f)
            )
            StatColumn(
                label = "↑ Upload",
                value = stats?.let { "${formatBytes(it.uploadBytesPerSec)}/s" } ?: "—",
                accent = LuwakTokens.Pink,
                border = LuwakTokens.CardBorderTintPink,
                modifier = Modifier.weight(1f)
            )
        }
        Spacer(Modifier.height(4.dp))
        Text(
            text = when {
                stats != null ->
                    "Total sesi: ↓ ${formatBytes(stats.totalDownloadBytes)} • " +
                        "↑ ${formatBytes(stats.totalUploadBytes)}"
                isConnected -> "Statistik tidak tersedia — tun2socks native tidak jalan"
                else -> "Belum terhubung"
            },
            color = LuwakTokens.Muted,
            fontSize = 10.sp,
            maxLines = 1,
            softWrap = false,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth()
        )
    }
}

@Composable
private fun StatColumn(
    label: String,
    value: String,
    accent: Color,
    border: Color,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .background(LuwakTokens.InnerCard, RoundedCornerShape(LuwakTokens.ChipRadius))
            .border(1.dp, border, RoundedCornerShape(LuwakTokens.ChipRadius))
            .padding(horizontal = 8.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = label,
            color = accent,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            softWrap = false
        )
        Text(
            text = value,
            color = LuwakTokens.White,
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            softWrap = false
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
