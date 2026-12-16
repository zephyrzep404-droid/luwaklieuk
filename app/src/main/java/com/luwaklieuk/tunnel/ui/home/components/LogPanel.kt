package com.luwaklieuk.tunnel.ui.home.components

import com.luwaklieuk.tunnel.ui.i18n.tr

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.luwaklieuk.tunnel.core.LogKind
import com.luwaklieuk.tunnel.core.LogLine
import com.luwaklieuk.tunnel.ui.theme.LuwakTokens

/**
 * Log layar penuh (redesign 0.1.4): panel log di bawah Home
 * DIHAPUS, log pindah ke tab LOG di Home (dan halaman Logs
 * di navigasi bawah memakai komponen yang sama ini).
 * Tiap baris tampil dengan timestamp "HH:mm:ss" (LogLine
 * mengisi otomatis saat dibuat), warna mengikuti LogKind
 * (NORMAL putih, CYAN cyan, PINK pink).
 * Tombol Copy / Clear / Auto-scroll semua bekerja;
 * auto-scroll BENARAN menggulir ke baris terakhir saat
 * log bertambah (dulu toggle-nya hanya mengubah label).
 * Ekspor Log (0.1.12) menyimpan semua baris ke file .txt
 * lewat dialog simpan sistem di MainActivity
 * (ACTION_CREATE_DOCUMENT, pola yang sama dengan ekspor
 * konfig); tombol mati saat log kosong supaya tidak ada
 * file kosong yang dibuat.
 */
@Composable
fun LogTabContent(
    logs: List<LogLine>,
    autoScrollEnabled: Boolean,
    onCopyLogs: () -> Unit,
    onClearLogs: () -> Unit,
    onExportLogs: () -> Unit,
    onToggleAutoScroll: () -> Unit,
    modifier: Modifier = Modifier
) {
    val scrollState = rememberScrollState()
    LaunchedEffect(logs.size, autoScrollEnabled) {
        if (autoScrollEnabled && logs.isNotEmpty()) {
            scrollState.animateScrollTo(scrollState.maxValue)
        }
    }
    Column(modifier = modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .background(LuwakTokens.LogGradientCyanToPink, RoundedCornerShape(LuwakTokens.CardRadius))
                .goldCornerLines()
                .padding(10.dp)
                .verticalScroll(scrollState)
        ) {
            if (logs.isEmpty()) {
                Text(
                    "Belum ada log",
                    color = LuwakTokens.White,
                    fontSize = 12.sp,
                    fontFamily = FontFamily.Monospace
                )
            }
            logs.forEach { line ->
                val color = when (line.kind) {
                    LogKind.NORMAL -> LuwakTokens.White
                    LogKind.CYAN -> LuwakTokens.Cyan
                    LogKind.PINK -> LuwakTokens.Pink
                    LogKind.GREEN -> LuwakTokens.Green
                }
                Text(
                    line.displayText,
                    color = color,
                    fontSize = 12.sp,
                    fontFamily = FontFamily.Monospace
                )
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(tr("${logs.size} baris log"), color = LuwakTokens.White, fontSize = 11.sp)
        Spacer(Modifier.height(6.dp))
        // Tiga tombol satu baris: weight membagi lebar layar
        // (Auto-scroll porsi lebih besar, labelnya terpanjang).
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                onClick = onCopyLogs,
                shape = RoundedCornerShape(LuwakTokens.ButtonRadius),
                // 0.1.82: tombol primer gradasi merah-cyan
                // kayak CONNECT + outline emas + teks putih
                // (cyan penuh susah dibaca, laporan conk).
                border = BorderStroke(1.dp, LuwakTokens.Gold),
                colors = ButtonDefaults.buttonColors(
                    containerColor = Color.Transparent,
                    contentColor = LuwakTokens.White
                ),
                modifier = Modifier.weight(1f)
                    .background(
                        LuwakTokens.ConnectGradient,
                        RoundedCornerShape(LuwakTokens.ButtonRadius)
                    ),
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp)
            ) { Text(tr("Copy"), fontSize = 11.sp, maxLines = 1, softWrap = false) }
            OutlinedButton(
                onClick = onClearLogs,
                shape = RoundedCornerShape(LuwakTokens.ButtonRadius),
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp)
            ) { Text(tr("Clear"), fontSize = 11.sp, maxLines = 1, softWrap = false) }
            OutlinedButton(
                onClick = onToggleAutoScroll,
                shape = RoundedCornerShape(LuwakTokens.ButtonRadius),
                modifier = Modifier.weight(1.3f),
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp)
            ) {
                Text(
                    if (autoScrollEnabled) "Auto-scroll: ON" else "Auto-scroll: OFF",
                    fontSize = 11.sp, maxLines = 1, softWrap = false
                )
            }
        }
        Spacer(Modifier.height(6.dp))
        // Baris sendiri: empat tombol sebaris terlalu sempit
        // untuk label yang jujur di layar kecil.
        OutlinedButton(
            onClick = onExportLogs,
            enabled = logs.isNotEmpty(),
            shape = RoundedCornerShape(LuwakTokens.ButtonRadius),
            modifier = Modifier.fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp)
        ) {
            Text(
                "Ekspor Log (.txt)",
                fontSize = 11.sp, maxLines = 1, softWrap = false
            )
        }
    }
}
