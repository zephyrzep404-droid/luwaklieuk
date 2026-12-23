package com.luwaklieuk.tunnel.core.mode

import com.luwaklieuk.tunnel.core.LogKind
import com.luwaklieuk.tunnel.core.LogLine
import com.luwaklieuk.tunnel.core.V2RayProtocol
import android.content.Context
import com.luwaklieuk.tunnel.core.config.LuwakConfig
import com.luwaklieuk.tunnel.core.config.SlowDnsV2Ray
import com.luwaklieuk.tunnel.core.config.UdpCustom
import com.luwaklieuk.tunnel.core.net.ConnectivityTest
import com.luwaklieuk.tunnel.core.v2ray.RawV2rayJson
import com.luwaklieuk.tunnel.core.v2ray.V2RayConfigBuilder
import com.luwaklieuk.tunnel.core.v2ray.V2RayCore
import libv2ray.CoreController

/**
 * Engine berbasis Xray-core (libv2ray AAR 2dust/AndroidLibXrayLite
 * v26.12.11, diunduh saat build): V2Ray, Shadowsocks standalone,
 * dan WireGuard standalone — ketiganya outbound Xray yang sama,
 * beda protokol yang dipaksakan + baris log khasnya.
 *
 * Alur bersama:
 *  1. prepare() memaksakan protokol outbound sesuai mode
 *     (chip Home bisa saja menyalin protokol UI V2Ray yang
 *     tidak relevan — mode standalone tidak boleh ikut-ikutan).
 *  2. Validasi config per protokol (UUID/password/key kosong,
 *     plugin Shadowsocks, kunci WireGuard tidak valid ->
 *     Failed jujur, jangan pura-pura connect).
 *  3. V2RayConfigBuilder membangun config JSON Xray.
 *  4. CoreController.startLoop(json, 0): 0 = TANPA TUN
 *     (mode proxy-only). TUN tetap dipegang LuwakVpnService +
 *     hev, yang meneruskan trafik ke SOCKS inbound core di
 *     127.0.0.1:{socksPort} (jalur yang sama seperti SSH).
 *     startLoop() TIDAK blocking (sumber Go: startCore parse +
 *     Start lalu return), jadi start() boleh memanggilnya
 *     langsung di thread background service, lalu cek
 *     getIsRunning().
 *  5. stop() -> controller.stopLoop().
 *
 * V2RayCore.init() dipanggil MainActivity.onCreate dan
 * LuwakVpnService sebelum engine jalan (idempotent).
 * Kalau core belum ter-init / .so tidak termuat, start()
 * menangkap Throwable dan mengembalikan Failed yang jelas.
 *
 * JUJUR (antrean 4): Xray tidak handshake saat start, jadi
 * core jalan + SOCKS lokal siap BELUM berarti server
 * menerima kredensial. Karena itu start() mem-PROBE trafik
 * nyata lewat SOCKS lokal sesi (HTTP, cadangan DNS UDP)
 * SEBELUM mengembalikan Started: selama probe status tetap
 * CONNECTING (status antara), CONNECTED penuh hanya sesudah
 * probe lolos. Probe gagal = Failed jujur + core dihentikan,
 * bukan CONNECTED tanpa trafik. Batasan jujur: konfig yang
 * routing-nya memblokir host probe / port 80 DAN UDP DNS
 * akan gagal di sini walau trafik lain mungkin jalan —
 * pesan gagalnya menyebut kemungkinan itu. Lihat
 * docs/V2RAY_CORE.md.
 */
abstract class XrayCoreEngine : BaseTunnelEngine() {

    /** Paksa protokol outbound + bersihkan flag yang tidak relevan. */
    protected abstract fun prepare(config: LuwakConfig): LuwakConfig

    /** Baris log khas mode, sesudah logInit. */
    protected abstract fun modeLog(config: LuwakConfig): String

    /**
     * True = config membawa JSON Xray mentah yang harus
     * diumpan utuh ke core (hanya V2RayEngine; standalone
     * Shadowsocks/WireGuard selalu jalur field).
     */
    protected open fun useRawJson(config: LuwakConfig): Boolean = false

    @Volatile
    private var controller: CoreController? = null

    @Volatile
    protected var appContext: Context? = null

    override fun init(context: Context) {
        appContext = context.applicationContext
    }

    /**
     * Lapisan sebelum core (0.2.25: SlowDNS tempelan
     * V2Ray menjalankan DNSTT lalu mengarahkan outbound
     * ke listener lokalnya). Return config efektif to
     * null, atau config to alasan gagal jujur.
     */
    protected open fun beforeCore(
        prepared: LuwakConfig,
        onLog: (LogLine) -> Unit
    ): Pair<LuwakConfig, String?> = prepared to null

    /** Bersihkan lapisan beforeCore (proses DNSTT). */
    protected open fun afterCoreStop() {}

    /** Kematian lapisan beforeCore, atau null. */
    protected open fun extraDeathReason(): String? = null

    override fun start(config: LuwakConfig, onLog: (LogLine) -> Unit): EngineResult {
        var prepared = prepare(config)
        // Mux (0.2.25): server yang terbukti menolak Mux
        // (probe gagal dengan Mux, lolos tanpa Mux) diingat
        // per host:port+protokol+transport — connect
        // berikutnya langsung tanpa Mux, di-log apa adanya.
        val muxKey = muxServerKey(prepared)
        if (V2RayConfigBuilder.muxApplies(prepared) &&
            muxRemembered(muxKey)
        ) {
            onLog(
                LogLine(
                    "Mux: server ini pernah menolak Mux — " +
                        "connect langsung tanpa Mux",
                    LogKind.PINK
                )
            )
            prepared = prepared.copy(v2rayMux = false)
        }
        val (effective, beforeProblem) = beforeCore(prepared, onLog)
        if (beforeProblem != null) {
            onLog(
                LogLine(
                    "Connection failed: $beforeProblem",
                    LogKind.PINK
                )
            )
            afterCoreStop()
            return EngineResult.Failed(beforeProblem)
        }
        prepared = effective
        // Jalur raw JSON (0.1.17): validasi + sanitasi
        // RawV2rayJson menggantikan validate/build field.
        // Chip protokol/transport/TLS Home + field V2Ray
        // TIDAK dipakai — log mengatakannya eksplisit.
        var rawJson: String? = null
        if (useRawJson(prepared)) {
            when (val result = RawV2rayJson.prepare(
                prepared.rawV2rayJson,
                prepared.socksPort,
                prepared.dnsServer,
                prepared.dnsServer2,
                prepared.localSocksUser,
                prepared.localSocksPass
            )) {
                is RawV2rayJson.Result.Invalid -> {
                    onLog(
                        LogLine(
                            "Connection failed: ${result.reason}",
                            LogKind.PINK
                        )
                    )
                    afterCoreStop()
                    return EngineResult.Failed(result.reason)
                }
                is RawV2rayJson.Result.Ready -> {
                    rawJson = result.json
                    logInit(prepared, onLog)
                    onLog(
                        LogLine(
                            "V2Ray JSON mentah: outbound utama " +
                                "${result.summary.protocol} " +
                                "${result.summary.host}:" +
                                "${result.summary.port} — JSON diumpan " +
                                "utuh ke core, inbound diganti SOCKS " +
                                "lokal; chip protokol/transport/TLS " +
                                "Home + field V2Ray diabaikan" +
                                if (prepared.v2rayMux) {
                                    "; Mux konfig juga diabaikan " +
                                        "(JSON mentah yang menentukan)"
                                } else {
                                    ""
                                },
                            LogKind.CYAN
                        )
                    )
                    result.notes.forEach { note ->
                        onLog(LogLine("JSON mentah: $note", LogKind.NORMAL))
                    }
                }
            }
        } else {
            val problem = V2RayConfigBuilder.validate(prepared)
            if (problem != null) {
                onLog(LogLine("Connection failed: $problem", LogKind.PINK))
                afterCoreStop()
                return EngineResult.Failed(problem)
            }
            logInit(prepared, onLog)
            onLog(LogLine(modeLog(prepared), LogKind.CYAN))
        }
        val first = startAttempt(prepared, rawJson, onLog)
        if (first is EngineResult.Started || rawJson != null ||
            !V2RayConfigBuilder.muxApplies(prepared)
        ) {
            if (first is EngineResult.Failed) afterCoreStop()
            return first
        }
        // Probe gagal dengan Mux ON: coba SEKALI lagi tanpa
        // Mux (server bisa menolak mux.cool). Bukan retry
        // membabi buta — hanya jalur Mux, dan hasilnya
        // diingat hanya bila tanpa Mux terbukti lolos.
        onLog(
            LogLine(
                "Mux: probe gagal dengan Mux ON — mencoba " +
                    "sekali lagi tanpa Mux...",
                LogKind.PINK
            )
        )
        val second = startAttempt(
            prepared.copy(v2rayMux = false), null, onLog
        )
        if (second is EngineResult.Started) {
            rememberMuxRejected(muxKey)
            onLog(
                LogLine(
                    "Mux: tanpa Mux terbukti jalan — server " +
                        "ini diingat menolak Mux",
                    LogKind.CYAN
                )
            )
        } else {
            afterCoreStop()
        }
        return second
    }

    private fun muxServerKey(config: LuwakConfig): String =
        config.serverHost.trim().lowercase() + ":" +
            config.serverPort + "|" +
            config.v2rayProtocol.name + "|" +
            config.v2rayTransport.name

    private fun muxRemembered(key: String): Boolean = try {
        appContext?.getSharedPreferences(
            "mux_memory", Context.MODE_PRIVATE
        )?.getStringSet("rejected", emptySet())
            ?.contains(key) == true
    } catch (_: Exception) {
        false
    }

    private fun rememberMuxRejected(key: String) {
        try {
            val prefs = appContext?.getSharedPreferences(
                "mux_memory", Context.MODE_PRIVATE
            ) ?: return
            val current = prefs.getStringSet("rejected", emptySet())
                ?.toMutableSet() ?: mutableSetOf()
            current.add(key)
            prefs.edit().putStringSet("rejected", current).apply()
        } catch (_: Exception) {
        }
    }

    private fun startAttempt(
        prepared: LuwakConfig,
        rawJson: String?,
        onLog: (LogLine) -> Unit
    ): EngineResult {
        val t0 = System.currentTimeMillis()
        var startedController: CoreController? = null
        return try {
            onLog(LogLine("$modeName core: Xray ${V2RayCore.version()}", LogKind.NORMAL))
            val json = rawJson ?: V2RayConfigBuilder.build(prepared)
            if (rawJson == null) {
                // Point 7 audit v0.2.44: bypass LAN dinyatakan
                // per sesi, bukan diam-diam. Raw JSON routing-nya
                // milik konfig itu sendiri, tidak diklaim di sini.
                onLog(
                    LogLine(
                        "Alamat jaringan lokal/privat (LAN, " +
                            "CGNAT, IPv6 privat) lewat langsung, " +
                            "tidak masuk tunnel — supaya router/" +
                            "perangkat lokal tetap terjangkau",
                        LogKind.NORMAL
                    )
                )
            }
            val c = V2RayCore.newController(onLog)
            startedController = c
            // Simpan dulu ke field SEBELUM startLoop — supaya kalau
            // startLoop melempar, jalur catch tetap bisa stopLoop().
            controller = c
            c.startLoop(json, 0)
            if (!c.isRunning) {
                val reason = "$modeName core tidak jalan setelah startLoop (tanpa pesan error)"
                onLog(LogLine("Connection failed: $reason", LogKind.PINK))
                stopController(c)
                return EngineResult.Failed(reason)
            }
            val ms = System.currentTimeMillis() - t0
            // ms = waktu START core (lokal), bukan latensi jaringan.
            onLog(
                LogLine(
                    "$modeName core jalan • SOCKS 127.0.0.1:${prepared.socksPort} " +
                        "• start ${ms}ms — status tetap CONNECTING, " +
                        "memprobe server lewat SOCKS lokal sebelum " +
                        "CONNECTED penuh",
                    LogKind.CYAN
                )
            )
            val probeFailure = probeOutbound(prepared, onLog)
            // Dibatalkan user saat probe berjalan: stop()
            // sudah menghentikan controller ini (atau sesi
            // baru sudah menggantinya) — jangan klaim Started
            // untuk sesi yang sudah batal/diganti.
            if (controller !== c || !c.isRunning) {
                val reason = "$modeName dibatalkan saat probe " +
                    "berjalan — core dihentikan"
                onLog(LogLine(reason, LogKind.PINK))
                stopController(c)
                return EngineResult.Failed(reason)
            }
            if (probeFailure != null) {
                onLog(
                    LogLine(
                        "Connection failed: $probeFailure",
                        LogKind.PINK
                    )
                )
                stopController(c)
                return EngineResult.Failed(probeFailure)
            }
            EngineResult.Started
        } catch (e: Throwable) {
            stopController(startedController)
            val reason = e.message ?: "$modeName gagal: ${e.javaClass.simpleName}"
            onLog(LogLine("Connection failed: $reason", LogKind.PINK))
            EngineResult.Failed(reason)
        }
    }

    override fun stop() {
        stopController(controller)
        afterCoreStop()
    }

    /**
     * Core Xray mati sesudah CONNECTED: controller hilang
     * atau isRunning=false. Server upstream mati TIDAK
     * tertangkap di sini (core tetap hidup) — itu tugas
     * Auto Ping, bukan watcher ini.
     */
    override fun deathReason(): String? {
        extraDeathReason()?.let { return it }
        val c = controller
            ?: return "$modeName core tidak ada lagi"
        return if (c.isRunning) {
            null
        } else {
            "$modeName core berhenti (isRunning=false)"
        }
    }

    /**
     * Hentikan [expected] hanya bila ia masih controller
     * sesi ini. Probe/start sesi lama yang selesai belakangan
     * tidak boleh menghentikan core sesi baru yang sudah
     * menggantikannya (engine ini singleton per mode).
     */
    private fun stopController(expected: CoreController?) {
        if (expected == null) return
        if (controller === expected) {
            controller = null
        }
        try {
            expected.stopLoop()
        } catch (_: Throwable) {
        }
    }

    /**
     * Probe trafik nyata lewat SOCKS lokal sesi (antrean 4):
     * HTTP GET (dua host cek konektivitas, di dalam
     * ConnectivityTest) membuktikan outbound TCP + kredensial
     * diterima server; bila HTTP gagal, DNS UDP dicoba
     * sebagai cadangan (konfig yang memblokir port 80 tapi
     * UDP-nya jalan tidak langsung divonis mati). Return
     * null = probe lolos; selain itu alasan gagal jujur
     * untuk Failed. Blocking — start() memang dipanggil dari
     * thread background service; tiap socket ber-timeout di
     * ConnectivityTest, dan stop() user menghentikan core
     * sehingga probe ikut gagal, bukan menggantung.
     *
     * Untuk JSON mentah probe membuktikan trafik lolos lewat
     * core sesuai routing JSON itu (bisa saja direct), jadi
     * log tidak mengklaim "kredensial server diterima" —
     * hanya "trafik probe lolos lewat core".
     */
    private fun probeOutbound(
        prepared: LuwakConfig,
        onLog: (LogLine) -> Unit
    ): String? {
        val http = try {
            ConnectivityTest.httpViaSocks(
                prepared.socksPort,
                prepared.localSocksUser,
                prepared.localSocksPass
            )
        } catch (e: Exception) {
            false to "HTTP gagal: " +
                (e.message ?: e.javaClass.simpleName)
        }
        if (http.first) {
            onLog(
                LogLine(
                    "$modeName probe OK • trafik lolos lewat core " +
                        "(${http.second}) — CONNECTED penuh",
                    LogKind.CYAN
                )
            )
            return null
        }
        onLog(
            LogLine(
                "$modeName probe HTTP belum lolos (${http.second}) " +
                    "— mencoba probe DNS UDP, status tetap CONNECTING",
                LogKind.NORMAL
            )
        )
        val dnsServer = prepared.dnsServer.trim()
            .takeIf { isIpv4Literal(it) } ?: "1.1.1.1"
        val dns = try {
            ConnectivityTest.dnsViaSocksUdp(
                prepared.socksPort,
                dnsServer,
                prepared.localSocksUser,
                prepared.localSocksPass
            )
        } catch (e: Exception) {
            false to "DNS gagal: " +
                (e.message ?: e.javaClass.simpleName)
        }
        if (dns.first) {
            onLog(
                LogLine(
                    "$modeName probe OK lewat DNS UDP " +
                        "(${dns.second}); probe HTTP tadi gagal — " +
                        "TCP/port 80 mungkin diblokir konfig/server, " +
                        "CONNECTED penuh dengan catatan itu",
                    LogKind.CYAN
                )
            )
            return null
        }
        return "$modeName probe gagal — server belum terbukti " +
            "menerima kredensial/trafik (${http.second}; " +
            "${dns.second}). Periksa akun/UUID/password/kunci, " +
            "host, port, transport, dan TLS/REALITY konfig; " +
            "atau routing konfig memang memblokir host probe " +
            "dan DNS UDP."
    }

    private fun isIpv4Literal(value: String): Boolean {
        val parts = value.split('.')
        return parts.size == 4 &&
            parts.all { part ->
                part.toIntOrNull()?.let { it in 0..255 } == true
            }
    }
}

/**
 * Engine V2Ray — protokol/transport/TLS/REALITY dari config
 * + UI Home, ATAU JSON Xray mentah utuh bila rawV2rayJson
 * terisi (semi-terbaca V2Ray Custom / skema C / paste JSON;
 * lihat RawV2rayJson untuk sanitasi inbound-nya).
 */
class V2RayEngine : XrayCoreEngine() {
    override val modeName = "V2Ray"

    /** Runner DNSTT tempelan (0.2.25), hanya saat useSlowDns. */
    private val dnsttEngine = SlowDnsEngine()

    @Volatile
    private var dnsttActive = false

    override fun init(context: Context) {
        super.init(context)
        dnsttEngine.init(context)
    }

    override fun prepare(config: LuwakConfig): LuwakConfig = config

    /**
     * SlowDNS tempelan V2Ray (0.2.25): DNSTT listener
     * lokal jalan dulu, outbound Xray diarahkan ke
     * 127.0.0.1:listener (WebSocket tanpa TLS — divalidasi
     * SlowDnsV2Ray). Tujuan stream ditentukan server
     * DNSTT; host/port konfig hanya info akun. CONNECTED
     * tetap hanya sesudah probe Xray lolos lewat DNSTT.
     */
    override fun beforeCore(
        prepared: LuwakConfig,
        onLog: (LogLine) -> Unit
    ): Pair<LuwakConfig, String?> {
        if (!prepared.useSlowDns) return prepared to null
        SlowDnsV2Ray.problem(prepared)?.let {
            return prepared to it
        }
        val (session, problem) = dnsttEngine.startDnsttOnly(
            prepared, onLog,
            requireSshAccount = false,
            logInitFirst = false
        )
        if (session == null) {
            return prepared to (problem ?: "SlowDNS gagal dimulai")
        }
        dnsttActive = true
        onLog(
            LogLine(
                "SlowDNS tempelan V2Ray: listener DNSTT lokal " +
                    "127.0.0.1:${session.localPort} siap — " +
                    "outbound Xray WebSocket tanpa TLS ke " +
                    "listener itu, tujuan stream ditentukan " +
                    "server DNSTT (host/port konfig info akun)",
                LogKind.CYAN
            )
        )
        return prepared.copy(
            serverHost = "127.0.0.1",
            serverPort = session.localPort,
            v2rayTls = false,
            useTls = false,
            proxyHost = "",
            proxyPort = 0,
            customIp = ""
        ) to null
    }

    override fun afterCoreStop() {
        if (dnsttActive) {
            dnsttActive = false
            dnsttEngine.stopDnsttOnly()
        }
    }

    override fun extraDeathReason(): String? =
        if (dnsttActive) dnsttEngine.dnsttDeathReason() else null

    override fun useRawJson(config: LuwakConfig): Boolean =
        config.rawV2rayJson.isNotBlank()

    override fun modeLog(config: LuwakConfig): String =
        "V2Ray: ${config.v2rayProtocol.label} • " +
            transportLog(config) + " • " +
            tlsLog(config) +
            allowInsecureLog(config) +
            realityLog(config) +
            alpnLog(config) +
            fingerprintLog(config) +
            muxLog(config)

    /** Transport hanya dibangun untuk VMess/VLESS/Trojan
     * (streamSettings builder); SS/WG/SOCKS5/HTTP tidak
     * memakainya — log tidak boleh mengklaim transport
     * itu aktif untuk mereka (0.1.68). Path/host/service
     * name ikut tersimpan saja di protokol itu. */
    private fun transportLog(config: LuwakConfig): String =
        if (streamProtocol(config)) {
            config.v2rayTransport.label
        } else {
            "${config.v2rayTransport.label} tersimpan saja — " +
                "protokol ${config.v2rayProtocol.label} " +
                "tidak memakai transport, diabaikan"
        }

    /** ALPN hanya masuk tlsSettings: protokol stream +
     * TLS nyala + bukan REALITY (builder). Di luar itu
     * tersimpan saja dan log mengatakannya. */
    private fun alpnLog(config: LuwakConfig): String = when {
        config.v2rayAlpn.isBlank() -> ""
        streamProtocol(config) && !config.v2rayReality &&
            (config.v2rayTls || config.useTls) ->
            " • ALPN ${config.v2rayAlpn}"
        else -> " • ALPN ${config.v2rayAlpn} tersimpan " +
            "saja — tidak dipakai untuk " +
            config.v2rayProtocol.label +
            (if (config.v2rayReality) "/REALITY" else "") +
            ", diabaikan"
    }

    /** Fingerprint dipakai tlsSettings DAN
     * realitySettings protokol stream; di luar itu
     * (non-stream / TLS+REALITY mati) tersimpan saja.
     * Nilai default "chrome" tidak di-log supaya log
     * tidak bising untuk config biasa. */
    private fun fingerprintLog(config: LuwakConfig): String {
        val fingerprint =
            config.v2rayRealityFingerprint.trim()
        if (fingerprint.isBlank() ||
            fingerprint.equals("chrome", ignoreCase = true)
        ) {
            return ""
        }
        val applied = streamProtocol(config) &&
            (config.v2rayReality || config.v2rayTls ||
                config.useTls)
        return if (applied) {
            " • fingerprint $fingerprint"
        } else {
            " • fingerprint $fingerprint tersimpan saja " +
                "— tidak dipakai untuk " +
                "${config.v2rayProtocol.label}, diabaikan"
        }
    }

    /** Protokol yang streamSettings-nya benar-benar dibangun
     * builder (VMess/VLESS/Trojan). SS/WG/SOCKS5/HTTP tidak
     * membawa TLS/REALITY/allowInsecure — flag-nya tersimpan
     * saja dan log wajib bilang begitu (0.1.67). */
    private fun streamProtocol(config: LuwakConfig): Boolean =
        config.v2rayProtocol in setOf(
            V2RayProtocol.VMESS,
            V2RayProtocol.VLESS,
            V2RayProtocol.TROJAN
        )

    private fun allowInsecureLog(config: LuwakConfig): String = when {
        !config.allowInsecure -> ""
        // allowInsecure hanya masuk tlsSettings: protokol
        // stream + TLS nyala + bukan REALITY (builder).
        streamProtocol(config) && !config.v2rayReality &&
            (config.v2rayTls || config.useTls) ->
            " • allowInsecure ON (tanpa verifikasi sertifikat)"
        else -> " • allowInsecure tersimpan saja — tidak " +
            "dipakai untuk ${config.v2rayProtocol.label}" +
            (if (config.v2rayReality) "/REALITY" else "") +
            ", diabaikan"
    }

    private fun realityLog(config: LuwakConfig): String = when {
        !config.v2rayReality -> ""
        streamProtocol(config) -> " • REALITY ON"
        else -> " • REALITY tersimpan saja — protokol " +
            "${config.v2rayProtocol.label} tidak memakai " +
            "REALITY, diabaikan"
    }

    /**
     * TLS disebut apa adanya (0.1.66): streamSettings TLS
     * hanya dibangun untuk VMess/VLESS/Trojan. Sub-protokol
     * SS/WG/SOCKS5/HTTP tidak membawa TLS — log tidak boleh
     * mengklaim "TLS ON" untuk mereka.
     */
    private fun tlsLog(config: LuwakConfig): String {
        val tlsWanted = config.v2rayTls || config.useTls
        val tlsBuilt = config.v2rayProtocol in setOf(
            V2RayProtocol.VMESS,
            V2RayProtocol.VLESS,
            V2RayProtocol.TROJAN
        )
        return when {
            tlsWanted && tlsBuilt -> "TLS ON"
            tlsWanted -> "TLS tersimpan saja — protokol " +
                "${config.v2rayProtocol.label} tidak memakai TLS, diabaikan"
            else -> "TLS OFF"
        }
    }

    /** Mux disebut apa adanya: jalan, atau ON tapi diabaikan + alasannya. */
    private fun muxLog(config: LuwakConfig): String = when {
        !config.v2rayMux -> ""
        V2RayConfigBuilder.muxApplies(config) ->
            " • Mux ON (concurrency 8)"
        config.v2rayFlow.isNotBlank() ->
            " • Mux ON di konfig tapi diabaikan (flow ${config.v2rayFlow} " +
                "tidak kompatibel mux)"
        else ->
            " • Mux ON di konfig tapi protokol ${config.v2rayProtocol.label} " +
                "tidak mendukung mux — diabaikan"
    }
}

/**
 * Engine Shadowsocks standalone — outbound shadowsocks Xray
 * (server, port, method, password, UoT untuk UDP).
 * Plugin SIP003 (obfs/v2ray-plugin) TIDAK didukung: config
 * ber-plugin gagal jujur di validate(), bukan connect diam-diam
 * tanpa plugin.
 */
class ShadowsocksEngine : XrayCoreEngine() {
    override val modeName = "Shadowsocks"

    override fun prepare(config: LuwakConfig): LuwakConfig = config.copy(
        v2rayProtocol = V2RayProtocol.SHADOWSOCKS,
        v2rayTls = false,
        v2rayReality = false,
        v2rayFlow = ""
    )

    override fun modeLog(config: LuwakConfig): String =
        "Shadowsocks: ${config.v2rayMethod} • " +
            "${config.serverHost}:${config.serverPort} • UDP via UoT"
}

/**
 * Engine WireGuard standalone — outbound wireguard Xray
 * (secretKey, peer publicKey + presharedKey opsional, endpoint
 * host:port, address, allowedIPs, MTU, keepAlive 25).
 * Kunci divalidasi Base64 32 byte di validate().
 */
class WireGuardEngine : XrayCoreEngine() {
    override val modeName = "WireGuard"

    override fun prepare(config: LuwakConfig): LuwakConfig = config.copy(
        v2rayProtocol = V2RayProtocol.WIREGUARD,
        v2rayTls = false,
        v2rayReality = false,
        v2rayFlow = ""
    )

    override fun modeLog(config: LuwakConfig): String =
        "WireGuard: endpoint ${config.serverHost}:${config.serverPort} • " +
            "address ${config.wireguardAddress.ifBlank { "10.0.0.2/32" }} • " +
            "allowed ${config.wireguardAllowedIps.ifBlank { "0.0.0.0/0" }}"
}

/*
 * Engine SKELETON tersisa (2 mode): UDP Custom, Psiphon.
 * Hysteria2 nyata di AdditionalEngines.kt, SlowDNS nyata di
 * SlowDnsEngine.kt, OpenVPN native nyata di
 * core/openvpn/OpenVpnEngine.kt. start() skeleton
 * mengembalikan Failed dengan pesan jelas — bukan Started +
 * log "Connected" palsu.
 */

/**
 * UDP Custom — SKELETON JUJUR, bukan engine palsu.
 * Client resmi UDP Custom tertutup (fork Hysteria v1 ePro,
 * obfs + sertifikat hard-coded, login diubah; Hysteria stok
 * macet di login) dan tidak ada source/lisensi/biner yang
 * bisa dipakai — lihat UdpCustom.kt. start() hanya me-log
 * field akun yang terbaca (host, range port, username —
 * TANPA password) lalu gagal presisi. Jangan labeli
 * Hysteria stok sebagai UDP Custom.
 */
class UdpCustomEngine : BaseTunnelEngine() {
    override val modeName = "UDP Custom"
    override fun start(config: LuwakConfig, onLog: (LogLine) -> Unit): EngineResult {
        logInit(config, onLog)
        val range = config.udpPortRange.trim()
        onLog(
            LogLine(
                "UDP Custom konfig terbaca: server " +
                    "${config.serverHost.ifBlank { "—" }}" +
                    (if (range.isNotBlank()) {
                        " • range port UDP $range"
                    } else {
                        " • port ${config.serverPort}"
                    }) +
                    " • akun ${config.sshUsername.ifBlank { "—" }}",
                LogKind.CYAN
            )
        )
        if (range.isNotBlank() &&
            UdpCustom.parsePortRange(range) == null
        ) {
            onLog(
                LogLine(
                    "Range Port UDP '$range' tidak valid (format " +
                        "awal-akhir, mis. 1-65535) — perbaiki di editor",
                    LogKind.PINK
                )
            )
        }
        // SNI otomatis UDP: kosong = pakai server host.
        onLog(
            LogLine(
                "SNI UDP: " + config.sni.ifBlank {
                    "${config.serverHost} (otomatis dari host)"
                } + " • metode ${config.methodText} tersimpan — " +
                    "engine UDP Custom belum ada, tidak dipakai",
                LogKind.PINK
            )
        )
        onLog(LogLine(UdpCustom.ENGINE_FAIL_REASON, LogKind.PINK))
        return EngineResult.Failed(UdpCustom.ENGINE_FAIL_REASON)
    }
}

/**
 * Psiphon — SKELETON PRESISI 0.1.21, bukan engine palsu.
 * Keputusan user (2026-12-14): server Psiphon SENDIRI
 * dengan server entry kustom (butuh VPS berbayar yang
 * dirawat user; region = lokasi VPS saja), core GPL
 * sebagai proses terpisah supaya app tidak harus GPL
 * seluruhnya. Dikerjakan setelah VPS siap; tidak pernah
 * memakai channel/entry aplikasi lain. Detail
 * docs/PSIPHON.md.
 * Region/entry/metode tersimpan dan di-log keberadaannya
 * (isi entry TIDAK pernah di-log).
 */
class PsiphonEngine : BaseTunnelEngine() {
    override val modeName = "Psiphon"
    override fun start(config: LuwakConfig, onLog: (LogLine) -> Unit): EngineResult {
        logInit(config, onLog)
        val methods = config.methodText
        onLog(
            LogLine(
                "Psiphon konfig terbaca: region " +
                    config.psiphonRegion.ifBlank { "otomatis" } +
                    " • server entry " +
                    (if (config.psiphonServerEntry.isNotBlank()) {
                        "ada (.dat)"
                    } else {
                        "kosong"
                    }) +
                    " • JSON entry " +
                    (if (config.psiphonServerEntryJson.isNotBlank()) {
                        "ada"
                    } else {
                        "kosong"
                    }) +
                    " • metode " + methods + " (tersimpan, " +
                    "belum dipakai engine Psiphon)",
                LogKind.CYAN
            )
        )
        val reason = "Engine Psiphon belum aktif: jalur " +
            "yang dipilih adalah server Psiphon sendiri " +
            "(VPS + server entry kustom, core GPL proses " +
            "terpisah) dan VPS-nya belum siap. Konfig " +
            "tersimpan apa adanya (docs/PSIPHON.md)."
        onLog(LogLine(reason, LogKind.PINK))
        return EngineResult.Failed(reason)
    }
}
