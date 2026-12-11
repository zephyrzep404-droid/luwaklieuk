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
import com.luwaklieuk.tunnel.ui.home.components.ConnectButton
import com.luwaklieuk.tunnel.ui.home.components.HomeHeader
import com.luwaklieuk.tunnel.ui.home.components.HomeOptions
import com.luwaklieuk.tunnel.ui.home.components.LogPanel
import com.luwaklieuk.tunnel.ui.home.components.TunnelModeCard
import com.luwaklieuk.tunnel.ui.theme.LuwakTokens

/**
 * HomeScreen — STATELESS, hanya menyusun komponen.
 *
 * Pondasi menu awal, urutan tampil (sesuai referensi):
 *   1. HomeHeader
 *   2. ActiveConfigCard
 *   3. TunnelModeCard
 *   4. LogPanel
 *   5. ConnectButton
 *   6. HomeOptions
 *
 * Jangan tambah logika di sini. State datang dari HomeUiState,
 * perubahan state lewat callback ke HomeViewModel.
 */
@Composable
fun HomeScreen(
    state: HomeUiState,
    onToggleConnection: () -> Unit,
    onModeSelected: (TunnelMode) -> Unit,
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
            selectedMode = state.selectedMode,
            onModeSelected = onModeSelected
        )

        LogPanel(logs = state.logs)

        ConnectButton(
            buttonText = state.connectButtonText,
            isConnected = state.isConnected,
            onClick = onToggleConnection
        )

        HomeOptions(
            state = state,
            onToggleCustomDns = onToggleCustomDns,
            onToggleLogOverlay = onToggleLogOverlay
        )
    }
}
