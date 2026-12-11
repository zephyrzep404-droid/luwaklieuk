package com.luwaklieuk.tunnel.ui.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.luwaklieuk.tunnel.core.TunnelMode
import com.luwaklieuk.tunnel.core.V2RayProtocol
import com.luwaklieuk.tunnel.core.V2RayTransport
import com.luwaklieuk.tunnel.ui.home.components.ActiveConfigCard
import com.luwaklieuk.tunnel.ui.home.components.HomeHeader
import com.luwaklieuk.tunnel.ui.home.components.HomeOptions
import com.luwaklieuk.tunnel.ui.home.components.LogPanel
import com.luwaklieuk.tunnel.ui.home.components.TunnelModeCard
import com.luwaklieuk.tunnel.ui.theme.LuwakTokens

/**
 * HomeScreen — STATELESS, hanya menyusun komponen.
 * Semua tombol di sini punya callback yang bekerja (lihat HomeViewModel
 * + MainActivity): Share / Bell / Tune, Edit/Import, gear Custom IP,
 * chip mode + sub-pilihan V2Ray, pill LIVE, CONNECT, opsi DNS/Overlay.
 * Notice tampil di bawah header kalau ada.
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
    onShareClick: () -> Unit,
    onNotificationsClick: () -> Unit,
    onTuneClick: () -> Unit,
    onToggleCustomIpSettings: () -> Unit,
    onToggleAutoScroll: () -> Unit,
    onSelectV2RayProtocol: (V2RayProtocol) -> Unit,
    onSelectV2RayTransport: (V2RayTransport) -> Unit,
    onToggleTls: () -> Unit,
    onToggleReality: () -> Unit,
    onClearNotice: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(LuwakTokens.ScreenPadding),
        verticalArrangement = Arrangement.spacedBy(LuwakTokens.CardSpacing)
    ) {
        HomeHeader(
            state = state,
            onShareClick = onShareClick,
            onNotificationsClick = onNotificationsClick,
            onTuneClick = onTuneClick
        )
        state.notice?.let { notice ->
            Text(
                text = notice,
                color = LuwakTokens.Cyan,
                modifier = Modifier.padding(horizontal = 4.dp)
            )
        }
        ActiveConfigCard(
            config = state.config,
            onEditImportClick = onEditImportClick
        )
        TunnelModeCard(
            state = state,
            onModeSelected = onModeSelected,
            onToggleCustomIp = onToggleCustomIp,
            onToggleCustomIpSettings = onToggleCustomIpSettings,
            onSelectV2RayProtocol = onSelectV2RayProtocol,
            onSelectV2RayTransport = onSelectV2RayTransport,
            onToggleTls = onToggleTls,
            onToggleReality = onToggleReality
        )
        LogPanel(
            logs = state.logs,
            buttonText = state.connectButtonText,
            isConnected = state.isConnected,
            liveText = state.liveText,
            onConnectClick = onToggleConnection,
            onToggleAutoScroll = onToggleAutoScroll
        )
        HomeOptions(
            state = state,
            onToggleCustomDns = onToggleCustomDns,
            onToggleLogOverlay = onToggleLogOverlay
        )
    }
}
