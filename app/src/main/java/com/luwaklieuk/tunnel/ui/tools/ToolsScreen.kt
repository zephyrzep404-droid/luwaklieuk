package com.luwaklieuk.tunnel.ui.tools

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.luwaklieuk.tunnel.ui.theme.LuwakTokens

/**
 * Halaman Tools — BUKAN placeholder lagi. Semua tombol bekerja
 * lewat ToolsViewModel: Per-app VPN, Hotspot, Ping, Check IP,
 * Test DNS, Clear Cache.
 * initialAction: kalau halaman dibuka dari drawer Home dengan
 * satu alat dipilih (Pencari IP / Auto Ping / Share Net), alat
 * itu langsung dijalankan sekali saat halaman muncul.
 */
@Composable
fun ToolsScreen(
    modifier: Modifier = Modifier,
    viewModel: ToolsViewModel = viewModel(),
    initialAction: ToolsAction? = null,
    onActionConsumed: () -> Unit = {}
) {
    val state by viewModel.uiState.collectAsState()
    LaunchedEffect(initialAction) {
        if (initialAction != null) {
            viewModel.runAction(initialAction)
            onActionConsumed()
        }
    }
    Column(modifier = modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Tools", fontSize = 22.sp, fontWeight = FontWeight.Bold, color = LuwakTokens.White)
        state.notice?.let { Text(it, color = LuwakTokens.Cyan, fontSize = 13.sp) }
        Button(onClick = viewModel::togglePerAppVpn, modifier = Modifier.fillMaxWidth()) {
            Text(if (state.perAppVpnEnabled) "Per-app VPN: ON — ketuk untuk OFF" else "Per-app VPN: OFF — ketuk untuk ON")
        }
        Button(onClick = viewModel::toggleHotspot, modifier = Modifier.fillMaxWidth()) {
            Text(if (state.hotspotEnabled) "Hotspot Sharing: ON — ketuk untuk OFF" else "Hotspot Sharing: OFF — ketuk untuk ON")
        }
        OutlinedButton(onClick = viewModel::runPing, modifier = Modifier.fillMaxWidth()) {
            Text("Ping Test" + (state.lastPingMs?.let { " — ${it}ms" } ?: ""))
        }
        OutlinedButton(onClick = viewModel::checkIp, modifier = Modifier.fillMaxWidth()) {
            Text("Check IP — ${state.lastIp}")
        }
        OutlinedButton(onClick = viewModel::testDns, modifier = Modifier.fillMaxWidth()) {
            Text("Test DNS — ${state.lastDns}")
        }
        OutlinedButton(onClick = viewModel::clearCache, modifier = Modifier.fillMaxWidth()) {
            Text("Clear Cache")
        }
    }
}
