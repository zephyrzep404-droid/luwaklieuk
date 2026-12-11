package com.luwaklieuk.tunnel.ui.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.Text
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.luwaklieuk.tunnel.core.TunnelMode
import com.luwaklieuk.tunnel.core.V2RayProtocol
import com.luwaklieuk.tunnel.core.V2RayTransport
import com.luwaklieuk.tunnel.ui.home.components.ActiveConfigCard
import com.luwaklieuk.tunnel.ui.home.components.HomeHeader
import com.luwaklieuk.tunnel.ui.home.components.HomeOptions
import com.luwaklieuk.tunnel.ui.home.components.LogPanel
import com.luwaklieuk.tunnel.ui.home.components.LuwakDrawerContent
import com.luwaklieuk.tunnel.ui.home.components.TunnelModeCard
import com.luwaklieuk.tunnel.ui.theme.LuwakTokens
import com.luwaklieuk.tunnel.ui.tools.ToolsAction
import kotlinx.coroutines.launch

/**
 * HomeScreen — STATELESS (kecuali state drawer), hanya menyusun komponen.
 * Semua tombol di sini punya callback yang bekerja (lihat HomeViewModel
 * + MainActivity): Share / Bell / Tune, Edit/Import, Custom IP,
 * pill LIVE, CONNECT, opsi DNS/Overlay.
 * Notice tampil di bawah header kalau ada.
 *
 * Navigation drawer (ModalNavigationDrawer): dibuka lewat ikon garis 3
 * di header atau geser dari tepi kiri. Isinya semua mode tunneling
 * (gaya menu samping HTTP Custom) + Utilitas. Klik mode mengganti
 * mode aktif lalu drawer tertutup sendiri; klik Utilitas pindah ke
 * layar Tools (dan langsung menjalankan alat yang dipilih).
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
    onToggleAutoScroll: () -> Unit,
    onSelectV2RayProtocol: (V2RayProtocol) -> Unit,
    onSelectV2RayTransport: (V2RayTransport) -> Unit,
    onToggleTls: () -> Unit,
    onToggleReality: () -> Unit,
    onNavigateToConfig: () -> Unit,
    onNavigateToTools: (ToolsAction) -> Unit,
    modifier: Modifier = Modifier
) {
    val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    var sshExpanded by remember { mutableStateOf(false) }
    fun closeDrawer() { scope.launch { drawerState.close() } }

    ModalNavigationDrawer(
        drawerState = drawerState,
        gesturesEnabled = true,
        drawerContent = {
            LuwakDrawerContent(
                selectedMode = state.selectedMode,
                sshExpanded = sshExpanded,
                onToggleSshExpanded = { sshExpanded = !sshExpanded },
                onModeSelected = { mode ->
                    onModeSelected(mode)
                    closeDrawer()
                },
                onLuwakCloudClick = {
                    closeDrawer()
                    onNavigateToConfig()
                },
                onCheckIpClick = {
                    closeDrawer()
                    onNavigateToTools(ToolsAction.CHECK_IP)
                },
                onAutoPingClick = {
                    closeDrawer()
                    onNavigateToTools(ToolsAction.PING)
                },
                onShareNetClick = {
                    closeDrawer()
                    onNavigateToTools(ToolsAction.HOTSPOT)
                }
            )
        },
        modifier = modifier
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(LuwakTokens.ScreenPadding),
            verticalArrangement = Arrangement.spacedBy(LuwakTokens.CardSpacing)
        ) {
            HomeHeader(
                state = state,
                onMenuClick = { scope.launch { drawerState.open() } },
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
                onToggleCustomIp = onToggleCustomIp,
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
}
