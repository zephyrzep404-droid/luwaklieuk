package com.luwaklieuk.tunnel.ui.home.components

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.sp
import com.luwaklieuk.tunnel.ui.theme.LuwakTokens

/** Kartu 3 — Log Aktivitas VPN. Hanya menampilkan list log dari state. */
@Composable
fun LogPanel(
    logs: List<String>,
    modifier: Modifier = Modifier
) {
    SectionCard(title = "LOG AKTIVITAS VPN  •  LIVE • AUTO-SCROLL", modifier = modifier) {
        logs.forEach { line ->
            Text(line, color = LuwakTokens.Cyan, fontSize = 12.sp)
        }
        Text(
            "[02:24:05] Status: Idle • Waiting for user action...",
            color = LuwakTokens.Pink,
            fontSize = 12.sp
        )
    }
}
