package com.luwaklieuk.tunnel.ui.logs

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.luwaklieuk.tunnel.core.LogKind
import com.luwaklieuk.tunnel.core.LogLine
import com.luwaklieuk.tunnel.ui.theme.LuwakTokens

/**
 * Halaman Logs — BUKAN placeholder lagi. Menampilkan log yang sama
 * dengan Home, dengan tombol yang bekerja: Clear, Copy, dan
 * Auto-scroll ON/OFF.
 */
@Composable
fun LogsScreen(
    logs: List<LogLine>,
    autoScrollEnabled: Boolean,
    onClearLogs: () -> Unit,
    onCopyLogs: () -> Unit,
    onToggleAutoScroll: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Logs", fontSize = 22.sp, fontWeight = FontWeight.Bold, color = LuwakTokens.White)
        // Tiga tombol HARUS muat satu baris: weight membagi
        // lebar layar (Auto-scroll dapat porsi lebih besar
        // karena labelnya paling panjang), padding isi
        // dikecilkan, teks 12sp satu baris. Dulu tanpa weight
        // tombol Auto-scroll menyempit dan teksnya membungkus
        // jadi lingkaran tinggi "Auto-s/croll:/ON" di HP user.
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                onClick = onCopyLogs,
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp)
            ) { Text("Copy Log", fontSize = 12.sp, maxLines = 1, softWrap = false) }
            OutlinedButton(
                onClick = onClearLogs,
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp)
            ) { Text("Clear Log", fontSize = 12.sp, maxLines = 1, softWrap = false) }
            OutlinedButton(
                onClick = onToggleAutoScroll,
                modifier = Modifier.weight(1.3f),
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp)
            ) {
                Text(
                    if (autoScrollEnabled) "Auto-scroll: ON" else "Auto-scroll: OFF",
                    fontSize = 12.sp, maxLines = 1, softWrap = false
                )
            }
        }
        Text("${logs.size} baris log", color = LuwakTokens.Muted, fontSize = 13.sp)
        Column(modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState())) {
            logs.forEach { line ->
                val color = when (line.kind) {
                    LogKind.NORMAL -> LuwakTokens.White
                    LogKind.CYAN -> LuwakTokens.Cyan
                    LogKind.PINK -> LuwakTokens.Pink
                }
                Text(line.text, color = color, fontSize = 12.sp)
            }
        }
    }
}
