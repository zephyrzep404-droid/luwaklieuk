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
 *
 * Alur yang jelas:
 *   MainActivity -> HomeScreen(state, onEvent) -> HomeViewModel -> HomeUiState
 *
 * ViewModel ini HANYA mengubah UI state untuk skeleton.
 * toggleConnection() di sini belum menghubungkan VPN apa pun —
 * nanti di tahap berikutnya fungsi ini yang memanggil service,
 * bukan UI-nya.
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
