package com.luwaklieuk.tunnel

import android.app.Activity
import android.content.Intent
import android.net.VpnService
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.List
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.viewmodel.compose.viewModel
import com.luwaklieuk.tunnel.ui.config.ConfigScreen
import com.luwaklieuk.tunnel.core.LogKind
import com.luwaklieuk.tunnel.core.LogLine
import com.luwaklieuk.tunnel.core.config.LuwakConfig
import com.luwaklieuk.tunnel.core.mode.TunnelLogBus
import com.luwaklieuk.tunnel.service.LuwakVpnService
import com.luwaklieuk.tunnel.ui.config.ConfigViewModel
import com.luwaklieuk.tunnel.ui.home.HomeScreen
import com.luwaklieuk.tunnel.ui.home.components.NebulaBackground
import com.luwaklieuk.tunnel.ui.home.components.SplashScreen
import kotlinx.coroutines.delay
import com.luwaklieuk.tunnel.ui.theme.LuwakTokens
import com.luwaklieuk.tunnel.ui.home.HomeViewModel
import com.luwaklieuk.tunnel.ui.logs.LogsScreen
import com.luwaklieuk.tunnel.ui.theme.LuwaklieukTheme
import com.luwaklieuk.tunnel.ui.tools.ToolsAction
import com.luwaklieuk.tunnel.ui.tools.ToolsScreen

enum class BottomTab(val label: String, val icon: ImageVector) {
    HOME("Home", Icons.Filled.Home),
    CONFIG("Config", Icons.Filled.Description),
    LOGS("Logs", Icons.Filled.List),
    TOOLS("Tools", Icons.Filled.Build)
}

/**
 * MainActivity — wiring SEMUA tombol.
 * - Bottom nav: pindah tab (semua tab sekarang berisi layar nyata).
 * - Header Share/Bell/Tune: lewat HomeViewModel (notice + log).
 * - Edit/Import: pindah ke tab Config.
 * - Tune: pindah ke tab Tools.
 * - Import File: file picker (GetContent) -> baca bytes ->
 *   ConfigViewModel.importFile(nama, bytes) -> pindah ke Config.
 * - Notice dari Home tampil sebagai Snackbar, lalu dibersihkan.
 */
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            LuwaklieukTheme {
                var tab by remember { mutableStateOf(BottomTab.HOME) }
                val homeViewModel: HomeViewModel = viewModel()
                val configViewModel: ConfigViewModel = viewModel()
                val homeState by homeViewModel.uiState.collectAsState()
                val configState by configViewModel.uiState.collectAsState()

                // Config impor (.lwk/.hc/.dtunnel) / manual diteruskan
                // ke HomeViewModel supaya CONNECT memakai akun asli.
                LaunchedEffect(configState.activeConfig) {
                    homeViewModel.setActiveConfig(configState.activeConfig)
                }
                val snackbarHostState = remember { SnackbarHostState() }
                val context = LocalContext.current

                // Alat Tools yang dipilih dari drawer Home
                // (Pencari IP / Auto Ping / Share Net): dijalankan
                // sekali saat tab Tools dibuka, lalu dibersihkan.
                var toolsAction by remember { mutableStateOf<ToolsAction?>(null) }

                val importLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.GetContent()
                ) { uri ->
                    if (uri != null) {
                        val bytes = context.contentResolver.openInputStream(uri)?.readBytes() ?: ByteArray(0)
                        val name = uri.lastPathSegment?.substringAfterLast('/') ?: "imported.hc"
                        configViewModel.importFile(name, bytes)
                        tab = BottomTab.CONFIG
                    }
                }

                // CONNECT -> minta izin VpnService.prepare, lalu jalankan LuwakVpnService.
                var pendingConfig by remember { mutableStateOf<LuwakConfig?>(null) }
                val prepareLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.StartActivityForResult()
                ) { result ->
                    val config = pendingConfig
                    pendingConfig = null
                    if (result.resultCode == Activity.RESULT_OK && config != null) {
                        startVpnService(config)
                    } else {
                        TunnelLogBus.emit(LogLine("Connection failed: izin VPN ditolak", LogKind.PINK))
                        TunnelLogBus.setConnected(false)
                    }
                }
                LaunchedEffect(Unit) {
                    homeViewModel.connectRequest.collect { config ->
                        val prepareIntent = VpnService.prepare(context)
                        if (prepareIntent == null) {
                            startVpnService(config)
                        } else {
                            pendingConfig = config
                            prepareLauncher.launch(prepareIntent)
                        }
                    }
                }
                LaunchedEffect(Unit) {
                    homeViewModel.disconnectRequest.collect {
                        context.stopService(Intent(context, LuwakVpnService::class.java))
                        TunnelLogBus.setConnected(false)
                    }
                }

                homeState.notice?.let { notice ->
                    LaunchedEffect(notice) {
                        snackbarHostState.showSnackbar(notice)
                        homeViewModel.clearNotice()
                    }
                }

                // Splash screen (seperti HTTP Custom): tampil
                // ~1.5 detik saat aplikasi pertama dibuka, lalu
                // masuk ke menu Home.
                var showSplash by remember { mutableStateOf(true) }
                LaunchedEffect(Unit) {
                    delay(1500)
                    showSplash = false
                }
                if (showSplash) {
                    SplashScreen()
                } else {
                NebulaBackground {
                Scaffold(
                    modifier = Modifier.fillMaxSize(),
                    containerColor = Color.Transparent,
                    snackbarHost = { SnackbarHost(snackbarHostState) },
                    bottomBar = {
                        NavigationBar(
                            containerColor = LuwakTokens.Background
                        ) {
                            BottomTab.entries.forEach { item ->
                                NavigationBarItem(
                                    selected = tab == item,
                                    onClick = { tab = item },
                                    label = { Text(item.label) },
                                    icon = { Icon(item.icon, contentDescription = item.label) },
                                    colors = NavigationBarItemDefaults.colors(
                                        selectedIconColor = LuwakTokens.Cyan,
                                        selectedTextColor = LuwakTokens.Cyan,
                                        unselectedIconColor = LuwakTokens.Muted,
                                        unselectedTextColor = LuwakTokens.Muted,
                                        indicatorColor = LuwakTokens.InnerCard
                                    )
                                )
                            }
                        }
                    }
                ) { innerPadding ->
                    val modifier = Modifier.padding(innerPadding)
                    when (tab) {
                        BottomTab.HOME -> HomeScreen(
                            state = homeState,
                            onToggleConnection = homeViewModel::toggleConnection,
                            onModeSelected = homeViewModel::selectMode,
                            onToggleCustomIp = homeViewModel::toggleCustomIp,
                            onToggleCustomDns = homeViewModel::toggleCustomDns,
                            onToggleLogOverlay = homeViewModel::toggleLogOverlay,
                            onEditImportClick = { tab = BottomTab.CONFIG },
                            onShareClick = homeViewModel::onShareClick,
                            onNotificationsClick = homeViewModel::onNotificationsClick,
                            onTuneClick = { tab = BottomTab.TOOLS },
                            onToggleAutoScroll = homeViewModel::toggleAutoScroll,
                            onSelectV2RayProtocol = homeViewModel::selectV2RayProtocol,
                            onSelectV2RayTransport = homeViewModel::selectV2RayTransport,
                            onToggleTls = homeViewModel::toggleTls,
                            onToggleReality = homeViewModel::toggleReality,
                            onNavigateToConfig = { tab = BottomTab.CONFIG },
                            onNavigateToTools = { action ->
                                toolsAction = action
                                tab = BottomTab.TOOLS
                            },
                            modifier = modifier
                        )
                        BottomTab.CONFIG -> ConfigScreen(
                            onImportClick = { importLauncher.launch("*/*") },
                            modifier = modifier,
                            viewModel = configViewModel
                        )
                        BottomTab.LOGS -> LogsScreen(
                            logs = homeState.logs,
                            autoScrollEnabled = homeState.autoScrollEnabled,
                            onClearLogs = homeViewModel::clearLogs,
                            onCopyLogs = homeViewModel::copyLogs,
                            onToggleAutoScroll = homeViewModel::toggleAutoScroll,
                            modifier = modifier
                        )
                        BottomTab.TOOLS -> ToolsScreen(
                            modifier = modifier,
                            initialAction = toolsAction,
                            onActionConsumed = { toolsAction = null }
                        )
                    }
                }
                }
                }
            }
        }
    }

    private fun startVpnService(config: LuwakConfig) {
        val intent = LuwakVpnService.intent(this, config)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            startForegroundService(intent)
        } else {
            @Suppress("DEPRECATION")
            startService(intent)
        }
    }
}
