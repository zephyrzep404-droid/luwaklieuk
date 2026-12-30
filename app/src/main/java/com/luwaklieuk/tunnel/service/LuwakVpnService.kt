package com.luwaklieuk.tunnel.service

import android.app.Notification
import android.app.PendingIntent
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.ProxyInfo
import android.net.Uri
import android.net.VpnService
import android.os.Build
import android.os.ParcelFileDescriptor
import android.system.OsConstants
import com.luwaklieuk.tunnel.R
import com.luwaklieuk.tunnel.core.LogKind
import com.luwaklieuk.tunnel.ui.i18n.tr
import com.luwaklieuk.tunnel.core.LogLine
import com.luwaklieuk.tunnel.core.ReconnectPolicy
import com.luwaklieuk.tunnel.core.SessionSecretFiles
import com.luwaklieuk.tunnel.core.SlowDnsRecord
import com.luwaklieuk.tunnel.core.SlowDnsType
import com.luwaklieuk.tunnel.core.SshMode
import com.luwaklieuk.tunnel.core.TunnelMode
import com.luwaklieuk.tunnel.core.V2RayProtocol
import com.luwaklieuk.tunnel.core.V2RayTransport
import com.luwaklieuk.tunnel.core.config.ConfigFormat
import com.luwaklieuk.tunnel.core.config.ConfigValidator
import com.luwaklieuk.tunnel.core.config.InsecureApprovalStore
import com.luwaklieuk.tunnel.core.config.InsecureGate
import com.luwaklieuk.tunnel.core.config.LuwakConfig
import com.luwaklieuk.tunnel.core.mode.ConnectionState
import com.luwaklieuk.tunnel.core.mode.InternetProof
import com.luwaklieuk.tunnel.core.mode.SessionSocks
import com.luwaklieuk.tunnel.core.mode.EngineResult
import com.luwaklieuk.tunnel.core.mode.SlowDnsEngine
import com.luwaklieuk.tunnel.core.mode.TunnelEngineManager
import com.luwaklieuk.tunnel.core.mode.TunnelLogBus
import com.luwaklieuk.tunnel.MainActivity
import com.luwaklieuk.tunnel.core.mode.TunnelStats
import com.luwaklieuk.tunnel.core.net.AutoPingEngine
import com.luwaklieuk.tunnel.core.net.ConnectivityTest
import com.luwaklieuk.tunnel.core.net.PublicIpInfo
import com.luwaklieuk.tunnel.core.settings.AUTO_PING_MAX_RECONNECT_ATTEMPTS
import com.luwaklieuk.tunnel.core.settings.AppSettingsStore
import com.luwaklieuk.tunnel.core.tools.IpRenewEngine
import com.luwaklieuk.tunnel.core.tools.IpRenewLogic
import com.luwaklieuk.tunnel.core.tools.IpRenewStore
import com.luwaklieuk.tunnel.core.sound.NotificationSound
import com.luwaklieuk.tunnel.core.settings.AutoPingMethod
import com.luwaklieuk.tunnel.core.settings.AutoPingMode
import com.luwaklieuk.tunnel.core.settings.AutoPingSettings
import com.luwaklieuk.tunnel.core.tools.SplitMode
import com.luwaklieuk.tunnel.core.tools.SplitSelection
import com.luwaklieuk.tunnel.core.history.ConnectionHistoryEntry
import com.luwaklieuk.tunnel.core.history.ConnectionHistoryStore
import com.luwaklieuk.tunnel.widget.LuwakWidgetProvider
import com.luwaklieuk.tunnel.core.ssh.SshTunnelEngine
import com.luwaklieuk.tunnel.core.openvpn.OpenVpnEngine
import com.luwaklieuk.tunnel.core.openvpn.OpenVpnHostProvider
import com.luwaklieuk.tunnel.core.openvpn.OpenVpnDiagnostics
import com.luwaklieuk.tunnel.core.openvpn.OpenVpnRouteGate
import com.luwaklieuk.tunnel.core.openvpn.OpenVpnTunHost
import java.math.BigInteger
import java.net.Inet4Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Proxy
import java.net.URL
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import com.luwaklieuk.tunnel.core.v2ray.V2RayCore

private val SSH_MODES = setOf(
    TunnelMode.SSH_DIRECT, TunnelMode.SSH_WEBSOCKET,
    TunnelMode.SSH_SSL_TLS, TunnelMode.SSH_PAYLOAD
)

// Kebijakan IPv6 TUN per mode ada di TunIpv6Policy
// (point 2 audit v0.2.44): dual-stack untuk core yang
// sanggup IPv6 keluar (Xray/Hysteria2), blackhole ::/0
// untuk jalur SSH/SlowDNS supaya IPv6 aplikasi tidak
// bocor ke jaringan asli di jaringan dual-stack (dulu
// TUN SSH IPv4 saja sejak 0.1.42 — IPv6 tidak diarahkan
// ke tunnel, tapi juga tidak ditutup).

/**
 * VpnService Luwaklieuk — BENERAN, untuk semua mode ber-engine.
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
 *
 * Pengecualian OpenVPN native (0.1.20): TIDAK lewat
 * establishTun + hev. Core OpenVPN3 memegang TUN sendiri
 * lewat callback tun_builder_* ke host Builder service ini
 * (OpenVpnHostProvider), socket server di-protect(),
 * statistik dari core, event reconnect/sesi-berakhir
 * pasca-connect membongkar status dengan jujur. Teardown
 * (failConnect/stopTunnel) asinkron supaya stop engine
 * native tidak memblokir main thread (ANR).
 */
class LuwakVpnService : VpnService(), OpenVpnHostProvider {

    companion object {
        const val ACTION_STOP = "com.luwaklieuk.tunnel.STOP"

        // Batas menunggu engine sesi sebelumnya berhenti
        // sebelum CONNECT baru mulai (0.2.35, race
        // cancel/reconnect): lewat batas ini CONNECT
        // gagal jujur, bukan start dobel di singleton.
        private const val ENGINE_FREE_TIMEOUT_MS = 15_000L
        // Kanal kepentingan normal tanpa suara/getar;
        // kanal lama IMPORTANCE_LOW bisa menyembunyikan
        // ikon dan kepentingannya tidak bisa dinaikkan
        // sesudah kanal terbuat di HP.
        private const val CHANNEL_ID = "luwaklieuk_tunnel_v2"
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
                // OpenVPN native: profil .ovpn utuh + flag
                // toggle DNS Cloudflare (keputusan DNS push
                // vs Cloudflare di host TUN service).
                putExtra("rawOvpnConfig", config.rawOvpnConfig)
                putExtra("customDnsEnabled", config.customDnsEnabled)
                // Metode gabungan 0.1.23.
                putExtra("usePayload", config.usePayload)
                putExtra("useEnhanced", config.useEnhanced)
                putExtra("useTls", config.useTls)
                putExtra("useSlowDns", config.useSlowDns)
                putExtra("sshMode", config.sshMode.name)
                putExtra("sniVersion", config.sniVersion)
                putExtra("allowInsecure", config.allowInsecure)
                putExtra("insecureConfirmed", config.insecureConfirmed)
                putExtra("slowDnsType", config.slowDnsType.name)
                putExtra("slowDnsResolver", config.slowDnsResolver)
                putExtra("slowDnsRecord", config.slowDnsRecord.name)
                putExtra("slowDnsMtu", config.slowDnsMtu)
                putExtra("proxyScheme", config.proxyScheme)
                putExtra("v2rayAlpn", config.v2rayAlpn)
                putExtra("udpGwHost", config.udpGwHost)
                putExtra("udpGwPort", config.udpGwPort)
                // JSON Xray mentah (0.1.28): dulu TIDAK dibawa
                // Intent, jadi config V2Ray raw JSON sampai di
                // service tanpa JSON-nya dan engine memvalidasi
                // field kosong — CONNECT raw tidak pernah jalan
                // lewat service. Sekarang dibawa apa adanya.
                putExtra("rawV2rayJson", config.rawV2rayJson)
                putExtra("sourceFileName", config.sourceFileName)
                // Masa berlaku absolut (antrean 1 audit
                // v0.2.2): dulu TIDAK dibawa Intent, jadi
                // config rekonstruksi di service selalu
                // expiresAtEpochMs=0 dan kelima cek expiry
                // service (CONNECT, reconnect, Auto Ping,
                // polling statistik) tidak pernah true.
                // expiredInDays relatif sengaja tidak dibawa:
                // itu sisa hari snapshot saat impor, jangkar
                // waktunya tidak diketahui, tidak ditegakkan
                // sebagai expiry pembuat.
                putExtra("expiresAtEpochMs", config.expiresAtEpochMs)
            }
        }

        fun configFromIntent(intent: Intent): LuwakConfig? {
            // Intent lama mode terhapus (UDP Custom/Psiphon)
            // atau mode tak dikenal: null, TIDAK diam-diam
            // jadi SSH_WEBSOCKET seperti dulu — pemanggil
            // (onStartCommand) me-log penolakannya jelas.
            // Extra mode hilang/kosong tetap default lama.
            val rawMode = intent.getStringExtra("mode")
            if (TunnelMode.removedLabel(rawMode) != null) {
                return null
            }
            val mode = if (rawMode.isNullOrBlank()) {
                TunnelMode.SSH_WEBSOCKET
            } else {
                runCatching {
                    TunnelMode.valueOf(rawMode)
                }.getOrNull() ?: return null
            }
            val rawOvpn = intent.getStringExtra("rawOvpnConfig") ?: ""
            val host = intent.getStringExtra("serverHost") ?: ""
            // OpenVPN: remote ada di dalam profil .ovpn, jadi
            // serverHost kosong sah selama profilnya ada
            // (engine preflight yang menolak profil kosong/
            // tanpa remote dengan pesan presisi). Mode lain
            // tetap wajib host.
            val rawV2ray = intent.getStringExtra("rawV2rayJson") ?: ""
            if (host.isBlank() &&
                !(mode == TunnelMode.V2RAY && rawV2ray.isNotBlank()) &&
                !(mode == TunnelMode.OPEN_VPN && rawOvpn.isNotBlank())
            ) {
                return null
            }
            return LuwakConfig(
                name = intent.getStringExtra("sourceFileName")
                    ?.substringBeforeLast('.')
                    ?: host.ifBlank { "OpenVPN" },
                mode = mode,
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
                rawOvpnConfig = rawOvpn,
                customDnsEnabled = intent.getBooleanExtra(
                    "customDnsEnabled", false
                ),
                usePayload = intent.getBooleanExtra("usePayload", false),
                useEnhanced =
                    intent.getBooleanExtra("useEnhanced", false),
                useTls = intent.getBooleanExtra("useTls", false),
                useSlowDns =
                    intent.getBooleanExtra("useSlowDns", false),
                sshMode = runCatching {
                    SshMode.valueOf(
                        intent.getStringExtra("sshMode") ?: "STANDARD"
                    )
                }.getOrDefault(SshMode.STANDARD),
                sniVersion = intent.getStringExtra("sniVersion") ?: "",
                allowInsecure =
                    intent.getBooleanExtra("allowInsecure", false),
                insecureConfirmed =
                    intent.getBooleanExtra("insecureConfirmed", false),
                slowDnsType = runCatching {
                    SlowDnsType.valueOf(
                        intent.getStringExtra("slowDnsType") ?: "AUTO"
                    )
                }.getOrDefault(SlowDnsType.AUTO),
                slowDnsResolver =
                    intent.getStringExtra("slowDnsResolver") ?: "",
                slowDnsRecord = runCatching {
                    SlowDnsRecord.valueOf(
                        intent.getStringExtra("slowDnsRecord") ?: "AUTO"
                    )
                }.getOrDefault(SlowDnsRecord.AUTO),
                slowDnsMtu = intent.getIntExtra("slowDnsMtu", 0),
                proxyScheme = intent.getStringExtra("proxyScheme") ?: "",
                v2rayAlpn = intent.getStringExtra("v2rayAlpn") ?: "",
                udpGwHost = intent.getStringExtra("udpGwHost") ?: "",
                udpGwPort = intent.getIntExtra("udpGwPort", 0),
                rawV2rayJson = intent.getStringExtra("rawV2rayJson") ?: "",
                expiresAtEpochMs =
                    intent.getLongExtra("expiresAtEpochMs", 0L),
                sourceFormat = ConfigFormat.LUWAK,
                sourceFileName = intent.getStringExtra("sourceFileName") ?: "config.lwk"
            )
        }
    }

    private var tunFd: ParcelFileDescriptor? = null
    private var currentMode: TunnelMode = TunnelMode.SSH_WEBSOCKET


    // Generasi + startId connect yang sedang berjalan dan
    // allowedApps per-app VPN-nya: callback sesi OpenVPN
    // pasca-connect (reconnecting/berakhir dari thread native)
    // memakainya untuk membongkar sesi yang benar lewat
    // failConnect, dan host TUN OpenVPN membaca allowedApps
    // dari sini (Intent connect tidak tersedia lagi saat
    // tun_builder_establish dipanggil core).
    @Volatile private var currentGeneration: Int = 0
    @Volatile private var currentStartId: Int = 0
    @Volatile private var currentSplit: SplitSelection = SplitSelection()
    private var forwarder: TunForwarder? = null
    @Volatile private var running = false
    // Sesi SOCKS lokal (0.1.83): port acak + kredensial
    // acak per CONNECT, supaya aplikasi lain di HP yang
    // sama tidak bisa ikut memakai tunnel. Diisi di
    // connect() sebelum engine start; Auto Ping/tes/IP
    // membaca field ini (config asli supervisor basi).
    @Volatile private var sessionSocksPort: Int = 1080
    @Volatile private var sessionSocksUser: String = ""
    @Volatile private var sessionSocksPass: String = ""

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

    /**
     * Auto Ping 0.1.31 (pengganti ping otomatis 0.1.30):
     * satu thread supervisor per sesi Connected.
     * [autoPingToken] naik tiap supervisor baru, tiap
     * CONNECT manual baru, dan tiap stop user/sistem —
     * supervisor lama yang tokennya basi langsung berhenti
     * dan tidak boleh menyentuh status/koneksi lagi.
     * [autoPingUserStop] membedakan "user menghentikan"
     * dari kegagalan connect saat supervisor sedang
     * menyambung ulang (Reset/Agresif): stop user selalu
     * menang, supervisor tidak melawan.
     * [autoPingKeepService] true hanya selama supervisor
     * Agresif menjalankan connect ulang sinkron: failConnect
     * saat itu tidak stopSelf/menghapus notifikasi, karena
     * supervisor masih akan coba lagi sesudah jeda (service
     * harus tetap foreground). Di luar itu failConnect
     * berperilaku persis seperti sebelumnya.
     */
    private val autoPingToken = AtomicInteger(0)
    private val autoPingUserStop = AtomicBoolean(false)
    private val autoPingKeepService = AtomicBoolean(false)

    /**
     * Jeda log ping sesudah TERHUBUNG (0.1.65): waktu baris
     * "TERHUBUNG" keluar dan waktu tes konektivitas selesai
     * (sukses/gagal), 0 = belum. speedLogLoop menahan baris
     * laporan ping pertamanya sampai tes selesai + 3 detik
     * sesudah TERHUBUNG, supaya urutan log terbaca: status,
     * TERHUBUNG, jeda, baru ping ms berkala. Direset
     * sinkron di awal runConnectivityTestAsync (sebelum
     * thread tes + supervisor dimulai, tanpa balapan).
     */
    @Volatile private var terhubungAtMs: Long = 0L
    // Suara 0.2.21: sesi ini sempat CONNECTED terbukti.
    @Volatile private var soundSessionConnected = false
    @Volatile private var soundConnectedPlayedGen = -1
    @Volatile private var connectivitySettledAtMs: Long = 0L

    /** Total [uploadBytes, downloadBytes] sesi terakhir,
     * untuk log penutup saat disconnect. */
    @Volatile
    private var lastStatsTotals: LongArray? = null

    /**
     * Sesi terakhir untuk kill switch / sambung ulang /
     * riwayat (0.1.47): config + per-app + startId CONNECT
     * manual terakhir, waktu CONNECTED sesi berjalan
     * (0 = belum/tidak terhubung), dan TUN pemblokir kill
     * switch. [dropToken] naik tiap stop user / CONNECT
     * manual baru supaya loop sambung ulang sesudah putus
     * tidak melawan user.
     */
    @Volatile private var sessionConfig: LuwakConfig? = null
    @Volatile private var sessionSplit: SplitSelection = SplitSelection()
    @Volatile private var sessionStartId: Int = 0
    @Volatile private var connectedAtMs: Long = 0L
    @Volatile private var killSwitchFd: ParcelFileDescriptor? = null
    @Volatile private var lastFailureReason: String = ""
    // Koreksi v0.2.51: asal TUN pemblokir. True hanya
    // bila dinaikkan untuk connect pertama (point 3
    // Batch 2) — gagal final sesudah itu melepasnya.
    // False bila dinaikkan sesudah putus tak terduga /
    // sambung ulang: blokir tetap sampai user
    // DISCONNECT sendiri (pengecualian mock).
    @Volatile private var killSwitchFirstConnectOnly = false
    private val dropToken = AtomicInteger(0)

    // Tolak QUIC cepat 0.2.71: baris log mini sekali
    // per sesi CONNECT, direset tiap connectInBackground.
    private val quicRejectLogged = AtomicBoolean(false)
    // Tolak TCP IPv6 cepat 0.2.72: log mini sekali per
    // sesi saat RST SYN pertama teramati polling.
    private val ipv6TcpRejectLogged = AtomicBoolean(false)

    /** Jalur yang SOCKS-nya SocksProxyServer (SSH/SlowDNS). */
    private fun isSshQuicPath(config: LuwakConfig): Boolean =
        config.mode in SSH_MODES ||
            config.mode == TunnelMode.SLOW_DNS

    /**
     * Terapkan flag native Tolak QUIC cepat menurut
     * pengaturan + bukti UDPGW sesi ini (0.2.71).
     * AUTO hanya menyala sesudah UDPGW terbukti tidak
     * tersedia; UDPGW tersambung lagi mematikannya.
     * Log mini sekali per sesi saat pertama menyala
     * sesudah TUN naik ([announce]).
     */
    private fun applyQuicReject(
        config: LuwakConfig,
        udpGwAvailable: Boolean?,
        announce: Boolean
    ) {
        // 0.2.72 perintah conk: tanpa pilihan rumit di
        // Pengaturan, QUIC selalu otomatis bawaan.
        val enabled = com.luwaklieuk.tunnel.core.net
            .QuicRejectPolicy.shouldReject(
                com.luwaklieuk.tunnel.core.net
                    .QuicRejectPolicy.AUTO,
                isSshQuicPath(config), udpGwAvailable
            )
        try {
            TProxyService.TProxySetQuicReject(enabled)
        } catch (_: Throwable) {
            // Native lama/tidak ada: QUIC kembali dibuang
            // diam-diam seperti sebelum 0.2.71, bukan crash.
            return
        }
        if (enabled && announce &&
            quicRejectLogged.compareAndSet(false, true)
        ) {
            TunnelLogBus.emit(
                LogLine(
                    if (udpGwAvailable == false) {
                        "QUIC ditolak cepat — server tanpa " +
                            "UDPGW, Chrome memakai TCP"
                    } else {
                        "QUIC ditolak cepat — Chrome " +
                            "memakai TCP"
                    },
                    LogKind.CYAN
                )
            )
        }
    }

    /** Matikan flag + lepas callback UDPGW sesi ini. */
    private fun clearQuicReject() {
        TunnelLogBus.onUdpGwAvailability = null
        try {
            TProxyService.TProxySetQuicReject(false)
        } catch (_: Throwable) {
        }
        try {
            TProxyService.TProxySetIpv6TcpReject(false)
        } catch (_: Throwable) {
        }
    }

    /**
     * Terapkan flag native Tolak TCP IPv6 cepat menurut
     * pengaturan (0.2.72): hanya jalur SSH/SlowDNS,
     * berlaku CONNECT berikutnya karena dibaca saat
     * connectInBackground mulai.
     */
    private fun applyIpv6TcpReject(config: LuwakConfig) {
        // 0.2.72 perintah conk: tanpa toggle rumit,
        // tolak TCP IPv6 selalu otomatis di jalur SSH.
        val enabled = com.luwaklieuk.tunnel.core.net
            .Ipv6TcpRejectPolicy.shouldReject(
                true, isSshQuicPath(config)
            )
        try {
            TProxyService.TProxySetIpv6TcpReject(enabled)
        } catch (_: Throwable) {
            // Native lama/tidak ada: penolakan IPv6
            // kembali ke jalur SOCKS seperti sebelum
            // 0.2.72, bukan crash.
        }
    }

    /** Ubah status + sinkronkan widget home screen. */
    private fun setState(state: ConnectionState) {
        if (state == ConnectionState.DISCONNECTED) {
            // Kredensial sesi tidak tinggal sesudah putus
            // (0.1.100): Authenticator dicabut, field dibersihkan.
            // TunnelLogBus juga membersihkan SessionSocks-nya.
            try {
                java.net.Authenticator.setDefault(null)
            } catch (_: Exception) { }
            sessionSocksUser = ""
            sessionSocksPass = ""
        }
        TunnelLogBus.setConnectionState(state)
        LuwakWidgetProvider.publishState(
            this, state,
            sessionConfig?.mode?.label ?: currentMode.label
        )
    }

    /** Tandai awal sesi CONNECTED (riwayat + kill switch). */
    private fun markConnected(config: LuwakConfig) {
        sessionConfig = config
        if (connectedAtMs == 0L) {
            connectedAtMs = System.currentTimeMillis()
        }
        closeKillSwitchFd()
    }

    /**
     * Tutup entri riwayat sesi yang sedang berjalan.
     * Hanya sesi yang benar-benar pernah CONNECTED yang
     * dicatat; trafik dari total statistik terakhir.
     */
    private fun finalizeHistory(reason: String) {
        val startedAt = connectedAtMs
        val config = sessionConfig
        connectedAtMs = 0L
        if (startedAt == 0L || config == null) return
        val totals = lastStatsTotals
        ConnectionHistoryStore.add(
            this,
            ConnectionHistoryEntry(
                startedAtMillis = startedAt,
                endedAtMillis = System.currentTimeMillis(),
                configName = config.name,
                modeLabel = config.mode.label,
                uploadBytes = totals?.getOrNull(0) ?: 0L,
                downloadBytes = totals?.getOrNull(1) ?: 0L,
                endReason = reason.take(160)
            )
        )
    }

    /**
     * Kill switch (0.1.47): TUN pemblokir — semua route
     * masuk TUN yang tidak diteruskan ke mana pun
     * (setBlocking), aplikasi sendiri dikecualikan supaya
     * engine tetap bisa menyambung ulang. TUN asli hasil
     * sambung ulang menggantikan interface ini saat
     * establish; fd lama ditutup di [markConnected].
     */

    /**
     * Terapkan split tunneling sesi ke Builder (0.2.26):
     * ALL = semua lewat VPN kecuali app sendiri;
     * ONLY_SELECTED = hanya terpilih; EXCLUDE_SELECTED =
     * semua kecuali terpilih + app sendiri. Satu package
     * gagal (mis. sudah di-uninstall) dilewati, TUN tetap naik.
     */
    private fun applySplitToBuilder(
        builder: Builder,
        split: SplitSelection,
        onLog: (LogLine) -> Unit = { TunnelLogBus.emit(it) }
    ) {
        val (allowed, disallowed) = split.builderLists(packageName)
        for (pkg in allowed) {
            try {
                builder.addAllowedApplication(pkg)
            } catch (e: Exception) {
                onLog(
                    LogLine(
                        "Per-app VPN: lewati $pkg (${e.message})",
                        LogKind.PINK
                    )
                )
            }
        }
        for (pkg in disallowed) {
            try {
                builder.addDisallowedApplication(pkg)
            } catch (e: Exception) {
                onLog(
                    LogLine(
                        if (pkg == packageName) {
                            "Pengecualian app sendiri dari TUN " +
                                "gagal (${e.message}) — core " +
                                "native bisa loop"
                        } else {
                            "Per-app VPN: lewati $pkg " +
                                "(${e.message})"
                        },
                        LogKind.PINK
                    )
                )
            }
        }
        if (split.mode != SplitMode.ALL) {
            onLog(
                LogLine(
                    "Per-app VPN: " + when (split.mode) {
                        SplitMode.ONLY_SELECTED ->
                            "hanya ${allowed.size} aplikasi " +
                                "terpilih lewat VPN"
                        SplitMode.EXCLUDE_SELECTED ->
                            "${split.packages.size} aplikasi " +
                                "dikecualikan dari VPN"
                        SplitMode.ALL -> "semua aplikasi lewat VPN"
                    },
                    LogKind.NORMAL
                )
            )
        }
    }

    private fun establishKillSwitch(firstConnect: Boolean = false): Boolean {
        if (killSwitchFd != null) return true
        killSwitchFirstConnectOnly = firstConnect
        try {
            val builder = Builder()
                .setSession("Luwaklieuk Tunnel")
                .addAddress("10.8.0.2", 32)
                .addAddress("fd00::2", 128)
                .addRoute("0.0.0.0", 0)
                .addRoute("::", 0)
                .addDnsServer("1.1.1.1")
                .setMtu(1500)
                .setBlocking(true)
            // Kill switch menghormati split sesi yang sama:
            // aplikasi dikecualikan / bukan terpilih tetap
            // online selama sambung ulang, bukan ikut diblokir.
            applySplitToBuilder(builder, sessionSplit)
            val fd = builder.establish()
            if (fd != null) {
                killSwitchFd = fd
                TunnelLogBus.emit(
                    LogLine(
                        if (firstConnect) {
                            "Kill switch aktif sejak awal: " +
                                "internet aplikasi diblokir " +
                                "selama menghubungkan sampai " +
                                "tunnel siap atau kamu DISCONNECT"
                        } else {
                            "Kill switch aktif: internet diblokir " +
                                "sampai tunnel tersambung lagi atau " +
                                "kamu DISCONNECT"
                        },
                        LogKind.PINK
                    )
                )
                updateNotification(
                    if (firstConnect) {
                        "Menghubungkan…"
                    } else {
                        "Terputus • internet ditahan kill switch"
                    },
                    if (firstConnect) {
                        NotifStatus.YELLOW
                    } else {
                        NotifStatus.RED
                    }
                )
                return true
            } else {
                TunnelLogBus.emit(
                    LogLine(
                        "Kill switch gagal: TUN pemblokir " +
                            "tidak bisa dibuka (izin VPN " +
                            "dicabut?) — internet mungkin " +
                            "berjalan tanpa VPN",
                        LogKind.PINK
                    )
                )
                return false
            }
        } catch (e: Exception) {
            TunnelLogBus.emit(
                LogLine(
                    "Kill switch gagal: ${e.message} — " +
                        "internet mungkin berjalan tanpa VPN",
                    LogKind.PINK
                )
            )
            return false
        }
    }

    /**
     * Ganti IP otomatis saat koneksi macet (0.2.66):
     * dipanggil sesudah sambung ulang habis. Hanya
     * kelompok mode yang toggle-nya ON, Sambung Ulang
     * Otomatis aktif, dan cooldown 10 menit lewat.
     * Percobaan jalan di thread sendiri supaya pelepasan
     * kill switch tidak tertahan; hasil dicatat ke
     * status Ganti IP + log, apa adanya.
     */
    private fun maybeAutoRenewIp(config: LuwakConfig) {
        val settings = IpRenewStore.read(this)
        val group = IpRenewLogic.groupFor(
            config.mode, config.useSlowDns
        )
        val autoReconnect = AppSettingsStore
            .readConnectionSettings(this).autoReconnect
        val now = System.currentTimeMillis()
        if (!IpRenewLogic.shouldAutoTrigger(
                settings, group, autoReconnect, now
            )
        ) {
            return
        }
        IpRenewStore.save(
            this, settings.copy(lastAutoAtMs = now)
        )
        TunnelLogBus.emit(
            LogLine(
                "Ganti IP otomatis: sambung ulang gagal, " +
                    "mencoba Mode Pesawat sebentar…",
                LogKind.PINK
            )
        )
        Thread {
            val result = IpRenewEngine.attempt(this)
            val current = IpRenewStore.read(this)
            IpRenewStore.save(
                this, current.copy(lastResult = result)
            )
            TunnelLogBus.emit(
                LogLine(
                    "Ganti IP otomatis: $result",
                    LogKind.PINK
                )
            )
        }.apply {
            isDaemon = true
            name = "luwak-auto-ip-renew"
        }.start()
    }

    /**
     * Koreksi mock v0.2.51: percobaan sambung ulang habis
     * / konfig kedaluwarsa di tengah reconnect = blokir
     * kill switch + notifikasi dilepas sendiri, internet
     * kembali lewat jaringan biasa. Selama reconnect
     * masih jalan blokir tetap (guna kill switch), dan
     * kill-switch-saja tanpa sambung ulang otomatis tetap
     * menahan sampai DISCONNECT manual (keputusan lama).
     */
    private fun releaseKillSwitchAndStop(
        startId: Int,
        logText: String
    ) {
        if (killSwitchFd != null) {
            TunnelLogBus.emit(LogLine(logText, LogKind.PINK))
        }
        closeKillSwitchFd()
        cancelTunnelNotification()
        setState(ConnectionState.DISCONNECTED)
        stopSelf(startId)
    }

    private fun closeKillSwitchFd() {
        val fd = killSwitchFd
        killSwitchFd = null
        killSwitchFirstConnectOnly = false
        try { fd?.close() } catch (_: Exception) { }
    }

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
        // CONNECT manual baru mengambil alih dari supervisor
        // Auto Ping lama (mis. Agresif sedang jeda coba
        // ulang saat user mengetuk CONNECT): supervisor lama
        // berhenti, penghitung percobaannya tidak dibawa.
        // Point 9: sisa YAML sesi dari crash/kill dibuang
        // sebelum sesi baru menulis file yang sama.
        runCatching { SessionSecretFiles.cleanupStale(this) }
        autoPingToken.incrementAndGet()
        autoPingUserStop.set(false)
        autoPingKeepService.set(false)
        dropToken.incrementAndGet()
        val config = intent?.let { configFromIntent(it) } ?: run {
            // Intent lama mode terhapus/tak dikenal ditolak
            // jelas di log, bukan pesan generik dan bukan
            // diam-diam jalan sebagai SSH_WEBSOCKET.
            val rawMode = intent?.getStringExtra("mode")
            val removedLabel = TunnelMode.removedLabel(rawMode)
            val reason = when {
                removedLabel != null ->
                    "Connection failed: " +
                        TunnelMode.removedMessage(removedLabel)
                !rawMode.isNullOrBlank() &&
                    runCatching {
                        TunnelMode.valueOf(rawMode)
                    }.isFailure ->
                    "Connection failed: mode \"$rawMode\" " +
                        "tidak dikenal — CONNECT ditolak dan " +
                        "tidak diubah jadi mode lain"
                else ->
                    "Connection failed: konfig tidak " +
                        "ditemukan di Intent"
            }
            TunnelLogBus.emit(LogLine(reason, LogKind.PINK))
            setState(ConnectionState.DISCONNECTED)
            stopSelf()
            return Service.START_NOT_STICKY
        }
        // Masa berlaku di service juga (keamanan A): Home
        // dan widget sudah menolak konfig kedaluwarsa, tapi
        // jalur lain yang sampai service (tile, intent lama)
        // tidak boleh connect. Reconnect diperiksa lagi di
        // connectInBackground + loop sambung ulang, dan
        // sesi berjalan diputus polling statistik saat
        // masa berlaku lewat di tengah koneksi.
        if (config.isExpired) {
            TunnelLogBus.emit(
                LogLine(
                    "Connection failed: konfig sudah lewat " +
                        "masa berlaku — CONNECT ditolak, " +
                        "hubungi pembuat konfig",
                    LogKind.PINK
                )
            )
            setState(ConnectionState.DISCONNECTED)
            stopSelf()
            return Service.START_NOT_STICKY
        }
        // Validasi kredensial per mode di service juga
        // (0.1.28, pengaman jalur selain Home): config tidak
        // lengkap gagal presisi SEBELUM TUN/engine, status
        // tidak pernah CONNECTING/Connected.
        val problem = ConfigValidator.validate(config)
        if (problem != null) {
            TunnelLogBus.emit(
                LogLine("Connection failed: $problem", LogKind.PINK)
            )
            setState(ConnectionState.DISCONNECTED)
            stopSelf()
            return Service.START_NOT_STICKY
        }
        // Gerbang insecure lapis terakhir (0.1.100): jalur
        // mana pun yang sampai service tanpa persetujuan
        // dialog Home ditolak jujur sebelum engine/TUN.
        val insecureReasons = InsecureGate.assess(config)
        // Tampil-sekali (0.2.6): persetujuan tersimpan per
        // konfig juga dihormati lapis terakhir ini; tanpa
        // persetujuan dialog maupun tersimpan, tetap tolak.
        val approvedStored = insecureReasons.isNotEmpty() &&
            InsecureApprovalStore.isApproved(this, config)
        if (insecureReasons.isNotEmpty() &&
            !config.insecureConfirmed && !approvedStored
        ) {
            // Koreksi v0.2.51: alasan panjang tidak
            // disalin ke log; dialog di aplikasi yang
            // menampilkannya. Baris gagal singkat di
            // bawah tetap jujur menyebut sebabnya.
            TunnelLogBus.emit(
                LogLine(
                    "Connection failed: konfig insecure belum " +
                        "disetujui — CONNECT dari aplikasi dan " +
                        "setujui peringatannya dulu",
                    LogKind.PINK
                )
            )
            setState(ConnectionState.DISCONNECTED)
            stopSelf()
            return Service.START_NOT_STICKY
        }
        // Mode sesi sebelumnya (0.2.35): teardown-nya bisa
        // melewatkan stop engine bila CONNECT baru ini
        // menaikkan generasi duluan — thread connect di
        // bawah menghentikannya sebelum start baru.
        val previousMode = currentMode
        val generation = synchronized(stateLock) {
            running = true
            currentMode = config.mode
            TunnelLogBus.setCurrentMode(config.mode)
            // Konfirmasi CONNECTING dari service (UI sudah
            // menandainya saat tombol ditekan).
            setState(ConnectionState.CONNECTING)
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
        // Snapshot split tunneling sesi ini (0.2.26):
        // mode + daftar dari intent CONNECT; perubahan
        // pilihan sesudahnya berlaku CONNECT berikutnya.
        // Extra lama allowedApps tetap diterima.
        val splitPackages =
            intent.getStringArrayListExtra("splitApps")
                ?: intent.getStringArrayListExtra("allowedApps")
                ?: emptyList<String>()
        val split = SplitSelection(
            mode = runCatching {
                SplitMode.valueOf(
                    intent.getStringExtra("splitMode") ?: ""
                )
            }.getOrElse {
                if (splitPackages.isNotEmpty()) {
                    SplitMode.ONLY_SELECTED
                } else {
                    SplitMode.ALL
                }
            },
            packages = splitPackages
        )
        if (split.emptySelectionFallsBackToAll) {
            TunnelLogBus.emit(
                LogLine(
                    "Per-app VPN: mode terpilih tapi daftar " +
                        "kosong — semua aplikasi lewat VPN",
                    LogKind.PINK
                )
            )
        }
        // Untuk callback OpenVPN pasca-connect + host TUN-nya.
        currentGeneration = generation
        currentStartId = startId
        currentSplit = split
        sessionConfig = config
        sessionSplit = split
        sessionStartId = startId
        connectedAtMs = 0L
        // Point 3 audit v0.2.44: leak selama CONNECTING.
        // Kill switch ON = TUN pemblokir naik SEBELUM engine
        // jalan, juga pada connect pertama (dulu hanya
        // sesudah putus tak terduga). App sendiri dikecualikan
        // dari TUN itu, jadi engine tetap bisa handshake.
        // Kill switch OFF = peringatan jujur di log, bukan
        // diam: trafik aplikasi masih jaringan biasa sampai
        // tunnel siap.
        if (AppSettingsStore.readConnectionSettings(this).killSwitch) {
            if (!establishKillSwitch(firstConnect = true)) {
                // Fail-closed (audit v0.3.40): kill switch ON
                // tapi TUN pemblokir gagal = connect
                // digagalkan sebelum engine jalan, bukan
                // lanjut dengan internet terbuka.
                failConnect(
                    generation, startId, config.mode,
                    "Connection failed: kill switch gagal " +
                        "dinaikkan — connect dibatalkan " +
                        "supaya internet tidak bocor tanpa VPN"
                )
                return Service.START_NOT_STICKY
            }
        } else {
            TunnelLogBus.emit(
                LogLine(
                    "Selama menghubungkan, aplikasi lain masih " +
                        "memakai jaringan biasa sampai tunnel " +
                        "siap. Nyalakan Kill Switch di " +
                        "Pengaturan > Keamanan & Koneksi untuk " +
                        "memblokirnya sejak awal.",
                    LogKind.PINK
                )
            )
        }
        Thread {
            try {
                // Race cancel/reconnect (0.2.35): batal saat
                // CONNECTING / DISCONNECT meninggalkan
                // start/stop/teardown engine singleton yang
                // masih berjalan di latar, sementara status
                // sudah DISCONNECTED. CONNECT baru menunggu
                // gerbang engine bebas dulu — tidak ada dua
                // start() di singleton yang sama. Batal dari
                // user selama menunggu tetap menang (generasi
                // naik, isCurrent false).
                val hadToWait = TunnelEngineManager.isBusy
                if (!awaitEngineFree(generation)) {
                    if (isCurrent(generation)) {
                        failConnect(
                            generation,
                            startId,
                            config.mode,
                            "Connection failed: engine sesi " +
                                "sebelumnya belum berhenti — " +
                                "tunggu sebentar lalu CONNECT lagi"
                        )
                    }
                    return@Thread
                }
                if (hadToWait) {
                    // Teardown sesi sebelumnya bisa melewatkan
                    // stop engine karena generasi sudah naik
                    // oleh CONNECT ini. Hentikan engine lama
                    // (idempoten) sebelum start baru supaya
                    // singleton bersih.
                    try {
                        TunnelEngineManager.stop(previousMode)
                    } catch (_: Exception) {
                    }
                    if (config.mode != previousMode) {
                        try {
                            TunnelEngineManager.stop(config.mode)
                        } catch (_: Exception) {
                        }
                    }
                    if (!isCurrent(generation)) return@Thread
                }
                connectInBackground(generation, startId, config, split)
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
     * Tunggu start/stop/teardown engine sesi sebelumnya
     * selesai (0.2.35). True bila gerbang bebas dan
     * [generation] masih percobaan yang hidup; false bila
     * user membatalkan di tengah menunggu atau batas
     * [ENGINE_FREE_TIMEOUT_MS] lewat.
     */
    private fun awaitEngineFree(generation: Int): Boolean {
        if (!TunnelEngineManager.isBusy) {
            return isCurrent(generation)
        }
        TunnelLogBus.emit(
            LogLine(
                "Menunggu engine sesi sebelumnya berhenti " +
                    "sebelum CONNECT baru dimulai...",
                LogKind.PINK
            )
        )
        val deadline =
            System.currentTimeMillis() + ENGINE_FREE_TIMEOUT_MS
        while (TunnelEngineManager.isBusy) {
            if (!isCurrent(generation)) return false
            if (System.currentTimeMillis() > deadline) {
                return false
            }
            try {
                Thread.sleep(200)
            } catch (_: InterruptedException) {
                return false
            }
        }
        return isCurrent(generation)
    }

    /**
     * Kegagalan connect: kembali ke DISCONNECTED + log alasan +
     * bersihkan engine/forwarder/TUN + stopSelf. Kalau
     * generasinya sudah basi (user membatalkan / connect baru
     * mengambil alih), status TIDAK disentuh — pemilik status
     * sekarang adalah generasi yang lebih baru.
     */
    private fun failConnect(generation: Int, startId: Int, mode: TunnelMode, reason: String) {
        lastFailureReason = reason
        val wasConnected = connectedAtMs != 0L
        var generationAfter = -1
        val resources = synchronized(stateLock) {
            if (!running || connectGeneration.get() != generation) {
                return
            }
            running = false
            generationAfter = connectGeneration.incrementAndGet()
            TunnelLogBus.emit(LogLine(reason, LogKind.PINK))
            setState(ConnectionState.DISCONNECTED)
            TunnelLogBus.setCurrentMode(null)
            val fwd = forwarder
            val fd = tunFd
            forwarder = null
            tunFd = null
            fwd to fd
        }
        if (wasConnected) {
            finalizeHistory(reason)
            TunnelLogBus.emit(
                LogLine(
                    "Sesi berakhir: gagal.",
                    LogKind.PINK
                )
            )
        }
        stopStatsPolling()
        clearQuicReject()
        // Teardown asinkron: stop engine (OpenVPN native bisa
        // menunggu core berhenti) tidak boleh memblokir thread
        // pemanggil — failConnect bisa datang dari main thread
        // (foreground gagal) atau thread native OpenVPN (sesi
        // berakhir). Engine hanya dihentikan bila generasi
        // belum diambil alih connect baru: engine adalah
        // singleton per mode, stop basi tidak boleh membunuh
        // percobaan baru. Forwarder/fd adalah objek snapshot
        // milik generasi ini, aman dihentikan kapan pun.
        // Gerbang sibuk ditandai sinkron sebelum thread
        // jalan (0.2.35): CONNECT yang datang sesudah ini
        // menunggu teardown selesai, bukan start dobel.
        TunnelEngineManager.beginTeardown()
        Thread {
            try {
                if (connectGeneration.get() == generationAfter) {
                    try { TunnelEngineManager.stop(mode) } catch (_: Exception) { }
                }
                try { resources.first?.stop() } catch (_: Exception) { }
                try { resources.second?.close() } catch (_: Exception) { }
            } finally {
                TunnelEngineManager.endTeardown()
            }
        }.apply {
            isDaemon = true
            name = "luwak-teardown"
        }.start()
        if (autoPingKeepService.get()) {
            // Supervisor Auto Ping Agresif / loop sambung
            // ulang sesudah putus masih memegang service
            // untuk coba ulang sesudah jeda: tetap
            // foreground, notifikasi jangan dihapus.
            updateNotification(
                "Sambung ulang gagal • menunggu"
            )
            return
        }
        // Putus tak terduga sesudah CONNECTED (0.1.47):
        // kill switch + sambung ulang otomatis mengambil
        // alih service; true = service tetap foreground.
        if (wasConnected && !autoPingUserStop.get() &&
            handleUnexpectedDrop(
                allowReconnect =
                    ReconnectPolicy.allowAutoReconnect(reason),
                finalFailure =
                    ReconnectPolicy.isFinalFailure(reason)
            )
        ) {
            return
        }
        // TUN pemblokir dari putus tak terduga / sambung
        // ulang (mis. Reset gagal) masih naik: tetap
        // blokir + foreground sampai user CONNECT manual
        // / DISCONNECT — pengecualian mock v0.2.51.
        if (killSwitchFd != null &&
            !killSwitchFirstConnectOnly &&
            !autoPingUserStop.get()
        ) {
            updateNotification(
                "Terputus • internet ditahan kill switch",
                NotifStatus.RED
            )
            return
        }
        // Koreksi v0.2.51: gagal final connect pertama
        // (termasuk Auth fail) — TUN pemblokir yang
        // dinaikkan sebelum engine jalan dilepas di
        // sini, notifikasi tidak nyangkut dan internet
        // kembali lewat jaringan biasa.
        closeKillSwitchFd()
        cancelTunnelNotification()
        // stopSelf(startId): kalau user sudah CONNECT lagi dan
        // start command baru sudah diterima, kegagalan lama ini
        // tidak boleh membunuh service percobaan baru.
        stopSelf(startId)
    }

    /**
     * Tunnel putus tak terduga sesudah CONNECTED (0.1.47).
     * Kill switch ON: TUN pemblokir naik supaya internet
     * tidak bocor. Sambung ulang otomatis ON: coba lagi
     * maks 5 kali berjeda 5 detik (config + per-app yang
     * sama). Return true bila service harus tetap
     * foreground (kill switch memblokir / loop berjalan);
     * false = perilaku lama (notifikasi dicabut, stopSelf).
     * Stop user selalu menang lewat [dropToken] +
     * [autoPingUserStop].
     */
    private fun handleUnexpectedDrop(
        allowReconnect: Boolean = true,
        finalFailure: Boolean = false
    ): Boolean {
        // Gagal final (AUTH_FAILED/fail-fast/timeout):
        // kill switch + notifikasi dilepas sendiri,
        // internet kembali. Bukti HP 2026-12-28 blokir
        // nyangkut sesudah AUTH_FAILED final.
        if (finalFailure) {
            if (killSwitchFd != null) {
                TunnelLogBus.emit(
                    LogLine(
                        "Kill switch dilepas: gagal final, " +
                            "internet kembali lewat jaringan biasa",
                        LogKind.PINK
                    )
                )
            }
            closeKillSwitchFd()
            cancelTunnelNotification()
            setState(ConnectionState.DISCONNECTED)
            return false
        }
        val settings = AppSettingsStore.readConnectionSettings(this)
        val config = sessionConfig ?: return false
        if (!settings.killSwitch &&
            (!settings.autoReconnect || !allowReconnect)
        ) {
            return false
        }
        if (settings.killSwitch && !establishKillSwitch()) {
            // Fail-closed: pemblokir gagal naik, jangan
            // sambung ulang dengan internet terbuka.
            TunnelLogBus.emit(
                LogLine(
                    "Sambung ulang otomatis dibatalkan: " +
                        "kill switch gagal dinaikkan",
                    LogKind.PINK
                )
            )
            return false
        }
        if (!settings.autoReconnect || !allowReconnect) {
            if (!allowReconnect) {
                TunnelLogBus.emit(
                    LogLine(
                        "Sambung ulang otomatis tidak dijalankan: " +
                            "auth ditolak server — ganti " +
                            "server/kredensial lalu CONNECT manual",
                        LogKind.PINK
                    )
                )
            }
            // Kill switch saja: blokir sampai user CONNECT
            // manual / DISCONNECT dari aplikasi/widget.
            return killSwitchFd != null
        }
        val token = dropToken.incrementAndGet()
        val split = sessionSplit
        val startId = sessionStartId
        Thread {
            dropReconnectLoop(token, config, split, startId)
        }.apply {
            isDaemon = true
            name = "luwak-drop-reconnect"
        }.start()
        return true
    }

    private fun dropReconnectLoop(
        token: Int,
        config: LuwakConfig,
        split: SplitSelection,
        startId: Int
    ) {
        val maxAttempts = 5
        for (attempt in 1..maxAttempts) {
            if (dropToken.get() != token ||
                autoPingUserStop.get()
            ) {
                return
            }
            if (config.isExpired) {
                TunnelLogBus.emit(
                    LogLine(
                        "Sambung ulang otomatis berhenti: " +
                            "konfig sudah lewat masa berlaku — " +
                            "hubungi pembuat konfig",
                        LogKind.PINK
                    )
                )
                releaseKillSwitchAndStop(
                    startId,
                    "Kill switch dilepas: konfig kedaluwarsa, " +
                        "internet kembali lewat jaringan biasa"
                )
                return
            }
            TunnelLogBus.emit(
                LogLine(
                    "Sambung ulang otomatis dalam 5 detik " +
                        "(percobaan $attempt/$maxAttempts)",
                    LogKind.PINK
                )
            )
            updateNotification(
                if (killSwitchFd != null) {
                    "Terputus • menyambung ulang " +
                        "$attempt/$maxAttempts"
                } else {
                    "Terputus • menyambung ulang " +
                        "$attempt/$maxAttempts"
                }
            )
            var sleptMs = 0L
            while (sleptMs < 5_000L) {
                if (dropToken.get() != token ||
                    autoPingUserStop.get()
                ) {
                    return
                }
                try {
                    Thread.sleep(500)
                } catch (_: InterruptedException) {
                    return
                }
                sleptMs += 500
            }
            val generation = synchronized(stateLock) {
                if (running || dropToken.get() != token ||
                    autoPingUserStop.get()
                ) {
                    return
                }
                running = true
                currentMode = config.mode
                TunnelLogBus.setCurrentMode(config.mode)
                setState(ConnectionState.CONNECTING)
                connectGeneration.incrementAndGet()
            }
            currentGeneration = generation
            currentStartId = startId
            currentSplit = split
            sessionConfig = config
            connectedAtMs = 0L
            // Tahan failConnect dari stopSelf selama
            // percobaan ini (kill switch / percobaan
            // berikutnya masih butuh service foreground).
            autoPingKeepService.set(true)
            try {
                val engineStop = Thread {
                    try {
                        TunnelEngineManager.stop(config.mode)
                    } catch (_: Exception) {
                    }
                }.apply {
                    isDaemon = true
                    name = "luwak-drop-pre-stop"
                }
                engineStop.start()
                try {
                    engineStop.join(5_000)
                } catch (_: InterruptedException) {
                }
                if (engineStop.isAlive) {
                    failConnect(
                        generation, startId, config.mode,
                        "Sambung ulang otomatis dibatalkan: " +
                            "engine lama belum berhenti"
                    )
                } else if (dropToken.get() == token &&
                    !autoPingUserStop.get()
                ) {
                    connectInBackground(
                        generation, startId, config, split
                    )
                }
            } catch (e: Throwable) {
                failConnect(
                    generation, startId, config.mode,
                    "Connection failed: " +
                        (e.message ?: e.javaClass.simpleName)
                )
            } finally {
                autoPingKeepService.set(false)
            }
            if (TunnelLogBus.connectionState.value ==
                ConnectionState.CONNECTED
            ) {
                return
            }
            if (dropToken.get() != token ||
                autoPingUserStop.get()
            ) {
                return
            }
            if (ReconnectPolicy.isFinalFailure(
                    lastFailureReason
                )
            ) {
                releaseKillSwitchAndStop(
                    startId,
                    "Kill switch dilepas: gagal final, " +
                        "internet kembali lewat jaringan biasa"
                )
                return
            }
        }
        TunnelLogBus.emit(
            LogLine(
                "Sambung ulang otomatis gagal 5 kali — " +
                    "berhenti mencoba. Cek konfig/server, " +
                    "lalu CONNECT manual.",
                LogKind.PINK
            )
        )
        maybeAutoRenewIp(config)
        // Koreksi mock v0.2.51: percobaan habis = blokir
        // + notifikasi dilepas sendiri, tidak nyangkut
        // menunggu DISCONNECT manual.
        releaseKillSwitchAndStop(
            startId,
            "Kill switch dilepas: sambung ulang gagal " +
                "$maxAttempts kali, internet kembali lewat " +
                "jaringan biasa"
        )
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
        split: SplitSelection,
        fromAutoPingRestart: Boolean = false
    ) {
        if (!isCurrent(generation)) return
        // Tolak QUIC cepat 0.2.71: flag awal sesi ini
        // (Selalu = nyala sejak TUN naik; Otomatis
        // menunggu bukti UDPGW gagal lewat callback;
        // Mati/non-SSH = mati, membersihkan sisa sesi
        // sebelumnya). Callback terikat generasi ini.
        quicRejectLogged.set(false)
        TunnelLogBus.setQuicRejectedCount(0)
        applyQuicReject(config, null, announce = false)
        ipv6TcpRejectLogged.set(false)
        TunnelLogBus.resetTcpIpv6RejectedCount()
        applyIpv6TcpReject(config)
        TunnelLogBus.onUdpGwAvailability = { available ->
            if (isCurrent(generation)) {
                applyQuicReject(
                    config, available, announce = true
                )
            }
        }
        // Kedaluwarsa di tengah jeda reconnect (keamanan A):
        // semua jalur sambung ulang (putus tak terduga,
        // Auto Ping Reset/Agresif) masuk lewat sini, jadi
        // satu pemeriksaan ini menutup semuanya.
        if (config.isExpired) {
            failConnect(
                generation, startId, config.mode,
                "Connection failed: konfig sudah lewat masa " +
                    "berlaku — sambung ulang ditolak, hubungi " +
                    "pembuat konfig"
            )
            return
        }
        // 0.1.76 (audit 5): urutan log connect dibuat jelas
        // dan satu penanda berhasil — Connecting ->
        // Handshaking -> Sending payload (bila ada) -> Auth
        // -> TERHUBUNG (sesudah tes koneksi internal lolos).
        TunnelLogBus.emit(
            LogLine(
                "Connecting • ${config.mode.label}",
                LogKind.CYAN
            )
        )
        // OpenVPN native: TIDAK lewat establishTun + hev.
        // Core OpenVPN3 memegang TUN sendiri lewat callback
        // tun_builder_* ke host Builder service ini, socket
        // server di-protect(), statistik dari core. Cabang
        // terpisah penuh di connectOpenVpn.
        if (config.mode == TunnelMode.OPEN_VPN) {
            connectOpenVpn(
                generation, startId, config, fromAutoPingRestart
            )
            return
        }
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
        if (config.mode == TunnelMode.SLOW_DNS ||
            (config.useSlowDns &&
                (config.mode in SSH_MODES ||
                    config.mode == TunnelMode.V2RAY))
        ) {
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
        // Sesi SOCKS acak (0.1.83): port bebas dipilih OS
        // lalu ditutup (celah balapan kecil, engine gagal
        // jujur bila port keburu diambil), user/pass acak
        // 16 hex. Config efektif saja yang membawa ini;
        // config tersimpan user tidak diubah.
        val socksSessionPort = try {
            java.net.ServerSocket(0).use { it.localPort }
        } catch (_: Exception) {
            effectiveConfig.socksPort
        }
        val socksRandom = java.security.SecureRandom()
        fun randomHex(): String {
            val bytes = ByteArray(8)
            socksRandom.nextBytes(bytes)
            return bytes.joinToString("") { "%02x".format(it) }
        }
        sessionSocksPort = socksSessionPort
        sessionSocksUser = "lw" + randomHex()
        sessionSocksPass = randomHex() + randomHex()
        effectiveConfig = effectiveConfig.copy(
            socksPort = sessionSocksPort,
            localSocksUser = sessionSocksUser,
            localSocksPass = sessionSocksPass
        )
        // Terbitkan sesi ke Tools (0.1.100): Cek IP/Tes DNS
        // memakai port+auth yang sama dengan engine.
        TunnelLogBus.setSessionSocks(
            SessionSocks(
                sessionSocksPort, sessionSocksUser, sessionSocksPass
            )
        )
        // PublicIpInfo lewat java.net.Proxy SOCKS: auth-nya
        // lewat Authenticator default proses ini. Di-scope
        // (0.1.100, diperbaiki 0.1.104): hanya menjawab
        // protokol SOCKS5 ke port sesi. JANGAN cek
        // requestorType == PROXY: Android memanggil
        // Authenticator versi 6 argumen untuk SOCKS,
        // tipe pemintanya SERVER bukan PROXY, syarat itu
        // tidak pernah cocok dan cek IP ditolak
        // "authentication failed" walau internet tunnel OK
        // (tes HP conk 0.1.101-0.1.103). Host juga tidak
        // dicek. Kredensial acak per sesi, dicabut putus.
        val authPort = sessionSocksPort
        val authUser = sessionSocksUser
        val authPass = sessionSocksPass
        java.net.Authenticator.setDefault(
            object : java.net.Authenticator() {
                override fun getPasswordAuthentication():
                    java.net.PasswordAuthentication? =
                    if (requestingProtocol == "SOCKS5" &&
                        requestingPort == authPort
                    ) {
                        java.net.PasswordAuthentication(
                            authUser, authPass.toCharArray()
                        )
                    } else {
                        null
                    }
            }
        )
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
        if (!isCurrent(generation)) return
        // URUTAN BARU 0.1.30 (tes 0.1.29: Connected tapi tidak
        // bisa internetan): ENGINE DULU sampai SOCKS lokal
        // benar-benar menerima koneksi, BARU TUN + hev naik.
        // Dulu TUN+hev naik duluan: selama engine menghubungkan,
        // semua trafik aplikasi masuk TUN menuju SOCKS yang
        // belum ada (blackhole), dan resolusi DNS host server
        // sendiri ikut lewat TUN yang belum jadi. Socket engine
        // tetap di-protect() sebelum TUN ada — protect menandai
        // socket ke jaringan asli dan tetap berlaku sesudah TUN
        // naik. Konsekuensi jujur: selama CONNECTING trafik
        // aplikasi masih lewat jaringan asli (belum ditunnel),
        // sama seperti kebanyakan aplikasi tunnel.
        when (val result = TunnelEngineManager.start(effectiveConfig, this) { line -> TunnelLogBus.emit(line) }) {
            is EngineResult.Failed -> {
                failConnect(
                    generation,
                    startId,
                    config.mode,
                    "Status: Idle • ${result.reason}"
                )
            }
            is EngineResult.Started -> {
                // Expiry lewat saat CONNECTING (handshake
                // lama): jangan sempat CONNECTED lalu diputus
                // polling — gagalkan jujur di sini.
                if (config.isExpired) {
                    failConnect(
                        generation,
                        startId,
                        config.mode,
                        "Connection failed: konfig sudah lewat " +
                            "masa berlaku saat menghubungkan — " +
                            "hubungi pembuat konfig"
                    )
                    return
                }
                if (!isCurrent(generation)) {
                    // Dibatalkan saat engine menghubungkan:
                    // hentikan engine yang baru jalan, jangan
                    // naikkan TUN untuk sesi yang sudah batal.
                    try { TunnelEngineManager.stop(effectiveConfig.mode) } catch (_: Exception) { }
                    TunnelLogBus.emit(
                        LogLine(
                            "Koneksi dibatalkan sebelum selesai — engine dihentikan",
                            LogKind.PINK
                        )
                    )
                    return
                }
                val fd = establishTun(effectiveConfig, split, excludedServerIps)
                if (fd == null) {
                    // failConnect menghentikan engine juga —
                    // tidak ada SOCKS zombie tanpa TUN.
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
                    try { TunnelEngineManager.stop(effectiveConfig.mode) } catch (_: Exception) { }
                    try { fd.close() } catch (_: Exception) { }
                    return
                }
                val forwarding = fwd.start(
                    fd,
                    effectiveConfig.socksPort,
                    TunIpv6Policy.hasIpv6Route(effectiveConfig.mode),
                    { line -> TunnelLogBus.emit(line) },
                    effectiveConfig.localSocksUser,
                    effectiveConfig.localSocksPass
                )
                if (!forwarding) {
                    // hev/NoOp gagal (0.1.100): TUN tanpa
                    // forwarding = blackhole semua aplikasi.
                    // Gagalkan CONNECT jujur, jangan CONNECTED.
                    failConnect(
                        generation,
                        startId,
                        config.mode,
                        "Connection failed: tun2socks (hev) " +
                            "gagal start — trafik tidak diteruskan"
                    )
                    return
                }
                // Transisi CONNECTED atomik terhadap stopTunnel:
                // yang mengambil kunci duluan yang menang. Kalau
                // batal menang, engine yang baru jalan ini
                // dihentikan lagi di sini — tidak ada zombie
                // CONNECTED setelah user membatalkan.
                val mine = synchronized(stateLock) {
                    if (running && connectGeneration.get() == generation) {
                        setState(ConnectionState.CONNECTED)
                        true
                    } else {
                        false
                    }
                }
                if (mine) {
                    markConnected(config)
                    setState(ConnectionState.CONNECTED)
                    startStatsPolling(
                        generation, startId, config, fwd
                    ) { fwd.stats() }
                    TunnelLogBus.emit(LogLine("Tunnel naik • ${effectiveConfig.mode.engineName} — tes koneksi internal berjalan", LogKind.CYAN))
                    // Selalu: umumkan sekali sesudah TUN naik
                    // (Otomatis mengumumkan saat UDPGW gagal).
                    applyQuicReject(
                        effectiveConfig, null, announce = true
                    )
                    updateNotification(connectedNotificationText(effectiveConfig))
                    runConnectivityTestAsync(generation, effectiveConfig, fwd)
                    // Supervisor Auto Ping yang menyambung ulang
                    // melanjutkan loop-nya sendiri; connect biasa
                    // memulai supervisor baru. Config ASLI yang
                    // diteruskan (bukan efektif hasil resolusi
                    // Hysteria2/SlowDNS) supaya sambung ulang
                    // me-resolusi ulang seperti CONNECT manual.
                    if (!fromAutoPingRestart) {
                        startAutoPing(generation, startId, config, split)
                    }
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
        }
    }

    /**
     * Cabang OpenVPN native (non-hev): engine OpenVPN3
     * memegang TUN sendiri lewat host Builder service ini.
     * Tidak ada establishTun/hev/SOCKS di jalur ini.
     * Started dari engine berarti event CONNECTED core sudah
     * diterima; transisi CONNECTED atomik terhadap batal
     * sama seperti jalur hev.
     */
    private fun connectOpenVpn(
        generation: Int,
        startId: Int,
        config: LuwakConfig,
        fromAutoPingRestart: Boolean = false
    ) {
        when (val result = TunnelEngineManager.start(config, this) {
            line -> TunnelLogBus.emit(line)
        }) {
            is EngineResult.Started -> {
                if (config.isExpired) {
                    failConnect(
                        generation,
                        startId,
                        config.mode,
                        "Connection failed: konfig sudah lewat " +
                            "masa berlaku saat menghubungkan — " +
                            "hubungi pembuat konfig"
                    )
                    return
                }
                val mine = synchronized(stateLock) {
                    if (running && connectGeneration.get() == generation) {
                        setState(
                            ConnectionState.CONNECTED
                        )
                        true
                    } else {
                        false
                    }
                }
                if (mine) {
                    markConnected(config)
                    setState(ConnectionState.CONNECTED)
                    val engine = TunnelEngineManager
                        .engineFor(TunnelMode.OPEN_VPN) as? OpenVpnEngine
                    startStatsPolling(
                        generation, startId, config, null
                    ) { engine?.stats() }
                    TunnelLogBus.emit(
                        LogLine(
                            "Tunnel naik • OpenVPN — tes " +
                                "koneksi internal berjalan",
                            LogKind.CYAN
                        )
                    )
                    updateNotification(connectedNotificationText(config))
                    runConnectivityTestAsync(generation, config, null)
                    if (!fromAutoPingRestart) {
                        startAutoPing(
                            generation, startId, config,
                            currentSplit
                        )
                    }
                } else {
                    try {
                        TunnelEngineManager.stop(TunnelMode.OPEN_VPN)
                    } catch (_: Exception) {
                    }
                    TunnelLogBus.emit(
                        LogLine(
                            "Koneksi dibatalkan sebelum selesai — " +
                                "engine OpenVPN dihentikan",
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

    // --- OpenVpnHostProvider: host TUN + kabar sesi ---

    override fun createOpenVpnTunHost(
        customDnsEnabled: Boolean,
        fallbackDns: List<String>,
        onLog: (LogLine) -> Unit
    ): OpenVpnTunHost = OpenVpnTunHostImpl(
        split = currentSplit,
        customDnsEnabled = customDnsEnabled,
        fallbackDns = fallbackDns,
        onLog = onLog
    )

    override fun onOpenVpnReconnecting() {
        synchronized(stateLock) {
            if (running && currentMode == TunnelMode.OPEN_VPN &&
                TunnelLogBus.connectionState.value ==
                ConnectionState.CONNECTED
            ) {
                setState(
                    ConnectionState.CONNECTING
                )
                TunnelLogBus.emit(
                    LogLine(
                        "OpenVPN reconnecting — status CONNECTING " +
                            "sampai core CONNECTED lagi",
                        LogKind.PINK
                    )
                )
                updateNotification("Menghubungkan ulang…")
                // Reconnect internal core (audit v0.3.40):
                // TUN lama bisa ditutup core (tunPersist
                // false) — naikkan pemblokir kill switch
                // bila ON, dan batasi reconnect 90 detik.
                if (AppSettingsStore
                        .readConnectionSettings(this).killSwitch
                ) {
                    establishKillSwitch()
                }
                val gen = currentGeneration
                val sid = currentStartId
                Thread {
                    try {
                        Thread.sleep(90_000)
                    } catch (_: InterruptedException) {
                        return@Thread
                    }
                    if (running && currentMode ==
                        TunnelMode.OPEN_VPN &&
                        connectGeneration.get() == gen &&
                        TunnelLogBus.connectionState.value ==
                        ConnectionState.CONNECTING
                    ) {
                        failConnect(
                            gen, sid, TunnelMode.OPEN_VPN,
                            "Connection failed: OpenVPN " +
                                "reconnect timeout 90 detik " +
                                "menunggu CONNECTED"
                        )
                    }
                }.apply {
                    isDaemon = true
                    name = "luwak-openvpn-reconnect-watchdog"
                }.start()
            }
        }
    }

    override fun onOpenVpnReconnected() {
        // Reconnect internal core saat status CONNECTING
        // tidak tertangkap polling statistik (syaratnya
        // CONNECTED): expiry yang lewat selama reconnect
        // tidak boleh ditandai CONNECTED lagi.
        if (currentMode == TunnelMode.OPEN_VPN &&
            sessionConfig?.isExpired == true
        ) {
            failConnect(
                currentGeneration,
                currentStartId,
                TunnelMode.OPEN_VPN,
                "Connection failed: konfig sudah lewat masa " +
                    "berlaku — reconnect ditolak, hubungi " +
                    "pembuat konfig"
            )
            return
        }
        synchronized(stateLock) {
            if (running && currentMode == TunnelMode.OPEN_VPN &&
                TunnelLogBus.connectionState.value ==
                ConnectionState.CONNECTING
            ) {
                setState(
                    ConnectionState.CONNECTED
                )
                TunnelLogBus.emit(
                    LogLine("OpenVPN tersambung ulang — tes internet diulang", LogKind.CYAN)
                )
                updateNotification("Terhubung • OpenVPN")
                // Bukti internet sesi lama tidak berlaku
                // sesudah reconnect (0.1.100): CONNECTING
                // sudah mereset proof ke CHECKING, tes ulang.
                sessionConfig?.let { cfg ->
                    runConnectivityTestAsync(
                        currentGeneration, cfg, null
                    )
                }
            }
        }
    }

    override fun onOpenVpnSessionEnded(reason: String) {
        // Datang dari thread native core sesudah CONNECTED:
        // bongkar sesi lewat jalur failConnect yang sama
        // (guard generasi di dalamnya menolak yang basi).
        if (currentMode != TunnelMode.OPEN_VPN) return
        failConnect(
            currentGeneration,
            currentStartId,
            TunnelMode.OPEN_VPN,
            "Status: Idle • $reason"
        )
    }

    /**
     * Host TUN OpenVPN: mengumpulkan state tun_builder_*
     * core (alamat v4/v6, route/reroute/exclude, DNS push,
     * MTU, session, proxy) lalu membangun VpnService.Builder
     * saat establish dan menyerahkan fd detachFd() ke core.
     * Semua callback dari thread connect native; state
     * dilindungi kunci sendiri.
     *
     * Keputusan DNS (di-log apa adanya):
     * - toggle Cloudflare ON: DNS push diganti
     *   1.1.1.1/1.0.0.1.
     * - OFF + server push DNS: DNS push dipakai.
     * - OFF tanpa push: DNS config (fallbackDns), terakhir
     *   1.1.1.1 supaya DNS tidak pernah kosong.
     */
    private inner class OpenVpnTunHostImpl(
        private val split: SplitSelection,
        private val customDnsEnabled: Boolean,
        private val fallbackDns: List<String>,
        private val onLog: (LogLine) -> Unit
    ) : OpenVpnTunHost {

        private val lock = Any()
        private val addresses = mutableListOf<Triple<String, Int, Boolean>>()
        private val routes = mutableListOf<Triple<String, Int, Boolean>>()
        private val excludes = mutableListOf<Triple<String, Int, Boolean>>()
        private var rerouteIpv4 = false
        private var rerouteIpv6 = false
        private var emulateExcludeRoutes = false
        private var dnsServers: List<String> = emptyList()
        private var dnsPorts: List<Int> = emptyList()
        private var searchDomains: List<String> = emptyList()
        private var mtu = 0
        private var sessionName = ""
        private var remoteAddress = ""
        private val proxyBypass = mutableListOf<String>()
        private var proxyPacUrl = ""
        private var proxyHttp: Pair<String, Int>? = null
        private var proxyHttps: Pair<String, Int>? = null
        private val allowFamily = mutableMapOf<Int, Boolean>()

        override fun socketProtect(
            fd: Int,
            remote: String,
            ipv6: Boolean
        ): Boolean {
            // WAJIB: tanpa protect socket core masuk TUN
            // sendiri (loop). False = core berhenti jujur.
            val ok = try {
                protect(fd)
            } catch (_: Exception) {
                false
            }
            onLog(
                LogLine(
                    "OpenVPN diagnostik: protect() socket " +
                        (if (ipv6) "IPv6" else "IPv4") +
                        if (ok) " berhasil" else " GAGAL",
                    if (ok) LogKind.NORMAL else LogKind.PINK
                )
            )
            return ok
        }

        override fun tunNew(): Boolean {
            synchronized(lock) {
                addresses.clear()
                routes.clear()
                excludes.clear()
                rerouteIpv4 = false
                rerouteIpv6 = false
                emulateExcludeRoutes = false
                dnsServers = emptyList()
                dnsPorts = emptyList()
                searchDomains = emptyList()
                mtu = 0
                sessionName = ""
                remoteAddress = ""
                proxyBypass.clear()
                proxyPacUrl = ""
                proxyHttp = null
                proxyHttps = null
                allowFamily.clear()
            }
            return true
        }

        override fun tunSetLayer(layer: Int): Boolean {
            if (layer == 2) {
                onLog(
                    LogLine(
                        "OpenVPN: core meminta layer 2 (tap) — " +
                            "Android hanya TUN layer 3",
                        LogKind.PINK
                    )
                )
                return false
            }
            return true
        }

        override fun tunSetRemoteAddress(
            address: String,
            ipv6: Boolean
        ): Boolean {
            synchronized(lock) { remoteAddress = address }
            return true
        }

        override fun tunAddAddress(
            address: String,
            prefixLength: Int,
            gateway: String,
            ipv6: Boolean,
            net30: Boolean
        ): Boolean {
            val maxPrefix = if (ipv6) 128 else 32
            if (prefixLength !in 0..maxPrefix ||
                !isIpLiteral(address) ||
                (':' in address) != ipv6
            ) {
                onLog(
                    LogLine(
                        "OpenVPN: alamat TUN tidak valid " +
                            "$address/$prefixLength — ditolak",
                        LogKind.PINK
                    )
                )
                return false
            }
            synchronized(lock) {
                addresses.add(Triple(address, prefixLength, ipv6))
            }
            return true
        }

        override fun tunSetRouteMetricDefault(metric: Int): Boolean {
            // VpnService.Builder tidak punya metrik route;
            // metrik diabaikan (route Android tidak berurutan
            // metrik). Bukan kegagalan.
            return true
        }

        override fun tunRerouteGw(
            ipv4: Boolean,
            ipv6: Boolean,
            flags: Int
        ): Boolean {
            synchronized(lock) {
                rerouteIpv4 = ipv4
                rerouteIpv6 = ipv6
                // RGWFlags.EmulateExcludeRoutes (1 shl 16):
                // core menghitung route include-only sendiri
                // dan mengirimnya lewat tunAddRoute — host
                // tidak boleh menambah default route sendiri.
                emulateExcludeRoutes = flags and (1 shl 16) != 0
            }
            onLog(
                LogLine(
                    "OpenVPN: reroute gateway " +
                        listOfNotNull(
                            if (ipv4) "IPv4" else null,
                            if (ipv6) "IPv6" else null
                        ).joinToString("+").ifBlank { "tidak ada" } +
                        if (flags and (1 shl 16) != 0) {
                            " (route emulasi exclude dari core)"
                        } else {
                            ""
                        },
                    LogKind.NORMAL
                )
            )
            return true
        }

        override fun tunAddRoute(
            address: String,
            prefixLength: Int,
            metric: Int,
            ipv6: Boolean
        ): Boolean = addRouteEntry(routes, address, prefixLength, ipv6)

        override fun tunExcludeRoute(
            address: String,
            prefixLength: Int,
            metric: Int,
            ipv6: Boolean
        ): Boolean = addRouteEntry(excludes, address, prefixLength, ipv6)

        private fun addRouteEntry(
            target: MutableList<Triple<String, Int, Boolean>>,
            address: String,
            prefixLength: Int,
            ipv6: Boolean
        ): Boolean {
            val maxPrefix = if (ipv6) 128 else 32
            if (prefixLength !in 0..maxPrefix ||
                !isIpLiteral(address) ||
                (':' in address) != ipv6
            ) {
                onLog(
                    LogLine(
                        "OpenVPN: route tidak valid " +
                            "$address/$prefixLength — ditolak",
                        LogKind.PINK
                    )
                )
                return false
            }
            synchronized(lock) {
                target.add(Triple(address, prefixLength, ipv6))
            }
            return true
        }

        override fun tunSetDnsOptions(
            servers: List<String>,
            ports: List<Int>,
            searchDomains: List<String>
        ): Boolean {
            synchronized(lock) {
                dnsServers = servers
                dnsPorts = ports
                this.searchDomains = searchDomains
            }
            val nonStandardPorts = ports.filter { it != 0 && it != 53 }
            if (nonStandardPorts.isNotEmpty()) {
                onLog(
                    LogLine(
                        "OpenVPN: DNS push memakai port " +
                            nonStandardPorts.joinToString(", ") +
                            " — VpnService.Builder hanya menerima " +
                            "alamat, port itu diabaikan (DNS ke " +
                            "alamat yang sama port 53)",
                        LogKind.PINK
                    )
                )
            }
            return true
        }

        override fun tunSetMtu(mtu: Int): Boolean {
            synchronized(lock) {
                this.mtu = when {
                    mtu <= 0 -> 0
                    mtu < 576 -> {
                        onLog(
                            LogLine(
                                "OpenVPN: MTU push $mtu terlalu " +
                                    "kecil — dipakai 576",
                                LogKind.PINK
                            )
                        )
                        576
                    }
                    mtu > 9000 -> {
                        onLog(
                            LogLine(
                                "OpenVPN: MTU push $mtu terlalu " +
                                    "besar — dipakai 9000",
                                LogKind.PINK
                            )
                        )
                        9000
                    }
                    else -> mtu
                }
            }
            return true
        }

        override fun tunSetSessionName(name: String): Boolean {
            synchronized(lock) { sessionName = name }
            return true
        }

        override fun tunAddProxyBypass(host: String): Boolean {
            synchronized(lock) { proxyBypass.add(host) }
            return true
        }

        override fun tunSetProxyAutoConfigUrl(url: String): Boolean {
            synchronized(lock) { proxyPacUrl = url }
            return true
        }

        override fun tunSetProxyHttp(host: String, port: Int): Boolean {
            synchronized(lock) { proxyHttp = host to port }
            return true
        }

        override fun tunSetProxyHttps(host: String, port: Int): Boolean {
            synchronized(lock) { proxyHttps = host to port }
            return true
        }

        override fun tunAddWinsServer(address: String): Boolean {
            onLog(
                LogLine(
                    "OpenVPN: WINS server $address diabaikan — " +
                        "Android tidak punya pengaturan WINS",
                    LogKind.PINK
                )
            )
            return true
        }

        override fun tunSetAllowFamily(af: Int, allow: Boolean): Boolean {
            synchronized(lock) { allowFamily[af] = allow }
            return true
        }

        override fun tunSetAllowLocalDns(allow: Boolean): Boolean {
            // Semantik upstream: hanya relevan di Windows
            // (opsi --dns); Android tidak punya padanannya.
            return true
        }

        override fun tunPersist(): Boolean {
            // TUN tidak di-persist antar reconnect: tiap
            // reconnect Builder dibangun ulang dari push
            // terbaru (route/DNS bisa berubah).
            return false
        }

        override fun tunGetLocalNetworks(ipv6: Boolean): List<String> {
            // allowLocalLanAccess tidak diaktifkan di Config
            // core, jadi tidak ada jaringan lokal yang
            // dikecualikan dari VPN.
            return emptyList()
        }

        override fun tunEstablishLite() {
            onLog(
                LogLine(
                    "OpenVPN: establish_lite dipanggil padahal " +
                        "TUN tidak di-persist — diabaikan",
                    LogKind.PINK
                )
            )
        }

        override fun tunTeardown(disconnect: Boolean) {
            onLog(
                LogLine(
                    "OpenVPN: TUN teardown" +
                        if (disconnect) " (disconnect)" else " (reconnect)",
                    LogKind.NORMAL
                )
            )
        }

        override fun tunEstablish(): Int {
            val snapshot = synchronized(lock) {
                EstablishSnapshot(
                    addresses = addresses.toList(),
                    routes = routes.toList(),
                    excludes = excludes.toList(),
                    rerouteIpv4 = rerouteIpv4,
                    rerouteIpv6 = rerouteIpv6,
                    emulateExcludeRoutes = emulateExcludeRoutes,
                    dnsServers = dnsServers,
                    searchDomains = searchDomains,
                    mtu = mtu,
                    sessionName = sessionName,
                    proxyBypass = proxyBypass.toList(),
                    proxyPacUrl = proxyPacUrl,
                    proxyHttp = proxyHttp,
                    proxyHttps = proxyHttps,
                    allowFamily = allowFamily.toMap()
                )
            }
            if (snapshot.addresses.isEmpty()) {
                onLog(
                    LogLine(
                        "OpenVPN: server tidak push alamat TUN — " +
                            "TUN tidak bisa dibangun",
                        LogKind.PINK
                    )
                )
                return -1
            }
            return try {
                val builder = Builder()
                // Nama sesi VPN seragam (perintah conk).
                builder.setSession("Luwaklieuk Tunnel")
                // Samakan referensi resmi (bedah 2026-12-29):
                // setConfigureIntent + setMetered(false) di
                // SDK 29+ sebelum establish.
                try {
                    builder.setConfigureIntent(
                        PendingIntent.getActivity(
                            this@LuwakVpnService,
                            0,
                            Intent(
                                this@LuwakVpnService,
                                MainActivity::class.java
                            ),
                            PendingIntent.FLAG_IMMUTABLE
                        )
                    )
                } catch (_: Exception) {
                }
                if (Build.VERSION.SDK_INT >= 29) {
                    try {
                        builder.setMetered(false)
                    } catch (_: Exception) {
                    }
                }
                var routeCount = 0
                val installedRoutes = mutableListOf<String>()
                for ((address, prefix, ipv6) in snapshot.addresses) {
                    builder.addAddress(address, prefix)
                    // Referensi resmi menambah route subnet
                    // alamat TUN IPv4 di add_address; kita
                    // dulu tidak (bedah struktur 2026-12-29).
                    // v0.3.21 route ini ikut terhitung dan
                    // ter-log: log v0.3.20 terbaca "1 route"
                    // padahal subnet sudah terpasang.
                    if (!ipv6) {
                        OpenVpnDiagnostics.networkAddressV4(
                            address, prefix
                        )?.let { network ->
                            try {
                                builder.addRoute(network, prefix)
                                routeCount++
                                installedRoutes.add(
                                    "$network/$prefix (subnet TUN)"
                                )
                            } catch (e: Exception) {
                                onLog(
                                    LogLine(
                                        "OpenVPN: route subnet " +
                                            "$network/$prefix gagal " +
                                            "(${e.message})",
                                        LogKind.PINK
                                    )
                                )
                            }
                        }
                    }
                }
                for ((address, prefix, _) in snapshot.routes) {
                    try {
                        builder.addRoute(address, prefix)
                        routeCount++
                        installedRoutes.add("$address/$prefix")
                    } catch (e: Exception) {
                        onLog(
                            LogLine(
                                "OpenVPN: route $address/$prefix " +
                                    "gagal ditambah (${e.message})",
                                LogKind.PINK
                            )
                        )
                    }
                }
                if (!snapshot.emulateExcludeRoutes) {
                    if (snapshot.rerouteIpv4) {
                        routeCount += addDefaultRouteExcluding(
                            builder,
                            ipv6 = false,
                            excludes = snapshot.excludes
                                .filter { !it.third }
                                .map { it.first to it.second }
                        )
                    }
                    if (snapshot.rerouteIpv6) {
                        routeCount += addDefaultRouteExcluding(
                            builder,
                            ipv6 = true,
                            excludes = snapshot.excludes
                                .filter { it.third }
                                .map { it.first to it.second }
                        )
                    }
                    if (snapshot.excludes.isNotEmpty() &&
                        !snapshot.rerouteIpv4 && !snapshot.rerouteIpv6
                    ) {
                        onLog(
                            LogLine(
                                "OpenVPN: exclude route tanpa " +
                                    "reroute gateway — pengecualian " +
                                    "hanya diterapkan ke default " +
                                    "route, jadi tidak berpengaruh",
                                LogKind.PINK
                            )
                        )
                    }
                }
                if (snapshot.rerouteIpv4 &&
                    !snapshot.emulateExcludeRoutes
                ) {
                    installedRoutes.add("0.0.0.0/0 (reroute)")
                }
                if (snapshot.rerouteIpv6 &&
                    !snapshot.emulateExcludeRoutes
                ) {
                    installedRoutes.add("::/0 (reroute)")
                }
                // Batch 42 point 6: route nol = gagal jujur,
                // bukan CONNECTED kosong. Return -1 ke core
                // (pola yang sama dengan alamat TUN kosong di
                // atas) membatalkan establish sebelum event
                // CONNECTED, jadi status tidak pernah hijau
                // padahal trafik tidak masuk tunnel. Ini juga
                // berlaku saat reconnect membangun ulang TUN.
                OpenVpnRouteGate.failureReason(routeCount)?.let {
                    onLog(LogLine(it, LogKind.PINK))
                    return -1
                }
                val dnsUsed = applyDns(builder, snapshot.dnsServers)
                for (domain in snapshot.searchDomains) {
                    if (domain.isBlank()) continue
                    try {
                        builder.addSearchDomain(domain)
                    } catch (e: Exception) {
                        onLog(
                            LogLine(
                                "OpenVPN: search domain $domain " +
                                    "gagal (${e.message})",
                                LogKind.PINK
                            )
                        )
                    }
                }
                // MTU hanya dari push core, seperti referensi
                // resmi (bedah struktur 2026-12-29): tanpa
                // push, Builder memakai default-nya sendiri.
                // Paksa 1400 v0.3.18 tidak menyembuhkan TUN
                // masuk 0 dan menyimpang dari referensi.
                if (snapshot.mtu > 0) {
                    builder.setMtu(snapshot.mtu)
                }
                applyAllowFamily(builder, snapshot)
                applyProxy(builder, snapshot)
                applySplitToBuilder(builder, split, onLog)
                // Blocking TIDAK diaktifkan: fd TUN non-blocking
                // (default Builder) yang diharapkan loop async
                // core OpenVPN3; referensi resmi juga tidak
                // memanggil setBlocking.
                // TUN pemblokir kill switch ditutup SEBELUM
                // establish ini, bukan sesudah CONNECTED di
                // markConnected: referensi resmi hanya punya
                // satu interface VPN. Menutup fd interface
                // lama sesudah interface baru naik diduga
                // membongkar jalur paket masuk di sebagian
                // perangkat (bukti HP: TUN keluar naik, TUN
                // masuk 0 terus, 2026-12-29).
                closeKillSwitchFd()
                val pfd = builder.establish()
                if (pfd == null) {
                    // Fail-closed: TUN baru gagal sesudah
                    // pemblokir ditutup — naikkan lagi
                    // pemblokir bila kill switch ON.
                    if (AppSettingsStore
                            .readConnectionSettings(
                                this@LuwakVpnService
                            ).killSwitch
                    ) {
                        establishKillSwitch()
                    }
                    onLog(
                        LogLine(
                            "OpenVPN: TUN tidak bisa dibuka " +
                                "(izin VPN dicabut?)",
                            LogKind.PINK
                        )
                    )
                    return -1
                }
                val fd = pfd.detachFd()
                onLog(
                    LogLine(
                        "OpenVPN TUN naik: alamat " +
                            snapshot.addresses.joinToString(", ") {
                                "${it.first}/${it.second}"
                            } +
                            " • $routeCount route terpasang (" +
                            installedRoutes.joinToString(", ")
                                .ifBlank { "tidak ada" } +
                            ") • DNS " +
                            dnsUsed.joinToString(", ") +
                            " • MTU " +
                            if (snapshot.mtu > 0) {
                                "${snapshot.mtu} (push core)"
                            } else {
                                "default Builder (core " +
                                    "tidak push MTU)"
                            },
                        LogKind.CYAN
                    )
                )
                fd
            } catch (e: Exception) {
                if (AppSettingsStore
                        .readConnectionSettings(
                            this@LuwakVpnService
                        ).killSwitch
                ) {
                    establishKillSwitch()
                }
                onLog(
                    LogLine(
                        "OpenVPN: TUN error " +
                            (e.message ?: e.javaClass.simpleName),
                        LogKind.PINK
                    )
                )
                -1
            }
        }

        /** Terapkan keputusan DNS; kembalikan daftar terpakai. */
        private fun applyDns(
            builder: Builder,
            pushedDns: List<String>
        ): List<String> {
            val pushed = pushedDns
                .map { it.trim() }
                .filter { isIpLiteral(it) }
                .distinct()
            val chosen: List<String>
            val reason: String
            when {
                customDnsEnabled -> {
                    chosen = listOf("1.1.1.1", "1.0.0.1")
                    reason = "toggle DNS Cloudflare ON" +
                        if (pushed.isNotEmpty()) {
                            " (DNS push server " +
                                pushed.joinToString(", ") +
                                " diganti)"
                        } else {
                            ""
                        }
                }
                pushed.isNotEmpty() -> {
                    chosen = pushed
                    reason = "DNS push server"
                }
                else -> {
                    val fallback = fallbackDns
                        .map { it.trim() }
                        .filter { isIpLiteral(it) }
                        .distinct()
                    chosen = fallback.ifEmpty { listOf("1.1.1.1") }
                    reason = if (fallback.isNotEmpty()) {
                        "server tidak push DNS, pakai DNS konfig"
                    } else {
                        "server tidak push DNS dan konfig kosong, " +
                            "fallback 1.1.1.1"
                    }
                }
            }
            val applied = mutableListOf<String>()
            for (dns in chosen) {
                try {
                    builder.addDnsServer(dns)
                    applied.add(dns)
                } catch (e: Exception) {
                    onLog(
                        LogLine(
                            "OpenVPN: DNS $dns gagal ditambah " +
                                "(${e.message})",
                            LogKind.PINK
                        )
                    )
                }
            }
            if (applied.isEmpty()) {
                builder.addDnsServer("1.1.1.1")
                applied.add("1.1.1.1")
            }
            onLog(
                LogLine(
                    "OpenVPN DNS: ${applied.joinToString(", ")} ($reason)",
                    LogKind.NORMAL
                )
            )
            return applied
        }

        private fun applyAllowFamily(
            builder: Builder,
            snapshot: EstablishSnapshot
        ) {
            // Samakan referensi resmi (bedah 2026-12-29):
            // allowFamily dipanggil tanpa syarat alamat
            // keluarga itu ada/tidak di TUN. Syarat lama kita
            // (hanya bila keluarga tanpa alamat) adalah sisa
            // beda struktural; log peringatan tetap tampil
            // apa adanya bila bypass dibuka.
            for ((af, allow) in snapshot.allowFamily) {
                val familyName = when (af) {
                    OsConstants.AF_INET -> "IPv4"
                    OsConstants.AF_INET6 -> "IPv6"
                    else -> "AF $af"
                }
                if (allow) {
                    try {
                        builder.allowFamily(af)
                        onLog(
                            LogLine(
                                "OpenVPN: trafik $familyName di luar " +
                                    "VPN diizinkan core (allowFamily)",
                                LogKind.PINK
                            )
                        )
                    } catch (e: Exception) {
                        onLog(
                            LogLine(
                                "OpenVPN: allowFamily $familyName " +
                                    "gagal (${e.message})",
                                LogKind.PINK
                            )
                        )
                    }
                }
            }
        }

        private fun applyProxy(
            builder: Builder,
            snapshot: EstablishSnapshot
        ) {
            val hasProxy = snapshot.proxyPacUrl.isNotBlank() ||
                snapshot.proxyHttp != null ||
                snapshot.proxyHttps != null
            if (!hasProxy) return
            if (Build.VERSION.SDK_INT < 29) {
                onLog(
                    LogLine(
                        "OpenVPN: proxy push server tidak " +
                            "diterapkan — Builder.setHttpProxy " +
                            "butuh Android 10+ (perangkat ini API " +
                            "${Build.VERSION.SDK_INT})",
                        LogKind.PINK
                    )
                )
                return
            }
            try {
                when {
                    snapshot.proxyPacUrl.isNotBlank() -> {
                        builder.setHttpProxy(
                            ProxyInfo.buildPacProxy(
                                Uri.parse(snapshot.proxyPacUrl)
                            )
                        )
                        onLog(
                            LogLine(
                                "OpenVPN: proxy PAC push diterapkan: " +
                                    snapshot.proxyPacUrl,
                                LogKind.NORMAL
                            )
                        )
                    }
                    snapshot.proxyHttp != null -> {
                        val (host, port) = snapshot.proxyHttp
                        builder.setHttpProxy(
                            ProxyInfo.buildDirectProxy(
                                host,
                                port,
                                snapshot.proxyBypass
                            )
                        )
                        onLog(
                            LogLine(
                                "OpenVPN: proxy HTTP push diterapkan: " +
                                    "$host:$port",
                                LogKind.NORMAL
                            )
                        )
                    }
                    else -> {
                        val (host, port) = snapshot.proxyHttps!!
                        onLog(
                            LogLine(
                                "OpenVPN: proxy HTTPS push $host:$port " +
                                    "tidak diterapkan — Builder " +
                                    "Android hanya punya setHttpProxy",
                                LogKind.PINK
                            )
                        )
                    }
                }
            } catch (e: Exception) {
                onLog(
                    LogLine(
                        "OpenVPN: proxy push gagal diterapkan " +
                            "(${e.message}) — tunnel jalan tanpa proxy",
                        LogKind.PINK
                    )
                )
            }
        }
    }

    // Di level service, bukan di dalam inner class
    // OpenVpnTunHostImpl: Kotlin melarang class bersarang
    // di dalam inner class ('class' is prohibited here,
    // run #41/#44).
    private class EstablishSnapshot(
        val addresses: List<Triple<String, Int, Boolean>>,
        val routes: List<Triple<String, Int, Boolean>>,
        val excludes: List<Triple<String, Int, Boolean>>,
        val rerouteIpv4: Boolean,
        val rerouteIpv6: Boolean,
        val emulateExcludeRoutes: Boolean,
        val dnsServers: List<String>,
        val searchDomains: List<String>,
        val mtu: Int,
        val sessionName: String,
        val proxyBypass: List<String>,
        val proxyPacUrl: String,
        val proxyHttp: Pair<String, Int>?,
        val proxyHttps: Pair<String, Int>?,
        val allowFamily: Map<Int, Boolean>
    )

    /**
     * Tambahkan default route (0.0.0.0/0 atau ::/0) dikurangi
     * prefix [excludes] lewat prefix splitting generik
     * (BigInteger, berlaku v4+v6). Mengembalikan jumlah route
     * yang ditambahkan.
     */
    private fun addDefaultRouteExcluding(
        builder: Builder,
        ipv6: Boolean,
        excludes: List<Pair<String, Int>>
    ): Int {
        val bits = if (ipv6) 128 else 32
        val parsedExcludes = excludes.mapNotNull { (address, prefix) ->
            val value = ipToBigInteger(address, bits) ?: return@mapNotNull null
            val masked = maskPrefix(value, prefix, bits)
            masked to prefix
        }
        var added = 0
        val stack = ArrayDeque<Pair<BigInteger, Int>>()
        stack.addLast(BigInteger.ZERO to 0)
        while (stack.isNotEmpty()) {
            val (base, prefix) = stack.removeLast()
            val blockSize = BigInteger.ONE.shiftLeft(bits - prefix)
            val blockEnd = base.add(blockSize).subtract(BigInteger.ONE)
            var overlaps = false
            var fullyExcluded = false
            for ((exBase, exPrefix) in parsedExcludes) {
                val exSize = BigInteger.ONE.shiftLeft(bits - exPrefix)
                val exEnd = exBase.add(exSize).subtract(BigInteger.ONE)
                if (base <= exEnd && exBase <= blockEnd) {
                    overlaps = true
                    // Blok yang SEPENUHNYA di dalam exclude
                    // dilewati utuh — membelahnya lagi akan
                    // meledak eksponensial (exclude /48 dibelah
                    // sampai /128).
                    if (exBase <= base && blockEnd <= exEnd) {
                        fullyExcluded = true
                        break
                    }
                }
            }
            when {
                !overlaps -> {
                    builder.addRoute(
                        bigIntegerToIp(base, bits),
                        prefix
                    )
                    added++
                }
                fullyExcluded -> Unit
                prefix == bits -> Unit // alamat terlarang persis
                else -> {
                    val half = blockSize.shiftRight(1)
                    stack.addLast(base to prefix + 1)
                    stack.addLast(base.add(half) to prefix + 1)
                }
            }
        }
        return added
    }

    private fun ipToBigInteger(address: String, bits: Int): BigInteger? {
        return try {
            val bytes = InetAddress.getByName(address).address
            if (bytes.size * 8 != bits) return null
            BigInteger(1, bytes)
        } catch (_: Exception) {
            null
        }
    }

    private fun maskPrefix(
        value: BigInteger,
        prefix: Int,
        bits: Int
    ): BigInteger {
        if (prefix <= 0) return BigInteger.ZERO
        val shift = bits - prefix
        return value.shiftRight(shift).shiftLeft(shift)
    }

    private fun bigIntegerToIp(value: BigInteger, bits: Int): String {
        val byteCount = bits / 8
        val raw = value.toByteArray()
        val bytes = ByteArray(byteCount)
        val copyLength = minOf(raw.size, byteCount)
        System.arraycopy(
            raw,
            raw.size - copyLength,
            bytes,
            byteCount - copyLength,
            copyLength
        )
        return InetAddress.getByAddress(bytes).hostAddress
            ?: if (bits == 128) "::" else "0.0.0.0"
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
     * Per-app VPN 3 mode lewat [split] (lihat
     * applySplitToBuilder); daftar kosong efektif semua.
     * DNS tidak pernah kosong: blank -> 1.1.1.1 (addDnsServer
     * dengan string kosong akan melempar dan menggagalkan TUN).
     */
    private fun establishTun(
        config: LuwakConfig,
        split: SplitSelection = SplitSelection(),
        excludedServerIps: List<String> = emptyList()
    ): ParcelFileDescriptor? {
        return try {
            val ipv6Policy = TunIpv6Policy.forMode(config.mode)
            // DNS IPv6 literal di jalur blackhole akan masuk
            // TUN lalu dibuang SOCKS (query sistem mati
            // total); ganti 1.1.1.1 dan katakan di log.
            // Dual-stack tetap memakai DNS IPv6 apa adanya.
            val rawDns = config.dnsServer.ifBlank { "1.1.1.1" }
            val dns = if (
                ipv6Policy == TunIpv6Policy.Ipv6Tun.BLACKHOLE &&
                ':' in rawDns && isIpLiteral(rawDns.trim())
            ) {
                TunnelLogBus.emit(
                    LogLine(
                        "DNS konfig IPv6 ($rawDns) tidak bisa " +
                            "dipakai di jalur SSH/SlowDNS " +
                            "(IPv6 ditutup di tunnel) — " +
                            "memakai 1.1.1.1 untuk sesi ini",
                        LogKind.PINK
                    )
                )
                "1.1.1.1"
            } else {
                rawDns
            }
            val builder = Builder()
                .setSession("Luwaklieuk Tunnel")
                .addAddress("10.8.0.2", 32)
                .addDnsServer(dns)
                .setMtu(1500)
            when (ipv6Policy) {
                TunIpv6Policy.Ipv6Tun.DUAL_STACK -> {
                    // Dual-stack: alamat + route IPv6 supaya
                    // trafik IPv6 aplikasi masuk TUN juga
                    // (hev tunnel.ipv6 fd00::2) dan diteruskan
                    // core yang sanggup IPv6 keluar, bukan
                    // bocor di luar tunnel.
                    builder.addAddress("fd00::2", 128)
                    builder.addRoute("::", 0)
                }
                TunIpv6Policy.Ipv6Tun.BLACKHOLE -> {
                    // Jalur SSH/SlowDNS (point 2 audit
                    // v0.2.44): server SSH tidak membuka
                    // channel IPv6 (log perangkat 0.1.39),
                    // tapi tanpa route ::/0 aplikasi di
                    // jaringan dual-stack bisa memakai IPv6
                    // asli di luar VPN. Route blackhole ini
                    // memasukkan IPv6 aplikasi ke TUN; hev
                    // (tunnel.ipv6 fd00::2) meneruskannya ke
                    // SOCKS lokal yang menolak CEPAT (TCP
                    // refused, UDP dibuang, AAAA disaring
                    // kosong di SocksProxyServer) sehingga
                    // aplikasi jatuh ke IPv4 — gagal jujur,
                    // bukan bocor. App sendiri dikecualikan
                    // dari TUN, jadi socket engine/proses
                    // anak tidak ikut ter-blackhole.
                    builder.addAddress("fd00::2", 128)
                    builder.addRoute("::", 0)
                    TunnelLogBus.emit(
                        LogLine(
                            "Mode ${config.mode.engineName}: " +
                                "IPv6 ditutup di dalam tunnel " +
                                "agar tidak bocor ke jaringan " +
                                "asli (blackhole ::/0; jalur " +
                                "SSH/SlowDNS memakai IPv4, " +
                                "IPv6 ditolak cepat supaya " +
                                "aplikasi jatuh ke IPv4)",
                            LogKind.CYAN
                        )
                    )
                }
                TunIpv6Policy.Ipv6Tun.NONE -> {
                    // OpenVPN tidak lewat establishTun (core
                    // memegang TUN sendiri): tanpa alamat/
                    // route IPv6 dari jalur ini.
                }
            }
            // DNS kedua hanya bila IP literal valid (addDnsServer
            // menolak hostname) dan berbeda dari DNS pertama;
            // di jalur blackhole DNS kedua IPv6 dilewati
            // dengan alasan yang sama seperti DNS pertama.
            val dns2 = config.dnsServer2.trim()
            if (dns2.isNotBlank() && dns2 != dns &&
                isIpLiteral(dns2) &&
                !(ipv6Policy == TunIpv6Policy.Ipv6Tun.BLACKHOLE &&
                    ':' in dns2)
            ) {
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
                val excludedWhat = if (
                    config.mode == TunnelMode.SLOW_DNS ||
                    (config.useSlowDns &&
                (config.mode in SSH_MODES ||
                    config.mode == TunnelMode.V2RAY))
                ) {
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
                if (split.mode != SplitMode.ALL) {
                    // Per-app VPN + pengecualian route: route
                    // hanya berlaku untuk aplikasi terpilih,
                    // dan trafik mereka ke IP terlarang itu
                    // tetap di luar VPN. Proses anak sendiri
                    // milik app ini dan jalan di luar TUN.
                    TunnelLogBus.emit(
                        LogLine(
                            "Per-app VPN aktif: pengecualian $excludedWhat " +
                                "berlaku sesuai mode Per-app VPN — trafik " +
                                "mereka ke IP itu tidak lewat VPN",
                            LogKind.NORMAL
                        )
                    )
                }
            }
            // App sendiri selalu DI LUAR TUN (anti-loop core
            // native, lihat SplitSelection.builderLists).
            applySplitToBuilder(builder, split)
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
     * - Hanya IPv6: TUN dual-stack (route ::/0 masuk TUN,
     *   diteruskan Hysteria2); koneksi server sendiri
     *   di-protect di luar TUN, config apa adanya tanpa
     *   pengecualian route IPv4, dan itu di-log jujur.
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
                    "Hysteria2: host IPv6 literal — TUN dual-stack, " +
                        "koneksi server di-protect di luar TUN (tanpa pengecualian route IPv4)",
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
                    "Hysteria2: $host hanya punya alamat IPv6 — TUN dual-stack, " +
                        "koneksi server di-protect di luar TUN (tanpa pengecualian route IPv4)",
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
        val type = config.effectiveSlowDnsType
        val resolverRaw = config.effectiveSlowDnsResolver
        // Host resolver untuk resolusi + pengecualian route.
        // DoH: host dari URL; DoT/UDP: host dari host[:port].
        val host: String
        val port: Int
        when (type) {
            SlowDnsType.DOH -> {
                host = Uri.parse(resolverRaw).host ?: ""
                port = 443
                if (!resolverRaw.startsWith("https://", true) ||
                    host.isBlank()
                ) {
                    TunnelLogBus.emit(
                        LogLine(
                            "Connection failed: SlowDNS DoH: resolver " +
                                "harus URL https (mis. " +
                                "https://dns.example/dns-query)",
                            LogKind.PINK
                        )
                    )
                    return null
                }
            }
            SlowDnsType.DOT, SlowDnsType.UDP, SlowDnsType.TCP, SlowDnsType.AUTO -> {
                val (h, p) = splitResolverHostPort(resolverRaw)
                host = h.ifBlank {
                    if (type == SlowDnsType.UDP ||
                        type == SlowDnsType.TCP
                    ) {
                        SlowDnsEngine.DEFAULT_RESOLVER_HOST
                    } else {
                        ""
                    }
                }
                port = if (p != 0) {
                    p
                } else if (type == SlowDnsType.DOT) {
                    SlowDnsEngine.DEFAULT_DOT_PORT
                } else {
                    SlowDnsEngine.DEFAULT_RESOLVER_PORT
                }
                if (host.isBlank()) {
                    TunnelLogBus.emit(
                        LogLine(
                            "Connection failed: SlowDNS DoT: resolver " +
                                "kosong — isi host:853 atau ganti " +
                                "jenis ke Otomatis/UDP",
                            LogKind.PINK
                        )
                    )
                    return null
                }
                if (resolverRaw.isBlank() &&
                    type == SlowDnsType.UDP
                ) {
                    TunnelLogBus.emit(
                        LogLine(
                            "SlowDNS: resolver UDP kosong di konfig — " +
                                "memakai default " +
                                "${SlowDnsEngine.DEFAULT_RESOLVER_HOST}:" +
                                SlowDnsEngine.DEFAULT_RESOLVER_PORT,
                            LogKind.PINK
                        )
                    )
                }
            }
        }
        if (port !in 1..65535) {
            TunnelLogBus.emit(
                LogLine(
                    "Connection failed: SlowDNS: port resolver " +
                        "tidak valid ($port) — harus 1-65535",
                    LogKind.PINK
                )
            )
            return null
        }
        if (parseIpv4(host) != null) {
            val effective = if (type == SlowDnsType.UDP) {
                config.copy(
                    dnsttUdpDnsHost = host,
                    dnsttUdpDnsPort = port,
                    slowDnsResolver = "$host:$port"
                )
            } else {
                config
            }
            return effective to listOf(host)
        }
        if (host.contains(":")) {
            TunnelLogBus.emit(
                LogLine(
                    "SlowDNS: resolver IPv6 literal — proses " +
                        "dnstt di luar TUN (app dikecualikan), " +
                        "tidak ter-blackhole IPv6 tunnel; " +
                        "tidak perlu pengecualian route",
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
                        "($ipv6) — proses dnstt di luar TUN (app " +
                        "dikecualikan), tidak ter-blackhole IPv6 " +
                        "tunnel; tidak perlu pengecualian route",
                    LogKind.NORMAL
                )
            )
            return config to emptyList()
        }
        TunnelLogBus.emit(
            LogLine(
                "SlowDNS: resolver $host -> ${ipv4.joinToString(", ")} " +
                    "(diresolusi sebelum TUN naik; IP dikecualikan " +
                    "dari route TUN)",
                LogKind.NORMAL
            )
        )
        // UDP: engine diumpan IP efektif (perilaku lama, tidak
        // perlu DNS sesudah TUN naik). DoH/DoT: hostname/URL
        // asli dipertahankan untuk verifikasi TLS dnstt;
        // IP hasil resolusi dikecualikan dari route.
        val effective = if (type == SlowDnsType.UDP) {
            config.copy(
                dnsttUdpDnsHost = ipv4.first(),
                dnsttUdpDnsPort = port,
                slowDnsResolver = "${ipv4.first()}:$port"
            )
        } else {
            config
        }
        return effective to ipv4
    }

    /** Pisah resolver host[:port]; IPv6 boleh [::1]:53 / ::1. */
    private fun splitResolverHostPort(raw: String): Pair<String, Int> {
        val text = raw.trim()
        if (text.startsWith("[")) {
            val close = text.indexOf(']')
            if (close > 0) {
                val host = text.substring(1, close)
                val port = text.substring(close + 1)
                    .removePrefix(":").toIntOrNull() ?: 0
                return host to port
            }
        }
        val colon = text.lastIndexOf(':')
        if (colon > 0 && text.count { it == ':' } == 1) {
            val port = text.substring(colon + 1).toIntOrNull()
            if (port != null) return text.substring(0, colon) to port
        }
        return text.removePrefix("[").removeSuffix("]") to 0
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

    /**
     * Teks dasar notifikasi sesi ini ("Terhubung • mode •
     * host"), dipakai update sesudah tes koneksi supaya
     * hasilnya menempel di teks yang sama.
     */
    @Volatile
    private var notificationBaseText: String = ""

    // Dedupe update notifikasi (0.2.0): teks sama tidak
    // diposting ulang, ikon mode senyap tidak berkedip.
    @Volatile
    private var lastPostedNotificationText: String? = null

    // Warna status panel notifikasi: HIJAU =
    // CONNECTED + internet terbukti, KUNING =
    // menghubungkan / tunnel naik tapi internet belum
    // terbukti / sambung ulang, MERAH = putus tak
    // terduga dan kill switch menahan internet.
    // Ikon telapak kaki v0.2.53 dihapus v0.2.57 atas
    // perintah conk karena tidak muncul di status bar
    // HP-nya; ikon kecil kembali gembok bawaan.
    enum class NotifStatus { GREEN, YELLOW, RED }

    @Volatile
    private var lastPostedNotifStatus: NotifStatus? = null

    // 0.2.34: host server TIDAK ditampilkan di notifikasi
    // (terlihat di layar kunci / screenshot). Mode saja.
    private fun connectedNotificationText(config: LuwakConfig): String =
        "Terhubung • ${config.mode.label}"

    private fun buildNotification(
        text: String,
        status: NotifStatus = NotifStatus.YELLOW
    ): Notification {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            // Kepentingan normal tanpa suara/getar/
            // lencana dan tanpa bunyi ulang
            // (setOnlyAlertOnce).
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Luwaklieuk Tunnel",
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                setSound(null, null)
                enableVibration(false)
                setShowBadge(false)
            }
            (getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager).createNotificationChannel(channel)
        }
        // Ketuk notifikasi membuka app (bukan notifikasi mati).
        val contentIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val builder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Notification.Builder(this, CHANNEL_ID)
        } else {
            @Suppress("DEPRECATION")
            Notification.Builder(this)
        }
        // Aksi DISCONNECT langsung dari notifikasi (0.2.34):
        // jalur ACTION_STOP yang sama dengan tombol di app.
        val stopIntent = PendingIntent.getService(
            this,
            1,
            Intent(this, LuwakVpnService::class.java).apply {
                action = ACTION_STOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or
                PendingIntent.FLAG_IMMUTABLE
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            builder.setColorized(true)
        }
        // v0.2.55 notifikasi ringkas (mock conk): satu
        // baris status saja. Judul dobel dan gaya
        // teks-besar yang mengembang dihapus supaya
        // hemat tempat di panel notifikasi.
        return builder
            .setContentTitle(tr(text))
            .setSmallIcon(
                android.R.drawable.ic_lock_lock
            )
            .setColor(
                when (status) {
                    NotifStatus.GREEN -> 0xFF00C853.toInt()
                    NotifStatus.YELLOW -> 0xFFFFB300.toInt()
                    NotifStatus.RED -> 0xFFFF1744.toInt()
                }
            )
            .setContentIntent(contentIntent)
            .setPriority(Notification.PRIORITY_DEFAULT)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .addAction(
                android.R.drawable.ic_menu_close_clear_cancel,
                "DISCONNECT",
                stopIntent
            )
            .build()
    }

    private fun startForegroundWithNotification(config: LuwakConfig) {
        val text = "Menghubungkan…"
        notificationBaseText = text
        lastPostedNotificationText = text
        lastPostedNotifStatus = NotifStatus.YELLOW
        val notification = buildNotification(text, NotifStatus.YELLOW)
        if (Build.VERSION.SDK_INT >= 29) {
            startForeground(NOTIF_ID, notification, android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(NOTIF_ID, notification)
        }
    }

    /**
     * Perbarui teks notifikasi foreground yang sedang tampil
     * (0.1.30: dulu teks selamanya "Menghubungkan ..." walau
     * app sudah Connected — temuan tes 0.1.29). Hanya
     * dipanggil selama service foreground hidup; saat
     * terputus notifikasi dicabut (cancelTunnelNotification),
     * bukan ditinggal sebagai notifikasi biasa yang harus
     * dibersihkan user manual.
     */
    private fun updateNotification(
        text: String,
        status: NotifStatus = NotifStatus.YELLOW
    ) {
        notificationBaseText = text
        // Dedupe: teks + status ikon sama dengan yang
        // sudah tampil tidak diposting ulang — posting
        // ulang yang membuat ikon mode senyap berkedip.
        if (text == lastPostedNotificationText &&
            status == lastPostedNotifStatus
        ) {
            return
        }
        lastPostedNotificationText = text
        lastPostedNotifStatus = status
        try {
            val manager = getSystemService(Context.NOTIFICATION_SERVICE)
                as NotificationManager
            manager.notify(NOTIF_ID, buildNotification(text, status))
        } catch (_: Exception) {
            // Notifikasi gagal diperbarui tidak boleh
            // menjatuhkan tunnel.
        }
    }

    private fun cancelTunnelNotification() {
        lastPostedNotificationText = null
        lastPostedNotifStatus = null
        try {
            val manager = getSystemService(Context.NOTIFICATION_SERVICE)
                as NotificationManager
            manager.cancel(NOTIF_ID)
        } catch (_: Exception) {
        }
    }

    /**
     * Tes koneksi internal sesudah Connected (0.1.30):
     * DNS + HTTP nyata lewat SOCKS lokal (OpenVPN: langsung
     * lewat TUN-nya), hasil di-log apa adanya. Gagal tes
     * TIDAK memutus tunnel (server tujuan tes bisa saja
     * diblokir), tapi status tidak diklaim "internet jalan":
     * log + notifikasi menyatakan internet belum terbukti.
     * Generasi basi (user sudah disconnect / connect baru)
     * tidak menyentuh log/notifikasi sesi lain.
     */
    private fun runConnectivityTestAsync(
        generation: Int,
        config: LuwakConfig,
        fwd: TunForwarder?
    ) {
        // Reset jeda log ping 0.1.65 sinkron di sini:
        // pemanggil memulai supervisor (speedLogLoop)
        // sesudah fungsi ini, jadi tidak ada balapan reset
        // melawan timestamp selesai dari thread tes.
        terhubungAtMs = 0L
        connectivitySettledAtMs = 0L
        Thread {
            val viaSocks = config.mode != TunnelMode.OPEN_VPN
            TunnelLogBus.emit(
                LogLine(
                    if (viaSocks) {
                        "Tes koneksi internal: DNS + HTTP lewat SOCKS " +
                            "127.0.0.1:$sessionSocksPort ..."
                    } else {
                        "Tes koneksi internal OpenVPN: aplikasi " +
                            "sendiri dikecualikan dari TUN, jadi " +
                            "probe DNS/HTTP ini lewat jalur fisik " +
                            "dan BUKAN bukti tunnel; bukti tunnel " +
                            "dari counter TUN masuk ..."
                    },
                    LogKind.NORMAL
                )
            )
            val dnsServer = config.dnsServer.ifBlank { "1.1.1.1" }
            val result = ConnectivityTest.run(
                socksPort = if (viaSocks) sessionSocksPort else null,
                dnsServer = dnsServer,
                socksUser = sessionSocksUser,
                socksPass = sessionSocksPass
            )
            if (!isCurrent(generation)) return@Thread
            TunnelLogBus.emit(
                LogLine(
                    "Tes koneksi: ${result.dnsDetail}",
                    if (result.dnsOk) LogKind.CYAN else LogKind.PINK
                )
            )
            TunnelLogBus.emit(
                LogLine(
                    "Tes koneksi: ${result.httpDetail}",
                    if (result.httpOk) LogKind.CYAN else LogKind.PINK
                )
            )
            // Diagnostik trafik jujur: byte TUN (hev) + counter
            // SOCKS SSH bila ada.
            val tunStats = try { fwd?.stats() } catch (_: Exception) { null }
            if (tunStats != null && tunStats.size >= 4) {
                TunnelLogBus.emit(
                    LogLine(
                        "Trafik TUN: ↑${tunStats[1]}B ↓${tunStats[3]}B " +
                            "(${tunStats[0]} paket naik, ${tunStats[2]} paket turun)",
                        LogKind.NORMAL
                    )
                )
            }
            val socksCounters = (
                TunnelEngineManager.engineFor(config.mode) as? SshTunnelEngine
                )?.socksCountersText()
            if (socksCounters != null) {
                TunnelLogBus.emit(LogLine(socksCounters, LogKind.NORMAL))
            }
            if (!isCurrent(generation)) return@Thread
            // OpenVPN: probe fisik tidak membuktikan tunnel.
            // Bukti hanya counter TUN masuk (rx) engine > 0.
            val openVpnTunRx = if (viaSocks) {
                null
            } else {
                try {
                    Thread.sleep(3_000)
                } catch (_: InterruptedException) {
                }
                (TunnelEngineManager.engineFor(config.mode)
                    as? com.luwaklieuk.tunnel.core.openvpn
                        .OpenVpnEngine)?.stats()?.getOrNull(3)
            }
            if (openVpnTunRx != null) {
                TunnelLogBus.emit(
                    LogLine(
                        "OpenVPN counter TUN masuk: " +
                            "$openVpnTunRx B" +
                            if (openVpnTunRx > 0) {
                                " — paket server sampai ke TUN"
                            } else {
                                " — belum ada paket server " +
                                    "sampai ke TUN"
                            },
                        if (openVpnTunRx > 0) {
                            LogKind.CYAN
                        } else {
                            LogKind.PINK
                        }
                    )
                )
            }
            val internetProven =
                if (viaSocks) result.allOk else (openVpnTunRx ?: 0) > 0
            TunnelLogBus.setInternetProof(
                if (internetProven) {
                    InternetProof.VERIFIED
                } else {
                    InternetProof.UNPROVEN
                }
            )
            if (internetProven) {
                // 0.1.65: baris sukses dipersingkat jadi
                // TERHUBUNG saja (detail DNS/HTTP sudah di
                // baris tes di atas); timestamp dicatat
                // sebelum emit supaya speedLogLoop memberi
                // jeda 3 detik sebelum laporan ping pertama.
                terhubungAtMs = System.currentTimeMillis()
                connectivitySettledAtMs = terhubungAtMs
                if (soundConnectedPlayedGen != generation) {
                    soundConnectedPlayedGen = generation
                    soundSessionConnected = true
                    NotificationSound.playConnected(this@LuwakVpnService)
                }
                TunnelLogBus.emit(
                    LogLine(
                        // Tambahan conk: log cukup TERHUBUNG.
                        "TERHUBUNG",
                        LogKind.CYAN
                    )
                )
                updateNotification(
                    connectedNotificationText(config),
                    NotifStatus.GREEN
                )
            } else {
                connectivitySettledAtMs =
                    System.currentTimeMillis()
                TunnelLogBus.emit(
                    LogLine(
                        "Tunnel naik tapi internet BELUM terbukti jalan " +
                            "(tes di atas gagal) — coba buka situs; " +
                            "bila tetap gagal, kirim log ini",
                        LogKind.PINK
                    )
                )
                updateNotification(
                    "Terhubung • internet belum terbukti",
                    NotifStatus.YELLOW
                )
            }
        }.apply {
            isDaemon = true
            name = "luwak-connectivity-test"
        }.start()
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
    fun stopTunnel(endReason: String = "diputus user") {
        // Stop user/sistem selalu menang atas Auto Ping:
        // supervisor (termasuk yang sedang jeda coba ulang
        // Agresif saat status DISCONNECTED) berhenti dan
        // tidak menyambung ulang melawan user.
        autoPingUserStop.set(true)
        autoPingToken.incrementAndGet()
        autoPingKeepService.set(false)
        dropToken.incrementAndGet()
        finalizeHistory("Sesi berakhir: $endReason")
        var generationAfter = -1
        val snapshot = synchronized(stateLock) {
            val state = TunnelLogBus.connectionState.value
            val wasActive = running ||
                state == ConnectionState.CONNECTING ||
                state == ConnectionState.CONNECTED ||
                state == ConnectionState.DISCONNECTING
            if (!wasActive) {
                // Mis. stop saat supervisor Agresif jeda coba
                // ulang / kill switch memblokir (DISCONNECTED
                // tapi service foreground ditahan): lepas
                // blokir + notifikasi jangan tertinggal.
                closeKillSwitchFd()
                cancelTunnelNotification()
                setState(ConnectionState.DISCONNECTED)
                return
            }
            running = false
            generationAfter = connectGeneration.incrementAndGet()
            setState(ConnectionState.DISCONNECTING)
            val mode = currentMode
            val fwd = forwarder
            val fd = tunFd
            forwarder = null
            tunFd = null
            Triple(mode, fwd, fd)
        }
        stopStatsPolling()
        clearQuicReject()
        updateNotification("Memutuskan…")
        // Teardown asinkron tanpa ANR: stopTunnel dipanggil
        // dari main thread (ACTION_STOP/onDestroy/onRevoke)
        // dan stop engine native (OpenVPN menunggu core
        // berhenti di thread destroy-nya) tidak boleh
        // memblokirnya.
        //
        // Urutan 0.1.28 (tes perangkat 0.1.23: konfirmasi
        // berhenti tidak datang 10 detik): forwarder + TUN
        // ditutup DULU — trafik berhenti saat itu juga — lalu
        // engine dihentikan di thread anak dengan batas tunggu
        // 2,5 detik. Sesudah itu DISCONNECTED dikonfirmasi
        // apa pun hasil bersih-bersih engine; bila engine
        // masih membersihkan di latar, log mengatakannya jujur
        // (generasi sudah naik, engine lama tidak bisa
        // menandai CONNECTED lagi). Dulu engine.stop() yang
        // lambat/macet menahan konfirmasi tanpa batas.
        // Engine singleton hanya dihentikan bila generasi
        // belum diambil alih connect baru.
        // Gerbang sibuk ditandai sinkron sebelum thread
        // jalan (0.2.35): CONNECT sesudah batal/DISCONNECT
        // menunggu teardown ini selesai dulu.
        TunnelEngineManager.beginTeardown()
        Thread {
          try {
            try { snapshot.second?.stop() } catch (_: Exception) { }
            try { snapshot.third?.close() } catch (_: Exception) { }
            closeKillSwitchFd()
            var engineStillStopping = false
            if (connectGeneration.get() == generationAfter) {
                val engineStop = Thread {
                    try {
                        TunnelEngineManager.stop(snapshot.first)
                    } catch (_: Exception) {
                    }
                }.apply {
                    isDaemon = true
                    name = "luwak-engine-stop"
                }
                engineStop.start()
                try {
                    engineStop.join(2_500)
                } catch (_: InterruptedException) {
                }
                engineStillStopping = engineStop.isAlive
            }
            synchronized(stateLock) {
                if (connectGeneration.get() == generationAfter &&
                    TunnelLogBus.connectionState.value ==
                    ConnectionState.DISCONNECTING
                ) {
                    setState(
                        ConnectionState.DISCONNECTED
                    )
                    TunnelLogBus.setCurrentMode(null)
                }
            }
            if (connectGeneration.get() == generationAfter) {
                if (soundSessionConnected) {
                    soundSessionConnected = false
                    NotificationSound.playDisconnected(
                        this@LuwakVpnService
                    )
                }
                cancelTunnelNotification()
                TunnelLogBus.emit(
                    LogLine(
                        "Sesi berakhir: $endReason.",
                        LogKind.PINK
                    )
                )
                val totals = lastStatsTotals
                if (totals != null) {
                    TunnelLogBus.emit(
                        LogLine(
                            "Total trafik sesi: ↑${totals[0]}B ↓${totals[1]}B",
                            LogKind.NORMAL
                        )
                    )
                }
            }
            if (connectGeneration.get() == generationAfter) {
                if (engineStillStopping) {
                    TunnelLogBus.emit(
                        LogLine(
                            "Tunnel sudah berhenti (TUN ditutup); " +
                                "engine masih membersihkan di latar",
                            LogKind.PINK
                        )
                    )
                }
                TunnelLogBus.emit(
                    LogLine(
                        "Status: diam • menunggu CONNECT",
                        LogKind.PINK
                    )
                )
            }
          } finally {
            TunnelEngineManager.endTeardown()
          }
        }.apply {
            isDaemon = true
            name = "luwak-stop"
        }.start()
    }

    /**
     * Supervisor Auto Ping 0.1.31 — pengganti ping otomatis
     * 0.1.30 (satu sistem, tidak dobel). Satu thread per
     * sesi Connected; pengaturan dibaca ulang tiap siklus
     * dari AppSettingsStore, jadi perubahan mode/metode/
     * interval di layar Pengaturan saat terhubung langsung
     * berlaku tanpa reconnect.
     *
     * - Nonaktif: thread tidur, tidak ping (tetap hidup
     *   supaya mode dinyalakan saat terhubung langsung
     *   jalan).
     * - Keep-alive: ping metode terpilih lewat tunnel tiap
     *   interval, hasil ke log, koneksi tidak disentuh.
     * - Reset: gagal [failThreshold] berturut-turut ->
     *   sambung ulang tunnel otomatis (config + per-app
     *   VPN yang sama persis dengan CONNECT manual).
     * - Agresif: seperti Reset; bila sambung ulangnya
     *   sendiri gagal, coba lagi tiap jeda coba ulang.
     * Anti loop: sambung ulang dibatasi
     * [AUTO_PING_MAX_RECONNECT_ATTEMPTS] kali berturut-turut
     * tanpa satu ping sukses di antaranya. Batas tercapai
     * = log jujur + lanjut ping Keep-alive sampai ada ping
     * sukses (penghitung reset) — tidak reconnect diam-diam
     * selamanya, tidak pula mematikan tunnel user.
     * Stop user/sistem selalu menang (autoPingUserStop +
     * token), termasuk di tengah jeda coba ulang.
     */
    private fun startAutoPing(
        generation: Int,
        startId: Int,
        config: LuwakConfig,
        split: SplitSelection
    ) {
        val token = autoPingToken.incrementAndGet()
        Thread {
            autoPingLoop(token, generation, startId, config, split)
        }.apply {
            isDaemon = true
            name = "luwak-auto-ping"
        }.start()
        Thread {
            speedLogLoop(token, generation, config)
        }.apply {
            isDaemon = true
            name = "luwak-speed-log"
        }.start()
    }

    /** Supervisor ini masih pemilik sesi? */
    private fun autoPingAlive(token: Int): Boolean =
        autoPingToken.get() == token && !autoPingUserStop.get()

    /**
     * Tidur [seconds] detik per 500ms; false bila supervisor
     * sudah tidak pemilik sesi / user menghentikan.
     */
    private fun autoPingSleep(token: Int, seconds: Int): Boolean {
        var sleptMs = 0L
        val targetMs = seconds * 1000L
        while (sleptMs < targetMs) {
            if (!autoPingAlive(token)) return false
            try {
                Thread.sleep(500)
            } catch (_: InterruptedException) {
                return false
            }
            sleptMs += 500
        }
        return autoPingAlive(token)
    }

    /**
     * Log kecepatan 0.1.43, diperluas 0.1.44: selama
     * Connected, tiap interval Auto Ping pilihan user
     * (0.1.81; dulu tetap ~3 detik) ping metode Auto Ping
     * AKTIF (STUN/DNS/TCP/HTTP, target sesuai pengaturan —
     * bukan Google saja) lewat tunnel + kecepatan trafik
     * NYATA dari statistik TUN (byte/detik -> Mbps).
     * Hijau = ping OK <=800ms, merah = gagal/lambat.
     * Toggle "Tampilkan laporan di log" OFF menyembunyikan
     * baris laporan ini (dan baris hasil Auto Ping) —
     * monitor tetap jalan.
     * Laporan pertama ditahan sampai tes konektivitas
     * selesai + jeda 2 detik sesudah baris TERHUBUNG
     * (tambahan conk 0.2.52); sesudahnya mengikuti
     * interval Auto Ping user (minimal 3 detik, sedikit
     * lebih lambat dari awal). Ping monitor sendiri
     * tetap jalan dan kartu status tetap diperbarui.
     * Batas tunggu 30 detik: bila tes tidak pernah selesai
     * (thread mati), laporan tetap keluar sesudahnya.
     */
    private fun speedLogLoop(
        token: Int,
        generation: Int,
        config: LuwakConfig
    ) {
        if (!autoPingSleep(token, 1)) return
        val loopStartedAtMs = System.currentTimeMillis()
        // IP+provider tunnel dicek sesudah connect;
        // cek ulang bila jaringan berganti / refresh
        // manual, plus retry terbatas 3/8/20/45 dtk
        // saat gagal (0.1.108).
        var ipChecked = false
        // Retry terbatas IP tunnel (0.1.108): gagal sesudah
        // ganti jaringan fisik tidak menetap sampai refresh
        // manual; jeda 3/8/20/45 dtk lalu berhenti jujur.
        var ipRetryAttempt = 0
        var ipRetryAtMs = 0L
        // 0.1.76 (audit 5): IP tunnel ditulis ke log
        // sesudah connect; nilai sama tidak diulang.
        var lastLoggedTunnelIp: String? = null
        var lastNetworkKey: String? = null
        // Permintaan refresh manual terakhir yang sudah
        // dilayani loop ini (0.1.68); nilai awal = nilai
        // saat loop mulai supaya permintaan sesi lama
        // tidak terpicu ulang.
        var lastIpRefreshRequest =
            TunnelLogBus.tunnelIpRefreshRequest.value
        while (autoPingAlive(token) && isCurrent(generation)) {
            val connectedNow =
                TunnelLogBus.connectionState.value ==
                    ConnectionState.CONNECTED
            if (connectedNow) {
                // Kartu Home: IP + provider lewat tunnel
                // dicek sekali per pemicu (connect / ganti
                // jaringan / refresh manual, 0.1.72).
                // "" = gagal (UI jujur), bukan IP karangan.
                // Jalur sama seperti Tools Cek IP: SOCKS
                // lokal, OpenVPN langsung lewat TUN.
                val networkKey = activeNetworkKey()
                val refreshRequest =
                    TunnelLogBus.tunnelIpRefreshRequest.value
                if ((lastNetworkKey != null &&
                        networkKey != lastNetworkKey) ||
                    refreshRequest != lastIpRefreshRequest
                ) {
                    // Jaringan berubah / tombol refresh
                    // manual: data lama dibuang, cek ulang
                    // sekarang juga (0.1.68).
                    TunnelLogBus.setTunnelIp(null)
                    TunnelLogBus.setTunnelProvider(null)
                    TunnelLogBus.setTunnelIpError(null)
                    ipChecked = false
                    ipRetryAttempt = 0
                    ipRetryAtMs = 0L
                }
                lastNetworkKey = networkKey
                lastIpRefreshRequest = refreshRequest
                if (!ipChecked &&
                    System.currentTimeMillis() >= ipRetryAtMs
                ) {
                    ipChecked = true
                    when (val result =
                        fetchTunnelIpInfo(config)) {
                        is PublicIpInfo.Result.Ok -> {
                            if (result.info.ip.isNotBlank() &&
                                result.info.ip !=
                                lastLoggedTunnelIp
                            ) {
                                lastLoggedTunnelIp =
                                    result.info.ip
                                TunnelLogBus.emit(
                                    LogLine(
                                        "IP tunnel: " +
                                            result.info.ip +
                                            (result.info.provider
                                                .takeIf {
                                                    it.isNotBlank()
                                                }
                                                ?.let { " · $it" }
                                                ?: ""),
                                        LogKind.CYAN
                                    )
                                )
                            }
                            TunnelLogBus.setTunnelIp(
                                result.info.ip
                            )
                            TunnelLogBus.setTunnelProvider(
                                result.info.provider
                            )
                            TunnelLogBus.setTunnelIpError(null)
                            ipRetryAttempt = 0
                            ipRetryAtMs = 0L
                        }
                        is PublicIpInfo.Result.Failed -> {
                            // Gagal: retry terbatas
                            // 3/8/20/45 dtk (0.1.108),
                            // sesudah itu gagal jujur
                            // sampai Refresh manual /
                            // ganti jaringan.
                            val delays = listOf(
                                3_000L, 8_000L,
                                20_000L, 45_000L
                            )
                            val delayMs =
                                delays.getOrNull(ipRetryAttempt)
                            TunnelLogBus.setTunnelIp("")
                            TunnelLogBus.setTunnelProvider("")
                            if (delayMs != null) {
                                ipRetryAttempt++
                                ipRetryAtMs =
                                    System.currentTimeMillis() +
                                        delayMs
                                ipChecked = false
                                TunnelLogBus.setTunnelIpError(
                                    "jaringan belum stabil — " +
                                        "mencoba lagi…"
                                )
                            } else {
                                TunnelLogBus.setTunnelIpError(
                                    "semua layanan " +
                                        "tidak terjangkau"
                                )
                            }
                        }
                    }
                }
                val settings =
                    AppSettingsStore.readAutoPingSettings(this)
                // 0.1.105: saklar utama OFF menghentikan
                // ping laporan ini juga (bukan cuma
                // supervisor Auto Ping); cek IP di atas
                // tetap jalan.
                if (!AppSettingsStore
                        .readAutoPingMasterEnabled(this)
                ) {
                    // Lewati ping siklus ini; tidur di
                    // bawah tetap mengikuti interval.
                } else {
                val outcome = AutoPingEngine.ping(
                    settings = settings,
                    socksPort = if (config.mode != TunnelMode.OPEN_VPN) {
                        sessionSocksPort
                    } else {
                        null
                    },
                    socksUser = sessionSocksUser,
                    socksPass = sessionSocksPass,
                    dnsServer = config.dnsServer,
                    udpSupported = config.mode in setOf(
                        TunnelMode.V2RAY,
                        TunnelMode.SHADOWSOCKS,
                        TunnelMode.WIREGUARD,
                        TunnelMode.HYSTERIA2,
                        TunnelMode.OPEN_VPN
                    ),
                    modeLabel = config.mode.label
                )
                if (!autoPingAlive(token) || !isCurrent(generation)) return
                // Ping terakhir untuk kartu status Home,
                // terlepas dari toggle laporan log.
                TunnelLogBus.setLastPingMs(
                    if (outcome.ok) outcome.latencyMs else -1L
                )
                if (settings.showReportInLog) {
                    // Jeda di thread daemon ini saja
                    // (bukan thread utama): tunggu tes
                    // konektivitas selesai, lalu 2 detik
                    // sesudah TERHUBUNG, sebelum laporan
                    // ping pertama. Sesudah itu syarat ini
                    // selalu lewat tanpa menunggu. Tes gagal
                    // = settled tanpa TERHUBUNG, laporan
                    // langsung jalan; tes tidak pernah
                    // selesai = batas 30 detik dari loop ini.
                    while (true) {
                        val nowMs = System.currentTimeMillis()
                        val terhubung = terhubungAtMs
                        val readyAtMs = when {
                            terhubung > 0L -> terhubung + 2_000L
                            connectivitySettledAtMs > 0L -> nowMs
                            nowMs - loopStartedAtMs >= 30_000L ->
                                nowMs
                            else -> nowMs + 250L
                        }
                        if (nowMs >= readyAtMs) break
                        if (!autoPingAlive(token) ||
                            !isCurrent(generation)
                        ) {
                            return
                        }
                        try {
                            Thread.sleep(
                                minOf(readyAtMs - nowMs, 250L)
                            )
                        } catch (_: InterruptedException) {
                            return
                        }
                    }
                    val stats = TunnelLogBus.stats.value
                    val speed = if (stats == null) {
                        "↓— Mbps ↑— Mbps (statistik belum tersedia)"
                    } else {
                        "↓${mbps(stats.downloadBytesPerSec)} Mbps " +
                            "↑${mbps(stats.uploadBytesPerSec)} Mbps"
                    }
                    val ms = outcome.latencyMs
                    // 0.1.45: tanpa nama target — user sudah
                    // memilih metodenya sendiri.
                    val line = if (outcome.ok && ms != null) {
                        "Ping: ${ms} ms • $speed"
                    } else {
                        "Ping: gagal • $speed"
                    }
                    TunnelLogBus.emit(
                        LogLine(
                            line,
                            if (outcome.ok &&
                                (ms ?: Long.MAX_VALUE) <= 800L
                            ) {
                                LogKind.GREEN
                            } else {
                                LogKind.PINK
                            }
                        )
                    )
                }
                }
            }
            // Tidur mengikuti interval Auto Ping pilihan
            // user (0.1.81): dulu tetap 3 dtk, log Ping
            // keluar jauh lebih cepat dari setting waktu
            // user. Pengaturan dibaca ulang per 500ms
            // (pola autoPingLoop) jadi perubahan interval
            // saat terhubung langsung berlaku di tengah
            // tidur. Belum CONNECTED: polling tetap 3 dtk
            // supaya status berubah cepat tertangkap.
            // Refresh IP manual membangunkan lebih awal.
            var sleptMs = 0L
            while (true) {
                if (!autoPingAlive(token) ||
                    !isCurrent(generation)
                ) {
                    return
                }
                if (TunnelLogBus.tunnelIpRefreshRequest.value !=
                    lastIpRefreshRequest
                ) {
                    break
                }
                // Retry IP tunnel jatuh tempo: bangun
                // sekarang, jangan tunggu interval ping.
                if (connectedNow && !ipChecked && ipRetryAtMs > 0L &&
                    System.currentTimeMillis() >= ipRetryAtMs
                ) {
                    break
                }
                val targetMs = if (connectedNow) {
                    // Sesudah ping log awal 2 detik,
                    // berikutnya sedikit lebih lambat:
                    // interval user, minimal 3 detik.
                    maxOf(
                        3_000L,
                        AppSettingsStore
                            .readAutoPingSettings(this)
                            .intervalSec * 1000L
                    )
                } else {
                    3_000L
                }
                if (sleptMs >= targetMs) break
                try {
                    Thread.sleep(500)
                } catch (_: InterruptedException) {
                    return
                }
                sleptMs += 500L
            }
        }
    }

    /**
     * IP publik lewat tunnel (kartu status Home 0.1.49):
     * GET https://api.ipify.org lewat SOCKS lokal (OpenVPN:
     * langsung, TUN-nya yang membawa). Mengembalikan IP, atau
     * "" bila gagal — UI menampilkan gagal apa adanya.
     */
    private fun activeNetworkKey(): String? = try {
        val cm = getSystemService(ConnectivityManager::class.java)
        cm?.activeNetwork?.toString()
    } catch (e: Exception) {
        null
    }

    /**
     * IP + provider lewat tunnel (0.1.52, HTTPS 0.1.67,
     * jalur bersama 0.1.68): PublicIpInfo lewat SOCKS
     * lokal (OpenVPN: langsung, TUN-nya yang membawa).
     * IPv4+IPv6 diterima, beberapa layanan HTTPS dicoba
     * berurutan + dua putaran; gagal = alasan apa adanya
     * untuk UI, bukan IP karangan.
     */
    private fun fetchTunnelIpInfo(
        config: LuwakConfig
    ): PublicIpInfo.Result {
        val proxy = if (config.mode != TunnelMode.OPEN_VPN) {
            Proxy(
                Proxy.Type.SOCKS,
                InetSocketAddress("127.0.0.1", sessionSocksPort)
            )
        } else {
            null
        }
        // Diagnostik per endpoint (0.1.110) ke log,
        // tersanitasi tanpa IP.
        val diagnostics = mutableListOf<String>()
        val result = PublicIpInfo.fetch(
            proxy, onDiagnostic = { diagnostics.add(it) }
        )
        if (result is PublicIpInfo.Result.Failed &&
            diagnostics.isNotEmpty()
        ) {
            TunnelLogBus.emit(
                LogLine(
                    "Cek IP tunnel gagal: " +
                        diagnostics.joinToString("; "),
                    LogKind.PINK
                )
            )
        }
        return result
    }

    private fun mbps(bytesPerSec: Long): String =
        String.format(
            java.util.Locale.US, "%.2f",
            bytesPerSec * 8.0 / 1_000_000.0
        )

    /**
     * Mode Auto Ping efektif (0.1.47): toggle Keamanan &
     * Koneksi menimpa mode Nonaktif/Keep-alive —
     * sambung ulang otomatis ON = perilaku Agresif,
     * keep-alive ON = minimal Keep-alive. Mode Reset/
     * Agresif pilihan user di Auto Ping tidak diubah.
     */
    private fun effectiveAutoPingSettings(
        settings: AutoPingSettings
    ): AutoPingSettings {
        // 0.1.105 saklar utama Panel Log Mini dicek
        // PERTAMA: OFF = mode Nonaktif sungguhan, timpaan
        // toggle Keamanan di bawah tidak boleh
        // menghidupkan ping lagi diam-diam.
        if (!AppSettingsStore.readAutoPingMasterEnabled(this)) {
            return if (settings.mode == AutoPingMode.OFF) {
                settings
            } else {
                settings.copy(mode = AutoPingMode.OFF)
            }
        }
        val connection =
            AppSettingsStore.readConnectionSettings(this)
        val mode = when {
            connection.autoReconnect &&
                (settings.mode == AutoPingMode.OFF ||
                    settings.mode == AutoPingMode.KEEP_ALIVE) ->
                AutoPingMode.AGGRESSIVE
            // Saklar utama ON tapi mode Pengaturan
            // Nonaktif: mock 0.1.105 memakai Keep-alive.
            settings.mode == AutoPingMode.OFF ->
                AutoPingMode.KEEP_ALIVE
            else -> settings.mode
        }
        return if (mode == settings.mode) {
            settings
        } else {
            settings.copy(mode = mode)
        }
    }

    private fun autoPingLoop(
        token: Int,
        startGeneration: Int,
        startId: Int,
        config: LuwakConfig,
        split: SplitSelection
    ) {
        var generation = startGeneration
        var failStreak = 0
        var reconnectAttempts = 0
        var exhaustedLogged = false
        var announcedMode: AutoPingMode? = null
        while (autoPingAlive(token) && isCurrent(generation)) {
            // Masa berlaku lewat di tengah sesi (keamanan
            // A): putus jujur, supervisor tidak menyambung
            // ulang konfig kedaluwarsa.
            if (config.isExpired) {
                TunnelLogBus.emit(
                    LogLine(
                        "Konfig sudah lewat masa berlaku — " +
                            "tunnel diputus, hubungi pembuat " +
                            "konfig",
                        LogKind.PINK
                    )
                )
                stopTunnel("konfig kedaluwarsa")
                stopSelf(startId)
                return
            }
            val settings = effectiveAutoPingSettings(
                AppSettingsStore.readAutoPingSettings(this)
            )
            if (settings.mode == AutoPingMode.OFF) {
                announcedMode = null
                failStreak = 0
                if (!autoPingSleep(token, 1)) return
                continue
            }
            if (announcedMode != settings.mode) {
                announcedMode = settings.mode
                TunnelLogBus.emit(
                    LogLine(
                        "Auto Ping ${settings.summary()} — hasil " +
                            "ping tampil di log (atur di tab " +
                            "Pengaturan > Auto Ping)",
                        LogKind.NORMAL
                    )
                )
            }
            // Tidur interval per 500ms sambil membaca ulang
            // pengaturan: interval/mode yang diubah user di
            // tengah tidur langsung terasa.
            var sleptMs = 0L
            while (autoPingAlive(token) && isCurrent(generation)) {
                val current = effectiveAutoPingSettings(
                    AppSettingsStore.readAutoPingSettings(this)
                )
                if (current.mode == AutoPingMode.OFF) break
                if (sleptMs >= current.intervalSec * 1000L) break
                try {
                    Thread.sleep(500)
                } catch (_: InterruptedException) {
                    return
                }
                sleptMs += 500
            }
            if (!autoPingAlive(token) || !isCurrent(generation)) return
            val cycle = effectiveAutoPingSettings(
                AppSettingsStore.readAutoPingSettings(this)
            )
            if (cycle.mode == AutoPingMode.OFF) continue
            val viaSocks = config.mode != TunnelMode.OPEN_VPN
            val outcome = AutoPingEngine.ping(
                settings = cycle,
                socksPort = if (viaSocks) sessionSocksPort else null,
                socksUser = sessionSocksUser,
                socksPass = sessionSocksPass,
                dnsServer = config.dnsServer,
                udpSupported = config.mode in setOf(
                    TunnelMode.V2RAY,
                    TunnelMode.SHADOWSOCKS,
                    TunnelMode.WIREGUARD,
                    TunnelMode.HYSTERIA2,
                    TunnelMode.OPEN_VPN
                ),
                modeLabel = config.mode.label
            )
            if (!autoPingAlive(token) || !isCurrent(generation)) return
            if (outcome.ok) {
                failStreak = 0
                reconnectAttempts = 0
                exhaustedLogged = false
                if (cycle.showReportInLog) TunnelLogBus.emit(
                    LogLine(
                        "Auto Ping: ${outcome.detail}",
                        if ((outcome.latencyMs ?: 0L) <= 800L) {
                            LogKind.GREEN
                        } else {
                            LogKind.PINK
                        }
                    )
                )
                continue
            }
            failStreak++
            val streakNote = if (cycle.mode == AutoPingMode.KEEP_ALIVE) {
                ""
            } else {
                " (gagal beruntun $failStreak/${cycle.failThreshold})"
            }
            if (cycle.showReportInLog) TunnelLogBus.emit(
                LogLine(
                    "Auto Ping: ${outcome.detail}$streakNote",
                    LogKind.PINK
                )
            )
            if (cycle.mode == AutoPingMode.KEEP_ALIVE ||
                failStreak < cycle.failThreshold
            ) {
                continue
            }
            // Ambang Reset/Agresif tercapai.
            failStreak = 0
            if (reconnectAttempts >= AUTO_PING_MAX_RECONNECT_ATTEMPTS) {
                if (!exhaustedLogged) {
                    exhaustedLogged = true
                    TunnelLogBus.emit(
                        LogLine(
                            "Auto Ping ${cycle.mode.label}: batas " +
                                "$AUTO_PING_MAX_RECONNECT_ATTEMPTS kali " +
                                "sambung ulang tanpa ping sukses " +
                                "tercapai — berhenti menyambung ulang, " +
                                "tunnel dibiarkan apa adanya dan ping " +
                                "lanjut sebagai Keep-alive sampai ada " +
                                "ping sukses. Cek konfig/server, atau " +
                                "DISCONNECT lalu CONNECT manual.",
                            LogKind.PINK
                        )
                    )
                }
                continue
            }
            reconnectAttempts++
            TunnelLogBus.emit(
                LogLine(
                    "Auto Ping ${cycle.mode.label}: ambang " +
                        "${cycle.failThreshold} kali gagal tercapai — " +
                        "menyambung ulang tunnel (percobaan " +
                        "$reconnectAttempts/" +
                        "$AUTO_PING_MAX_RECONNECT_ATTEMPTS)",
                    LogKind.PINK
                )
            )
            val newGeneration = autoPingRestart(
                token = token,
                generation = generation,
                startId = startId,
                config = config,
                split = split,
                aggressive = cycle.mode == AutoPingMode.AGGRESSIVE,
                retryDelaySec = cycle.retryDelaySec,
                attempt = reconnectAttempts
            ) ?: return
            generation = newGeneration
            if (isCurrent(generation) &&
                TunnelLogBus.connectionState.value ==
                ConnectionState.CONNECTED
            ) {
                continue
            }
            // Sambung ulang gagal connect.
            if (cycle.mode != AutoPingMode.AGGRESSIVE) {
                // Reset: satu percobaan; failConnect sudah
                // DISCONNECTED + log alasannya.
                return
            }
            // Agresif: coba lagi berkala sesudah jeda, tetap
            // dibatasi total percobaan yang sama.
            var reconnected = false
            while (autoPingAlive(token) &&
                reconnectAttempts < AUTO_PING_MAX_RECONNECT_ATTEMPTS
            ) {
                TunnelLogBus.emit(
                    LogLine(
                        "Auto Ping Agresif: coba ulang lagi dalam " +
                            "${cycle.retryDelaySec} detik (percobaan " +
                            "${reconnectAttempts + 1}/" +
                            "$AUTO_PING_MAX_RECONNECT_ATTEMPTS)",
                        LogKind.PINK
                    )
                )
                if (!autoPingSleep(token, cycle.retryDelaySec)) return
                reconnectAttempts++
                generation = autoPingConnectAttempt(
                    token = token,
                    startId = startId,
                    config = config,
                    split = split,
                    aggressive = true
                ) ?: return
                if (isCurrent(generation) &&
                    TunnelLogBus.connectionState.value ==
                    ConnectionState.CONNECTED
                ) {
                    reconnected = true
                    break
                }
            }
            if (!reconnected) {
                if (!autoPingAlive(token)) return
                TunnelLogBus.emit(
                    LogLine(
                        "Auto Ping Agresif: batas " +
                            "$AUTO_PING_MAX_RECONNECT_ATTEMPTS kali " +
                            "percobaan tercapai dan tunnel tetap " +
                            "gagal tersambung — berhenti mencoba. " +
                            "Cek konfig/server, lalu CONNECT manual.",
                        LogKind.PINK
                    )
                )
                maybeAutoRenewIp(config)
                // Percobaan habis (koreksi mock v0.2.51):
                // blokir kill switch + notifikasi dilepas
                // sendiri, sama seperti jalur putus tak
                // terduga.
                releaseKillSwitchAndStop(
                    startId,
                    "Kill switch dilepas: sambung ulang " +
                        "gagal, internet kembali lewat " +
                        "jaringan biasa"
                )
                return
            }
        }
    }

    /**
     * Sambung ulang dari supervisor: bongkar sesi sekarang
     * (forwarder/TUN dulu, engine dengan batas tunggu),
     * jeda singkat, lalu connect lagi sinkron di thread
     * supervisor. Return generasi baru, atau null bila user
     * menghentikan / sesi diambil alih / engine lama tidak
     * mau berhenti (sudah di-log jujur + status dibersihkan).
     */
    private fun autoPingRestart(
        token: Int,
        generation: Int,
        startId: Int,
        config: LuwakConfig,
        split: SplitSelection,
        aggressive: Boolean,
        retryDelaySec: Int,
        attempt: Int
    ): Int? {
        var generationAfter = -1
        val snapshot = synchronized(stateLock) {
            if (!running || connectGeneration.get() != generation ||
                !autoPingAlive(token)
            ) {
                return null
            }
            running = false
            generationAfter = connectGeneration.incrementAndGet()
            setState(
                ConnectionState.DISCONNECTING
            )
            val fwd = forwarder
            val fd = tunFd
            forwarder = null
            tunFd = null
            fwd to fd
        }
        finalizeHistory("Sambung ulang otomatis (Auto Ping)")
        stopStatsPolling()
        updateNotification(
            "Menyambung ulang " +
                "$attempt/$AUTO_PING_MAX_RECONNECT_ATTEMPTS"
        )
        try { snapshot.first?.stop() } catch (_: Exception) { }
        try { snapshot.second?.close() } catch (_: Exception) { }
        // Kill switch menutup celah bocor selama sambung
        // ulang (TUN asli menggantikannya saat establish).
        if (AppSettingsStore.readConnectionSettings(this)
                .killSwitch && !establishKillSwitch()
        ) {
            TunnelLogBus.emit(
                LogLine(
                    "Auto Ping: sambung ulang dibatalkan — " +
                        "kill switch gagal dinaikkan",
                    LogKind.PINK
                )
            )
            synchronized(stateLock) {
                if (connectGeneration.get() == generationAfter) {
                    setState(ConnectionState.DISCONNECTED)
                }
            }
            return null
        }
        // Engine singleton per mode: connect baru tidak boleh
        // jalan selagi engine lama masih membersihkan diri.
        val engineStop = Thread {
            try {
                TunnelEngineManager.stop(config.mode)
            } catch (_: Exception) {
            }
        }.apply {
            isDaemon = true
            name = "luwak-auto-ping-engine-stop"
        }
        engineStop.start()
        try {
            engineStop.join(5_000)
        } catch (_: InterruptedException) {
            return null
        }
        if (engineStop.isAlive) {
            TunnelLogBus.emit(
                LogLine(
                    "Auto Ping: engine lama belum berhenti dalam " +
                        "5 detik — sambung ulang dibatalkan supaya " +
                        "tidak ada dua engine berebut. Tunnel " +
                        "dimatikan; CONNECT manual untuk mencoba lagi.",
                    LogKind.PINK
                )
            )
            synchronized(stateLock) {
                if (connectGeneration.get() == generationAfter) {
                    setState(
                        ConnectionState.DISCONNECTED
                    )
                    TunnelLogBus.setCurrentMode(null)
                }
            }
            if (autoPingAlive(token)) {
                cancelTunnelNotification()
                stopSelf(startId)
            }
            return null
        }
        // Jeda sebelum connect lagi: Agresif memakai jeda
        // coba ulang pengaturan; Reset jeda aman 1 detik.
        val delaySec = if (aggressive) retryDelaySec else 1
        if (!autoPingSleep(token, delaySec)) return null
        if (connectGeneration.get() != generationAfter) {
            // User stop/CONNECT manual mengambil alih di
            // tengah jeda — jangan melawan.
            return null
        }
        return autoPingConnectAttempt(
            token = token,
            startId = startId,
            config = config,
            split = split,
            aggressive = aggressive
        )
    }

    /**
     * Satu percobaan connect sinkron milik supervisor.
     * Status CONNECTING -> connectInBackground (jalur yang
     * sama persis dengan CONNECT manual, termasuk tes
     * koneksi internal sesudah Connected). Return generasi
     * percobaan ini, atau null bila user mengambil alih
     * sebelum percobaan dimulai.
     */
    private fun autoPingConnectAttempt(
        token: Int,
        startId: Int,
        config: LuwakConfig,
        split: SplitSelection,
        aggressive: Boolean
    ): Int? {
        // Expiry lewat di tengah jeda restart: berhenti
        // final di sini, jangan bakar percobaan Agresif
        // menyambung ulang konfig kedaluwarsa.
        if (config.isExpired) {
            TunnelLogBus.emit(
                LogLine(
                    "Konfig sudah lewat masa berlaku — " +
                        "sambung ulang Auto Ping ditolak, " +
                        "hubungi pembuat konfig",
                    LogKind.PINK
                )
            )
            stopTunnel("konfig kedaluwarsa")
            stopSelf(startId)
            return null
        }
        val generation = synchronized(stateLock) {
            if (running || !autoPingAlive(token)) {
                return null
            }
            running = true
            currentMode = config.mode
            TunnelLogBus.setCurrentMode(config.mode)
            setState(ConnectionState.CONNECTING)
            connectGeneration.incrementAndGet()
        }
        currentGeneration = generation
        currentStartId = startId
        currentSplit = split
        // Agresif menahan failConnect dari stopSelf selama
        // percobaan ini, supaya jeda + coba ulang berikutnya
        // masih punya service foreground. Reset tidak:
        // gagal = DISCONNECTED final seperti CONNECT manual.
        autoPingKeepService.set(aggressive)
        try {
            // Pastikan engine percobaan sebelumnya benar-benar
            // berhenti sebelum engine baru start (teardown
            // failConnect berjalan asinkron; stop idempoten).
            // Klaim running di atas membuat CONNECT manual
            // tidak bisa menyela di tengah ini.
            val engineStop = Thread {
                try {
                    TunnelEngineManager.stop(config.mode)
                } catch (_: Exception) {
                }
            }.apply {
                isDaemon = true
                name = "luwak-auto-ping-pre-stop"
            }
            engineStop.start()
            try {
                engineStop.join(5_000)
            } catch (_: InterruptedException) {
            }
            if (engineStop.isAlive) {
                failConnect(
                    generation,
                    startId,
                    config.mode,
                    "Auto Ping: engine lama belum berhenti dalam " +
                        "5 detik — percobaan sambung ulang " +
                        "dibatalkan supaya tidak ada dua engine " +
                        "berebut"
                )
                return generation
            }
            if (!autoPingAlive(token) || !isCurrent(generation)) {
                return generation
            }
            connectInBackground(
                generation, startId, config, split,
                fromAutoPingRestart = true
            )
        } catch (e: Throwable) {
            failConnect(
                generation,
                startId,
                config.mode,
                "Connection failed: " +
                    (e.message ?: e.javaClass.simpleName)
            )
        } finally {
            autoPingKeepService.set(false)
        }
        return generation
    }

    /**
     * Polling statistik tiap 1 detik selama terhubung.
     * Supplier: hev TunForwarder untuk mode SOCKS, statistik
     * native OpenVPN3 untuk OpenVPN — format sama
     * [txPackets, txBytes, rxPackets, rxBytes].
     * Kecepatan = delta byte / delta waktu antar sampel;
     * sampel pertama hanya jadi baseline (kecepatan 0), supaya
     * angka tidak meledak di detik pertama. stats() null
     * (NoOp / native belum jalan) -> kirim null, UI tampil "—".
     * tx = upload, rx = download (lihat TunnelStats).
     */
    private fun startStatsPolling(
        connectGen: Int,
        startId: Int,
        config: LuwakConfig,
        forwarder: TunForwarder?,
        statsSupplier: () -> LongArray?
    ) {
        val generation = statsGeneration.incrementAndGet()
        lastStatsTotals = null
        // Point 8 audit v0.2.44: watcher kesehatan upstream
        // mandiri dari Auto Ping. Core hidup tapi server mati
        // dulu bisa tetap CONNECTED hijau sampai Auto Ping
        // bertindak (atau selamanya bila Auto Ping OFF/
        // Keep-alive). Tiap 30 detik probe HTTP lewat tunnel;
        // 2x gagal beruntun = bukti internet diturunkan
        // (titik status tidak hijau) + log sebab, probe lolos
        // lagi = bukti dipulihkan + log. Status CONNECTED
        // sendiri tidak diputus watcher ini — reconnect tetap
        // urusan Auto Ping/pengaturan user.
        Thread {
            var failStreak = 0
            var warned = false
            // Beri tes konektivitas awal + Auto Ping waktu
            // membuktikan sesi dulu sebelum watcher menilai.
            try { Thread.sleep(30_000) } catch (_: InterruptedException) {
                return@Thread
            }
            while (statsGeneration.get() == generation &&
                isCurrent(connectGen) &&
                !autoPingUserStop.get() &&
                TunnelLogBus.connectionState.value ==
                ConnectionState.CONNECTED
            ) {
                val settings = AppSettingsStore
                    .readAutoPingSettings(this)
                    .copy(
                        method = AutoPingMethod.HTTP,
                        timeoutSec = minOf(
                            AppSettingsStore
                                .readAutoPingSettings(this)
                                .timeoutSec, 5
                        )
                    )
                val outcome = AutoPingEngine.ping(
                    settings = settings,
                    socksPort = if (config.mode !=
                        TunnelMode.OPEN_VPN
                    ) {
                        sessionSocksPort
                    } else {
                        null
                    },
                    socksUser = sessionSocksUser,
                    socksPass = sessionSocksPass,
                    dnsServer = config.dnsServer,
                    udpSupported = true,
                    modeLabel = config.mode.label
                )
                if (statsGeneration.get() != generation ||
                    !isCurrent(connectGen) ||
                    autoPingUserStop.get() ||
                    TunnelLogBus.connectionState.value !=
                    ConnectionState.CONNECTED
                ) {
                    break
                }
                if (outcome.ok) {
                    failStreak = 0
                    if (warned) {
                        warned = false
                        TunnelLogBus.setInternetProof(
                            InternetProof.VERIFIED
                        )
                        TunnelLogBus.emit(
                            LogLine(
                                "Server tunnel menjawab lagi — " +
                                    "internet lewat tunnel " +
                                    "terbukti jalan",
                                LogKind.GREEN
                            )
                        )
                        sessionConfig?.let { cfg ->
                            updateNotification(
                                connectedNotificationText(cfg),
                                NotifStatus.GREEN
                            )
                        }
                    }
                } else {
                    failStreak++
                    if (failStreak >= 2 && !warned) {
                        warned = true
                        TunnelLogBus.setInternetProof(
                            InternetProof.UNPROVEN
                        )
                        sessionConfig?.let { cfg ->
                            updateNotification(
                                "Terhubung • internet lemah",
                                NotifStatus.YELLOW
                            )
                        }
                        TunnelLogBus.emit(
                            LogLine(
                                "Server tunnel tidak menjawab " +
                                    "2x beruntun (${outcome.detail}) " +
                                    "— status tetap CONNECTED " +
                                    "tapi internet belum terbukti " +
                                    "jalan; Auto Ping/reconnect " +
                                    "sesuai pengaturanmu",
                                LogKind.PINK
                            )
                        )
                    }
                }
                try { Thread.sleep(30_000) } catch (
                    _: InterruptedException
                ) {
                    break
                }
            }
        }.apply {
            isDaemon = true
            name = "luwak-upstream-watch"
        }.start()
        Thread {
            var prevTx: Long? = null
            var prevRx: Long? = null
            var prevAtMs = 0L
            val startedAtMs = System.currentTimeMillis()
            var zeroRxWarned = false
            var tick = 0
            var deathStreak = 0
            while (statsGeneration.get() == generation) {
                // Masa berlaku lewat di tengah sesi
                // (keamanan A): polling 1 detik ini jalan
                // selama CONNECTED walau Auto Ping OFF, jadi
                // di sinilah sesi kedaluwarsa diputus.
                if (sessionConfig?.isExpired == true &&
                    TunnelLogBus.connectionState.value ==
                    ConnectionState.CONNECTED
                ) {
                    TunnelLogBus.emit(
                        LogLine(
                            "Konfig sudah lewat masa berlaku " +
                                "— tunnel diputus, hubungi " +
                                "pembuat konfig",
                            LogKind.PINK
                        )
                    )
                    val expiryStartId = sessionStartId
                    stopTunnel("konfig kedaluwarsa")
                    stopSelf(expiryStartId)
                    break
                }
                // Pengawas kematian engine (antrean 1 audit
                // v0.2.2): tiap 2 tick (2 detik) selama
                // CONNECTED, tanya sinyal definitif engine +
                // forwarder. 2x berturut-turut ada alasan ->
                // status turun jujur lewat failConnect (kill
                // switch + sambung ulang sesuai pengaturan,
                // sama seperti sesi OpenVPN berakhir).
                // Guard: generasi sesi ini masih yang
                // berjalan, status CONNECTED, bukan stop
                // user — disconnect manual/Auto Ping restart
                // menaikkan generasi + menurunkan status
                // SEBELUM engine dihentikan, jadi teardown
                // disengaja tidak terbaca kematian. OpenVPN
                // dikecualikan: callback sesinya sendiri
                // lebih cepat dan sudah menangani ini.
                tick++
                if (tick % 2 == 0 &&
                    config.mode != TunnelMode.OPEN_VPN &&
                    isCurrent(connectGen) &&
                    !autoPingUserStop.get() &&
                    TunnelLogBus.connectionState.value ==
                    ConnectionState.CONNECTED
                ) {
                    val death = TunnelEngineManager.deathReason(
                        config.mode, config.useSlowDns
                    ) ?: if (forwarder != null &&
                        !forwarder.isRunning()
                    ) {
                        "tun2socks (hev) berhenti"
                    } else {
                        null
                    }
                    if (death == null) {
                        deathStreak = 0
                    } else {
                        deathStreak++
                        if (deathStreak >= 2) {
                            TunnelLogBus.emit(
                                LogLine(
                                    "Engine mati sesudah " +
                                        "CONNECTED: $death — " +
                                        "status diturunkan jujur",
                                    LogKind.PINK
                                )
                            )
                            failConnect(
                                connectGen,
                                startId,
                                config.mode,
                                "Status: Idle • Engine mati " +
                                    "sesudah CONNECTED: $death"
                            )
                            break
                        }
                    }
                }
                // Counter QUIC ditolak cepat native (0.2.71)
                // dipolling seirama statistik trafik.
                try {
                    TunnelLogBus.setQuicRejectedCount(
                        TProxyService
                            .TProxyGetQuicRejectedCount()
                            .coerceIn(0L, Int.MAX_VALUE.toLong())
                            .toInt()
                    )
                } catch (_: Throwable) {
                }
                // Counter RST TCP IPv6 native (0.2.72)
                // seirama polling yang sama; log mini
                // sekali per sesi saat pertama teramati.
                try {
                    val ipv6Rejected = TProxyService
                        .TProxyGetIpv6TcpRejectedCount()
                        .coerceIn(0L, Int.MAX_VALUE.toLong())
                        .toInt()
                    TunnelLogBus
                        .setTcpIpv6NativeRejectedCount(
                            ipv6Rejected
                        )
                    if (ipv6Rejected > 0 &&
                        ipv6TcpRejectLogged
                            .compareAndSet(false, true)
                    ) {
                        TunnelLogBus.emit(
                            LogLine(
                                "TCP IPv6 ditolak cepat — " +
                                    "jalur SSH memakai IPv4, " +
                                    "Chrome langsung " +
                                    "memakai IPv4",
                                LogKind.CYAN
                            )
                        )
                    }
                } catch (_: Throwable) {
                }
                val raw = try { statsSupplier() } catch (_: Exception) { null }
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
                    lastStatsTotals = longArrayOf(txBytes, rxBytes)
                    // Diagnostik jujur (0.1.30): 20 detik
                    // terhubung, upload jalan tapi download
                    // nol = trafik tidak kembali (DNS/UDP/
                    // route bermasalah), katakan sekali di log
                    // alih-alih diam terlihat Connected.
                    if (!zeroRxWarned &&
                        System.currentTimeMillis() - startedAtMs > 20_000 &&
                        txBytes > 0 && rxBytes == 0L
                    ) {
                        zeroRxWarned = true
                        TunnelLogBus.emit(
                            LogLine(
                                "Diagnostik trafik: upload ${txBytes}B " +
                                    "tapi download 0B setelah 20 detik — " +
                                    "trafik tidak kembali lewat tunnel " +
                                    "(cek hasil tes koneksi di log)",
                                LogKind.PINK
                            )
                        )
                    }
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
        stopTunnel("dihentikan sistem")
        stopSelf()
        super.onRevoke()
    }

    override fun onDestroy() {
        stopTunnel("dihentikan sistem")
        super.onDestroy()
    }
}
