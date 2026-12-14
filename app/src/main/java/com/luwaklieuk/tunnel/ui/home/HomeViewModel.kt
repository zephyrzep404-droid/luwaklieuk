package com.luwaklieuk.tunnel.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.luwaklieuk.tunnel.core.LogKind
import com.luwaklieuk.tunnel.core.LogLine
import com.luwaklieuk.tunnel.core.TunnelConfig
import com.luwaklieuk.tunnel.core.TunnelMode
import com.luwaklieuk.tunnel.core.V2RayProtocol
import com.luwaklieuk.tunnel.core.V2RayTransport
import com.luwaklieuk.tunnel.core.config.LuwakConfig
import com.luwaklieuk.tunnel.core.mode.TunnelLogBus
import com.luwaklieuk.tunnel.core.notifications.NotificationStore
import com.luwaklieuk.tunnel.core.config.ConfigExporter
import com.luwaklieuk.tunnel.core.initialLogs
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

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

    private val _uiState = MutableStateFlow(HomeUiState(logs = initialLogs(null)))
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

    /** True selama log yang tampil masih log awal (belum ada
     * aktivitas). Log awal dibangun ulang dari config aktif
     * supaya tidak basi ("Belum ada config" padahal config
     * sudah dimuat). Log aktivitas pertama mematikannya. */
    private var showingInitialLogs = true

    fun setActiveConfig(config: LuwakConfig?) {
        activeConfig = config
        if (config != null) {
            val summary = TunnelConfig(
                fileName = config.sourceFileName,
                protocol = config.mode.label,
                expiredInDays = config.expiredInDays,
                mode = config.mode,
                port = config.serverPort,
                serverHost = config.serverHost,
                serverPort = config.serverPort,
                payload = config.payload,
                sni = config.sni,
                customIp = config.customIp,
                // Ringkasan adaptif per mode (audit 0.1.10):
                // field yang relevan mode itu, bukan selalu
                // SNI/Payload untuk semua mode.
                detailLabel = when (config.mode) {
                    TunnelMode.V2RAY -> "Protokol"
                    TunnelMode.SHADOWSOCKS -> "Method"
                    TunnelMode.WIREGUARD -> "Address"
                    TunnelMode.SLOW_DNS -> "Nameserver"
                    else -> "SNI"
                },
                detailValue = when (config.mode) {
                    TunnelMode.V2RAY -> config.v2rayProtocol.label +
                        if (config.v2rayReality) " + REALITY" else if (config.v2rayTls) " + TLS" else ""
                    TunnelMode.SHADOWSOCKS -> config.v2rayMethod
                    TunnelMode.WIREGUARD -> config.wireguardAddress.ifBlank { "10.0.0.2/32" }
                    TunnelMode.SLOW_DNS -> config.dnsttServerName.ifBlank { "—" }
                    else -> config.sni.ifBlank { "—" }
                },
                detail2Label = when (config.mode) {
                    TunnelMode.V2RAY -> "Transport"
                    TunnelMode.SHADOWSOCKS -> "Plugin"
                    TunnelMode.WIREGUARD -> "Allowed IPs"
                    TunnelMode.SLOW_DNS -> "Resolver"
                    TunnelMode.SSH_DIRECT -> "Akun"
                    TunnelMode.HYSTERIA2 -> "Obfs"
                    else -> "Payload"
                },
                detail2Value = when (config.mode) {
                    TunnelMode.V2RAY -> config.v2rayTransport.label
                    TunnelMode.SHADOWSOCKS -> config.ssPlugin.ifBlank { "—" }
                    TunnelMode.WIREGUARD -> config.wireguardAllowedIps.ifBlank { "0.0.0.0/0" }
                    TunnelMode.SLOW_DNS -> config.dnsttUdpDnsHost.ifBlank { "—" }
                    TunnelMode.SSH_DIRECT -> config.sshUsername.ifBlank { "—" }
                    TunnelMode.HYSTERIA2 -> config.hysteriaObfsType.ifBlank { "—" }
                    else -> config.payload.ifBlank { "—" }
                }
            )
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
                    config = summary,
                    // Log awal diganti versi yang mencerminkan
                    // config ini — hanya selama belum ada log
                    // aktivitas (log koneksi tidak boleh hilang).
                    logs = if (showingInitialLogs) initialLogs(summary) else state.logs,
                    notice = "Konfig aktif: ${config.sourceFileName}"
                )
            }
        } else {
            _uiState.update { state ->
                state.copy(
                    config = null,
                    logs = if (showingInitialLogs) initialLogs(null) else state.logs
                )
            }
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
        showingInitialLogs = false
        _uiState.update { it.copy(logs = it.logs + line) }
    }
    private fun notice(text: String) {
        _uiState.update { it.copy(notice = text) }
    }
    fun clearNotice() { _uiState.update { it.copy(notice = null) } }

    fun toggleConnection() {
        val current = _uiState.value
        if (current.isConnected) {
            _uiState.update { it.copy(notice = "Memutuskan koneksi...") }
            _disconnectRequest.tryEmit(Unit)
        } else {
            // Tanpa config impor yang valid, CONNECT tidak boleh
            // jalan — dulu tombol ini memakai config contoh
            // SG-VIP-LUWAK dan service jalan tanpa tujuan.
            val config = activeConfig
            if (config == null || !config.isValid) {
                _uiState.update { it.copy(notice = "Belum ada konfig — impor konfig dulu") }
                appendLog(LogLine("CONNECT dibatalkan: belum ada konfig yang valid", LogKind.PINK))
                return
            }
            // Mode yang jalan = chip terpilih (audit 0.1.10):
            // notice/log menyebut mode itu apa adanya, dan
            // kalau beda dari mode konfig, user diperingatkan
            // eksplisit — kredensial konfig dipakai apa adanya.
            if (current.selectedMode != config.mode) {
                appendLog(
                    LogLine(
                        "Peringatan: konfig ini mode ${config.mode.label}, " +
                            "kamu memilih ${current.selectedMode.label} — " +
                            "CONNECT memakai ${current.selectedMode.label} " +
                            "dengan server/akun konfig apa adanya",
                        LogKind.PINK
                    )
                )
            }
            if (!current.selectedMode.engineReady) {
                appendLog(
                    LogLine(
                        "Mode ${current.selectedMode.label}: engine belum ada — CONNECT akan gagal jujur",
                        LogKind.PINK
                    )
                )
            }
            _uiState.update { it.copy(notice = "Menghubungkan ${current.selectedMode.label}...") }
            NotificationStore.add(
                "Menghubungkan",
                "${current.selectedMode.label} • ${config.serverHost}:${config.serverPort}"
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

    fun selectMode(mode: TunnelMode) {
        // Saat terhubung, ganti chip tidak mengubah tunnel
        // yang jalan — tolak dengan penjelasan, jangan
        // tampilkan mode baru seolah itu koneksi aktif.
        if (_uiState.value.isConnected) {
            notice("Putuskan dulu untuk ganti mode — tunnel aktif tidak berubah")
            return
        }
        _uiState.update { it.copy(selectedMode = mode, notice = "Mode: ${mode.label}") }
        appendLog(LogLine("Mode dipilih: ${mode.engineName}", LogKind.NORMAL))
    }
    fun selectV2RayProtocol(p: V2RayProtocol) {
        _uiState.update { it.copy(v2rayProtocol = p, notice = "V2Ray: ${p.label}") }
    }
    fun selectV2RayTransport(t: V2RayTransport) {
        _uiState.update { it.copy(v2rayTransport = t, notice = "Transport: ${t.label}") }
    }
    fun toggleTls() { _uiState.update { it.copy(tlsEnabled = !it.tlsEnabled, notice = "TLS: ${if (!it.tlsEnabled) "ON" else "OFF"}") } }
    fun toggleReality() { _uiState.update { it.copy(realityEnabled = !it.realityEnabled, notice = "REALITY: ${if (!it.realityEnabled) "ON" else "OFF"}") } }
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
            notice("Belum ada konfig")
            return null
        }
        val text = "Luwaklieuk konfig: ${config.displayName}\n" +
            "Mode: ${config.mode.label}\n" +
            "Server: ${config.serverHost}:${config.serverPort}"
        appendLog(LogLine("Bagikan ringkasan konfig (tanpa password): ${config.displayName}", LogKind.NORMAL))
        return text
    }

    fun clearLogs() {
        showingInitialLogs = false
        _uiState.update { it.copy(logs = emptyList(), notice = "Log dibersihkan") }
    }

    /**
     * Ekspor config aktif ke file .lwk (JSON format asli,
     * bisa diimpor balik). Mengembalikan (nama file usulan,
     * isi JSON) untuk ditulis MainActivity lewat dialog
     * simpan sistem (ACTION_CREATE_DOCUMENT), atau null
     * kalau belum ada config — notice jujur, tidak ada file
     * kosong yang dibuat.
     *
     * File hasil ekspor BERISI KREDENSIAL (username/password/
     * UUID/private key) karena tujuannya backup/share config.
     * Peringatan ditampilkan sebagai notice + baris log
     * sebelum dialog simpan dibuka.
     */
    fun exportConfig(): Pair<String, String>? {
        val config = activeConfig
        if (config == null || !config.isValid) {
            notice("Belum ada konfig aktif — impor konfig dulu sebelum ekspor")
            return null
        }
        appendLog(
            LogLine(
                "Ekspor konfig ${config.displayName}: file .lwk berisi kredensial — simpan & bagikan hati-hati",
                LogKind.PINK
            )
        )
        notice("File ekspor berisi kredensial — simpan/bagikan hati-hati")
        return ConfigExporter.suggestedFileName(config) to ConfigExporter.toLwkJson(config)
    }

    /** Hasil penulisan file ekspor dari MainActivity. */
    fun onExportResult(success: Boolean, fileName: String) {
        if (success) {
            appendLog(LogLine("Konfig diekspor: $fileName", LogKind.NORMAL))
            notice("Konfig diekspor: $fileName")
        } else {
            appendLog(LogLine("Ekspor konfig gagal ditulis: $fileName", LogKind.PINK))
            notice("Ekspor gagal — file tidak tertulis")
        }
    }

    /** Dipanggil MainActivity setelah ClipboardManager berhasil
     * menyalin log — notice menampilkan jumlah baris yang nyata. */
    fun onLogsCopied(count: Int) { notice("Log disalin ($count baris)") }

}
