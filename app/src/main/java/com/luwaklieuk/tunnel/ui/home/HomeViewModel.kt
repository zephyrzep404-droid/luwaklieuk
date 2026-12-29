package com.luwaklieuk.tunnel.ui.home

import android.app.Application
import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.luwaklieuk.tunnel.core.LogCompactor
import com.luwaklieuk.tunnel.core.LogKind
import com.luwaklieuk.tunnel.core.LogLine
import com.luwaklieuk.tunnel.core.TunnelConfig
import com.luwaklieuk.tunnel.core.TunnelMode
import com.luwaklieuk.tunnel.core.V2RayProtocol
import com.luwaklieuk.tunnel.core.V2RayTransport
import com.luwaklieuk.tunnel.core.config.ConfigValidator
import com.luwaklieuk.tunnel.core.config.InsecureApprovalStore
import com.luwaklieuk.tunnel.core.config.InsecureGate
import com.luwaklieuk.tunnel.core.config.LuwakConfig
import com.luwaklieuk.tunnel.core.config.jalurTerpilih
import com.luwaklieuk.tunnel.core.config.OpenVpn
import com.luwaklieuk.tunnel.core.mode.ConnectionState
import com.luwaklieuk.tunnel.core.mode.SlowDnsEngine
import com.luwaklieuk.tunnel.core.mode.TunnelLogBus
import com.luwaklieuk.tunnel.core.net.PublicIpInfo
import com.luwaklieuk.tunnel.core.settings.AppSettingsStore
import com.luwaklieuk.tunnel.core.config.ServerListStore
import com.luwaklieuk.tunnel.core.config.ShadowsocksMethod
import com.luwaklieuk.tunnel.core.tools.LoadBalanceStore
import com.luwaklieuk.tunnel.core.tools.LoadBalanceStrategy
import com.luwaklieuk.tunnel.core.tools.loadBalancePrimaryIsA
import com.luwaklieuk.tunnel.core.settings.LogSettings
import com.luwaklieuk.tunnel.core.v2ray.RawV2rayJson
import com.luwaklieuk.tunnel.core.config.ConfigDetector
import com.luwaklieuk.tunnel.core.config.ConfigExporter
import com.luwaklieuk.tunnel.core.config.ImportResult
import com.luwaklieuk.tunnel.core.config.ExportField
import com.luwaklieuk.tunnel.core.config.LockedExport
import com.luwaklieuk.tunnel.core.config.ServerKeyClient
import com.luwaklieuk.tunnel.core.initialLogs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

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
class HomeViewModel(application: Application) :
    AndroidViewModel(application) {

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

    /** True sesudah setActiveConfig pertama dari
     * MainActivity (audit ulang sebaiknya: snackbar
     * "Konfig aktif" tiap aplikasi dibuka). Pengiriman
     * pertama adalah muatan awal dari penyimpanan,
     * bukan aksi user — tanpa notice. Notice hanya
     * bila konfig aktif benar-benar berganti sesudah
     * itu (impor/pilih/edit/failover Load Balance). */
    private var activeConfigSeen = false

    /** True selama log yang tampil masih log awal (belum ada
     * aktivitas). Log awal dibangun ulang dari config aktif
     * supaya tidak basi ("Belum ada config" padahal config
     * sudah dimuat). Log aktivitas pertama mematikannya. */
    private var showingInitialLogs = true

    /**
     * True kalau DISCONNECTED berikutnya adalah hasil ketukan
     * user sendiri (batal saat CONNECTING / DISCONNECT saat
     * CONNECTED), supaya collector tidak menampilkannya sebagai
     * "koneksi gagal/terputus". Dibersihkan saat status sampai
     * DISCONNECTED atau CONNECTING baru dimulai.
     */
    private var userRequestedStop = false

    /** Profil kedua Load Balance (0.2.28) yang dicoba
     * sekali bila profil utama gagal menghubungkan.
     * Null = tidak ada failover menunggu. Dibersihkan
     * saat CONNECTED, saat user membatalkan, dan sesudah
     * dipakai sekali — tidak pernah berputar. */
    private var loadBalanceSecondary: LuwakConfig? = null
    private var lbUserCancelled = false
    /** True saat CONNECT failover berjalan: pemilihan
     * Load Balance tidak diulang (tidak berputar). */
    private var lbFailoverConnect = false

    /**
     * Pengaman DISCONNECTING: normalnya LuwakVpnService
     * mengonfirmasi DISCONNECTED begitu engine berhenti. Kalau
     * service ternyata tidak pernah jalan (mis. batal saat
     * dialog izin VPN masih tampil) tidak ada yang
     * mengonfirmasi dan UI akan terkunci di MEMUTUS... —
     * watchdog ini mengembalikannya ke DISCONNECTED dengan
     * log jujur, bukan diam-diam.
     */
    private var disconnectWatchdog: Job? = null

    /** Job cek IP provider yang sedang jalan (0.1.68);
     * dibatalkan saat CONNECT mulai / refresh baru, dan
     * hasilnya hanya diterapkan bila generasinya masih
     * yang terbaru + status masih DISCONNECTED — hasil
     * cek sebelum connect tidak boleh menimpa tampilan
     * sesudah disconnect berikutnya. */
    private var localIpJob: Job? = null
    private var localIpGeneration = 0L
    private var lastLocalIpCheckAtMs = 0L

    /** Jaringan default yang sudah VALIDATED (0.1.108):
     * cek IP provider diikat ke jaringan ini supaya tidak
     * nyangkut rute provider lama. Null = belum tahu /
     * jaringan hilang; fetch tetap jalan tanpa ikatan. */
    private var validatedNetwork: Network? = null

    /** Trailing debounce perubahan jaringan (0.1.108):
     * kejadian terakhir yang menang, bukan yang pertama. */
    private var networkChangeJob: Job? = null

    /** Retry terbatas cek IP provider (0.1.108). */
    private var localIpRetryJob: Job? = null

    /** Balapan cek IP yang sedang jalan (0.1.110):
     * dibatalkan nyata (disconnect socket) saat cek baru /
     * CONNECT / jaringan berganti — single-flight. */
    private var localIpFetcher: PublicIpInfo.Fetcher? = null

    /** State machine jaringan (0.1.110): jaringan default
     * saat ini + status validated-nya. Fetch hanya pada
     * transisi ke VALIDATED (atau fallback probe diblokir),
     * bukan tiap perubahan kapabilitas. */
    private var currentNetwork: Network? = null
    private var currentNetworkValidated = false
    private var networkKnown = false

    /** Retry yang dijeda selama offline (0.1.110): hitungan
     * tidak terbakar saat mode pesawat ON; lanjut saat
     * jaringan validated kembali. -1 = tidak ada. */
    private var pausedRetryAttempt = -1

    /** Jaringan fisik yang dikenal (0.1.112): callback
     * NOT_VPN di ViewModel, bukan jaringan default di
     * HomeScreen. Selama VPN aktif jaringan default
     * adalah VPN itu sendiri, jadi ganti kartu/provider
     * di bawahnya tidak pernah memicu cek ulang (audit
     * v0.1.111). Peta: jaringan -> (validated, captive,
     * internet). Callback hidup selama ViewModel, juga
     * saat user ganti kartu lewat Pengaturan Android. */
    private val physicalNetworks =
        mutableMapOf<Network, Triple<Boolean, Boolean, Boolean>>()
    private var physicalCallback:
        ConnectivityManager.NetworkCallback? = null

    /** Jaringan fisik saat IP provider terakhir dicek;
     * balik ke Home dengan jaringan berbeda = cek ulang. */
    private var lastCheckedPhysicalNetwork: Network? = null

    /** Refresh manual saat CONNECTING/DISCONNECTING
     * diantrekan (0.2.16), dijalankan saat status menetap. */
    private var queuedManualIpRefresh = false

    /** Sumber jaringan fisik aktif terakhir (label IP). */
    private var currentNetworkSource: String? = null

    fun setActiveConfig(config: LuwakConfig?) {
        val previousConfig = activeConfig
        val firstDelivery = !activeConfigSeen
        activeConfigSeen = true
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
                proxyHost = config.proxyHost,
                proxyPort = config.proxyPort,
                // Ringkasan adaptif per mode (audit 0.1.10):
                // field yang relevan mode itu, bukan selalu
                // SNI/Payload untuk semua mode.
                detailLabel = when (config.mode) {
                    TunnelMode.V2RAY -> "Protokol"
                    TunnelMode.SHADOWSOCKS -> "Method"
                    TunnelMode.WIREGUARD -> "Address"
                    TunnelMode.SLOW_DNS -> "Nameserver"
                    // OpenVPN: Server (baris tetap) + Proto.
                    TunnelMode.OPEN_VPN -> "Proto"
                    else -> "SNI"
                },
                detailValue = when (config.mode) {
                    // Raw JSON terisi: protokol outbound utama
                    // JSON yang jalan, bukan chip protokol.
                    TunnelMode.V2RAY -> if (config.rawV2rayJson.isNotBlank()) {
                        "JSON mentah (" +
                            (RawV2rayJson.summarize(config.rawV2rayJson)
                                ?.protocol ?: "?") + ")"
                    } else {
                        config.v2rayProtocol.label +
                            // Kualifikasi 0.1.67: +REALITY/+TLS
                            // hanya untuk VMess/VLESS/Trojan.
                            if (config.v2rayProtocol in setOf(
                                    V2RayProtocol.VMESS,
                                    V2RayProtocol.VLESS,
                                    V2RayProtocol.TROJAN
                                )
                            ) {
                                if (config.v2rayReality) {
                                    " + REALITY"
                                } else if (config.v2rayTls) {
                                    " + TLS"
                                } else {
                                    ""
                                }
                            } else if (config.v2rayReality ||
                                config.v2rayTls
                            ) {
                                " (TLS/REALITY tersimpan saja)"
                            } else {
                                ""
                            }
                    }
                    TunnelMode.SHADOWSOCKS ->
                        ShadowsocksMethod.normalize(config.v2rayMethod)
                    TunnelMode.WIREGUARD -> config.wireguardAddress.ifBlank { "10.0.0.2/32" }
                    TunnelMode.SLOW_DNS -> config.dnsttServerName.ifBlank { "—" }
                    TunnelMode.OPEN_VPN ->
                        if (config.rawOvpnConfig.isBlank()) {
                            "—"
                        } else {
                            OpenVpn.parse(config.rawOvpnConfig)
                                .effectiveProto.uppercase()
                        }
                    else -> config.sni.ifBlank { "—" }
                },
                detail2Label = when (config.mode) {
                    TunnelMode.V2RAY -> "Transport"
                    TunnelMode.SHADOWSOCKS -> "Plugin"
                    TunnelMode.WIREGUARD -> "Allowed IPs"
                    TunnelMode.SLOW_DNS -> "Resolver"
                    TunnelMode.SSH_DIRECT -> "Akun"
                    TunnelMode.HYSTERIA2 -> "Obfs"
                    // OpenVPN cukup Server + Proto; baris
                    // detail kedua disembunyikan (label kosong).
                    TunnelMode.OPEN_VPN -> ""
                    else -> "Payload"
                },
                detail2Value = when (config.mode) {
                    TunnelMode.V2RAY -> if (config.rawV2rayJson.isNotBlank()) {
                        "dari JSON mentah"
                    } else if (config.v2rayProtocol in setOf(
                            V2RayProtocol.VMESS,
                            V2RayProtocol.VLESS,
                            V2RayProtocol.TROJAN
                        )
                    ) {
                        config.v2rayTransport.label
                    } else {
                        // Transport hanya dibangun untuk
                        // VMess/VLESS/Trojan (0.1.68).
                        config.v2rayTransport.label +
                            " (tersimpan saja)"
                    }
                    TunnelMode.SHADOWSOCKS -> config.ssPlugin.ifBlank { "—" }
                    TunnelMode.WIREGUARD -> config.wireguardAllowedIps.ifBlank { "0.0.0.0/0" }
                    TunnelMode.SLOW_DNS ->
                        config.effectiveSlowDnsType.label + " " +
                            config.effectiveSlowDnsResolver.ifBlank {
                                "${SlowDnsEngine.DEFAULT_RESOLVER_HOST}:" +
                                    SlowDnsEngine.DEFAULT_RESOLVER_PORT +
                                    " (default)"
                            }
                    TunnelMode.SSH_DIRECT -> config.sshUsername.ifBlank { "—" }
                    TunnelMode.HYSTERIA2 -> config.hysteriaObfsType.ifBlank { "—" }
                    TunnelMode.OPEN_VPN -> ""
                    else -> config.payload.ifBlank { "—" }
                },
                methodText = config.methodText,
                sshModeText = config.sshMode.label,
                expiresAtEpochMs = config.expiresAtEpochMs,
                promoHtml = config.promoHtml,
                // Audit ulang nomor 8: Jalur Terpilih
                // dihitung dari salinan EFEKTIF yang
                // sama dengan yang dikirim CONNECT
                // (opsi V2Ray Home menimpa field
                // tersimpan), bukan konfig tersimpan
                // mentah — chip/toggle dan Jalur tidak
                // boleh bertentangan. Raw JSON tetap
                // "Raw JSON" (opsi memang diabaikan).
                jalur = if (config.mode == TunnelMode.V2RAY) {
                    effectiveV2rayConfig(
                        config,
                        config.v2rayProtocol,
                        config.v2rayTransport,
                        config.v2rayTls,
                        config.v2rayReality
                    ).jalurTerpilih()
                } else {
                    config.jalurTerpilih()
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
                    // Chip TLS mengikuti v2rayTls, tapi
                    // Jalur tersimpan membaca
                    // v2rayTls||useTls: useTls lama ON
                    // dengan v2rayTls OFF berarti opsi
                    // Home sudah beda dari tersimpan
                    // sejak dimuat (CONNECT memakai
                    // chip, TLS mati) — tandai sementara
                    // supaya labelnya jujur.
                    v2rayOptionsPending =
                        config.mode == TunnelMode.V2RAY &&
                            config.rawV2rayJson.isBlank() &&
                            config.useTls && !config.v2rayTls,
                    activeConfigRawV2rayJson =
                        config.mode == TunnelMode.V2RAY &&
                            config.rawV2rayJson.isNotBlank(),
                    config = summary,
                    // Log awal diganti versi yang mencerminkan
                    // config ini — hanya selama belum ada log
                    // aktivitas (log koneksi tidak boleh hilang).
                    logs = if (showingInitialLogs) initialLogs(summary) else state.logs,
                    // Tanpa snackbar tiap aplikasi dibuka:
                    // muatan pertama dan pengiriman ulang
                    // konfig yang sama tidak memberi
                    // notice; pergantian nyata sesudah
                    // itu tetap dikabarkan sekali.
                    notice = if (!firstDelivery &&
                        config != previousConfig
                    ) {
                        "Konfig aktif: ${config.sourceFileName}"
                    } else {
                        state.notice
                    }
                )
            }
        } else {
            _uiState.update { state ->
                state.copy(
                    config = null,
                    v2rayOptionsPending = false,
                    activeConfigRawV2rayJson = false,
                    logs = if (showingInitialLogs) initialLogs(null) else state.logs,
                    notice = if (!firstDelivery &&
                        previousConfig != null
                    ) {
                        "Tidak ada konfig aktif — impor " +
                            "atau buat konfig dulu"
                    } else {
                        state.notice
                    }
                )
            }
        }
    }

    /**
     * Salinan efektif opsi V2Ray Home (audit ulang
     * nomor 8): SATU tempat yang menimpa field V2Ray
     * tersimpan dengan chip/toggle Home. Dipakai
     * toggleConnection untuk CONNECT dan untuk
     * menghitung Jalur Terpilih, supaya yang
     * ditampilkan persis yang akan jalan. useTls
     * ikut chip (0.2.34: useTls lama tidak boleh
     * menghidupkan lagi TLS yang dimatikan).
     */
    private fun effectiveV2rayConfig(
        config: LuwakConfig,
        protocol: V2RayProtocol,
        transport: V2RayTransport,
        tls: Boolean,
        reality: Boolean
    ): LuwakConfig = config.copy(
        v2rayProtocol = protocol,
        v2rayTransport = transport,
        v2rayTls = tls,
        useTls = tls,
        v2rayReality = reality
    )

    /**
     * Terapkan pilihan chip/toggle V2Ray ke state +
     * hitung ulang Jalur Terpilih dari salinan
     * efektifnya. Konfig tersimpan tidak diubah;
     * [HomeUiState.v2rayOptionsPending] menandai
     * bedanya untuk label sementara di Home. Raw
     * JSON / bukan V2Ray / belum ada konfig: Jalur
     * tidak berubah karena opsi memang tidak
     * dipakai CONNECT.
     */
    private fun HomeUiState.withV2rayOptions(
        protocol: V2RayProtocol = v2rayProtocol,
        transport: V2RayTransport = v2rayTransport,
        tls: Boolean = tlsEnabled,
        reality: Boolean = realityEnabled,
        noticeText: String
    ): HomeUiState {
        val storedV2ray = activeConfig?.takeIf {
            it.mode == TunnelMode.V2RAY &&
                it.rawV2rayJson.isBlank()
        }
        val pending = storedV2ray != null &&
            (protocol != storedV2ray.v2rayProtocol ||
                transport != storedV2ray.v2rayTransport ||
                tls != (storedV2ray.v2rayTls ||
                    storedV2ray.useTls) ||
                reality != storedV2ray.v2rayReality)
        val summary = config
        val newSummary = if (storedV2ray != null &&
            summary != null
        ) {
            // Detail ringkasan ikut opsi efektif
            // (cermin setActiveConfig) supaya tidak
            // ada sisa nilai tersimpan yang beda
            // dari chip/Jalur di objek yang sama.
            val stream = protocol in setOf(
                V2RayProtocol.VMESS,
                V2RayProtocol.VLESS,
                V2RayProtocol.TROJAN
            )
            summary.copy(
                detailValue = protocol.label +
                    if (stream) {
                        if (reality) {
                            " + REALITY"
                        } else if (tls) {
                            " + TLS"
                        } else {
                            ""
                        }
                    } else if (reality || tls) {
                        " (TLS/REALITY tersimpan saja)"
                    } else {
                        ""
                    },
                detail2Value = if (stream) {
                    transport.label
                } else {
                    transport.label + " (tersimpan saja)"
                },
                jalur = effectiveV2rayConfig(
                    storedV2ray, protocol, transport,
                    tls, reality
                ).jalurTerpilih()
            )
        } else {
            summary
        }
        return copy(
            v2rayProtocol = protocol,
            v2rayTransport = transport,
            tlsEnabled = tls,
            realityEnabled = reality,
            v2rayOptionsPending = pending,
            config = newSummary,
            notice = noticeText
        )
    }

    /** Kualifikasi notice chip/toggle V2Ray: pilihan
     * itu sementara dan kadang memang tidak dipakai
     * (Raw JSON / belum ada konfig V2Ray aktif). */
    private fun v2rayOptionSuffix(state: HomeUiState): String {
        val activeMode = state.config?.mode
        return when {
            state.activeConfigRawV2rayJson ->
                " (diabaikan — konfig aktif Raw JSON)"
            activeMode == null ->
                " (sementara — belum ada konfig aktif)"
            activeMode != TunnelMode.V2RAY ->
                " (sementara — konfig aktif bukan V2Ray)"
            else ->
                " (sementara, diterapkan saat CONNECT)"
        }
    }

    init {
        viewModelScope.launch {
            TunnelLogBus.logs.collect { line ->
                appendLog(line)
            }
        }
        viewModelScope.launch {
            var previous = ConnectionState.DISCONNECTED
            // Status sebelum DISCONNECTING, supaya putus dari
            // luar (izin dicabut/onRevoke) yang melewati
            // DISCONNECTING tetap dapat notice yang benar.
            var beforeDisconnecting = ConnectionState.DISCONNECTED
            TunnelLogBus.connectionState.collect { state ->
                if (state == ConnectionState.DISCONNECTING &&
                    previous != ConnectionState.DISCONNECTING
                ) {
                    beforeDisconnecting = previous
                }
                if (state == ConnectionState.DISCONNECTED &&
                    previous != ConnectionState.DISCONNECTED
                ) {
                    // Sampai di DISCONNECTED: watchdog tidak
                    // diperlukan lagi, dan kegagalan harus
                    // terlihat sebagai notice — bukan cuma pill
                    // berubah diam-diam. Batal/putus oleh user
                    // sendiri sudah punya notice-nya sendiri.
                    disconnectWatchdog?.cancel()
                    disconnectWatchdog = null
                    if (!userRequestedStop) {
                        when (
                            if (previous == ConnectionState.DISCONNECTING) {
                                beforeDisconnecting
                            } else {
                                previous
                            }
                        ) {
                            ConnectionState.CONNECTING -> notice(
                                "Koneksi gagal — lihat log untuk alasannya"
                            )
                            ConnectionState.CONNECTED -> {
                                notice("Koneksi terputus — lihat log")
                            }
                            else -> Unit
                        }
                    }
                    // Load Balance failover (0.2.28): profil
                    // utama gagal menghubungkan dan user
                    // tidak membatalkan -> profil kedua
                    // dicoba sekali otomatis.
                    val lbSecondary = loadBalanceSecondary
                    loadBalanceSecondary = null
                    val wasConnecting =
                        (if (previous ==
                            ConnectionState.DISCONNECTING
                        ) {
                            beforeDisconnecting
                        } else {
                            previous
                        }) == ConnectionState.CONNECTING
                    userRequestedStop = false
                    if (lbSecondary != null && wasConnecting &&
                        !lbUserCancelled
                    ) {
                        appendLog(
                            LogLine(
                                "Load Balance: profil utama " +
                                    "gagal — mencoba profil " +
                                    "kedua \"${lbSecondary.name}\"",
                                LogKind.CYAN
                            )
                        )
                        setActiveConfig(lbSecondary)
                        lbFailoverConnect = true
                        viewModelScope.launch {
                            delay(600)
                            if (_uiState.value
                                    .connectionState ==
                                ConnectionState.DISCONNECTED
                            ) {
                                toggleConnection()
                            }
                        }
                    }
                    lbUserCancelled = false
                    // Sesudah disconnect/gagal: IP provider
                    // dicek ulang sekarang juga (0.1.68),
                    // sekali saja (0.1.72) — IP
                    // lama dari sebelum connect bisa basi.
                    _uiState.update { it.copy(connectionState = state) }
                    // Sekali cek sesudah disconnect (0.1.72),
                    // tanpa jadwal berkala/retry sesudahnya.
                    refreshLocalIp(
                        manual = false, notify = false,
                        force = true
                    )
                }
                if (state == ConnectionState.CONNECTED &&
                    previous != ConnectionState.CONNECTED
                ) {
                    loadBalanceSecondary = null
                    // Transisi CONNECTED (0.2.16): IP provider
                    // fisik dicek ulang + antrean refresh
                    // manual dijalankan.
                    refreshLocalIp(
                        manual = false, notify = false,
                        force = true
                    )
                    if (queuedManualIpRefresh) {
                        queuedManualIpRefresh = false
                        refreshIp(manual = true, force = true)
                    }
                }
                if (state == ConnectionState.DISCONNECTED &&
                    queuedManualIpRefresh
                ) {
                    queuedManualIpRefresh = false
                    refreshLocalIp(
                        manual = true, notify = false,
                        force = true
                    )
                }
                if (state == ConnectionState.CONNECTING &&
                    previous != ConnectionState.CONNECTING
                ) {
                    // 0.1.112: cek IP provider TIDAK berhenti
                    // saat CONNECT — baris IP provider tetap
                    // akurat di samping IP tunnel. Fetch-nya
                    // terikat jaringan fisik (NOT_VPN),
                    // melewati VPN.
                    _uiState.update {
                        it.copy(
                            tunnelIpStale =
                                !it.tunnelIp.isNullOrEmpty()
                        )
                    }
                }
                previous = state
                _uiState.update {
                    it.copy(
                        connectionState = state,
                        // Statistik sesi lama tidak boleh tampil
                        // seolah masih live setelah putus/gagal.
                        stats = if (state == ConnectionState.DISCONNECTED) {
                            null
                        } else {
                            it.stats
                        }
                    )
                }
            }
        }
        viewModelScope.launch {
            TunnelLogBus.stats.collect { stats ->
                _uiState.update { it.copy(stats = stats) }
            }
        }
        // Kartu status Home 0.1.49.
        viewModelScope.launch {
            TunnelLogBus.sessionStartedAtMs.collect { value ->
                _uiState.update { it.copy(sessionStartedAtMs = value) }
            }
        }
        viewModelScope.launch {
            TunnelLogBus.lastPingMs.collect { value ->
                _uiState.update { it.copy(lastPingMs = value) }
            }
        }
        viewModelScope.launch {
            TunnelLogBus.internetProof.collect { value ->
                _uiState.update { it.copy(internetProof = value) }
            }
        }
        viewModelScope.launch {
            TunnelLogBus.tunnelIp.collect { value ->
                _uiState.update {
                    it.copy(
                        // IP tunnel lama tidak dikosongkan
                        // (0.2.16): hasil kosong = basi.
                        tunnelIp = value?.takeIf { v ->
                            v.isNotEmpty()
                        } ?: it.tunnelIp,
                        tunnelIpCheckedAtMs = if (
                            !value.isNullOrEmpty()
                        ) {
                            System.currentTimeMillis()
                        } else {
                            it.tunnelIpCheckedAtMs
                        },
                        tunnelIpStale = value.isNullOrEmpty() &&
                            !it.tunnelIp.isNullOrEmpty()
                    )
                }
            }
        }
        viewModelScope.launch {
            TunnelLogBus.tunnelProvider.collect { value ->
                _uiState.update { it.copy(tunnelProvider = value) }
            }
        }
        viewModelScope.launch {
            TunnelLogBus.tunnelIpError.collect { value ->
                _uiState.update { it.copy(tunnelIpError = value) }
            }
        }
        // IP + provider jaringan sendiri sebelum connect:
        // cek SEKALI saat aplikasi dibuka (0.1.72 — jadwal
        // berkala 60 dtk + retry backoff 5/15/30 dtk
        // DIHAPUS, terasa spam). Cek ulang hanya saat
        // connect/disconnect, jaringan berganti, atau
        // tombol refresh manual ditekan user.
        // Kartu Home 0.2.16: urutan + sembunyi tersimpan;
        // LOG sinkron toggle Panel Log Mini lama.
        runCatching {
            val app = getApplication<Application>()
            val hidden = AppSettingsStore.readHomeCardsHidden(app)
                .toMutableSet()
            val logOn = AppSettingsStore.readLogPanelMiniEnabled(app)
            if (logOn) hidden.remove("LOG") else hidden.add("LOG")
            _uiState.update {
                it.copy(
                    homeCardOrder =
                        AppSettingsStore.readHomeCardOrder(app),
                    homeCardsHidden = hidden,
                    logOverlayEnabled = logOn
                )
            }
        }
        // 0.2.16: TIDAK fetch awal tanpa ikatan jaringan —
        // callback fisik melaporkan jaringan yang sudah ada
        // dan transisi VALIDATED memicu fetch terikat.
        // Fetch init lama hasilnya dibuang cek generasi.
        startPhysicalNetworkWatch()
    }

    /**
     * Pantau jaringan FISIK (0.1.112): NetworkRequest
     * INTERNET + NOT_VPN. Ganti kartu/provider/Wi-Fi-data/
     * mode pesawat terlihat walau VPN aktif dan walau
     * Home tidak tampil. Jaringan aktif dipilih yang
     * VALIDATED; hilang semua = offline jujur.
     */
    private fun startPhysicalNetworkWatch() {
        val connectivity = getApplication<Application>()
            .getSystemService(Context.CONNECTIVITY_SERVICE)
            as? ConnectivityManager ?: return
        fun flags(
            caps: NetworkCapabilities?
        ): Triple<Boolean, Boolean, Boolean> = Triple(
            caps?.hasCapability(
                NetworkCapabilities.NET_CAPABILITY_VALIDATED
            ) == true,
            caps?.hasCapability(
                NetworkCapabilities.NET_CAPABILITY_CAPTIVE_PORTAL
            ) == true,
            caps?.hasCapability(
                NetworkCapabilities.NET_CAPABILITY_INTERNET
            ) == true
        )
        fun reportActive() {
            val entries = synchronized(physicalNetworks) {
                physicalNetworks.entries.toList()
            }
            // Wi-Fi/Ethernet validated didahulukan dari
            // seluler validated: itu jalur yang benar-benar
            // dipakai HP, IP provider harus mengikutinya.
            fun wired(network: Network): Boolean {
                val caps = try {
                    connectivity.getNetworkCapabilities(network)
                } catch (_: Exception) {
                    null
                }
                return caps?.hasTransport(
                    NetworkCapabilities.TRANSPORT_WIFI
                ) == true || caps?.hasTransport(
                    NetworkCapabilities.TRANSPORT_ETHERNET
                ) == true
            }
            // 0.2.16: jaringan default fisik = jalur yang
            // benar-benar aktif (Wi-Fi aktif atau kartu data
            // aktif SIM terpilih). Saat VPN aktif jaringan
            // default adalah VPN, jadi hanya dipakai bila
            // ia ada di peta fisik NOT_VPN ini. Ini yang
            // membedakan SIM1 vs SIM2 saat keduanya overlap.
            val defaultPhysical = try {
                connectivity.activeNetwork?.takeIf { net ->
                    entries.any { it.key == net }
                }
            } catch (_: Exception) { null }
            val active = entries.firstOrNull {
                it.key == defaultPhysical && it.value.first
            } ?: entries.firstOrNull {
                it.value.first && wired(it.key)
            } ?: entries.firstOrNull { it.value.first }
                ?: entries.firstOrNull()
            if (active == null) {
                onNetworkChanged(null, false, false, false)
            } else {
                val caps = try {
                    connectivity.getNetworkCapabilities(active.key)
                } catch (_: Exception) { null }
                val source = when {
                    caps?.hasTransport(
                        NetworkCapabilities.TRANSPORT_WIFI
                    ) == true -> "Wi-Fi"
                    caps?.hasTransport(
                        NetworkCapabilities.TRANSPORT_ETHERNET
                    ) == true -> "Ethernet"
                    caps?.hasTransport(
                        NetworkCapabilities.TRANSPORT_CELLULAR
                    ) == true -> "Data seluler"
                    else -> null
                }
                onNetworkChanged(
                    active.key, active.value.first,
                    active.value.second, active.value.third,
                    source
                )
            }
        }
        val callback = object :
            ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                val caps = try {
                    connectivity.getNetworkCapabilities(network)
                } catch (_: Exception) {
                    null
                }
                synchronized(physicalNetworks) {
                    physicalNetworks[network] = flags(caps)
                }
                reportActive()
            }

            override fun onCapabilitiesChanged(
                network: Network,
                networkCapabilities: NetworkCapabilities
            ) {
                synchronized(physicalNetworks) {
                    physicalNetworks[network] =
                        flags(networkCapabilities)
                }
                reportActive()
            }

            override fun onLinkPropertiesChanged(
                network: Network,
                linkProperties: android.net.LinkProperties
            ) {
                // 0.2.74: alamat jaringan yang sama berubah
                // (mode pesawat singkat/ganti kartu handle
                // sama) ikut memicu cek ulang ter-debounce.
                reportActive()
                if (network == currentNetwork &&
                    currentNetworkValidated
                ) {
                    networkChangeJob?.cancel()
                    networkChangeJob = viewModelScope.launch {
                        delay(NETWORK_DEBOUNCE_MS)
                        refreshLocalIp(
                            manual = false, notify = false,
                            force = true
                        )
                    }
                }
            }

            override fun onLost(network: Network) {
                synchronized(physicalNetworks) {
                    physicalNetworks.remove(network)
                }
                reportActive()
            }
        }
        physicalCallback = callback
        try {
            connectivity.registerNetworkCallback(
                NetworkRequest.Builder()
                    .addCapability(
                        NetworkCapabilities.NET_CAPABILITY_INTERNET
                    )
                    .addCapability(
                        NetworkCapabilities.NET_CAPABILITY_NOT_VPN
                    )
                    .build(),
                callback
            )
        } catch (_: Exception) {
            // Tanpa callback, refresh manual + balik ke
            // Home tetap mengecek — bukan alasan crash.
            physicalCallback = null
            refreshLocalIp(manual = false, force = true)
        }
        // Seed jaringan yang sudah ada (0.2.16) supaya cek
        // awal terikat jaringan aktif, bukan menunggu
        // perubahan berikutnya.
        try {
            connectivity.allNetworks.forEach { net ->
                val caps = connectivity
                    .getNetworkCapabilities(net)
                if (caps?.hasCapability(
                        NetworkCapabilities.NET_CAPABILITY_INTERNET
                    ) == true && caps.hasCapability(
                        NetworkCapabilities.NET_CAPABILITY_NOT_VPN
                    )
                ) {
                    synchronized(physicalNetworks) {
                        physicalNetworks[net] = flags(caps)
                    }
                }
            }
            reportActive()
        } catch (_: Exception) { }

    }

    override fun onCleared() {
        physicalCallback?.let { callback ->
            try {
                (getApplication<Application>()
                    .getSystemService(
                        Context.CONNECTIVITY_SERVICE
                    ) as? ConnectivityManager)
                    ?.unregisterNetworkCallback(callback)
            } catch (_: Exception) {
            }
        }
        physicalCallback = null
        super.onCleared()
    }

    // Pengaturan Log 0.1.50: disinkronkan MainActivity dari
    // AppSettingsStore saat start + sesudah halaman Pengaturan
    // Log disimpan. Default sama dengan store.
    private var logSettings: LogSettings = LogSettings()

    fun setLogSettings(settings: LogSettings) {
        logSettings = settings.sanitized()
        _uiState.update { it.copy(logs = pruneLogs(it.logs)) }
    }

    private fun pruneLogs(lines: List<LogLine>): List<LogLine> {
        val s = logSettings
        if (!s.autoDelete) return lines.takeLast(1000)
        val cutoff = System.currentTimeMillis() -
            s.maxAgeHours.toLong() * 60L * 60L * 1000L
        return lines
            .filter { it.timestampMillis >= cutoff }
            .takeLast(s.maxLines)
    }

    private fun appendLog(line: LogLine) {
        showingInitialLogs = false
        // Log ringkas (koreksi mock v0.2.51): SOCKS
        // channel ditolak berulang digabung satu baris
        // hitungan; baris lain apa adanya.
        _uiState.update {
            it.copy(logs = pruneLogs(LogCompactor.append(it.logs, line)))
        }
    }
    private fun notice(text: String) {
        _uiState.update { it.copy(notice = text) }
    }
    fun clearNotice() { _uiState.update { it.copy(notice = null) } }

    /**
     * Minta berhenti (batal saat CONNECTING atau DISCONNECT
     * saat CONNECTED). Status pindah ke DISCONNECTING lebih
     * dulu — BUKAN langsung DISCONNECTED — dan MainActivity
     * menghentikan LuwakVpnService beneran (stopService ->
     * engine/forwarder/TUN dihentikan), bukan cuma UI.
     * DISCONNECTED datang dari service setelah berhenti;
     * watchdog jadi pengaman kalau service tidak pernah jalan.
     */
    private fun requestStop(noticeText: String) {
        userRequestedStop = true
        TunnelLogBus.setConnectionState(ConnectionState.DISCONNECTING)
        _uiState.update {
            it.copy(
                connectionState = ConnectionState.DISCONNECTING,
                notice = noticeText
            )
        }
        _disconnectRequest.tryEmit(Unit)
        disconnectWatchdog?.cancel()
        disconnectWatchdog = viewModelScope.launch {
            delay(DISCONNECT_TIMEOUT_MS)
            if (TunnelLogBus.connectionState.value ==
                ConnectionState.DISCONNECTING
            ) {
                appendLog(
                    LogLine(
                        "Service tidak mengonfirmasi berhenti dalam " +
                            "${DISCONNECT_TIMEOUT_MS / 1000} detik — " +
                            "status dikembalikan ke DISCONNECTED",
                        LogKind.PINK
                    )
                )
                TunnelLogBus.setConnectionState(ConnectionState.DISCONNECTED)
            }
        }
    }

    /** Konfig efektif yang sedang menunggu persetujuan
     *  dialog sertifikat (0.2.6): sidik jarinya yang
     *  disimpan bila user mencentang jangan tanya lagi. */
    private var pendingInsecureConfig: LuwakConfig? = null

    fun confirmInsecureConnect(dontAskAgain: Boolean = false) {
        // Persetujuan tampil-sekali hanya disimpan bila
        // user mencentang DAN memilih Tetap CONNECT.
        if (dontAskAgain) {
            pendingInsecureConfig?.let { pending ->
                InsecureApprovalStore.approve(
                    getApplication<Application>(), pending
                )
            }
        }
        // pendingInsecureConfig SENGAJA belum dibersihkan:
        // toggleConnection mencocokkan sidik jarinya dengan
        // konfig efektif yang akan jalan, lalu membersihkan.
        _uiState.update { it.copy(insecureConfirmPending = false) }
        // 0.2.34: lanjutkan profil yang SAMA dengan yang
        // ditampilkan dialog — pemilihan Load Balance tidak
        // diulang (Bergantian akan pindah profil dan
        // persetujuan insecure ikut pindah ke profil lain).
        toggleConnection(
            insecureConfirmed = true,
            resumeAfterInsecure = true
        )
    }

    fun dismissInsecureConfirm() {
        // Batal tidak menyimpan persetujuan apa pun.
        pendingInsecureConfig = null
        _uiState.update { it.copy(insecureConfirmPending = false) }
        appendLog(
            LogLine(
                "CONNECT dibatalkan: peringatan insecure " +
                    "tidak disetujui",
                LogKind.PINK
            )
        )
    }

    fun toggleConnection(
        insecureConfirmed: Boolean = false,
        resumeAfterInsecure: Boolean = false
    ) {
        val current = _uiState.value
        when (current.connectionState) {
            ConnectionState.CONNECTED -> {
                requestStop("Memutuskan koneksi...")
                return
            }
            ConnectionState.CONNECTING -> {
                // Ketukan saat MENGHUBUNGKAN = BATAL, bukan
                // CONNECT kedua. Service/engine dihentikan
                // beneran lewat jalur disconnect yang sama.
                lbUserCancelled = true
                loadBalanceSecondary = null
                appendLog(
                    LogLine(
                        "CONNECT dibatalkan user saat menghubungkan",
                        LogKind.PINK
                    )
                )
                requestStop("Membatalkan koneksi...")
                return
            }
            ConnectionState.DISCONNECTING -> {
                // Anti dobel-ketuk: sudah dalam proses berhenti,
                // jangan emit request kedua.
                notice("Sedang memutus koneksi — tunggu sebentar")
                return
            }
            ConnectionState.DISCONNECTED -> Unit
        }
        // Load Balance dua profil (0.2.28): bila aktif dan
        // dua profil berbeda terpilih, CONNECT memakai
        // profil utama menurut strategi; profil kedua
        // disiapkan untuk failover sekali bila utama gagal
        // menghubungkan. Pilihan tidak lengkap = CONNECT
        // biasa memakai konfig aktif, disebut di log.
        if (lbFailoverConnect || resumeAfterInsecure) {
            // Failover: profil kedua sudah dipilih. Resume
            // sesudah dialog insecure: profil utama + cadangan
            // sudah dipilih sebelum dialog tampil — jangan
            // memilih ulang, persetujuan hanya untuk profil itu.
            lbFailoverConnect = false
        } else {
        loadBalanceSecondary = null
        lbUserCancelled = false
        runCatching {
            val lb = LoadBalanceStore.read(
                getApplication<Application>()
            )
            if (lb.enabled) {
                val servers = ServerListStore.load()
                val a = servers.firstOrNull {
                    it.id == lb.profileAId
                }
                val b = servers.firstOrNull {
                    it.id == lb.profileBId
                }
                if (lb.ready && a != null && b != null) {
                    val primaryIsA = loadBalancePrimaryIsA(
                        lb.strategy, a.lastPingMs,
                        b.lastPingMs, lb.alternateNextIsB
                    )
                    val primary =
                        if (primaryIsA) a else b
                    val secondary =
                        if (primaryIsA) b else a
                    if (lb.strategy ==
                        LoadBalanceStrategy.ALTERNATE
                    ) {
                        LoadBalanceStore.save(
                            getApplication<Application>(),
                            lb.copy(
                                alternateNextIsB =
                                    !lb.alternateNextIsB
                            )
                        )
                    }
                    loadBalanceSecondary = secondary.config
                    setActiveConfig(primary.config)
                    appendLog(
                        LogLine(
                            "Load Balance ${lb.strategy.label}" +
                                ": utama \"${primary.config.name}\"" +
                                ", cadangan " +
                                "\"${secondary.config.name}\"",
                            LogKind.CYAN
                        )
                    )
                } else {
                    appendLog(
                        LogLine(
                            "Load Balance aktif tapi profil " +
                                "A/B belum lengkap — CONNECT " +
                                "memakai konfig aktif biasa",
                            LogKind.PINK
                        )
                    )
                }
            }
        }
        }
        // Tanpa config impor yang valid, CONNECT tidak boleh
        // jalan — dulu tombol ini memakai config contoh
        // SG-VIP-LUWAK dan service jalan tanpa tujuan.
        val config = activeConfig
        if (config == null || !config.isValid) {
            _uiState.update { it.copy(notice = "Belum ada konfig — impor konfig dulu") }
            appendLog(LogLine("CONNECT dibatalkan: belum ada konfig yang valid", LogKind.PINK))
            return
        }
        if (config.isExpired) {
            val msg = "Konfig \"${config.name}\" sudah lewat " +
                "masa berlaku — CONNECT tidak dijalankan. " +
                "Hubungi pembuat konfig untuk perpanjangan."
            _uiState.update { it.copy(notice = msg) }
            appendLog(LogLine(msg, LogKind.PINK))
            return
        }
        // CONNECT SELALU memakai mode config aktif (0.1.28).
        // Dulu mode chip menimpa mode config (config.copy(mode =
        // chip)): config SSH yang dijalankan sebagai V2Ray bisa
        // tampil "Status: Connected" padahal bukan koneksi yang
        // dimaksud user (fake-connected, tes perangkat 0.1.23).
        // Chip hanya memilih mode yang DITAMPILKAN/dibuat;
        // bila chip beda dari config aktif, CONNECT tidak jalan
        // — user diarahkan membuat/memilih config mode chip,
        // atau mengembalikan chip ke mode config aktif.
        if (current.selectedMode != config.mode) {
            // 0.2.37 (audit ulang nomor 18): mode sudah
            // di drawer garis tiga sejak 0.2.31, teks
            // peringatan tidak lagi menyebut chip Home.
            val warning = "Mode dipilih " +
                "${current.selectedMode.label} beda dari " +
                "konfig aktif (${config.mode.label}) — " +
                "CONNECT tidak dijalankan. Ketuk mode " +
                "${current.selectedMode.label} di drawer " +
                "untuk buat konfig mode itu, atau ketuk " +
                "mode ${config.mode.label} untuk memakai " +
                "konfig ini."
            appendLog(LogLine("CONNECT dibatalkan: $warning", LogKind.PINK))
            notice(warning)
            return
        }
        // Custom DNS BENARAN: toggle ON = VPN pakai 1.1.1.1
        // (Cloudflare), toggle OFF = pakai DNS dari config impor;
        // kalau config tidak membawa DNS, fallback 1.1.1.1.
        val dns = if (current.customDnsEnabled) {
            "1.1.1.1"
        } else {
            config.dnsServer.ifBlank { "1.1.1.1" }
        }
        val dns2 = if (current.customDnsEnabled) {
            "1.0.0.1"
        } else {
            config.dnsServer2
        }
        // Config efektif yang dikirim ke service: mode TETAP
        // mode config aktif (tidak pernah ditimpa chip).
        // Pilihan V2Ray UI (chip protokol/transport, toggle
        // TLS/REALITY) hanya disalin bila config memang V2Ray —
        // untuk mode lain pilihan itu tidak relevan dan tidak
        // boleh mengubah config-nya.
        val effective = if (config.mode == TunnelMode.V2RAY) {
            // Salinan efektif yang sama dengan dasar
            // Jalur Terpilih (effectiveV2rayConfig):
            // yang ditampilkan = yang dikirim.
            effectiveV2rayConfig(
                config,
                current.v2rayProtocol,
                current.v2rayTransport,
                current.tlsEnabled,
                current.realityEnabled
            ).copy(
                dnsServer = dns,
                dnsServer2 = dns2,
                customDnsEnabled = current.customDnsEnabled
            )
        } else {
            config.copy(
                dnsServer = dns,
                dnsServer2 = dns2,
                // Flag toggle Cloudflare diteruskan apa adanya:
                // OpenVPN native memakainya untuk memutuskan
                // DNS push server vs Cloudflare (mode lain
                // sudah memakai dns/dns2 hasil rewrite di atas).
                customDnsEnabled = current.customDnsEnabled
            )
        }
        // Validasi kredensial per mode SEBELUM engine start:
        // UUID/host/akun kosong gagal presisi di sini, status
        // tidak pernah masuk CONNECTING apalagi Connected.
        val problem = ConfigValidator.validate(effective)
        if (problem != null) {
            appendLog(
                LogLine("CONNECT dibatalkan: $problem", LogKind.PINK)
            )
            notice(problem)
            return
        }
        // Gerbang insecure TUNGGAL (0.1.100): dinilai pada
        // config EFEKTIF (chip TLS Home ikut menentukan),
        // mencakup allowInsecure efektif, Hysteria2 insecure,
        // dan raw JSON allowInsecure/direct luas. Dialog
        // merinci alasannya; persetujuan ditandai transien
        // supaya service (lapis terakhir) bisa membedakan.
        val insecureReasons = InsecureGate.assess(effective)
        // Tampil-sekali (0.2.6): konfig yang sudah
        // disetujui user dengan centang jangan tanya lagi
        // langsung jalan tanpa dialog. Sidik jari field
        // keamanan berubah (edit host/SNI/mode) = tanya
        // lagi. Konfig baru tetap ditanya sekali.
        val alreadyApproved = insecureReasons.isNotEmpty() &&
            InsecureApprovalStore.isApproved(
                getApplication<Application>(), effective
            )
        // 0.2.34: persetujuan dialog hanya berlaku untuk
        // konfig yang persis ditampilkan dialog itu. Konfig
        // aktif diganti sesudah dialog tampil = sidik jari
        // beda = dialog ditampilkan lagi, persetujuan tidak
        // pindah ke konfig/profil lain.
        val resumeMatches = if (resumeAfterInsecure) {
            val pending = pendingInsecureConfig
            pendingInsecureConfig = null
            pending != null &&
                InsecureApprovalStore.fingerprint(pending) ==
                InsecureApprovalStore.fingerprint(effective)
        } else {
            false
        }
        val confirmedForThis = insecureConfirmed &&
            (!resumeAfterInsecure || resumeMatches)
        if (insecureReasons.isNotEmpty() && !confirmedForThis &&
            !alreadyApproved
        ) {
            pendingInsecureConfig = effective
            _uiState.update {
                it.copy(
                    insecureConfirmPending = true,
                    insecureReasons = insecureReasons
                )
            }
            // Koreksi v0.2.51: blok peringatan panjang
            // TIDAK disalin ke Panel Log — isi yang sama
            // sudah dibaca/diputuskan di dialog ini.
            return
        }
        val confirmedEffective = effective.copy(
            insecureConfirmed = confirmedForThis || alreadyApproved
        )
        // CONNECTING dicatat SEBELUM request di-emit: ketukan
        // kedua sesudah ini membaca CONNECTING dan menjadi
        // BATAL, bukan CONNECT kedua (anti dobel-ketuk).
        userRequestedStop = false
        TunnelLogBus.setConnectionState(ConnectionState.CONNECTING)
        _uiState.update {
            it.copy(
                connectionState = ConnectionState.CONNECTING,
                notice = "Menghubungkan ${config.mode.label}..."
            )
        }
        val emitted = _connectRequest.tryEmit(confirmedEffective)
        if (!emitted) {
            // Request tidak sampai ke MainActivity: jangan
            // tinggalkan UI di MENGHUBUNGKAN selamanya.
            appendLog(
                LogLine(
                    "Connection failed: permintaan CONNECT tidak terkirim",
                    LogKind.PINK
                )
            )
            TunnelLogBus.setConnectionState(ConnectionState.DISCONNECTED)
        }
    }

    /**
     * Pilihan yang ikut terkirim saat CONNECT (mode, opsi
     * V2Ray, Custom DNS) terkunci selama CONNECTING /
     * CONNECTED / DISCONNECTING: mengubahnya di tengah jalan
     * tidak mengubah tunnel yang sedang menghubungkan/aktif,
     * jadi UI tidak boleh menampilkannya seolah berlaku.
     * Mengembalikan true kalau aksi harus ditolak.
     */
    private fun connectionLocked(): Boolean {
        return when (_uiState.value.connectionState) {
            ConnectionState.DISCONNECTED -> false
            ConnectionState.CONNECTING -> {
                notice("Sedang menghubungkan — batalkan dulu untuk mengubah pilihan")
                true
            }
            ConnectionState.CONNECTED -> {
                notice("Putuskan dulu untuk mengubah pilihan — tunnel aktif tidak berubah")
                true
            }
            ConnectionState.DISCONNECTING -> {
                notice("Sedang memutus koneksi — tunggu sebentar")
                true
            }
        }
    }

    /**
     * Ketuk chip mode Home (0.1.29): memilih mode DAN memberi
     * tahu pemanggil (MainActivity) boleh membuka editor mode
     * itu. Mengembalikan false bila terkunci koneksi — editor
     * tidak dibuka, tunnel aktif tidak berubah. Anti
     * fake-connect tetap: selectedMode hanya mode yang
     * ditampilkan/dibuat; CONNECT selalu mode config aktif
     * dan ditolak selama chip beda (toggleConnection).
     */
    fun selectMode(mode: TunnelMode): Boolean {
        if (connectionLocked()) return false
        val config = activeConfig
        if (config != null && mode != config.mode) {
            // Chip beda dari config aktif: editor yang dibuka
            // adalah config BARU mode chip — config aktif tidak
            // diubah diam-diam, dan CONNECT tidak jalan sampai
            // config mode chip disimpan + dijadikan aktif.
            val warning = "Editor konfig BARU ${mode.label} — " +
                "konfig aktif ${config.mode.label} tidak diubah"
            _uiState.update { it.copy(selectedMode = mode, notice = warning) }
            appendLog(LogLine(warning, LogKind.PINK))
            return true
        }
        val notice = if (config != null) {
            "Editor konfig aktif ${mode.label}"
        } else {
            "Editor konfig baru ${mode.label}"
        }
        _uiState.update { it.copy(selectedMode = mode, notice = notice) }
        appendLog(LogLine("Mode dipilih: ${mode.engineName}", LogKind.NORMAL))
        return true
    }

    /**
     * Kembalikan chip ke mode config aktif tanpa notice/log
     * (0.1.29): dipakai saat editor dari chip dibatalkan atau
     * config baru disimpan TANPA dijadikan aktif — Home
     * kembali persis seperti sebelum chip diketuk, CONNECT
     * config aktif tidak terblokir chip beda. Tanpa config
     * aktif tidak ada yang dikembalikan.
     */
    fun syncSelectedModeToActive() {
        val config = activeConfig ?: return
        _uiState.update { it.copy(selectedMode = config.mode) }
    }
    fun selectV2RayProtocol(p: V2RayProtocol) {
        if (connectionLocked()) return
        _uiState.update {
            it.withV2rayOptions(
                protocol = p,
                noticeText = "V2Ray: ${p.label}" +
                    v2rayOptionSuffix(it)
            )
        }
    }
    fun selectV2RayTransport(t: V2RayTransport) {
        if (connectionLocked()) return
        _uiState.update {
            it.withV2rayOptions(
                transport = t,
                noticeText = "Transport: ${t.label}" +
                    if (it.v2rayProtocol in setOf(
                            V2RayProtocol.VMESS,
                            V2RayProtocol.VLESS,
                            V2RayProtocol.TROJAN
                        )
                    ) {
                        ""
                    } else {
                        " (tersimpan saja untuk " +
                            "${it.v2rayProtocol.label}, diabaikan)"
                    } + v2rayOptionSuffix(it)
            )
        }
    }
    fun toggleTls() {
        if (connectionLocked()) return
        _uiState.update {
            val on = !it.tlsEnabled
            it.withV2rayOptions(
                tls = on,
                noticeText = "TLS: ${if (on) "ON" else "OFF"}" +
                    tlsStoredOnlyNote(it.v2rayProtocol, on) +
                    v2rayOptionSuffix(it)
            )
        }
    }
    fun toggleReality() {
        if (connectionLocked()) return
        _uiState.update {
            val on = !it.realityEnabled
            it.withV2rayOptions(
                reality = on,
                noticeText = "REALITY: ${if (on) "ON" else "OFF"}" +
                    tlsStoredOnlyNote(it.v2rayProtocol, on) +
                    v2rayOptionSuffix(it)
            )
        }
    }

    /** Kualifikasi 0.1.67: TLS/REALITY hanya dibangun untuk
     * VMess/VLESS/Trojan — notice toggle untuk sub-protokol
     * lain wajib bilang tersimpan saja. */
    private fun tlsStoredOnlyNote(
        protocol: V2RayProtocol,
        on: Boolean
    ): String = if (on && protocol !in setOf(
            V2RayProtocol.VMESS, V2RayProtocol.VLESS,
            V2RayProtocol.TROJAN
        )
    ) {
        " (tersimpan saja untuk ${protocol.label}, diabaikan)"
    } else {
        ""
    }

    /**
     * Laporan crash pembukaan sebelumnya (0.1.67): halaman
     * Notifikasi yatim dihapus, jadi laporan diarahkan ke
     * LOG Home + notice — tidak hilang diam-diam. Halaman
     * crash saat kejadian (CrashActivity) tetap ada.
     */
    fun onPreviousCrash(report: String) {
        appendLog(
            LogLine(
                "Aplikasi crash pada pembukaan sebelumnya — " +
                    "laporan di bawah, salin log untuk dilaporkan:",
                LogKind.PINK
            )
        )
        report.lineSequence().take(40).forEach { line ->
            if (line.isNotBlank()) {
                appendLog(LogLine(line.take(300), LogKind.PINK))
            }
        }
        notice("Crash sebelumnya tercatat — lihat LOG")
    }
    fun toggleCustomDns() {
        if (connectionLocked()) return
        val on = !_uiState.value.customDnsEnabled
        _uiState.update {
            it.copy(
                customDnsEnabled = on,
                // Perilaku nyata saat CONNECT: ON = VPN pakai
                // 1.1.1.1 (Cloudflare), OFF = pakai DNS dari config.
                notice = if (on) "Custom DNS ON — VPN pakai 1.1.1.1 (Cloudflare)"
                else "Custom DNS OFF — VPN pakai DNS dari konfig"
            )
        }
    }
    fun toggleLogOverlay() {
        val nowOn = !_uiState.value.logOverlayEnabled
        val hidden = _uiState.value.homeCardsHidden.toMutableSet()
        if (nowOn) hidden.remove("LOG") else hidden.add("LOG")
        _uiState.update {
            it.copy(
                logOverlayEnabled = nowOn,
                homeCardsHidden = hidden,
                notice = "Panel Log Mini: " +
                    if (nowOn) "ON" else "OFF"
            )
        }
        persistHomeCards()
    }

    /** Toggle tampil kartu Home dari drawer (0.2.16). */
    fun toggleHomeCard(cardId: String) {
        if (cardId == "LOG") { toggleLogOverlay(); return }
        val hidden = _uiState.value.homeCardsHidden.toMutableSet()
        if (!hidden.remove(cardId)) hidden.add(cardId)
        _uiState.update { it.copy(homeCardsHidden = hidden) }
        persistHomeCards()
    }

    /** Sembunyikan kartu lewat geser samping (0.2.16). */
    fun hideHomeCard(cardId: String) {
        if (cardId in _uiState.value.homeCardsHidden) return
        if (cardId == "LOG") { toggleLogOverlay(); return }
        _uiState.update {
            it.copy(homeCardsHidden = it.homeCardsHidden + cardId)
        }
        persistHomeCards()
    }

    /** Urutan kartu baru sesudah seret tukar posisi. */
    fun setHomeCardOrder(order: List<String>) {
        val safe = AppSettingsStore.parseHomeCardOrder(
            order.joinToString(",")
        )
        if (safe == _uiState.value.homeCardOrder) return
        _uiState.update { it.copy(homeCardOrder = safe) }
        persistHomeCards()
    }

    private fun persistHomeCards() {
        runCatching {
            val app = getApplication<Application>()
            AppSettingsStore.saveHomeCardOrder(
                app, _uiState.value.homeCardOrder
            )
            AppSettingsStore.saveHomeCardsHidden(
                app, _uiState.value.homeCardsHidden
            )
        }
    }

    fun clearLogs() {
        // Panel kosong: aksi log nonaktif di UI, dan
        // di sini pun tidak boleh mengaku membersihkan
        // log yang memang tidak ada.
        if (_uiState.value.logs.isEmpty()) {
            notice("Belum ada log untuk dihapus")
            return
        }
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
    fun exportConfig(
        promoHtml: String? = null,
        expiresAtEpochMs: Long? = null,
        // 0.1.76 A3: nama file manual dari halaman Ekspor.
        fileName: String? = null
    ): Pair<String, String>? {
        val config = activeConfig
        if (config == null || !config.isValid) {
            notice("Belum ada konfig aktif — impor konfig dulu sebelum ekspor")
            return null
        }
        // 0.1.74: ekspor polos = jalur utama tanpa kata
        // sandi; promo/masa berlaku dari halaman Ekspor ikut.
        val effective = config.copy(
            promoHtml = promoHtml ?: config.promoHtml,
            expiresAtEpochMs = expiresAtEpochMs
                ?: config.expiresAtEpochMs
        )
        val exportFileName = ConfigExporter.sanitizeFileName(
            fileName, effective
        )
        val json = ConfigExporter.toLwkJson(effective)
        // Round-trip diverifikasi SEBELUM file ditulis:
        // ekspor sendiri harus bisa diimpor balik.
        val roundTrip = ConfigDetector.import(
            exportFileName, json.encodeToByteArray()
        )
        if (roundTrip !is ImportResult.Success) {
            notice(
                "Ekspor dibatalkan: file .lwk gagal uji " +
                    "impor-balik, tidak ada file dibuat"
            )
            return null
        }
        appendLog(
            LogLine(
                "Ekspor konfig ${config.displayName}: file .lwk berisi kredensial — simpan & bagikan hati-hati",
                LogKind.PINK
            )
        )
        notice("File ekspor berisi kredensial — simpan/bagikan hati-hati")
        return exportFileName to json
    }

    /**
     * Ekspor terkunci kata sandi (0.1.48): promo + masa
     * berlaku dari halaman Ekspor menimpa salinan konfig;
     * field Tampil terbaca, Private terenkripsi.
     */
    fun exportLockedConfig(
        password: String,
        promoHtml: String,
        expiresAtEpochMs: Long,
        visibleFields: Set<ExportField>,
        fileName: String? = null,
        onResult: (Pair<String, String>?) -> Unit
    ) {
        val config = activeConfig
        if (config == null || !config.isValid) {
            notice("Belum ada konfig aktif — impor konfig dulu sebelum ekspor")
            onResult(null)
            return
        }
        val effective = config.copy(
            promoHtml = promoHtml,
            expiresAtEpochMs = expiresAtEpochMs
        )
        val exportFileName = ConfigExporter.sanitizeFileName(
            fileName, effective
        )
        notice("Menghubungi server kunci…")
        viewModelScope.launch {
            val configId = LockedExport.newConfigId()
            val fetched = withContext(Dispatchers.IO) {
                ServerKeyClient.fetchKey(
                    LockedExport.DEFAULT_KEY_SERVER, configId
                )
            }
            val serverKey = when (fetched) {
                is ServerKeyClient.Result.Ok -> fetched.key
                is ServerKeyClient.Result.Fail -> {
                    notice(
                        "Ekspor terkunci dibatalkan: " +
                            fetched.reason +
                            ". Tidak ada file dibuat."
                    )
                    onResult(null)
                    return@launch
                }
            }
            val lockedJson = withContext(Dispatchers.IO) {
                runCatching {
                    LockedExport.toLockedJsonV3(
                        effective, password.trim(), visibleFields,
                        configId, LockedExport.DEFAULT_KEY_SERVER,
                        serverKey
                    )
                }.getOrNull()
            }
            val unlocked = lockedJson?.let {
                withContext(Dispatchers.IO) {
                    LockedExport.unlockV3(
                        it.encodeToByteArray(),
                        password.trim(), serverKey
                    )
                }
            }
            val roundTrip = unlocked?.let {
                ConfigDetector.import(exportFileName, it)
            }
            if (lockedJson == null ||
                roundTrip !is ImportResult.Success
            ) {
                notice(
                    "Ekspor terkunci dibatalkan: file gagal uji " +
                        "buka/impor-balik, tidak ada file dibuat"
                )
                onResult(null)
                return@launch
            }
            appendLog(
                LogLine(
                    "Ekspor terkunci server ${config.displayName}: " +
                        "field Private terenkripsi kata sandi + " +
                        "kunci server",
                    LogKind.NORMAL
                )
            )
            onResult(exportFileName to lockedJson)
        }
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
    fun onLogsCopied(count: Int) {
        notice(
            if (count <= 0) {
                "Belum ada log untuk disalin"
            } else {
                "Log disalin ($count baris)"
            }
        )
    }

    private companion object {
        /** Batas menunggu konfirmasi service berhenti; lihat
         * [disconnectWatchdog]. */
        const val DISCONNECT_TIMEOUT_MS = 10_000L

        /** Jeda trailing debounce ganti jaringan. */
        const val NETWORK_DEBOUNCE_MS = 800L

        /** Fallback probe VALIDATED diblokir. */
        const val UNVALIDATED_FALLBACK_MS = 6_000L

        /** Retry terbatas sesudah cek IP gagal
         * (detik ke-3/8/20/45 dari kegagalan). */
        val IP_RETRY_DELAYS_MS = listOf(
            3_000L, 8_000L, 20_000L, 45_000L
        )
    }

    /**
     * Home tampil: cek IP hanya bila BELUM ada hasil
     * (0.1.72). Balik dari halaman lain tidak menembak
     * cek baru — hasil terakhir tetap tampil sampai
     * connect/disconnect/ganti jaringan/refresh manual.
     */
    fun onHomeVisible() {
        // Balik ke Home sesudah ganti kartu di Pengaturan:
        // jaringan fisik beda dari cek terakhir / IP basi
        // = cek ulang paksa, jangan puas IP lama ada.
        val changed = currentNetwork != null &&
            currentNetwork != lastCheckedPhysicalNetwork
        if (changed || _uiState.value.localIpStale ||
            _uiState.value.tunnelIpStale ||
            _uiState.value.localIp.isNullOrEmpty()
        ) {
            refreshIp(manual = false, force = true)
        } else {
            refreshIp(manual = false)
        }
    }

    /**
     * Jaringan berubah (Wi-Fi/data/mode pesawat, callback
     * HomeScreen 0.1.68): IP lama tidak boleh tampil
     * seolah masih berlaku — cek ulang jalur yang sedang
     * aktif. Debounce di refreshLocalIp/refreshTunnelIp.
     */
    fun onNetworkChanged(
        network: Network?,
        validated: Boolean,
        captive: Boolean,
        internet: Boolean,
        source: String? = null
    ) {
        if (source != null) currentNetworkSource = source
        networkKnown = true
        if (network == null) {
            // Offline (mode pesawat): ikatan dibuang, retry
            // dijeda (tidak terbakar), IP terakhir tetap
            // tampil ditandai basi.
            currentNetwork = null
            currentNetworkValidated = false
            validatedNetwork = null
            currentNetworkSource = null
            // Generasi naik (0.2.16): hasil fetch lama yang
            // tiba sesudah offline tidak boleh diterapkan.
            localIpGeneration++
            networkChangeJob?.cancel()
            localIpRetryJob?.cancel()
            localIpRetryJob = null
            localIpFetcher?.cancel()
            // 0.1.112: IP provider DAN IP tunnel lama
            // ditandai basi juga saat CONNECTED — jaringan
            // fisik hilang, keduanya belum terbukti lagi.
            _uiState.update {
                it.copy(
                    localIp = it.localIp?.takeIf { ip ->
                        ip.isNotEmpty()
                    } ?: "",
                    localIpStale = !it.localIp
                        .isNullOrEmpty(),
                    localIpError =
                        "tidak ada jaringan — menunggu…",
                    tunnelIpStale = !it.tunnelIp
                        .isNullOrEmpty(),
                    providerIpRefreshing = false,
                    ipRefreshing = false
                )
            }
            return
        }
        val isNewNetwork = network != currentNetwork
        if (isNewNetwork) {
            // Jaringan baru: ikatan lama BAU dibuang dulu,
            // hanya diisi callback validated jaringan ini.
            currentNetwork = network
            currentNetworkValidated = false
            validatedNetwork = null
            localIpFetcher?.cancel()
            localIpGeneration++
            _uiState.update {
                it.copy(
                    localIpStale = !it.localIp
                        .isNullOrEmpty(),
                    tunnelIpStale = !it.tunnelIp
                        .isNullOrEmpty(),
                    // Fetch lama dibatalkan; indikator tidak
                    // boleh terkunci "mengecek…" (0.2.16).
                    providerIpRefreshing = false
                )
            }
        }
        if (!validated && currentNetworkValidated &&
            network == currentNetwork
        ) {
            // VALIDATED turun: IP lama basi, ikatan lepas.
            currentNetworkValidated = false
            validatedNetwork = null
            _uiState.update {
                it.copy(
                    localIpStale = !it.localIp.isNullOrEmpty(),
                    providerIpRefreshing = true
                )
            }
        }
        if (captive) {
            localIpGeneration++
            localIpFetcher?.cancel()
            _uiState.update {
                it.copy(
                    localIpError =
                        "jaringan butuh login (captive)",
                    providerIpRefreshing = false
                )
            }
            return
        }
        if (validated && !currentNetworkValidated) {
            // Transisi ke VALIDATED: satu-satunya pemicu
            // fetch dari callback jaringan.
            currentNetworkValidated = true
            // Ikatan jaringan fisik dipakai cek IP provider
            // juga saat CONNECTED (melewati VPN).
            validatedNetwork = network
            val resumeAttempt =
                if (pausedRetryAttempt >= 0) {
                    pausedRetryAttempt
                } else {
                    0
                }
            pausedRetryAttempt = -1
            networkChangeJob?.cancel()
            networkChangeJob = viewModelScope.launch {
                delay(NETWORK_DEBOUNCE_MS)
                if (_uiState.value.connectionState ==
                    ConnectionState.CONNECTED
                ) {
                    // Dua-duanya dicek ulang: IP provider
                    // kartu baru + IP tunnel membuktikan
                    // tunnel hidup lewat provider baru.
                    refreshLocalIp(
                        manual = false, notify = false,
                        force = true,
                        retryAttempt = resumeAttempt
                    )
                    refreshIp(manual = false, force = true)
                } else {
                    refreshLocalIp(
                        manual = false, notify = false,
                        force = true,
                        retryAttempt = resumeAttempt
                    )
                }
            }
        } else if (internet && !validated &&
            !currentNetworkValidated
        ) {
            // Ada INTERNET tapi tak kunjung VALIDATED
            // (probe Android diblokir provider): fallback
            // sesudah 6 dtk, dicatat jujur di log.
            if (networkChangeJob?.isActive != true) {
                networkChangeJob = viewModelScope.launch {
                    delay(UNVALIDATED_FALLBACK_MS)
                    if (!currentNetworkValidated &&
                        currentNetwork == network
                    ) {
                        appendLog(
                            LogLine(
                                "Cek IP: jaringan belum " +
                                    "tervalidasi Android — " +
                                    "tetap mencoba",
                                LogKind.PINK
                            )
                        )
                        refreshIp(manual = false, force = true)
                    }
                }
            }
        }
        // Perubahan kapabilitas lain (bandwidth sinyal dll)
        // sengaja diabaikan: tidak me-reset apa pun.
    }

    /** Tombol refresh IP manual di kartu trafik/status. */
    fun refreshIpManually() {
        refreshIp(manual = true)
    }

    private fun refreshIp(manual: Boolean, force: Boolean = false) {
        when (_uiState.value.connectionState) {
            ConnectionState.CONNECTED -> {
                // IP config dicek service lewat tunnel;
                // UI hanya meminta + menampilkan mengecek.
                // 0.1.72: hasil apa pun (berhasil/gagal)
                // yang sudah ada tidak dicek ulang oleh
                // trigger biasa — hanya manual/force.
                if (!manual && !force &&
                    _uiState.value.tunnelIp != null
                ) {
                    return
                }
                _uiState.update {
                    it.copy(
                        // IP tunnel lama tetap tampil
                        // ditandai basi selama cek ulang
                        // (0.1.112), tidak dikosongkan.
                        tunnelIpStale = !it.tunnelIp
                            .isNullOrEmpty(),
                        tunnelIpError = null,
                        ipRefreshing = true,
                        notice = if (manual) {
                            "Mengecek ulang IP…"
                        } else {
                            it.notice
                        }
                    )
                }
                if (manual) {
                    refreshLocalIp(
                        manual = true, notify = false,
                        force = true
                    )
                }
                TunnelLogBus.requestTunnelIpRefresh()
                // ipRefreshing dimatikan saat hasil tunnel
                // tiba (collector tunnelIp di bawah lewat
                // refreshTunnelIpWatch) atau timeout jujur.
                watchTunnelIpRefresh()
            }
            ConnectionState.DISCONNECTED ->
                refreshLocalIp(
                    manual = manual, notify = manual,
                    force = force || manual
                )
            ConnectionState.CONNECTING,
            ConnectionState.DISCONNECTING -> {
                if (manual) {
                    queuedManualIpRefresh = true
                    notice(
                        "Tunggu status koneksi selesai — " +
                            "IP dicek ulang otomatis sesudahnya"
                    )
                }
            }
        }
    }

    private var tunnelIpWatchJob: Job? = null

    /** Matikan indikator refresh tunnel saat hasil tiba;
     * batas 30 dtk supaya tidak menggantung selamanya
     * bila service tidak menjawab. */
    private fun watchTunnelIpRefresh() {
        tunnelIpWatchJob?.cancel()
        tunnelIpWatchJob = viewModelScope.launch {
            val deadline = System.currentTimeMillis() + 30_000L
            while (System.currentTimeMillis() < deadline) {
                if ((!_uiState.value.tunnelIp
                        .isNullOrEmpty() &&
                        !_uiState.value.tunnelIpStale) ||
                    _uiState.value.tunnelIp?.isEmpty() == true ||
                    !_uiState.value.isConnected
                ) {
                    break
                }
                delay(500L)
            }
            _uiState.update { it.copy(ipRefreshing = false) }
        }
    }

    /**
     * Cek IP + provider jaringan sendiri (tanpa tunnel),
     * sekali per pemicu: buka aplikasi, disconnect,
     * jaringan berganti ([force]), atau tombol refresh
     * manual ([manual] = langsung, membatalkan retry yang
     * menunggu). 0.1.108: gagal tidak lagi menetap —
     * retry terbatas 3/8/20/45 dtk ([retryAttempt]),
     * berhenti saat berhasil / status berubah / refresh
     * manual / jaringan berubah lagi. Bukan cek berkala
     * selamanya.
     */
    private fun refreshLocalIp(
        manual: Boolean,
        notify: Boolean = manual,
        force: Boolean = false,
        retryAttempt: Int = 0
    ) {
        // 0.1.112: jalan juga saat CONNECTED — fetch
        // terikat jaringan fisik NOT_VPN, jadi hasilnya
        // IP provider kartu aktif, bukan IP tunnel.
        // Offline diketahui: jangan bakar retry/fetch.
        if (networkKnown && currentNetwork == null &&
            !manual
        ) {
            pausedRetryAttempt = retryAttempt
            return
        }
        val now = System.currentTimeMillis()
        // Single-flight (0.1.110): cek otomatis tidak
        // menumpuk di atas cek yang sedang jalan; manual
        // membatalkan yang lama secara nyata.
        // Force/manual TIDAK tertelan single-flight
        // (0.2.16): cek lama dibatalkan di bawah.
        if (!manual && !force &&
            localIpJob?.isActive == true
        ) return
        if (!manual && !force && retryAttempt == 0 &&
            _uiState.value.localIp != null &&
            !_uiState.value.localIpStale
        ) {
            return
        }
        if (!manual && !force && retryAttempt == 0 &&
            now - lastLocalIpCheckAtMs < 3_000L
        ) {
            return
        }
        lastLocalIpCheckAtMs = now
        val generation = ++localIpGeneration
        localIpFetcher?.cancel()
        localIpJob?.cancel()
        if (retryAttempt == 0) {
            localIpRetryJob?.cancel()
            localIpRetryJob = null
            pausedRetryAttempt = -1
        }
        _uiState.update {
            it.copy(
                // IP terakhir TIDAK dikosongkan (0.1.110):
                // tampil ditandai "terakhir HH:mm" selama
                // cek ulang; belum pernah ada = mengecek.
                localIp = it.localIp?.takeIf { ip ->
                    ip.isNotEmpty()
                },
                localIpStale = !it.localIp.isNullOrEmpty(),
                localIpError = null,
                providerIpRefreshing = true,
                notice = if (notify && retryAttempt == 0) {
                    "Mengecek ulang IP provider…"
                } else {
                    it.notice
                }
            )
        }
        // 0.2.74: fetch WAJIB terikat jaringan fisik.
        // Belum VALIDATED pun ikat jaringan fisik aktif;
        // tidak ada jaringan = jangan fetch tanpa ikatan
        // (saat VPN aktif itu membaca IP tunnel).
        val network = validatedNetwork ?: currentNetwork
        if (network == null && networkKnown) {
            _uiState.update {
                it.copy(
                    localIpError = "tidak ada jaringan — menunggu…",
                    providerIpRefreshing = false
                )
            }
            return
        }
        val fetchSource = currentNetworkSource
        val fetchNetwork = currentNetwork
        val fetcher = PublicIpInfo.Fetcher()
        localIpFetcher = fetcher
        localIpJob = viewModelScope.launch {
            val diagnostics = mutableListOf<String>()
            val result = withContext(Dispatchers.IO) {
                fetcher.fetch(
                    proxy = null, network = network,
                    onDiagnostic = { diagnostics.add(it) }
                )
            }
            if (generation != localIpGeneration) {
                return@launch
            }
            when (result) {
                is PublicIpInfo.Result.Ok -> {
                    lastCheckedPhysicalNetwork = fetchNetwork
                    localIpRetryJob?.cancel()
                    localIpRetryJob = null
                    pausedRetryAttempt = -1
                    _uiState.update {
                        it.copy(
                            localIp = result.info.ip,
                            localProvider = result.info.provider,
                            localIpSource = fetchSource,
                            localIpError = null,
                            localIpCheckedAtMs =
                                System.currentTimeMillis(),
                            localIpStale = false,
                            providerIpRefreshing = false,
                            notice = if (notify) {
                                "IP provider: ${result.info.ip}"
                            } else {
                                it.notice
                            }
                        )
                    }
                }
                is PublicIpInfo.Result.Failed -> {
                    // Diagnostik per endpoint ke log,
                    // tersanitasi (tanpa IP).
                    if (diagnostics.isNotEmpty()) {
                        appendLog(
                            LogLine(
                                "Cek IP gagal: " +
                                    diagnostics.joinToString(
                                        "; "
                                    ),
                                LogKind.PINK
                            )
                        )
                    }
                    val retryDelayMs =
                        IP_RETRY_DELAYS_MS.getOrNull(retryAttempt)
                    if (retryDelayMs != null) {
                        _uiState.update {
                            it.copy(
                                localIp = it.localIp?.takeIf { ip ->
                                    ip.isNotEmpty()
                                } ?: "",
                                localIpStale = !it.localIp
                                    .isNullOrEmpty(),
                                localIpError =
                                    "jaringan belum stabil — " +
                                        "mencoba lagi…",
                                providerIpRefreshing = true
                            )
                        }
                        localIpRetryJob =
                            viewModelScope.launch {
                                delay(retryDelayMs)
                                if (generation !=
                                    localIpGeneration
                                ) {
                                    return@launch
                                }
                                // Jeda offline: retry lanjut
                                // saat validated kembali.
                                if (networkKnown &&
                                    currentNetwork == null
                                ) {
                                    pausedRetryAttempt =
                                        retryAttempt + 1
                                    return@launch
                                }
                                refreshLocalIp(
                                    manual = false,
                                    notify = notify,
                                    force = true,
                                    retryAttempt =
                                        retryAttempt + 1
                                )
                            }
                    } else {
                        _uiState.update {
                            it.copy(
                                localIp = it.localIp?.takeIf { ip ->
                                    ip.isNotEmpty()
                                } ?: "",
                                localIpStale = !it.localIp
                                    .isNullOrEmpty(),
                                localIpError =
                                    "semua layanan " +
                                        "tidak terjangkau",
                                providerIpRefreshing = false,
                                notice = if (notify) {
                                    "Cek IP provider gagal: " +
                                        "semua layanan tidak " +
                                        "terjangkau — ketuk " +
                                        "Perbarui IP untuk " +
                                        "coba lagi"
                                } else {
                                    it.notice
                                }
                            )
                        }
                    }
                }
            }
        }
    }

}
