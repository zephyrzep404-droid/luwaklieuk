package com.luwaklieuk.tunnel.ui.home.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Description
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.luwaklieuk.tunnel.core.TunnelConfig
import com.luwaklieuk.tunnel.ui.theme.LuwakTokens

/**
 * Kartu 1 — Active Configuration, sesuai referensi: inner card + tombol Edit/Import.
 *
 * Perbaikan dari tes APK di HP user: kartu ini tampil JAUH lebih
 * tinggi dari isinya (ruang kosong besar, tombol Edit/Import
 * terdesak keluar layar). Penyebabnya: baris dalam memakai
 * Arrangement.SpaceBetween tanpa weight — teks nama file +
 * tombol lebih lebar dari layar, tombol terdorong keluar.
 * Sekarang kolom teks memakai weight(1f) + maxLines=1 dengan
 * ellipsis, tombol selalu muat, dan tinggi kartu mengikuti isi
 * (tidak ada tinggi tetap / scroll di dalam kartu).
 *
 * Config KOSONG: kalau belum ada config impor, kartu menampilkan
 * "Belum ada config" — dulu di sini tampil config contoh
 * SG-VIP-LUWAK dari gambar referensi seolah-olah itu config asli.
 */
@Composable
fun ActiveConfigCard(
    config: TunnelConfig?,
    onEditImportClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    SectionCard(
        title = "ACTIVE CONFIGURATION",
        modifier = modifier,
        background = LuwakTokens.CardTintCyan,
        border = LuwakTokens.CardBorderTintCyan,
        backgroundBrush = LuwakTokens.CardGradientCyanToPink
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(LuwakTokens.InnerGradientCyanToPink, RoundedCornerShape(12.dp))
                .border(1.dp, LuwakTokens.CardBorderTintCyan, RoundedCornerShape(12.dp))
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Kolom teks dapat weight(1f) PENUH (fill=true) dan
            // tombol padding-nya dikecilkan, supaya nama config
            // terbaca utuh — dulu terpotong "config-man..." dan
            // "SSH + Websoc..." di HP user karena baris teks
            // memakai weight(1f, fill=false).
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .background(LuwakTokens.Card, RoundedCornerShape(8.dp)),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Filled.Description, contentDescription = "Config file", tint = LuwakTokens.Muted)
            }
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(start = 12.dp)
            ) {
                if (config == null) {
                    Text(
                        "Belum ada config",
                        fontWeight = FontWeight.Bold,
                        color = LuwakTokens.White,
                        fontSize = 15.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        "Import file .lwk / .hc / .dark atau isi manual",
                        color = LuwakTokens.Muted,
                        fontSize = 13.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                } else {
                    Text(
                        config.fileName,
                        fontWeight = FontWeight.Bold,
                        color = LuwakTokens.White,
                        fontSize = 15.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    val expired = config.expiredInDays?.let { " • Expired: ${it}d" } ?: ""
                    Text(
                        "${config.protocol}$expired",
                        color = LuwakTokens.Muted,
                        fontSize = 13.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            OutlinedButton(
                onClick = onEditImportClick,
                colors = ButtonDefaults.outlinedButtonColors(contentColor = LuwakTokens.White),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                modifier = Modifier.padding(start = 8.dp)
            ) {
                Text(
                    if (config == null) "Import" else "Edit/Import",
                    fontSize = 13.sp,
                    maxLines = 1,
                    softWrap = false
                )
            }
        }
    }
}
