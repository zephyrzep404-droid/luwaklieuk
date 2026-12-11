package com.luwaklieuk.tunnel.ui.home

import androidx.lifecycle.ViewModel
import com.luwaklieuk.tunnel.core.TunnelMode
import com.luwaklieuk.tunnel.core.sampleLogs
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * Pondasi logika Home — pemilik HomeUiState.
 * Alur: MainActivity -> HomeScreen(state, onEvent) -> HomeViewModel -> HomeUiState
 * ViewModel ini HANYA mengubah UI state untuk skeleton.
 * toggleConnection() belum menghubungkan VPN apa pun.
 */
class HomeViewModel : ViewModel() {

    private val _uiState = MutableStateFlow(
        HomeUiState(logs = sampleLogs)
    )
    val uiState: StateFlow<HomeUiState> = _uiState.asStateFlow()

    fun toggleConnection() {
        _uiState.update { it.copy(isConnected = !it.isConnected) }
    }

    fun selectMode(mode: TunnelMode) {
        _uiState.update { it.copy(selectedMode = mode) }
    }

    fun toggleCustomIp() {
        _uiState.update { it.copy(customIpEnabled = !it.customIpEnabled) }
    }

    fun toggleCustomDns() {
        _uiState.update { it.copy(customDnsEnabled = !it.customDnsEnabled) }
    }

    fun toggleLogOverlay() {
        _uiState.update { it.copy(logOverlayEnabled = !it.logOverlayEnabled) }
    }

    /** Placeholder: nanti membuka halaman Config / Import. */
    fun onEditImportClick() {
        // TODO: navigasi ke Config saat halaman itu dibuat.
    }
}
