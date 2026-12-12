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
import com.luwaklieuk.tunnel.core.notifications.NotificationStore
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
                    // Pilihan V2Ray UI mengikuti config yang diimpor,
                    // supaya chip/toggle di Home cocok dengan akun
                    // yang dipakai engine (bukan pilihan lama).
                    v2rayProtocol = config.v2rayProtocol,
                    v2rayTransport = config.v2rayTransport,
                    tlsEnabled = config.v2rayTls,
                    realityEnabled = config.v2rayReality,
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
            TunnelLogBus.logs.collect { line ->
                appendLog(line)
                // Engine gagal: baris log PINK yang mengandung kata
                // gagal — direkam sebagai notifikasi supaya user
                // melihatnya di daftar Bell, bukan cuma di log.
                if (line.kind == LogKind.PINK) {
                    val lower = line.text.lowercase()
                    if (lower.contains("failed") || lower.contains("gagal")) {
                        NotificationStore.add("Koneksi gagal", line.text)
                    }
                }
            }
        }
        viewModelScope.launch {
            var wasConnected = false
            TunnelLogBus.connected.collect { connected ->
                if (connected && !wasConnected) {
                    NotificationStore.add(
                        "Terhubung",
                        "${_uiState.value.selectedMode.label} terhubung"
                    )
                } else if (!connected && wasConnected) {
                    NotificationStore.add("Terputus", "Koneksi tunnel terputus")
                }
                wasConnected = connected
                _uiState.update { it.copy(isConnected = connected) }
            }
        }
        viewModelScope.launch {
            TunnelLogBus.stats.collect { stats ->
                _uiState.update { it.copy(stats = stats) }
            }
        }
        viewModelScope.launch {
            NotificationStore.unreadCount.collect { count ->
                _uiState.update { it.copy(unreadNotifications = count) }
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
            NotificationStore.add(
                "Menghubungkan",
                "${config.mode.label} • ${config.serverHost}:${config.serverPort}"
            )
            // Custom DNS BENARAN: toggle ON = VPN pakai 1.1.1.1
            // (Cloudflare), toggle OFF = pakai DNS dari config impor;
            // kalau config tidak membawa DNS, fallback 1.1.1.1.
            val dns = if (current.customDnsEnabled) {
                "1.1.1.1"
            } else {
                config.dnsServer.ifBlank { "1.1.1.1" }
            }
            // Pilihan V2Ray UI (chip protokol/transport, toggle
            // TLS/REALITY) disalin ke config yang dikirim ke service
            // — tanpa ini engine tidak akan pernah melihatnya dan
            // selalu memakai default VMess/WebSocket/TLS.
            _connectRequest.tryEmit(
                config.copy(
                    mode = current.selectedMode,
                    dnsServer = dns,
                    v2rayProtocol = current.v2rayProtocol,
                    v2rayTransport = current.v2rayTransport,
                    v2rayTls = current.tlsEnabled,
                    v2rayReality = current.realityEnabled
                )
            )
        }
    }

    /** Config yang dikirim ke LuwakVpnService. Dipakai hanya
     * setelah guard di toggleConnection lolos (activeConfig
     * ada dan valid). Kalau belum ada config impor, kembalikan
     * config kosong — service akan menolaknya dengan jelas. */
    fun buildLuwakConfig(state: HomeUiState = _uiState.value): LuwakConfig {
        // Aturan DNS sama seperti toggleConnection: toggle Custom DNS
        // ON = 1.1.1.1, OFF = DNS dari config (blank -> 1.1.1.1).
        val dns = if (state.customDnsEnabled) "1.1.1.1"
            else activeConfig?.dnsServer?.ifBlank { "1.1.1.1" } ?: "1.1.1.1"
        activeConfig?.let {
            return it.copy(
                mode = state.selectedMode,
                dnsServer = dns,
                v2rayProtocol = state.v2rayProtocol,
                v2rayTransport = state.v2rayTransport,
                v2rayTls = state.tlsEnabled,
                v2rayReality = state.realityEnabled
            )
        }
        val c = state.config
        return LuwakConfig(
            name = c?.fileName?.substringBeforeLast('.') ?: "",
            mode = state.selectedMode,
            serverHost = c?.serverHost ?: "",
            serverPort = c?.serverPort ?: state.selectedMode.defaultPort,
            payload = c?.payload ?: "",
            sni = c?.sni ?: "",
            customIp = c?.customIp ?: "",
            v2rayProtocol = state.v2rayProtocol,
            v2rayTransport = state.v2rayTransport,
            v2rayTls = state.tlsEnabled,
            v2rayReality = state.realityEnabled,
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
    fun toggleCustomDns() {
        val on = !_uiState.value.customDnsEnabled
        _uiState.update {
            it.copy(
                customDnsEnabled = on,
                // Perilaku nyata saat CONNECT: ON = VPN pakai
                // 1.1.1.1 (Cloudflare), OFF = pakai DNS dari config.
                notice = if (on) "Custom DNS ON — VPN pakai 1.1.1.1 (Cloudflare)"
                else "Custom DNS OFF — VPN pakai DNS dari config"
            )
        }
    }
    fun toggleLogOverlay() { _uiState.update { it.copy(logOverlayEnabled = !it.logOverlayEnabled, notice = "Log Panel Overlay: ${if (!it.logOverlayEnabled) "ON" else "OFF"}") } }

    /**
     * Teks untuk lembar share Android (Intent.ACTION_SEND).
     * Isi: nama config + mode + server host:port — TANPA username
     * dan password, jangan pernah sertakan kredensial.
     * Kembalikan null kalau belum ada config impor; MainActivity
     * yang meluncurkan chooser (butuh Context Activity).
     */
    fun shareText(): String? {
        val config = activeConfig
        if (config == null) {
            notice("Belum ada config")
            return null
        }
        val text = "Luwaklieuk config: ${config.displayName}\n" +
            "Mode: ${config.mode.label}\n" +
            "Server: ${config.serverHost}:${config.serverPort}"
        appendLog(LogLine("Share config: ${config.displayName}", LogKind.NORMAL))
        return text
    }

    fun onTuneClick() { notice("Pengaturan dibuka di Tools") }

    fun clearLogs() { _uiState.update { it.copy(logs = emptyList(), notice = "Log dibersihkan") } }

    /** Dipanggil MainActivity setelah ClipboardManager berhasil
     * menyalin log — notice menampilkan jumlah baris yang nyata. */
    fun onLogsCopied(count: Int) { notice("Log disalin ($count baris)") }

    fun onEditImportClick() { notice("Buka Config untuk Edit/Import") }
}
