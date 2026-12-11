package com.luwaklieuk.tunnel.ui.home

import androidx.lifecycle.ViewModel
import com.luwaklieuk.tunnel.core.LogKind
import com.luwaklieuk.tunnel.core.LogLine
import com.luwaklieuk.tunnel.core.TunnelMode
import com.luwaklieuk.tunnel.core.V2RayProtocol
import com.luwaklieuk.tunnel.core.V2RayTransport
import com.luwaklieuk.tunnel.core.config.ConfigFormat
import com.luwaklieuk.tunnel.core.config.LuwakConfig
import com.luwaklieuk.tunnel.core.mode.TunnelEngineManager
import com.luwaklieuk.tunnel.core.sampleLogs
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * Semua tombol Home bekerja lewat sini. Setiap aksi:
 * - mengubah state, menambah log kalau relevan,
 *   dan mengisi notice supaya user melihat hasilnya.
 * Navigasi (ke Config / Tools) dilakukan MainActivity lewat
 * callback, bukan dari ViewModel.
 */
class HomeViewModel : ViewModel() {

    private val _uiState = MutableStateFlow(HomeUiState(logs = sampleLogs))
    val uiState: StateFlow<HomeUiState> = _uiState.asStateFlow()

    private fun appendLog(line: LogLine) {
        _uiState.update { it.copy(logs = it.logs + line) }
    }
    private fun notice(text: String) {
        _uiState.update { it.copy(notice = text) }
    }
    fun clearNotice() { _uiState.update { it.copy(notice = null) } }

    fun toggleConnection() {
        val current = _uiState.value
        if (current.isConnected) {
            TunnelEngineManager.stop(current.selectedMode)
            _uiState.update {
                it.copy(isConnected = false, notice = "Disconnected dari ${it.config.serverHost}")
            }
            appendLog(LogLine("Status: Idle • Waiting for user action...", LogKind.PINK))
        } else {
            val config = LuwakConfig(
                name = current.config.fileName.substringBeforeLast('.'),
                mode = current.selectedMode,
                serverHost = current.config.serverHost,
                serverPort = current.config.serverPort,
                payload = current.config.payload,
                sni = current.config.sni,
                customIp = current.config.customIp,
                sourceFormat = ConfigFormat.LUWAK,
                sourceFileName = current.config.fileName
            )
            _uiState.update { it.copy(isConnected = true, notice = "Menghubungkan ${config.mode.label}...") }
            TunnelEngineManager.start(config) { line -> appendLog(line) }
            appendLog(LogLine("Status: Connected • ${config.mode.engineName}", LogKind.CYAN))
        }
    }

    fun selectMode(mode: TunnelMode) {
        _uiState.update { it.copy(selectedMode = mode, notice = "Mode: ${mode.label}") }
        appendLog(LogLine("Mode changed: ${mode.engineName}", LogKind.NORMAL))
    }
    fun selectV2RayProtocol(p: V2RayProtocol) {
        _uiState.update { it.copy(v2rayProtocol = p, notice = "V2Ray: ${p.label}") }
    }
    fun selectV2RayTransport(t: V2RayTransport) {
        _uiState.update { it.copy(v2rayTransport = t, notice = "Transport: ${t.label}") }
    }
    fun toggleTls() { _uiState.update { it.copy(tlsEnabled = !it.tlsEnabled, notice = "TLS: ${if (!it.tlsEnabled) "ON" else "OFF"}") } }
    fun toggleReality() { _uiState.update { it.copy(realityEnabled = !it.realityEnabled, notice = "REALITY: ${if (!it.realityEnabled) "ON" else "OFF"}") } }
    fun toggleCustomIp() { _uiState.update { it.copy(customIpEnabled = !it.customIpEnabled) } }
    fun toggleCustomIpSettings() { _uiState.update { it.copy(showCustomIpSettings = !it.showCustomIpSettings) } }
    fun toggleAutoScroll() { _uiState.update { it.copy(autoScrollEnabled = !it.autoScrollEnabled, notice = if (!it.autoScrollEnabled) "Auto-scroll ON" else "Auto-scroll OFF") } }
    fun toggleCustomDns() { _uiState.update { it.copy(customDnsEnabled = !it.customDnsEnabled, notice = "Custom DNS (Cloudflare): ${if (!it.customDnsEnabled) "ON" else "OFF"}") } }
    fun toggleLogOverlay() { _uiState.update { it.copy(logOverlayEnabled = !it.logOverlayEnabled, notice = "Log Panel Overlay: ${if (!it.logOverlayEnabled) "ON" else "OFF"}") } }

    fun onShareClick() {
        val c = _uiState.value.config
        notice("Config dibagikan: ${c.fileName} • ${c.protocol} • Expired ${c.expiredInDays}d (contoh, tanpa kredensial)")
        appendLog(LogLine("Share config: ${c.fileName}", LogKind.NORMAL))
    }
    fun onNotificationsClick() { notice("Tidak ada notifikasi baru") }
    fun onTuneClick() { notice("Pengaturan dibuka di Tools") }

    fun clearLogs() { _uiState.update { it.copy(logs = emptyList(), notice = "Log dibersihkan") } }
    fun copyLogs() { notice("Log disalin (${_uiState.value.logs.size} baris) — contoh, tanpa clipboard di skeleton") }

    fun onEditImportClick() { notice("Buka Config untuk Edit/Import") }
}
