package com.luwaklieuk.tunnel.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.luwaklieuk.tunnel.core.LogKind
import com.luwaklieuk.tunnel.core.LogLine
import com.luwaklieuk.tunnel.core.TunnelConfig
import com.luwaklieuk.tunnel.core.TunnelMode
import com.luwaklieuk.tunnel.core.V2RayProtocol
import com.luwaklieuk.tunnel.core.V2RayTransport
import com.luwaklieuk.tunnel.core.config.ConfigFormat
import com.luwaklieuk.tunnel.core.config.LuwakConfig
import com.luwaklieuk.tunnel.core.mode.TunnelLogBus
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.launch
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
 *
 * CONNECT / DISCONNECT tidak lagi menjalankan engine langsung:
 * ViewModel hanya emit connect/disconnect request, MainActivity
 * yang meminta izin VpnService.prepare lalu menjalankan
 * LuwakVpnService. Log + status koneksi kembali lewat
 * TunnelLogBus dan dikumpulkan di init.
 */
class HomeViewModel : ViewModel() {

    private val _uiState = MutableStateFlow(HomeUiState(logs = sampleLogs))
    val uiState: StateFlow<HomeUiState> = _uiState.asStateFlow()

    private val _connectRequest = MutableSharedFlow<LuwakConfig>(extraBufferCapacity = 1)
    val connectRequest: SharedFlow<LuwakConfig> = _connectRequest.asSharedFlow()

    private val _disconnectRequest = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    val disconnectRequest: SharedFlow<Unit> = _disconnectRequest.asSharedFlow()

    /** Config hasil impor (.lwk/.hc/.dtunnel) atau isi manual dari
     * Config. Kalau ada, CONNECT memakai ini — bukan contoh bawaan.
     * Diisi MainActivity dari ConfigViewModel.activeConfig.
     * Kalau null (belum ada config), Home kembali kosong. */
    private var activeConfig: LuwakConfig? = null

    fun setActiveConfig(config: LuwakConfig?) {
        activeConfig = config
        if (config != null) {
            _uiState.update { state ->
                state.copy(
                    selectedMode = config.mode,
                    config = TunnelConfig(
                        fileName = config.sourceFileName,
                        protocol = config.mode.label,
                        expiredInDays = config.expiredInDays,
                        mode = config.mode,
                        port = config.serverPort,
                        serverHost = config.serverHost,
                        serverPort = config.serverPort,
                        payload = config.payload,
                        sni = config.sni,
                        customIp = config.customIp
                    ),
                    notice = "Config aktif: ${config.sourceFileName}"
                )
            }
        } else {
            _uiState.update { it.copy(config = null) }
        }
    }

    init {
        viewModelScope.launch {
            TunnelLogBus.logs.collect { line -> appendLog(line) }
        }
        viewModelScope.launch {
            TunnelLogBus.connected.collect { connected ->
                _uiState.update { it.copy(isConnected = connected) }
            }
        }
    }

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
            _uiState.update { it.copy(notice = "Disconnecting...") }
            _disconnectRequest.tryEmit(Unit)
        } else {
            // Tanpa config impor yang valid, CONNECT tidak boleh
            // jalan — dulu tombol ini memakai config contoh
            // SG-VIP-LUWAK dan service jalan tanpa tujuan.
            val config = activeConfig
            if (config == null || !config.isValid) {
                _uiState.update { it.copy(notice = "Belum ada config — import config dulu") }
                appendLog(LogLine("CONNECT dibatalkan: belum ada config yang valid", LogKind.PINK))
                return
            }
            _uiState.update { it.copy(notice = "Menghubungkan ${config.mode.label}...") }
            _connectRequest.tryEmit(config.copy(mode = current.selectedMode))
        }
    }

    /** Config yang dikirim ke LuwakVpnService. Dipakai hanya
     * setelah guard di toggleConnection lolos (activeConfig
     * ada dan valid). Kalau belum ada config impor, kembalikan
     * config kosong — service akan menolaknya dengan jelas. */
    fun buildLuwakConfig(state: HomeUiState = _uiState.value): LuwakConfig {
        activeConfig?.let { return it.copy(mode = state.selectedMode) }
        val c = state.config
        return LuwakConfig(
            name = c?.fileName?.substringBeforeLast('.') ?: "",
            mode = state.selectedMode,
            serverHost = c?.serverHost ?: "",
            serverPort = c?.serverPort ?: state.selectedMode.defaultPort,
            payload = c?.payload ?: "",
            sni = c?.sni ?: "",
            customIp = c?.customIp ?: "",
            sourceFormat = ConfigFormat.LUWAK,
            sourceFileName = c?.fileName ?: ""
        )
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
    fun toggleAutoScroll() { _uiState.update { it.copy(autoScrollEnabled = !it.autoScrollEnabled, notice = if (!it.autoScrollEnabled) "Auto-scroll ON" else "Auto-scroll OFF") } }
    fun toggleCustomDns() { _uiState.update { it.copy(customDnsEnabled = !it.customDnsEnabled, notice = "Custom DNS (Cloudflare): ${if (!it.customDnsEnabled) "ON" else "OFF"}") } }
    fun toggleLogOverlay() { _uiState.update { it.copy(logOverlayEnabled = !it.logOverlayEnabled, notice = "Log Panel Overlay: ${if (!it.logOverlayEnabled) "ON" else "OFF"}") } }

    fun onShareClick() {
        val c = _uiState.value.config
        if (c == null) {
            notice("Belum ada config untuk dibagikan — import dulu")
            return
        }
        val expired = c.expiredInDays?.let { " • Expired ${it}d" } ?: ""
        notice("Config dibagikan: ${c.fileName} • ${c.protocol}$expired (tanpa kredensial)")
        appendLog(LogLine("Share config: ${c.fileName}", LogKind.NORMAL))
    }
    fun onNotificationsClick() { notice("Tidak ada notifikasi baru") }
    fun onTuneClick() { notice("Pengaturan dibuka di Tools") }

    fun clearLogs() { _uiState.update { it.copy(logs = emptyList(), notice = "Log dibersihkan") } }
    fun copyLogs() { notice("Log disalin (${_uiState.value.logs.size} baris) — contoh, tanpa clipboard di skeleton") }

    fun onEditImportClick() { notice("Buka Config untuk Edit/Import") }
}
