package com.luwaklieuk.tunnel

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.List
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.viewmodel.compose.viewModel
import com.luwaklieuk.tunnel.ui.config.ConfigScreen
import com.luwaklieuk.tunnel.ui.home.HomeScreen
import com.luwaklieuk.tunnel.ui.home.HomeViewModel
import com.luwaklieuk.tunnel.ui.logs.LogsScreen
import com.luwaklieuk.tunnel.ui.theme.LuwaklieukTheme
import com.luwaklieuk.tunnel.ui.tools.ToolsScreen

enum class BottomTab(val label: String, val icon: ImageVector) {
    HOME("Home", Icons.Filled.Home),
    CONFIG("Config", Icons.Filled.Description),
    LOGS("Logs", Icons.Filled.List),
    TOOLS("Tools", Icons.Filled.Build)
}

/**
 * MainActivity — hanya wiring navigasi bawah + HomeViewModel.
 * Fokus tahap ini: tab Home. Tab lain masih placeholder,
 * sengaja tidak disentuh.
 */
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            LuwaklieukTheme {
                var tab by remember { mutableStateOf(BottomTab.HOME) }
                val homeViewModel: HomeViewModel = viewModel()
                val homeState by homeViewModel.uiState.collectAsState()

                Scaffold(
                    modifier = Modifier.fillMaxSize(),
                    bottomBar = {
                        NavigationBar {
                            BottomTab.entries.forEach { item ->
                                NavigationBarItem(
                                    selected = tab == item,
                                    onClick = { tab = item },
                                    label = { Text(item.label) },
                                    icon = { Icon(item.icon, contentDescription = item.label) }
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
                            onEditImportClick = homeViewModel::onEditImportClick,
                            modifier = modifier
                        )
                        BottomTab.CONFIG -> ConfigScreen(modifier = modifier)
                        BottomTab.LOGS -> LogsScreen(modifier = modifier)
                        BottomTab.TOOLS -> ToolsScreen(modifier = modifier)
                    }
                }
            }
        }
    }
}
