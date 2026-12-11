package com.luwaklieuk.tunnel.ui.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.luwaklieuk.tunnel.core.TunnelMode
import com.luwaklieuk.tunnel.ui.home.components.ActiveConfigCard
import com.luwaklieuk.tunnel.ui.home.components.HomeHeader
import com.luwaklieuk.tunnel.ui.home.components.HomeOptions
import com.luwaklieuk.tunnel.ui.home.components.LogPanel
import com.luwaklieuk.tunnel.ui.home.components.TunnelModeCard
import com.luwaklieuk.tunnel.ui.theme.LuwakTokens

/**
 * HomeScreen — STATELESS, hanya menyusun komponen.
 * Urutan tampil, sesuai gambar referensi:
 *   1. HomeHeader (logo, judul, DISCONNECTED, 3 ikon)
 *   2. ActiveConfigCard
 *   3. TunnelModeCard (Custom IP + chip mode yang bisa diklik)
 *   4. LogPanel — SUDAH termasuk tombol CONNECT di dalam kartu yang sama
 *   5. HomeOptions (DNS / Log Overlay + pill Current Tunnel Mode)
 * Jangan tambah logika di sini.
 */
@Composable
fun HomeScreen(
    state: HomeUiState,
    onToggleConnection: () -> Unit,
    onModeSelected: (TunnelMode) -> Unit,
    onToggleCustomIp: () -> Unit,
    onToggleCustomDns: () -> Unit,
    onToggleLogOverlay: () -> Unit,
    onEditImportClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(LuwakTokens.ScreenPadding),
        verticalArrangement = Arrangement.spacedBy(LuwakTokens.CardSpacing)
    ) {
        HomeHeader(state = state)

        ActiveConfigCard(
            config = state.config,
            onEditImportClick = onEditImportClick
        )

        TunnelModeCard(
            customIp = state.config.customIp,
            customIpEnabled = state.customIpEnabled,
            selectedMode = state.selectedMode,
            onModeSelected = onModeSelected,
            onToggleCustomIp = onToggleCustomIp
        )

        LogPanel(
            logs = state.logs,
            buttonText = state.connectButtonText,
            isConnected = state.isConnected,
            onConnectClick = onToggleConnection
        )

        HomeOptions(
            state = state,
            onToggleCustomDns = onToggleCustomDns,
            onToggleLogOverlay = onToggleLogOverlay
        )
    }
}
