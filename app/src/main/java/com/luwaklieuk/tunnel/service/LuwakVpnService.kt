package com.luwaklieuk.tunnel.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.net.VpnService
import android.os.Build
import android.os.ParcelFileDescriptor
import com.luwaklieuk.tunnel.core.LogKind
import com.luwaklieuk.tunnel.core.LogLine
import com.luwaklieuk.tunnel.core.TunnelMode
import com.luwaklieuk.tunnel.core.V2RayProtocol
import com.luwaklieuk.tunnel.core.V2RayTransport
import com.luwaklieuk.tunnel.core.config.ConfigFormat
import com.luwaklieuk.tunnel.core.config.LuwakConfig
import com.luwaklieuk.tunnel.core.mode.ConnectionState
import com.luwaklieuk.tunnel.core.mode.EngineResult
import com.luwaklieuk.tunnel.core.mode.SlowDnsEngine
import com.luwaklieuk.tunnel.core.mode.TunnelEngineManager
import com.luwaklieuk.tunnel.core.mode.TunnelLogBus
import com.luwaklieuk.tunnel.core.mode.TunnelStats
import java.net.Inet4Address
import java.net.InetAddress
import java.util.concurrent.atomic.AtomicInteger
import com.luwaklieuk.tunnel.core.v2ray.V2RayCore

/**
 * VpnService Luwaklieuk — BENERAN, untuk SSH + Websocket.
 *
 * Alur:
 *  Home CONNECT -> HomeViewModel (emit connect request)
 *   -> MainActivity (VpnService.prepare, lalu startForegroundService)
 *   -> onStartCommand: foreground notification + TUN establish
 *   -> thread background: TunnelEngineManager.start(config)
 *      (SSH + Websocket: JSch di atas WebSocket, SOCKS 127.0.0.1:1080)
 *   -> log + status dikirim ke UI lewat TunnelLogBus
 * Status jujur (0.1.12): CONNECTING sejak start diterima,
 * CONNECTED hanya setelah engine Started, DISCONNECTING
 * selama stop, DISCONNECTED setelah berhenti/gagal. Batal
 * saat CONNECTING menghentikan engine beneran; generasi
 * connect mencegah thread lama menandai CONNECTED zombie.
 *
 * Routing paket TUN -> SOCKS: hev-socks5-tunnel (native C)
 * lewat TunForwarderFactory. Kalau library native belum
 * ter-build, factory jatuh ke NoOpTunForwarder dan menulis
 * itu jelas di log — SOCKS tetap jalan, traffic sistem belum
 * dialihkan. Lihat docs/TUN2SOCKS.md.
 */
class LuwakVpnService : VpnService() {

    companion object {
        const val ACTION_STOP = "com.luwaklieuk.tunnel.STOP"
        private const val CHANNEL_ID = "luwaklieuk_tunnel"
        private const val NOTIF_ID = 1

        fun intent(context: Context, config: LuwakConfig): Intent {
            return Intent(context, LuwakVpnService::class.java).apply {
                putExtra("mode", config.mode.name)
                putExtra("serverHost", config.serverHost)
                putExtra("serverPort", config.serverPort)
                putExtra("sshUsername", config.sshUsername)
                putExtra("sshPassword", config.sshPassword)
                putExtra("payload", config.payload)
                putExtra("sni", config.sni)
                putExtra("proxyHost", config.proxyHost)
                putExtra("proxyPort", config.proxyPort)
                putExtra("customIp", config.customIp)
                putExtra("payloadEnhanced", config.payloadEnhanced)
                putExtra("v2rayMux", config.v2rayMux)
                putExtra("dnsServer", config.dnsServer)
                putExtra("dnsServer2", config.dnsServer2)
                putExtra("proxyUsername", config.proxyUsername)
                putExtra("proxyPassword", config.proxyPassword)
                putExtra("wsUseFraming", config.wsUseFraming)
                putExtra("socksPort", config.socksPort)
                // V2Ray — semua field dibawa lewat Intent, karena
                // service dimulai lewat Intent dan config tidak
                // bisa dibagikan lewat objek.
                putExtra("v2rayProtocol", config.v2rayProtocol.name)
                putExtra("v2rayTransport", config.v2rayTransport.name)
                putExtra("v2rayTls", config.v2rayTls)
                putExtra("v2rayReality", config.v2rayReality)
                putExtra("v2rayUuid", config.v2rayUuid)
                putExtra("v2rayAlterId", config.v2rayAlterId)
                putExtra("v2raySecurity", config.v2raySecurity)
                putExtra("v2rayFlow", config.v2rayFlow)
                putExtra("v2rayPassword", config.v2rayPassword)
                putExtra("v2rayMethod", config.v2rayMethod)
                putExtra("v2rayPath", config.v2rayPath)
                putExtra("v2rayHost", config.v2rayHost)
                putExtra("v2rayServiceName", config.v2rayServiceName)
                putExtra("v2rayRealityPublicKey", config.v2rayRealityPublicKey)
                putExtra("v2rayRealityShortId", config.v2rayRealityShortId)
                putExtra("v2rayRealityFingerprint", config.v2rayRealityFingerprint)
                putExtra("v2rayWireguardPrivateKey", config.v2rayWireguardPrivateKey)
                putExtra("v2rayWireguardPublicKey", config.v2rayWireguardPublicKey)
                putExtra("v2rayWireguardPresharedKey", config.v2rayWireguardPresharedKey)
                putExtra("ssPlugin", config.ssPlugin)
                putExtra("wireguardAddress", config.wireguardAddress)
                putExtra("wireguardAllowedIps", config.wireguardAllowedIps)
                putExtra("wireguardMtu", config.wireguardMtu)
                // Hysteria2 standalone.
                putExtra("hysteriaAuth", config.hysteriaAuth)
                putExtra("hysteriaObfsType", config.hysteriaObfsType)
                putExtra("hysteriaObfsPassword", config.hysteriaObfsPassword)
                putExtra("hysteriaInsecure", config.hysteriaInsecure)
                putExtra("hysteriaUpMbps", config.hysteriaUpMbps)
                putExtra("hysteriaDownMbps", config.hysteriaDownMbps)
                putExtra("hysteriaPortRange", config.hysteriaPortRange)
                putExtra("hysteriaPinSha256", config.hysteriaPinSha256)
                // SlowDNS/DNSTT standalone.
                putExtra("dnsttServerName", config.dnsttServerName)
                putExtra("dnsttPublicKey", config.dnsttPublicKey)
                putExtra("dnsttUdpDnsHost", config.dnsttUdpDnsHost)
                putExtra("dnsttUdpDnsPort", config.dnsttUdpDnsPort)
                // UDP Custom (persiapan jujur; engine gagal
                // presisi, log range tanpa password).
                putExtra("udpPortRange", config.udpPortRange)
                // OpenVPN (fondasi config; engine skeleton
                // me-log remote/proto/raw tanpa password).
                putExtra("rawOvpnConfig", config.rawOvpnConfig)
                putExtra("sourceFileName", config.sourceFileName)
            }
        }

        fun configFromIntent(intent: Intent): LuwakConfig? {
            val host = intent.getStringExtra("serverHost") ?: return null
            return LuwakConfig(
                name = intent.getStringExtra("sourceFileName")?.substringBeforeLast('.') ?: host,
                mode = runCatching { TunnelMode.valueOf(intent.getStringExtra("mode") ?: "SSH_WEBSOCKET") }
                    .getOrDefault(TunnelMode.SSH_WEBSOCKET),
                serverHost = host,
                serverPort = intent.getIntExtra("serverPort", 443),
                sshUsername = intent.getStringExtra("sshUsername") ?: "",
                sshPassword = intent.getStringExtra("sshPassword") ?: "",
                payload = intent.getStringExtra("payload") ?: "",
                sni = intent.getStringExtra("sni") ?: "",
                proxyHost = intent.getStringExtra("proxyHost") ?: "",
                proxyPort = intent.getIntExtra("proxyPort", 0),
                customIp = intent.getStringExtra("customIp") ?: "",
                payloadEnhanced = intent.getBooleanExtra("payloadEnhanced", false),
                v2rayMux = intent.getBooleanExtra("v2rayMux", false),
                dnsServer = intent.getStringExtra("dnsServer") ?: "1.1.1.1",
                dnsServer2 = intent.getStringExtra("dnsServer2") ?: "",
                proxyUsername = intent.getStringExtra("proxyUsername") ?: "",
                proxyPassword = intent.getStringExtra("proxyPassword") ?: "",
                wsUseFraming = intent.getBooleanExtra("wsUseFraming", true),
                socksPort = intent.getIntExtra("socksPort", 1080),
                v2rayProtocol = runCatching { V2RayProtocol.valueOf(intent.getStringExtra("v2rayProtocol") ?: "VMESS") }
                    .getOrDefault(V2RayProtocol.VMESS),
                v2rayTransport = runCatching { V2RayTransport.valueOf(intent.getStringExtra("v2rayTransport") ?: "WEBSOCKET") }
                    .getOrDefault(V2RayTransport.WEBSOCKET),
                v2rayTls = intent.getBooleanExtra("v2rayTls", true),
                v2rayReality = intent.getBooleanExtra("v2rayReality", false),
                v2rayUuid = intent.getStringExtra("v2rayUuid") ?: "",
                v2rayAlterId = intent.getIntExtra("v2rayAlterId", 0),
                v2raySecurity = intent.getStringExtra("v2raySecurity") ?: "auto",
                v2rayFlow = intent.getStringExtra("v2rayFlow") ?: "",
                v2rayPassword = intent.getStringExtra("v2rayPassword") ?: "",
                v2rayMethod = intent.getStringExtra("v2rayMethod") ?: "aes-128-gcm",
                v2rayPath = intent.getStringExtra("v2rayPath") ?: "",
                v2rayHost = intent.getStringExtra("v2rayHost") ?: "",
                v2rayServiceName = intent.getStringExtra("v2rayServiceName") ?: "",
                v2rayRealityPublicKey = intent.getStringExtra("v2rayRealityPublicKey") ?: "",
                v2rayRealityShortId = intent.getStringExtra("v2rayRealityShortId") ?: "",
                v2rayRealityFingerprint = intent.getStringExtra("v2rayRealityFingerprint") ?: "chrome",
                v2rayWireguardPrivateKey = intent.getStringExtra("v2rayWireguardPrivateKey") ?: "",
                v2rayWireguardPublicKey = intent.getStringExtra("v2rayWireguardPublicKey") ?: "",
                v2rayWireguardPresharedKey = intent.getStringExtra("v2rayWireguardPresharedKey") ?: "",
                ssPlugin = intent.getStringExtra("ssPlugin") ?: "",
                wireguardAddress = intent.getStringExtra("wireguardAddress") ?: "",
                wireguardAllowedIps = intent.getStringExtra("wireguardAllowedIps") ?: "",
                wireguardMtu = intent.getIntExtra("wireguardMtu", 0),
                hysteriaAuth = intent.getStringExtra("hysteriaAuth") ?: "",
                hysteriaObfsType = intent.getStringExtra("hysteriaObfsType") ?: "",
                hysteriaObfsPassword = intent.getStringExtra("hysteriaObfsPassword") ?: "",
                hysteriaInsecure = intent.getBooleanExtra("hysteriaInsecure", false),
                hysteriaUpMbps = intent.getIntExtra("hysteriaUpMbps", 0),
                hysteriaDownMbps = intent.getIntExtra("hysteriaDownMbps", 0),
                hysteriaPortRange = intent.getStringExtra("hysteriaPortRange") ?: "",
                hysteriaPinSha256 = intent.getStringExtra("hysteriaPinSha256") ?: "",
                dnsttServerName = intent.getStringExtra("dnsttServerName") ?: "",
                dnsttPublicKey = intent.getStringExtra("dnsttPublicKey") ?: "",
                dnsttUdpDnsHost = intent.getStringExtra("dnsttUdpDnsHost") ?: "",
                dnsttUdpDnsPort = intent.getIntExtra("dnsttUdpDnsPort", 0),
                udpPortRange = intent.getStringExtra("udpPortRange") ?: "",
                rawOvpnConfig = intent.getStringExtra("rawOvpnConfig") ?: "",
                sourceFormat = ConfigFormat.LUWAK,
                sourceFileName = intent.getStringExtra("sourceFileName") ?: "config.lwk"
            )
        }
    }

    private var tunFd: ParcelFileDescriptor? = null
    private var currentMode: TunnelMode = TunnelMode.SSH_WEBSOCKET
    private var forwarder: TunForwarder? = null
    @Volatile private var running = false

    /**
     * Kunci transisi status (0.1.12). Thread connect berjalan
     * di background sementara batal/DISCONNECT datang di main
     * thread; tanpa kunci, engine yang selesai SETELAH user
     * membatalkan akan menandai CONNECTED lagi (zombie).
     * [connectGeneration] naik tiap connect baru dan tiap
     * stop: thread connect lama yang generasinya basi tidak
     * boleh menyentuh status — ia hanya membersihkan engine/
     * forwarder/TUN miliknya sendiri.
     */
    private val stateLock = Any()
    private val connectGeneration = AtomicInteger(0)

    /**
     * Generasi polling statistik: tiap start/stop menaikkan
     * nilai ini, thread polling lama berhenti sendiri saat
     * generasinya tidak lagi yang terbaru (reconnect cepat
     * tidak meninggalkan dua thread polling).
     */
    private val statsGeneration = AtomicInteger(0)

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopTunnel()
            stopSelf()
            return Service.START_NOT_STICKY
        }
        // Anti dobel-start di service: CONNECT kedua saat masih
        // CONNECTING/CONNECTED tidak memulai thread/engine kedua.
        // (UI juga mengunci ini; ini pengaman jalur lain, mis.
        // ketukan ganda sebelum UI sempat berubah status.)
        if (running) {
            TunnelLogBus.emit(
                LogLine(
                    "CONNECT diabaikan: tunnel sudah menghubungkan/terhubung",
                    LogKind.PINK
                )
            )
            return Service.START_STICKY
        }
        val config = intent?.let { configFromIntent(it) } ?: run {
            TunnelLogBus.emit(LogLine("Connection failed: config tidak ditemukan di Intent", LogKind.PINK))
            TunnelLogBus.setConnectionState(ConnectionState.DISCONNECTED)
            stopSelf()
            return Service.START_NOT_STICKY
        }
        val generation = synchronized(stateLock) {
            running = true
            currentMode = config.mode
            // Konfirmasi CONNECTING dari service (UI sudah
            // menandainya saat tombol ditekan).
            TunnelLogBus.setConnectionState(ConnectionState.CONNECTING)
            connectGeneration.incrementAndGet()
        }
        try {
            startForegroundWithNotification(config)
        } catch (e: Exception) {
            // Foreground service ditolak sistem: gagal jujur,
            // jangan tinggalkan status CONNECTING menggantung.
            failConnect(
                generation,
                startId,
                config.mode,
                "Connection failed: foreground service gagal dimulai " +
                    "(${e.message ?: e.javaClass.simpleName})"
            )
            return Service.START_NOT_STICKY
        }
        val allowedApps =
            intent.getStringArrayListExtra("allowedApps") ?: emptyList<String>()
        Thread {
            try {
                connectInBackground(generation, startId, config, allowedApps)
            } catch (e: Throwable) {
                // Engine/service melempar di luar jalur
                // EngineResult.Failed: tetap kembali ke
                // DISCONNECTED dengan alasan, bukan CONNECTING
                // selamanya di foreground service yang menggantung.
                failConnect(
                    generation,
                    startId,
                    config.mode,
                    "Connection failed: ${e.message ?: e.javaClass.simpleName}"
                )
            }
        }.apply {
            isDaemon = true
            name = "luwak-connect"
        }.start()
        return Service.START_STICKY
    }

    /** True selama [generation] masih percobaan connect yang hidup. */
    private fun isCurrent(generation: Int): Boolean =
        running && connectGeneration.get() == generation

    /**
     * Kegagalan connect: kembali ke DISCONNECTED + log alasan +
     * bersihkan engine/forwarder/TUN + stopSelf. Kalau
     * generasinya sudah basi (user membatalkan / connect baru
     * mengambil alih), status TIDAK disentuh — pemilik status
     * sekarang adalah generasi yang lebih baru.
     */
    private fun failConnect(generation: Int, startId: Int, mode: TunnelMode, reason: String) {
        val resources = synchronized(stateLock) {
            if (!running || connectGeneration.get() != generation) {
                return
            }
            running = false
            connectGeneration.incrementAndGet()
            TunnelLogBus.emit(LogLine(reason, LogKind.PINK))
            TunnelLogBus.setConnectionState(ConnectionState.DISCONNECTED)
            val fwd = forwarder
            val fd = tunFd
            forwarder = null
            tunFd = null
            fwd to fd
        }
        stopStatsPolling()
        try { TunnelEngineManager.stop(mode) } catch (_: Exception) { }
        try { resources.first?.stop() } catch (_: Exception) { }
        try { resources.second?.close() } catch (_: Exception) { }
        // stopSelf(startId): kalau user sudah CONNECT lagi dan
        // start command baru sudah diterima, kegagalan lama ini
        // tidak boleh membunuh service percobaan baru.
        stopSelf(startId)
    }

    /**
     * Isi thread connect. Setiap tahap memeriksa [isCurrent]:
     * kalau user membatalkan di tengah (stopTunnel menaikkan
     * generasi), tahap berikutnya tidak jalan dan resource
     * lokal tahap ini dibersihkan — batal benar-benar
     * menghentikan service/engine, bukan cuma mengubah UI.
     */
    private fun connectInBackground(
        generation: Int,
        startId: Int,
        config: LuwakConfig,
        allowedApps: List<String>
    ) {
        if (!isCurrent(generation)) return
        // Hysteria2: socket QUIC ada di proses anak, TIDAK
        // bisa di-protect() dari Kotlin, jadi IP server harus
        // dikecualikan dari route TUN supaya trafiknya tidak
        // masuk TUN sendiri (loop). Host domain diresolusi
        // SEKARANG, sebelum TUN naik — sesudah TUN naik DNS
        // akan lewat tunnel yang belum jadi. Config efektif
        // memakai IP hasil resolusi; SNI tetap domain asli
        // (atau SNI config bila diisi) supaya verifikasi
        // sertifikat TLS tetap terhadap nama yang benar.
        var effectiveConfig = config
        var excludedServerIps: List<String> = emptyList()
        if (config.mode == TunnelMode.HYSTERIA2) {
            val resolved = resolveHysteriaServer(config)
            if (resolved == null) {
                failConnect(
                    generation,
                    startId,
                    config.mode,
                    "Status: Idle • resolusi server Hysteria2 gagal (lihat log di atas)"
                )
                return
            }
            effectiveConfig = resolved.first
            excludedServerIps = resolved.second
        }
        // SlowDNS: pola yang sama — socket UDP dnstt-client
        // ada di proses anak, tidak bisa di-protect(), jadi
        // IP RESOLVER dikecualikan dari route TUN dan hostname
        // resolver diresolusi sebelum TUN naik. Engine menerima
        // resolver IP efektif lewat config salinan ini.
        if (config.mode == TunnelMode.SLOW_DNS) {
            val resolved = resolveSlowDnsResolver(config)
            if (resolved == null) {
                failConnect(
                    generation,
                    startId,
                    config.mode,
                    "Status: Idle • resolusi resolver SlowDNS gagal (lihat log di atas)"
                )
                return
            }
            effectiveConfig = resolved.first
            excludedServerIps = resolved.second
        }
        if (!isCurrent(generation)) return
        val fd = establishTun(effectiveConfig, allowedApps, excludedServerIps)
        if (fd == null) {
            failConnect(
                generation,
                startId,
                config.mode,
                "Connection failed: TUN tidak bisa dibuka (izin VPN dicabut?)"
            )
            return
        }
        val fwd = TunForwarderFactory.create(this) { line -> TunnelLogBus.emit(line) }
        val adopted = synchronized(stateLock) {
            if (running && connectGeneration.get() == generation) {
                tunFd = fd
                forwarder = fwd
                true
            } else {
                false
            }
        }
        if (!adopted) {
            // Dibatalkan saat TUN dibuka: tutup milik sendiri,
            // jangan sentuh status/resource generasi lain.
            try { fd.close() } catch (_: Exception) { }
            return
        }
        fwd.start(fd, effectiveConfig.socksPort) { line -> TunnelLogBus.emit(line) }
        // V2Ray: inisialisasi core (idempotent — sudah dipanggil
        // MainActivity juga; ini pengaman kalau service di-restart
        // sistem tanpa MainActivity). Kalau .so tidak termuat /
        // init gagal, batalkan dengan jelas sebelum engine jalan.
        if (config.mode == TunnelMode.V2RAY || config.mode == TunnelMode.SHADOWSOCKS ||
            config.mode == TunnelMode.WIREGUARD) {
            try {
                V2RayCore.init(this)
            } catch (e: Throwable) {
                failConnect(
                    generation,
                    startId,
                    config.mode,
                    "Connection failed: V2Ray core gagal di-init: " +
                        (e.message ?: e.javaClass.simpleName)
                )
                return
            }
        }
        if (!isCurrent(generation)) {
            // Dibatalkan sebelum engine mulai. stopTunnel sudah
            // membersihkan status, tapi forwarder bisa saja
            // baru start SETELAH stopTunnel melewatinya —
            // hentikan milik sendiri di sini (stop idempoten).
            try { fwd.stop() } catch (_: Exception) { }
            try { fd.close() } catch (_: Exception) { }
            return
        }
        when (val result = TunnelEngineManager.start(effectiveConfig, this) { line -> TunnelLogBus.emit(line) }) {
            is EngineResult.Started -> {
                // Transisi CONNECTED atomik terhadap stopTunnel:
                // yang mengambil kunci duluan yang menang. Kalau
                // batal menang, engine yang baru jalan ini
                // dihentikan lagi di sini — tidak ada zombie
                // CONNECTED setelah user membatalkan.
                val mine = synchronized(stateLock) {
                    if (running && connectGeneration.get() == generation) {
                        TunnelLogBus.setConnectionState(ConnectionState.CONNECTED)
                        true
                    } else {
                        false
                    }
                }
                if (mine) {
                    startStatsPolling(fwd)
                    TunnelLogBus.emit(LogLine("Status: Connected • ${effectiveConfig.mode.engineName}", LogKind.CYAN))
                } else {
                    try { TunnelEngineManager.stop(effectiveConfig.mode) } catch (_: Exception) { }
                    try { fwd.stop() } catch (_: Exception) { }
                    try { fd.close() } catch (_: Exception) { }
                    TunnelLogBus.emit(
                        LogLine(
                            "Koneksi dibatalkan sebelum selesai — engine dihentikan",
                            LogKind.PINK
                        )
                    )
                }
            }
            is EngineResult.Failed -> {
                failConnect(
                    generation,
                    startId,
                    config.mode,
                    "Status: Idle • ${result.reason}"
                )
            }
        }
    }

    private fun isIpLiteral(value: String): Boolean {
        if (':' in value) {
            if (!value.all {
                    it.isDigit() || it in 'a'..'f' ||
                        it in 'A'..'F' || it == ':' || it == '.'
                }
            ) {
                return false
            }
            return try {
                InetAddress.getByName(value) != null
            } catch (_: Exception) {
                false
            }
        }
        val octets = value.split('.')
        return octets.size == 4 && octets.all { octet ->
            octet.isNotEmpty() && octet.length <= 3 &&
                octet.all { it.isDigit() } &&
                (octet.toIntOrNull() ?: -1) in 0..255
        }
    }

    /**
     * Per-app VPN: kalau [allowedApps] tidak kosong, hanya aplikasi
     * itu yang lewat VPN (addAllowedApplication per package).
     * Daftar kosong = semua aplikasi lewat VPN (perilaku lama).
     * DNS tidak pernah kosong: blank -> 1.1.1.1 (addDnsServer
     * dengan string kosong akan melempar dan menggagalkan TUN).
     */
    private fun establishTun(
        config: LuwakConfig,
        allowedApps: List<String> = emptyList(),
        excludedServerIps: List<String> = emptyList()
    ): ParcelFileDescriptor? {
        return try {
            val dns = config.dnsServer.ifBlank { "1.1.1.1" }
            val builder = Builder()
                .setSession("Luwaklieuk")
                .addAddress("10.8.0.2", 32)
                .addDnsServer(dns)
                .setMtu(1500)
            // DNS kedua hanya bila IP literal valid (addDnsServer
            // menolak hostname) dan berbeda dari DNS pertama.
            val dns2 = config.dnsServer2.trim()
            if (dns2.isNotBlank() && dns2 != dns && isIpLiteral(dns2)) {
                builder.addDnsServer(dns2)
            }
            if (excludedServerIps.isEmpty()) {
                builder.addRoute("0.0.0.0", 0)
            } else {
                // Route 0.0.0.0/0 dipecah (prefix splitting)
                // menghindari IP tujuan proses anak (server
                // Hysteria2 / resolver SlowDNS): UDP proses
                // anak ke IP itu lewat jaringan asli, bukan
                // masuk TUN sendiri. Konsekuensi jujur: trafik
                // aplikasi lain ke IP yang sama juga tidak
                // lewat VPN selama mode ini jalan.
                // (Builder.excludeRoute baru ada API 33;
                // minSdk 24, jadi pecah prefix manual.)
                addRoutesExcluding(builder, excludedServerIps)
                val excludedWhat = if (config.mode == TunnelMode.SLOW_DNS) {
                    "IP resolver SlowDNS"
                } else {
                    "IP server Hysteria2"
                }
                TunnelLogBus.emit(
                    LogLine(
                        "Route TUN mengecualikan $excludedWhat " +
                            excludedServerIps.joinToString(", ") +
                            " (anti-loop UDP proses anak)",
                        LogKind.NORMAL
                    )
                )
                if (allowedApps.isNotEmpty()) {
                    // Per-app VPN + pengecualian route: route
                    // hanya berlaku untuk aplikasi terpilih,
                    // dan trafik mereka ke IP terlarang itu
                    // tetap di luar VPN. Proses anak sendiri
                    // milik app ini dan jalan di luar TUN.
                    TunnelLogBus.emit(
                        LogLine(
                            "Per-app VPN aktif: pengecualian $excludedWhat " +
                                "berlaku untuk aplikasi terpilih — trafik " +
                                "mereka ke IP itu tidak lewat VPN",
                            LogKind.NORMAL
                        )
                    )
                }
            }
            for (pkg in allowedApps) {
                try {
                    builder.addAllowedApplication(pkg)
                } catch (e: Exception) {
                    // Satu package gagal (mis. sudah di-uninstall)
                    // dilewati saja, jangan gagalkan seluruh TUN.
                    TunnelLogBus.emit(
                        LogLine("Per-app VPN: lewati $pkg (${e.message})", LogKind.PINK)
                    )
                }
            }
            builder.establish()
        } catch (e: Exception) {
            TunnelLogBus.emit(LogLine("Connection failed: TUN error ${e.message}", LogKind.PINK))
            null
        }
    }

    /**
     * Resolusi host Hysteria2 sebelum TUN naik. Mengembalikan
     * (config efektif, daftar IP IPv4 server untuk dikecualikan
     * dari route TUN), atau null bila resolusi gagal (pesan
     * sudah di-log; pemanggil membatalkan connect).
     *
     * - Host IPv4 literal: config apa adanya, IP itu dikecualikan.
     * - Host domain: config efektif serverHost = IPv4 pertama
     *   hasil resolusi, sni = SNI config atau domain aslinya,
     *   SEMUA IPv4 hasil resolusi dikecualikan dari route.
     * - Hanya IPv6: TUN kita IPv4 saja (tidak ada route IPv6),
     *   jadi trafik IPv6 memang tidak masuk TUN; config apa
     *   adanya, tanpa pengecualian, dan itu di-log jujur.
     */
    private fun resolveHysteriaServer(
        config: LuwakConfig
    ): Pair<LuwakConfig, List<String>>? {
        val host = config.serverHost.trim()
        if (host.isEmpty()) {
            // Engine akan gagal jujur soal host kosong; di sini
            // jangan gagalkan lebih dulu dengan pesan DNS.
            return config to emptyList()
        }
        if (parseIpv4(host) != null) {
            return config to listOf(host)
        }
        if (host.contains(":")) {
            TunnelLogBus.emit(
                LogLine(
                    "Hysteria2: host IPv6 literal — TUN hanya IPv4, " +
                        "trafik IPv6 tidak masuk TUN (tidak perlu pengecualian route)",
                    LogKind.NORMAL
                )
            )
            return config to emptyList()
        }
        val addresses = try {
            InetAddress.getAllByName(host).toList()
        } catch (e: Exception) {
            TunnelLogBus.emit(
                LogLine(
                    "Connection failed: Hysteria2: resolusi DNS $host gagal " +
                        "(${e.message ?: e.javaClass.simpleName}) — periksa host/koneksi",
                    LogKind.PINK
                )
            )
            return null
        }
        val ipv4 = addresses.filterIsInstance<Inet4Address>()
            .mapNotNull { it.hostAddress }
            .distinct()
        if (ipv4.isEmpty()) {
            TunnelLogBus.emit(
                LogLine(
                    "Hysteria2: $host hanya punya alamat IPv6 — TUN hanya IPv4, " +
                        "trafik IPv6 tidak masuk TUN (tidak perlu pengecualian route)",
                    LogKind.NORMAL
                )
            )
            return config to emptyList()
        }
        val effective = config.copy(
            serverHost = ipv4.first(),
            sni = config.sni.ifBlank { host }
        )
        TunnelLogBus.emit(
            LogLine(
                "Hysteria2: $host -> ${ipv4.joinToString(", ")} " +
                    "(diresolusi sebelum TUN naik; SNI ${effective.sni})",
                LogKind.NORMAL
            )
        )
        return effective to ipv4
    }

    /**
     * Resolusi resolver SlowDNS sebelum TUN naik. Mengembalikan
     * (config efektif dengan dnsttUdpDnsHost = IP resolver,
     * daftar IP IPv4 resolver untuk dikecualikan dari route
     * TUN), atau null bila resolusi/port gagal (pesan sudah
     * di-log; pemanggil membatalkan connect).
     *
     * - Resolver kosong: default 8.8.8.8 (engine juga default
     *   yang sama) — di-log eksplisit, dan IP default itu
     *   tetap dikecualikan dari route.
     * - IP IPv4 literal: config apa adanya, IP dikecualikan.
     * - Hostname: config efektif memakai IPv4 pertama hasil
     *   resolusi, semua IPv4 hasil resolusi dikecualikan.
     * - Hanya IPv6: TUN IPv4 saja, trafik IPv6 tidak masuk
     *   TUN; config efektif memakai alamat IPv6 itu, tanpa
     *   pengecualian, dan itu di-log jujur.
     */
    private fun resolveSlowDnsResolver(
        config: LuwakConfig
    ): Pair<LuwakConfig, List<String>>? {
        if (config.dnsttUdpDnsPort != 0 &&
            config.dnsttUdpDnsPort !in 1..65535
        ) {
            TunnelLogBus.emit(
                LogLine(
                    "Connection failed: SlowDNS: port resolver UDP " +
                        "tidak valid (${config.dnsttUdpDnsPort}) — " +
                        "harus 1-65535 atau 0 (default 53)",
                    LogKind.PINK
                )
            )
            return null
        }
        val hostRaw = config.dnsttUdpDnsHost.trim()
        val host = hostRaw.ifBlank { SlowDnsEngine.DEFAULT_RESOLVER_HOST }
        if (hostRaw.isBlank()) {
            TunnelLogBus.emit(
                LogLine(
                    "SlowDNS: resolver UDP kosong di config — memakai " +
                        "default ${SlowDnsEngine.DEFAULT_RESOLVER_HOST}:" +
                        "${SlowDnsEngine.DEFAULT_RESOLVER_PORT}",
                    LogKind.PINK
                )
            )
        }
        if (parseIpv4(host) != null) {
            return config.copy(dnsttUdpDnsHost = host) to listOf(host)
        }
        if (host.contains(":")) {
            TunnelLogBus.emit(
                LogLine(
                    "SlowDNS: resolver IPv6 literal — TUN hanya IPv4, " +
                        "trafik IPv6 tidak masuk TUN (tidak perlu pengecualian route)",
                    LogKind.NORMAL
                )
            )
            return config.copy(dnsttUdpDnsHost = host) to emptyList()
        }
        val addresses = try {
            InetAddress.getAllByName(host).toList()
        } catch (e: Exception) {
            TunnelLogBus.emit(
                LogLine(
                    "Connection failed: SlowDNS: resolusi DNS resolver " +
                        "$host gagal (${e.message ?: e.javaClass.simpleName}) " +
                        "— periksa resolver/koneksi",
                    LogKind.PINK
                )
            )
            return null
        }
        val ipv4 = addresses.filterIsInstance<Inet4Address>()
            .mapNotNull { it.hostAddress }
            .distinct()
        if (ipv4.isEmpty()) {
            val ipv6 = addresses.firstOrNull()?.hostAddress
            if (ipv6 == null) {
                TunnelLogBus.emit(
                    LogLine(
                        "Connection failed: SlowDNS: resolver $host " +
                            "tidak punya alamat IP hasil resolusi",
                        LogKind.PINK
                    )
                )
                return null
            }
            TunnelLogBus.emit(
                LogLine(
                    "SlowDNS: resolver $host hanya punya alamat IPv6 " +
                        "($ipv6) — TUN hanya IPv4, trafik IPv6 tidak " +
                        "masuk TUN (tidak perlu pengecualian route)",
                    LogKind.NORMAL
                )
            )
            return config.copy(dnsttUdpDnsHost = ipv6) to emptyList()
        }
        TunnelLogBus.emit(
            LogLine(
                "SlowDNS: resolver $host -> ${ipv4.joinToString(", ")} " +
                    "(diresolusi sebelum TUN naik)",
                LogKind.NORMAL
            )
        )
        return config.copy(dnsttUdpDnsHost = ipv4.first()) to ipv4
    }

    /** Tambahkan route yang mencakup 0.0.0.0/0 kecuali IP di [excludedIps]. */
    private fun addRoutesExcluding(builder: Builder, excludedIps: List<String>) {
        val excluded = excludedIps.mapNotNull { parseIpv4(it) }
        if (excluded.isEmpty()) {
            builder.addRoute("0.0.0.0", 0)
            return
        }
        // Pecah prefix rekursif (stack eksplisit): blok yang
        // tidak memuat IP terlarang jadi route; blok /32 yang
        // terlarang dilewati; sisanya dibelah dua.
        val stack = ArrayDeque<Pair<Long, Int>>()
        stack.addLast(0L to 0)
        while (stack.isNotEmpty()) {
            val (base, prefix) = stack.removeLast()
            val size = 1L shl (32 - prefix)
            val end = base + size - 1
            val inside = excluded.any { it in base..end }
            when {
                !inside -> builder.addRoute(ipv4String(base), prefix)
                prefix == 32 -> Unit // IP server sendiri: jangan di-route ke TUN
                else -> {
                    val half = size / 2
                    stack.addLast(base to prefix + 1)
                    stack.addLast(base + half to prefix + 1)
                }
            }
        }
    }

    /** "a.b.c.d" -> nilai 32-bit sebagai Long, null bila bukan IPv4 literal. */
    private fun parseIpv4(text: String): Long? {
        val parts = text.trim().split(".")
        if (parts.size != 4) return null
        var value = 0L
        for (part in parts) {
            if (part.isEmpty() || part.length > 3) return null
            val octet = part.toIntOrNull() ?: return null
            if (octet !in 0..255) return null
            value = (value shl 8) or octet.toLong()
        }
        return value
    }

    private fun ipv4String(value: Long): String =
        "${(value shr 24) and 0xff}.${(value shr 16) and 0xff}." +
            "${(value shr 8) and 0xff}.${value and 0xff}"

    private fun startForegroundWithNotification(config: LuwakConfig) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(CHANNEL_ID, "Luwaklieuk Tunnel", NotificationManager.IMPORTANCE_LOW)
            (getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager).createNotificationChannel(channel)
        }
        val notification = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Notification.Builder(this, CHANNEL_ID)
                .setContentTitle("Luwaklieuk Tunnel")
                .setContentText("Menghubungkan ${config.mode.label} • ${config.serverHost}")
                .setSmallIcon(android.R.drawable.ic_lock_lock)
                .build()
        } else {
            @Suppress("DEPRECATION")
            Notification.Builder(this)
                .setContentTitle("Luwaklieuk Tunnel")
                .setContentText("Menghubungkan ${config.mode.label} • ${config.serverHost}")
                .setSmallIcon(android.R.drawable.ic_lock_lock)
                .build()
        }
        if (Build.VERSION.SDK_INT >= 29) {
            startForeground(NOTIF_ID, notification, android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(NOTIF_ID, notification)
        }
    }

    /**
     * Hentikan tunnel beneran: naikkan generasi (thread connect
     * yang masih jalan jadi basi dan tidak bisa menandai
     * CONNECTED lagi), DISCONNECTING selama engine/forwarder/
     * TUN dihentikan, lalu DISCONNECTED. Idempoten: panggilan
     * kedua (mis. onDestroy setelah failConnect/stopSelf) tidak
     * mengulang log Idle dan tidak menyentuh status generasi
     * yang lebih baru.
     */
    fun stopTunnel() {
        val snapshot = synchronized(stateLock) {
            val state = TunnelLogBus.connectionState.value
            val wasActive = running ||
                state == ConnectionState.CONNECTING ||
                state == ConnectionState.CONNECTED ||
                state == ConnectionState.DISCONNECTING
            if (!wasActive) {
                return
            }
            running = false
            connectGeneration.incrementAndGet()
            TunnelLogBus.setConnectionState(ConnectionState.DISCONNECTING)
            val mode = currentMode
            val fwd = forwarder
            val fd = tunFd
            forwarder = null
            tunFd = null
            Triple(mode, fwd, fd)
        }
        stopStatsPolling()
        try { TunnelEngineManager.stop(snapshot.first) } catch (_: Exception) { }
        try { snapshot.second?.stop() } catch (_: Exception) { }
        try { snapshot.third?.close() } catch (_: Exception) { }
        synchronized(stateLock) {
            // Connect baru tidak bisa mulai selagi service ini
            // berhenti (onStartCommand menolak saat running,
            // dan service dihancurkan sesudah stop), jadi
            // DISCONNECTING di sini pasti milik kita.
            if (TunnelLogBus.connectionState.value ==
                ConnectionState.DISCONNECTING
            ) {
                TunnelLogBus.setConnectionState(ConnectionState.DISCONNECTED)
            }
        }
        TunnelLogBus.emit(LogLine("Status: Idle • Waiting for user action...", LogKind.PINK))
    }

    /**
     * Polling statistik native tiap 1 detik selama terhubung.
     * Kecepatan = delta byte / delta waktu antar sampel;
     * sampel pertama hanya jadi baseline (kecepatan 0), supaya
     * angka tidak meledak di detik pertama. stats() null
     * (NoOp / native belum jalan) -> kirim null, UI tampil "—".
     * tx = upload, rx = download (lihat TunnelStats).
     */
    private fun startStatsPolling(fwd: TunForwarder) {
        val generation = statsGeneration.incrementAndGet()
        Thread {
            var prevTx: Long? = null
            var prevRx: Long? = null
            var prevAtMs = 0L
            while (statsGeneration.get() == generation) {
                val raw = try { fwd.stats() } catch (_: Exception) { null }
                if (raw != null && raw.size >= 4) {
                    val txBytes = raw[1]
                    val rxBytes = raw[3]
                    val nowMs = System.currentTimeMillis()
                    val dtMs = nowMs - prevAtMs
                    val prevTxVal = prevTx
                    val prevRxVal = prevRx
                    val uploadPerSec = if (prevTxVal != null && dtMs > 0) {
                        (txBytes - prevTxVal).coerceAtLeast(0) * 1000 / dtMs
                    } else 0L
                    val downloadPerSec = if (prevRxVal != null && dtMs > 0) {
                        (rxBytes - prevRxVal).coerceAtLeast(0) * 1000 / dtMs
                    } else 0L
                    TunnelLogBus.setStats(
                        TunnelStats(
                            downloadBytesPerSec = downloadPerSec,
                            uploadBytesPerSec = uploadPerSec,
                            totalDownloadBytes = rxBytes,
                            totalUploadBytes = txBytes
                        )
                    )
                    prevTx = txBytes
                    prevRx = rxBytes
                    prevAtMs = nowMs
                } else {
                    TunnelLogBus.setStats(null)
                    prevTx = null
                    prevRx = null
                }
                try {
                    Thread.sleep(1000)
                } catch (_: InterruptedException) {
                    break
                }
            }
        }.apply {
            isDaemon = true
            name = "luwak-stats"
        }.start()
    }

    /** Hentikan polling statistik dan bersihkan angka di UI. */
    private fun stopStatsPolling() {
        statsGeneration.incrementAndGet()
        TunnelLogBus.setStats(null)
    }

    /**
     * Izin VPN dicabut sistem / VPN lain mengambil alih:
     * tunnel mati dari luar, jadi status harus kembali
     * DISCONNECTED dengan log jujur — bukan tetap CONNECTED
     * di UI padahal trafik sudah tidak lewat tunnel.
     */
    override fun onRevoke() {
        TunnelLogBus.emit(
            LogLine(
                "Connection failed: izin VPN dicabut sistem / diambil alih VPN lain",
                LogKind.PINK
            )
        )
        stopTunnel()
        stopSelf()
        super.onRevoke()
    }

    override fun onDestroy() {
        stopTunnel()
        super.onDestroy()
    }
}
