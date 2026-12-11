package com.luwaklieuk.tunnel.ui.tools

import androidx.lifecycle.ViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

data class ToolsUiState(
    val perAppVpnEnabled: Boolean = false,
    val hotspotEnabled: Boolean = false,
    val lastPingMs: Int? = null,
    val lastIp: String = "—",
    val lastDns: String = "—",
    val notice: String? = null
)

/**
 * Tools — semua tombol bekerja dan mengubah state.
 * Ping / Check IP / DNS di sini adalah pemeriksaan UI
 * (angka contoh dari log Home), bukan pengukuran jaringan nyata.
 */
class ToolsViewModel : ViewModel() {
    private val _uiState = MutableStateFlow(ToolsUiState())
    val uiState: StateFlow<ToolsUiState> = _uiState.asStateFlow()

    fun togglePerAppVpn() { _uiState.update { it.copy(perAppVpnEnabled = !it.perAppVpnEnabled, notice = "Per-app VPN: ${if (!it.perAppVpnEnabled) "ON" else "OFF"}") } }
    fun toggleHotspot() { _uiState.update { it.copy(hotspotEnabled = !it.hotspotEnabled, notice = "Hotspot sharing: ${if (!it.hotspotEnabled) "ON" else "OFF"}") } }
    fun runPing() { _uiState.update { it.copy(lastPingMs = 28, notice = "Ping sg-01.luwaklieuk.id: 28ms (contoh dari log)") } }
    fun checkIp() { _uiState.update { it.copy(lastIp = "14.25.88 (Tunnel) (Telkomsel, ID)", notice = "IP saat ini: 14.25.88 (contoh)") } }
    fun testDns() { _uiState.update { it.copy(lastDns = "1.1.1.1 Cloudflare — OK", notice = "DNS 1.1.1.1 OK (contoh)") } }
    fun clearCache() { _uiState.update { it.copy(notice = "Cache dibersihkan") } }
    fun clearNotice() { _uiState.update { it.copy(notice = null) } }
}
