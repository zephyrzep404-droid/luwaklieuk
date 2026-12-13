package com.luwaklieuk.tunnel.ui.home.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.luwaklieuk.tunnel.ui.home.HomeUiState
import com.luwaklieuk.tunnel.ui.theme.LuwakTokens

/**
 * Baris CONNECT di atas StatsCard/LogPanel (layout disetujui user
 * dari mockup): kolom kiri checkbox Custom DNS, tengah tombol
 * CONNECT besar, kolom kanan checkbox Log Panel Overlay.
 * Fungsi toggle + CONNECT sama persis seperti sebelumnya —
 * hanya posisinya yang pindah ke atas.
 */
@Composable
fun ConnectRow(
    state: HomeUiState,
    onConnectClick: () -> Unit,
    onToggleCustomDns: () -> Unit,
    onToggleLogOverlay: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        OptionColumn(
            label = "Custom DNS",
            subLabel = "(Cloudflare)",
            checked = state.customDnsEnabled,
            onClick = onToggleCustomDns,
            modifier = Modifier.weight(1f)
        )
        ConnectButton(
            buttonText = state.connectButtonText,
            isConnected = state.isConnected,
            onClick = onConnectClick,
            modifier = Modifier.weight(2f)
        )
        OptionColumn(
            label = "Log Panel",
            subLabel = "Overlay",
            checked = state.logOverlayEnabled,
            onClick = onToggleLogOverlay,
            modifier = Modifier.weight(1f)
        )
    }
}

/**
 * Kolom opsi di sisi CONNECT: kotak centang di atas, label di
 * bawahnya. Seluruh kolom bisa diklik. Gaya kotak X/centang sama
 * seperti opsi lama di HomeOptions (referensi desain).
 */
@Composable
private fun OptionColumn(
    label: String,
    subLabel: String,
    checked: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier.clickable { onClick() },
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            if (checked) "☑" else "☒",
            color = if (checked) LuwakTokens.Cyan else LuwakTokens.Muted,
            fontSize = 22.sp,
            maxLines = 1
        )
        Text(
            label,
            color = LuwakTokens.White,
            fontSize = 11.sp,
            maxLines = 1,
            softWrap = false,
            textAlign = TextAlign.Center
        )
        Text(
            subLabel,
            color = LuwakTokens.Muted,
            fontSize = 10.sp,
            maxLines = 1,
            softWrap = false,
            textAlign = TextAlign.Center
        )
    }
}
