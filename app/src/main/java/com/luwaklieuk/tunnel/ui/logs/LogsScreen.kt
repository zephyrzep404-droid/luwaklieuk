package com.luwaklieuk.tunnel.ui.logs

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.luwaklieuk.tunnel.core.LogLine
import com.luwaklieuk.tunnel.ui.home.components.LogTabContent
import com.luwaklieuk.tunnel.ui.theme.LuwakTokens

/**
 * Halaman Logs (navigasi bawah) — log yang sama dengan tab
 * LOG di Home, memakai komponen LogTabContent yang sama:
 * timestamp per baris, Copy/Clear/Auto-scroll bekerja.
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
    Column(modifier = modifier.fillMaxSize().padding(16.dp)) {
        Text("Logs", fontSize = 22.sp, fontWeight = FontWeight.Bold, color = LuwakTokens.White)
        Spacer(Modifier.height(12.dp))
        LogTabContent(
            logs = logs,
            autoScrollEnabled = autoScrollEnabled,
            onCopyLogs = onCopyLogs,
            onClearLogs = onClearLogs,
            onToggleAutoScroll = onToggleAutoScroll,
            modifier = Modifier.fillMaxSize()
        )
    }
}
