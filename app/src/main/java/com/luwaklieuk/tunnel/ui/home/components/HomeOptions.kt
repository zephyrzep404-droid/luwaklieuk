package com.luwaklieuk.tunnel.ui.home.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.sp
import com.luwaklieuk.tunnel.ui.home.HomeUiState
import com.luwaklieuk.tunnel.ui.theme.LuwakTokens

/** Bagian bawah Home: opsi DNS / log + info mode saat ini. */
@Composable
fun HomeOptions(
    state: HomeUiState,
    onToggleCustomDns: () -> Unit,
    onToggleLogOverlay: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Checkbox(
                checked = state.customDnsEnabled,
                onCheckedChange = { onToggleCustomDns() }
            )
            Text("Custom DNS (Cloudflare)", color = LuwakTokens.White, fontSize = 13.sp)
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Checkbox(
                checked = state.logOverlayEnabled,
                onCheckedChange = { onToggleLogOverlay() }
            )
            Text("Log Panel Overlay", color = LuwakTokens.White, fontSize = 13.sp)
        }
        Text(
            state.config.currentTunnelModeText,
            color = LuwakTokens.Muted,
            fontSize = 13.sp
        )
    }
}
