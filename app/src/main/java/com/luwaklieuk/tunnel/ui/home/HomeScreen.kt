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
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.luwaklieuk.tunnel.core.LogKind
import com.luwaklieuk.tunnel.core.LogLine
import com.luwaklieuk.tunnel.core.TunnelMode
import com.luwaklieuk.tunnel.core.V2RayProtocol
import com.luwaklieuk.tunnel.core.V2RayTransport
import com.luwaklieuk.tunnel.ui.home.components.ActiveConfigCard
import com.luwaklieuk.tunnel.ui.home.components.ConnectRow
import com.luwaklieuk.tunnel.ui.home.components.HomeHeader
import com.luwaklieuk.tunnel.ui.home.components.HomeOptions
import com.luwaklieuk.tunnel.ui.home.components.LogPanel
import com.luwaklieuk.tunnel.ui.home.components.StatsCard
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
            // Panel log mini BENARAN (hanya di dalam aplikasi, tanpa
            // izin system overlay / SYSTEM_ALERT_WINDOW). Muncul hanya
            // saat state.logOverlayEnabled == true; membaca state.logs
            // langsung, jadi ikut update otomatis setiap log berubah.
            if (state.logOverlayEnabled) {
                LogOverlayPanel(logs = state.logs)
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
            // CONNECT di atas, diapit kolom Custom DNS (kiri) dan
            // Log Panel Overlay (kanan) — layout dari mockup yang
            // disetujui user.
            ConnectRow(
                state = state,
                onConnectClick = onToggleConnection,
                onToggleCustomDns = onToggleCustomDns,
                onToggleLogOverlay = onToggleLogOverlay
            )
            StatsCard(
                stats = state.stats,
                isConnected = state.isConnected
            )
            LogPanel(
                logs = state.logs,
                liveText = state.liveText,
                onToggleAutoScroll = onToggleAutoScroll
            )
            HomeOptions(state = state)
        }
    }
}

/**
 * LogOverlayPanel — panel log mini yang menempel di Home, BUKAN
 * overlay sistem: ini kartu biasa di dalam Column Home (scroll
 * bersama konten), jadi tidak butuh izin SYSTEM_ALERT_WINDOW dan
 * tidak pernah menutupi tombol CONNECT (posisinya di atas
 * ActiveConfigCard/LogPanel). Menampilkan 5 baris log TERAKHIR
 * dari state.logs; warna teks mengikuti LogKind persis seperti
 * LogPanel (NORMAL putih, CYAN cyan, PINK pink). Saat log kosong,
 * menampilkan satu baris "Belum ada log".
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
                Text(line.text, color = color, fontSize = 12.sp)
            }
        }
    }
}
