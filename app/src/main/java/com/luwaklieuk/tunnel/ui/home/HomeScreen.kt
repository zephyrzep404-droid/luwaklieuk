package com.luwaklieuk.tunnel.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.luwaklieuk.tunnel.core.LogKind
import com.luwaklieuk.tunnel.core.LogLine
import com.luwaklieuk.tunnel.core.TunnelMode
import com.luwaklieuk.tunnel.core.V2RayProtocol
import com.luwaklieuk.tunnel.core.V2RayTransport
import com.luwaklieuk.tunnel.ui.home.components.ConfigSummary
import com.luwaklieuk.tunnel.ui.home.components.ConnectButton
import com.luwaklieuk.tunnel.ui.home.components.HomeHeader
import com.luwaklieuk.tunnel.ui.home.components.HomeTab
import com.luwaklieuk.tunnel.ui.home.components.ImportExportRow
import com.luwaklieuk.tunnel.ui.home.components.LogTabContent
import com.luwaklieuk.tunnel.ui.home.components.LuwakDrawerContent
import com.luwaklieuk.tunnel.ui.home.components.ModeChipsGrid
import com.luwaklieuk.tunnel.ui.home.components.SshLogTabs
import com.luwaklieuk.tunnel.ui.home.components.StatsCard
import com.luwaklieuk.tunnel.ui.home.components.V2RayOptions
import com.luwaklieuk.tunnel.ui.theme.LuwakTokens
import com.luwaklieuk.tunnel.ui.tools.ToolsAction
import kotlinx.coroutines.launch

/**
 * HomeScreen 0.1.5 — STATELESS kecuali state drawer + tab
 * SSH/LOG. Navigasi bawah Home/Config/Logs/Tools DIHAPUS
 * (permintaan user, polos): Config/Daftar Server lewat
 * drawer + Impor, Tools lewat drawer UTILITAS + titik tiga,
 * Notifikasi lewat titik tiga, log lewat tab LOG.
 *
 * Tab SSH (urutan 0.1.5): baris Impor/Ekspor Konfig (naik ke
 * bekas posisi kartu KONFIG AKTIF yang dihapus), label MODE
 * TUNNELING + SEMUA 12 mode chip kecil 3x4, ringkasan config
 * (Server/SNI/Payload/Custom IP), sub-pilihan V2Ray (kalau
 * mode V2Ray), tombol CONNECT besar, statistik kecil.
 * Panel log mini opt-in (toggle drawer) di paling bawah.
 *
 * Drawer garis tiga: MENU (Luwak Cloud, Daftar Server,
 * Buat/Edit Konfig, Impor/Ekspor Konfig), PENGATURAN
 * (Custom DNS + Log Panel Overlay toggle, Per-app VPN,
 * Hotspot), UTILITAS (Pencari IP, Auto Ping, Share Net,
 * Ping, Check IP, Test DNS, Clear Cache).
 */
@Composable
fun HomeScreen(
    state: HomeUiState,
    onToggleConnection: () -> Unit,
    onModeSelected: (TunnelMode) -> Unit,
    onToggleCustomIp: () -> Unit,
    onToggleCustomDns: () -> Unit,
    onToggleLogOverlay: () -> Unit,
    onImportClick: () -> Unit,
    onExportClick: () -> Unit,
    onShareClick: () -> Unit,
    onNotificationsClick: () -> Unit,
    onTuneClick: () -> Unit,
    onToggleAutoScroll: () -> Unit,
    onCopyLogs: () -> Unit,
    onClearLogs: () -> Unit,
    onSelectV2RayProtocol: (V2RayProtocol) -> Unit,
    onSelectV2RayTransport: (V2RayTransport) -> Unit,
    onToggleTls: () -> Unit,
    onToggleReality: () -> Unit,
    onNavigateToConfig: () -> Unit,
    onNavigateToTools: (ToolsAction) -> Unit,
    onOpenTools: () -> Unit,
    modifier: Modifier = Modifier
) {
    val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    var homeTab by remember { mutableStateOf(HomeTab.SSH) }
    fun closeDrawer() { scope.launch { drawerState.close() } }
    fun drawerAction(action: () -> Unit) {
        closeDrawer()
        action()
    }

    ModalNavigationDrawer(
        drawerState = drawerState,
        gesturesEnabled = true,
        drawerContent = {
            LuwakDrawerContent(
                customDnsEnabled = state.customDnsEnabled,
                onToggleCustomDns = onToggleCustomDns,
                logOverlayEnabled = state.logOverlayEnabled,
                onToggleLogOverlay = onToggleLogOverlay,
                onLuwakCloudClick = { drawerAction(onNavigateToConfig) },
                onServerListClick = { drawerAction(onNavigateToConfig) },
                onCreateEditConfigClick = { drawerAction(onNavigateToConfig) },
                onImportClick = { drawerAction(onImportClick) },
                onExportClick = { drawerAction(onExportClick) },
                onPerAppVpnClick = { drawerAction(onOpenTools) },
                onHotspotClick = { drawerAction { onNavigateToTools(ToolsAction.HOTSPOT) } },
                onCheckIpClick = { drawerAction { onNavigateToTools(ToolsAction.CHECK_IP) } },
                onAutoPingClick = { drawerAction { onNavigateToTools(ToolsAction.PING) } },
                onShareNetClick = { drawerAction { onNavigateToTools(ToolsAction.HOTSPOT) } },
                onPingClick = { drawerAction { onNavigateToTools(ToolsAction.PING) } },
                onTestDnsClick = { drawerAction { onNavigateToTools(ToolsAction.TEST_DNS) } },
                onClearCacheClick = { drawerAction { onNavigateToTools(ToolsAction.CLEAR_CACHE) } }
            )
        },
        modifier = modifier
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(LuwakTokens.ScreenPadding)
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
                    fontSize = 13.sp,
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp)
                )
            }
            Spacer(Modifier.height(8.dp))
            SshLogTabs(selected = homeTab, onSelect = { homeTab = it })
            Spacer(Modifier.height(12.dp))

            when (homeTab) {
                HomeTab.SSH -> Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    // Impor/Ekspor naik ke bekas posisi kartu
                    // KONFIG AKTIF (dihapus 0.1.5, permintaan user).
                    ImportExportRow(
                        onImportClick = onImportClick,
                        onExportClick = onExportClick
                    )
                    ModeChipsGrid(
                        selectedMode = state.selectedMode,
                        onModeSelected = onModeSelected
                    )
                    ConfigSummary(
                        state = state,
                        onToggleCustomIp = onToggleCustomIp
                    )
                    if (state.selectedMode == TunnelMode.V2RAY) {
                        V2RayOptions(
                            state = state,
                            onSelectV2RayProtocol = onSelectV2RayProtocol,
                            onSelectV2RayTransport = onSelectV2RayTransport,
                            onToggleTls = onToggleTls,
                            onToggleReality = onToggleReality
                        )
                    }
                    ConnectButton(
                        buttonText = state.connectButtonText,
                        isConnected = state.isConnected,
                        onClick = onToggleConnection,
                        modifier = Modifier.fillMaxWidth()
                    )
                    StatsCard(
                        stats = state.stats,
                        isConnected = state.isConnected
                    )
                    // Panel log mini opt-in (toggle drawer
                    // PENGATURAN): kartu di dalam Home, BUKAN
                    // overlay sistem, tanpa izin khusus. Di
                    // paling bawah supaya tidak menggeser urutan
                    // utama tab SSH saat dinyalakan.
                    if (state.logOverlayEnabled) {
                        LogOverlayPanel(logs = state.logs)
                    }
                    // Bawah lega/kosong sesuai mockup — panel
                    // log lama di sini sudah pindah ke tab LOG.
                    Spacer(Modifier.height(24.dp))
                }
                HomeTab.LOG -> LogTabContent(
                    logs = state.logs,
                    autoScrollEnabled = state.autoScrollEnabled,
                    onCopyLogs = onCopyLogs,
                    onClearLogs = onClearLogs,
                    onToggleAutoScroll = onToggleAutoScroll,
                    modifier = Modifier.fillMaxSize()
                )
            }
        }
    }
}

/**
 * LogOverlayPanel — panel log mini opt-in di tab SSH (toggle
 * di drawer PENGATURAN), BUKAN overlay sistem: kartu biasa
 * di dalam scroll Home, tanpa izin SYSTEM_ALERT_WINDOW.
 * Menampilkan 5 baris log TERAKHIR dengan timestamp.
 */
@Composable
private fun LogOverlayPanel(
    logs: List<LogLine>,
    modifier: Modifier = Modifier
) {
    val lastLogs = logs.takeLast(5)
    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(LuwakTokens.CardTintPink, RoundedCornerShape(LuwakTokens.CardRadius))
            .border(1.dp, LuwakTokens.CardBorderTintPink, RoundedCornerShape(LuwakTokens.CardRadius))
            .padding(LuwakTokens.CardPadding)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "LOG OVERLAY",
                color = LuwakTokens.Cyan,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                softWrap = false
            )
            Text(
                text = "5 TERAKHIR",
                color = LuwakTokens.Muted,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                softWrap = false
            )
        }
        Spacer(Modifier.height(8.dp))
        if (lastLogs.isEmpty()) {
            Text(
                text = "Belum ada log",
                color = LuwakTokens.Muted,
                fontSize = 12.sp
            )
        } else {
            lastLogs.forEach { line ->
                val color = when (line.kind) {
                    LogKind.NORMAL -> LuwakTokens.White
                    LogKind.CYAN -> LuwakTokens.Cyan
                    LogKind.PINK -> LuwakTokens.Pink
                }
                Text(
                    line.displayText,
                    color = color,
                    fontSize = 12.sp,
                    fontFamily = FontFamily.Monospace
                )
            }
        }
    }
}
