package com.luwaklieuk.tunnel.core.ssh

import android.content.Context
import android.net.VpnService
import com.jcraft.jsch.JSch
import com.jcraft.jsch.Session
import com.jcraft.jsch.SocketFactory
import com.luwaklieuk.tunnel.core.LogKind
import com.luwaklieuk.tunnel.core.LogLine
import com.luwaklieuk.tunnel.core.SshMode
import com.luwaklieuk.tunnel.core.TunnelMode
import com.luwaklieuk.tunnel.core.config.LuwakConfig
import com.luwaklieuk.tunnel.core.mode.BaseTunnelEngine
import com.luwaklieuk.tunnel.core.mode.EngineResult
import com.luwaklieuk.tunnel.core.net.ConnectivityTest
import java.io.InputStream
import java.lang.ref.WeakReference
import java.net.Socket

/**
 * Runner bersama keempat engine SSH (Direct, Websocket, SSL/TLS,
 * Payload). Yang beda antar mode HANYA cara socket dibuka
 * (socketFactory) + log khas mode; sisanya sama persis:
 *
 *  1. Username/password kosong -> Failed jujur, tidak connect.
 *  2. logInit (alur log khas Luwaklieuk).
 *  3. JSch session + password auth di atas socket dari factory.
 *     Host key diverifikasi TOFU (SshHostKeyStore): fingerprint
 *     connect pertama disimpan + di-log, connect berikutnya
 *     beda = gagal sebelum password dikirim (anti-MITM).
 *     StrictHostKeyChecking=yes dengan repository TOFU itu;
 *     reset pin sah di Keamanan & Koneksi > Host Key SSH.
 *  4. SOCKS5 lokal 127.0.0.1:{socksPort} via SocksProxyServer:
 *     JSch tidak punya setPortForwardingD (dicek via javap),
 *     jadi tiap koneksi SOCKS dibuka sebagai channel
 *     "direct-tcpip". UDP ASSOCIATE: DNS via DNS-over-TCP,
 *     UDP non-DNS via UDPGW/BadVPN bila server mendukung
 *     (0.1.32, bukan protokol UDP Custom).
 *  5. Probe forwarding lewat SOCKS lokal (point 1 audit
 *     v0.2.44): Started hanya sesudah direct-tcpip terbukti
 *     jalan (HTTP, cadangan DNS); auth OK tapi forwarding
 *     ditolak = Failed jujur, bukan CONNECTED palsu.
 *  6. Latensi ASLI terukur dari mulai connect sampai session
 *     terhubung + SOCKS jalan (sebelum probe).
 *
 * Socket TCP-nya sendiri dibuka SshSocketConnector (bersama
 * keempat mode): Custom IP mengganti alamat TCP tujuan, Proxy
 * Host/Port membuat socket lewat HTTP CONNECT, dan socket
 * di-protect() dari TUN sebelum connect. Factory mode hanya
 * menerima openSocket jadi dan menambahkan lapisan khasnya
 * (TLS/payload/framing WebSocket) di atasnya.
 *
 * start() BLOCKING (connect timeout 30 detik) — pemanggil HARUS
 * menjalankannya di thread background (LuwakVpnService sudah
 * begitu). stop() memutus SOCKS + session JSch.
 */

/**
 * Sebab gagal SSH ringkas Indonesia (koreksi mock
 * v0.2.51): alamat/port mentah dari pesan JSch/socket
 * ("failed to connect to /x (port ..) from /y (port ..)
 * after 15000ms") tidak masuk log; sebabnya saja yang
 * dipertahankan. Auth/host-key tetap jelas apa adanya.
 * Kata kunci Inggris dipertahankan dalam kurung supaya
 * klasifikasi retry handshake tidak berubah.
 */
internal fun conciseSshFailure(raw: String): String {
    val lower = raw.lowercase()
    return when {
        "failed to connect" in lower -> {
            val ms = Regex("after (\\d+)ms").find(lower)
                ?.groupValues?.get(1)?.toLongOrNull()
            if (ms != null && ms >= 1000) {
                "server tidak menjawab dalam " +
                    "${ms / 1000} detik (timeout connect)"
            } else {
                "server tidak menjawab (timeout connect)"
            }
        }
        "read timed out" in lower ->
            "server tidak menjawab (read timed out)"
        "auth fail" in lower ||
            "authentication failed" in lower ->
            "Auth gagal — username/password ditolak " +
                "server (Auth fail)"
        "connection refused" in lower ->
            "server menolak koneksi (connection refused)"
        "network is unreachable" in lower ->
            "jaringan tidak terjangkau " +
                "(network is unreachable)"
        "connection reset" in lower ->
            "koneksi direset server/jaringan " +
                "(connection reset)"
        "socket is closed" in lower ->
            "koneksi ditutup sebelum SSH masuk " +
                "(socket is closed)"
        else -> raw
    }
}

abstract class SshTunnelEngine : BaseTunnelEngine() {

    private companion object {
        const val HANDSHAKE_PREFS = "luwak_handshake_method"
    }

    @Volatile
    private var session: Session? = null

    @Volatile
    private var socksProxy: SocksProxyServer? = null

    /** DISCONNECT user menang atas retry handshake (0.1.74). */
    @Volatile
    private var stopRequested: Boolean = false

    /** Auth percobaan terakhir sudah lolos: jangan retry. */
    @Volatile
    private var lastAttemptAuthOk: Boolean = false

    /**
     * VpnService pemilik TUN, untuk protect() socket SSH.
     * Diisi init() oleh TunnelEngineManager (Context yang
     * dikirim LuwakVpnService adalah service itu sendiri).
     * WeakReference: engine adalah singleton di manager, service
     * boleh mati tanpa tertahan engine. Dipanggil di luar
     * service (bukan VpnService) = protect memang tidak ada,
     * dilewati. Tapi bila init() menerima VpnService lalu
     * service-nya mati di tengah connect, protect TIDAK boleh
     * dianggap sukses diam-diam — [protectExpected] membedakan
     * dua keadaan itu (0.1.28).
     */
    @Volatile
    private var vpnServiceRef: WeakReference<VpnService>? = null

    @Volatile
    private var protectExpected: Boolean = false

    /**
     * applicationContext untuk pin host key TOFU
     * (SshHostKeyStore). Diisi init(), tidak dibersihkan
     * stop(): applicationContext hidup selama proses dan
     * tidak menahan service/activity. Null = init belum
     * pernah dipanggil; start() menggagalkan connect jujur
     * daripada diam-diam tanpa verifikasi host key.
     */
    @Volatile
    private var appContext: Context? = null

    /**
     * protect() satu pintu untuk semua factory SSH. False =
     * socket tidak terlindungi dari TUN; pemanggil
     * (SshSocketConnector) menggagalkan CONNECT jujur.
     */
    private fun protectSocket(socket: Socket): Boolean {
        val service = vpnServiceRef?.get()
        if (service != null) return service.protect(socket)
        return !protectExpected
    }

    /**
     * Port listener dnstt lokal bila runner ini jalan di atas
     * SlowDNS (diisi SlowDnsEngine sebelum start, dibersihkan
     * stop). Terisi = jalur dasar socket adalah stream DNSTT,
     * lapisan HCR/TLS/payload/WS tetap di atasnya.
     */
    @Volatile
    private var slowDnsListenerPort: Int? = null

    internal fun setSlowDnsListenerPort(port: Int?) {
        slowDnsListenerPort = port
    }

    override fun init(context: Context) {
        appContext = context.applicationContext
        val service = context as? VpnService
        protectExpected = service != null
        vpnServiceRef = service?.let { WeakReference(it) }
    }

    /**
     * Cara membuka socket ke server untuk mode ini. [openSocket]
     * membuka TCP mentah ke (host, port) yang diminta JSch —
     * sudah termasuk Custom IP, Proxy HTTP CONNECT, dan
     * protect() (lihat SshSocketConnector); factory tinggal
     * menambahkan lapisan khas modenya di atas socket itu.
     */
    protected abstract fun socketFactory(
        config: LuwakConfig,
        onLog: (LogLine) -> Unit,
        isCancelled: () -> Boolean,
        openSocket: (host: String, port: Int) -> Socket
    ): SocketFactory

    /** Log khas mode sebelum connect (setelah logInit). */
    protected open fun beforeConnect(config: LuwakConfig, onLog: (LogLine) -> Unit) {
        // Default: tidak ada; factory mode yang menulis log
        // langkah nyatanya (TCP/TLS/payload).
    }

    /** Log setelah session + SOCKS jalan. Default jujur untuk
     * mode baru; SSH + Websocket menimpa dengan baris lamanya
     * supaya perilakunya tidak berubah. */
    protected open fun afterConnect(
        config: LuwakConfig,
        onLog: (LogLine) -> Unit,
        latencyMs: Long
    ) {
        onLog(
            LogLine(
                "Auth OK • SSH masuk, SOCKS5 127.0.0.1:${config.socksPort}",
                LogKind.CYAN
            )
        )
        onLog(LogLine("Route established • latency: ${latencyMs}ms", LogKind.CYAN))
    }

    /** Pesan gagal generik kalau exception tanpa message. */
    protected open val genericFailure: String
        get() = "$modeName gagal"

    /**
     * Timeout connect+auth JSch. Default 30 detik untuk 4 mode
     * SSH langsung; SlowDNS menimpanya lebih longgar karena
     * banner/auth SSH berjalan di atas tunnel DNS yang lambat
     * (tetap terbatas, bukan menunggu selamanya).
     */
    protected open val connectTimeoutMs: Int = 30_000

    /**
     * False hanya untuk SlowDNS: engine kompositnya sudah
     * memanggil logInit dengan config asli (nameserver/
     * resolver), jadi runner SSH internal tidak mengulang
     * logInit dengan alamat listener lokalnya.
     */
    protected open val logInitOnStart: Boolean = true

    final override fun start(config: LuwakConfig, onLog: (LogLine) -> Unit): EngineResult {
        stopRequested = false
        // 0.1.74: SSH TLS/SNI dicoba otomatis berulang (maks
        // 7x, koreksi conk 2026-12-24) seperti app tunneling lain yang terus handshake
        // sampai dapat, tanpa user klik CONNECT berulang.
        // Payload konfig (bila ada) dikirim otomatis sesudah
        // TLS walau toggle Payload belum dinyalakan. Payload
        // kosong: percobaan ganjil TLS langsung (perilaku lama
        // yang terbukti), percobaan genap payload HTTP default
        // + Enhanced (server yang menunggu payload sesudah
        // handshake, lalu mengirim pesan/banner SSH).
        // Auth/host-key/validasi TIDAK di-retry.
        // v0.2.95: SSH Websocket/Payload ikut retry maks 5x
        // dengan varian cara kirim payload berurutan
        // (PayloadAttemptPolicy) — server jenis ini terbukti
        // menutup sesudah 101 beberapa kali dan profil
        // referensi yang konek me-retry otomatis, sedangkan
        // Luwaklieuk dulu gagal sesudah 1 percobaan.
        val maxAttempts = when {
            slowDnsListenerPort != null -> 1
            config.mode == TunnelMode.SSH_SSL_TLS -> 7
            config.mode == TunnelMode.SSH_WEBSOCKET ||
                config.mode == TunnelMode.SSH_PAYLOAD ->
                PayloadAttemptPolicy.MAX_ATTEMPTS
            else -> 1
        }
        // v0.2.69: mulai dari metode terakhir yang berhasil
        // untuk konfig ini (diingat per sidik jari tanpa
        // kredensial), lalu bergantian. Konfig berpayload
        // selalu payload+Enhanced seperti sebelumnya.
        val alternating = maxAttempts > 1 &&
            config.payload.isBlank() && !config.usePayload
        val remembered = if (alternating) {
            rememberedHandshakeMethod(config)
        } else {
            null
        }
        val methods = HandshakeRetryPolicy.methodOrder(
            remembered, maxAttempts
        )
        var lastFailure: EngineResult.Failed? = null
        for (attempt in 1..maxAttempts) {
            if (stopRequested) {
                // Tanpa log: sesi sudah berakhir di UI,
                // baris sesudahnya membingungkan.
                return EngineResult.Failed(
                    "Dibatalkan user saat handshake"
                )
            }
            val method = methods[attempt - 1]
            val attemptConfig = attemptConfig(config, method, attempt)
            lastAttemptAuthOk = false
            when (val result = startOnce(
                attemptConfig, onLog, attempt, maxAttempts,
                rememberedFirst = attempt == 1 &&
                    remembered != null
            )) {
                EngineResult.Started -> {
                    if (alternating) {
                        rememberHandshakeMethod(config, method)
                    }
                    return result
                }
                is EngineResult.Failed -> {
                    lastFailure = result
                    if (stopRequested) return result
                    if (lastAttemptAuthOk ||
                        !isRetryableHandshakeFailure(result.reason)
                    ) return result
                    if (attempt >= maxAttempts) {
                        onLog(
                            LogLine(
                                "Gagal sesudah $maxAttempts " +
                                    "percobaan: ${result.reason}. " +
                                    "Tunggu sebentar lalu " +
                                    "CONNECT lagi.",
                                LogKind.PINK
                            )
                        )
                        return result
                    }
                    val delaySec = HandshakeRetryPolicy
                        .delayAfterAttemptSec(attempt)
                    onLog(
                        LogLine(
                            "Handshake belum dapat — coba lagi " +
                                "otomatis (${attempt + 1}/" +
                                "$maxAttempts) dalam " +
                                "$delaySec dtk, DISCONNECT " +
                                "untuk berhenti",
                            LogKind.PINK
                        )
                    )
                    var sleptMs = 0
                    while (sleptMs < delaySec * 1_000 &&
                        !stopRequested
                    ) {
                        Thread.sleep(100)
                        sleptMs += 100
                    }
                }
            }
        }
        return lastFailure ?: EngineResult.Failed(genericFailure)
    }

    /** Ingatan metode handshake terakhir berhasil (v0.2.69). */
    private fun rememberedHandshakeMethod(
        config: LuwakConfig
    ): HandshakeRetryPolicy.Method? {
        val context = appContext ?: return null
        val name = try {
            context.getSharedPreferences(
                HANDSHAKE_PREFS, Context.MODE_PRIVATE
            ).getString(
                HandshakeRetryPolicy.configFingerprint(config),
                null
            )
        } catch (_: Exception) {
            null
        }
        return HandshakeRetryPolicy.Method.entries
            .firstOrNull { it.name == name }
    }

    private fun rememberHandshakeMethod(
        config: LuwakConfig,
        method: HandshakeRetryPolicy.Method
    ) {
        val context = appContext ?: return
        try {
            context.getSharedPreferences(
                HANDSHAKE_PREFS, Context.MODE_PRIVATE
            ).edit().putString(
                HandshakeRetryPolicy.configFingerprint(config),
                method.name
            ).apply()
        } catch (_: Exception) {
            // Ingatan metode hanya optimasi urutan; gagal
            // menyimpan tidak boleh menggagalkan CONNECT
            // yang sudah berhasil.
        }
    }

    private fun attemptConfig(
        config: LuwakConfig,
        method: HandshakeRetryPolicy.Method,
        attempt: Int
    ): LuwakConfig {
        if (config.mode == TunnelMode.SSH_WEBSOCKET ||
            config.mode == TunnelMode.SSH_PAYLOAD
        ) {
            // Varian cara kirim payload per percobaan;
            // payload tersimpan user tidak diubah.
            return config.copy(
                payload = PayloadAttemptPolicy.transform(
                    config.payload,
                    PayloadAttemptPolicy.variantFor(attempt)
                )
            )
        }
        if (config.mode != TunnelMode.SSH_SSL_TLS) return config
        if (config.payload.isNotBlank()) {
            // Konfig membawa payload: kirim otomatis sesudah
            // TLS + Enhanced membuang pesan pra-banner server.
            return config.copy(
                useTls = true,
                usePayload = true,
                useEnhanced = true
            )
        }
        if (config.usePayload) {
            return config.copy(useTls = true, useEnhanced = true)
        }
        return if (
            method == HandshakeRetryPolicy.Method.PAYLOAD_ENHANCED
        ) {
            config.copy(
                payload = "GET / HTTP/1.1[crlf]" +
                    "Host: [sni][crlf]" +
                    "Connection: keep-alive[crlf][crlf]",
                useTls = true,
                usePayload = true,
                useEnhanced = true
            )
        } else {
            config.copy(useTls = true, usePayload = false)
        }
    }

    private fun isRetryableHandshakeFailure(reason: String): Boolean {
        val lower = reason.lowercase()
        val permanent = listOf(
            "auth fail", "authentication failed", "permission denied",
            "host key", "hostkey", "username/password ssh kosong",
            "context belum tersedia", "ambigu", "tidak dikenal",
            "dibatalkan user"
        )
        if (permanent.any { it in lower }) return false
        return listOf(
            "closed by foreign host", "connection reset",
            "broken pipe", "eof",
            "sebelum banner ssh",
            "failed to connect", "tidak menjawab",
            "connection refused", "menolak koneksi",
            "network is unreachable", "tidak terjangkau",
            "session is down", "invalid server's version string",
            "websocket handshake gagal", "payload ditolak server"
        ).any { it in lower }
    }

    private fun startOnce(
        config: LuwakConfig,
        onLog: (LogLine) -> Unit,
        attempt: Int = 1,
        maxAttempts: Int = 1,
        rememberedFirst: Boolean = false
    ): EngineResult {
        if (config.sshUsername.isBlank() || config.sshPassword.isBlank()) {
            val reason = "Username/password SSH kosong — isi di Konfig atau impor ekspor terbuka/.lwk yang berisi akun"
            onLog(LogLine("Connection failed: $reason", LogKind.PINK))
            return EngineResult.Failed(reason)
        }
        if (logInitOnStart) logInit(config, onLog)
        combinationProblem(config)?.let { reason ->
            onLog(LogLine("Connection failed: $reason", LogKind.PINK))
            return EngineResult.Failed(reason)
        }
        beforeConnect(config, onLog)
        // 0.1.76 (audit 5): tahap Handshaking eksplisit di
        // urutan log, sesudah init/metode dan sebelum
        // payload/auth di dalam s.connect().
        onLog(
            LogLine(
                "Handshaking • $modeName" +
                    if (maxAttempts > 1) {
                        " percobaan $attempt/$maxAttempts" +
                            if (config.mode ==
                                TunnelMode.SSH_WEBSOCKET ||
                                config.mode ==
                                TunnelMode.SSH_PAYLOAD
                            ) {
                                " • " + PayloadAttemptPolicy
                                    .variantFor(attempt).label
                            } else if (config.usePayload) {
                                " • TLS + payload otomatis + Enhanced"
                            } else {
                                " • TLS langsung"
                            } +
                            if (rememberedFirst) {
                                " (metode terakhir berhasil)"
                            } else {
                                ""
                            }
                    } else {
                        ""
                    },
                LogKind.CYAN
            )
        )
        val context = appContext ?: run {
            val reason = "Context belum tersedia untuk verifikasi " +
                "host key SSH — connect dibatalkan (tidak mau " +
                "connect tanpa verifikasi). Coba CONNECT lagi; " +
                "kalau berulang, restart aplikasi."
            onLog(LogLine("Connection failed: $reason", LogKind.PINK))
            return EngineResult.Failed(reason)
        }
        // Identitas pin host key: host:port config; jalur
        // SlowDNS ditambah nameserver karena sshd upstream
        // ditentukan server DNSTT (host config hanya info
        // akun) — lihat SshHostKeyStore.
        val hostKeyRepo = TofuHostKeyRepository(
            context = context,
            identity = SshHostKeyStore.identityFor(
                host = config.serverHost,
                port = config.serverPort,
                slowDnsNameserver = if (slowDnsListenerPort != null) {
                    config.dnsttServerName
                } else {
                    null
                }
            ),
            onLog = onLog
        )
        val t0 = System.currentTimeMillis()
        return try {
            val jsch = JSch()
            jsch.setHostKeyRepository(hostKeyRepo)
            val s = jsch.getSession(config.sshUsername, config.serverHost, config.serverPort)
            s.setPassword(config.sshPassword)
            // "yes" + repository TOFU: kontak pertama disimpan
            // repository (check -> OK), key berubah -> CHANGED
            // -> JSch melempar sebelum auth/password terkirim.
            s.setConfig("StrictHostKeyChecking", "yes")
            s.setConfig("PreferredAuthentications", "password")
            // Keep-alive SSH (0.1.30): server/NAT yang memutus
            // sesi idle diam-diam membuat tunnel terlihat
            // Connected padahal mati. Paket keep-alive tiap
            // 15 detik, putus setelah 2x tanpa balasan (point 8:
            // half-open ketahuan ~30 detik, bukan ~90).
            s.setServerAliveInterval(15_000)
            s.setServerAliveCountMax(2)
            val openSocket: (String, Int) -> Socket = { host, port ->
                SshSocketConnector.open(
                    config, host, port,
                    protect = { socket -> protectSocket(socket) },
                    onLog = onLog
                )
            }
            s.setSocketFactory(
                effectiveSocketFactory(config, onLog, openSocket)
            )
            // Session dicatat SEBELUM connect (0.1.28): DISCONNECT
            // saat masih CONNECTING memanggil stop() ->
            // session.disconnect() menutup socket yang sedang
            // connect/auth, bukan menunggu timeout 30 detik.
            // Dulu session baru diisi sesudah connect sukses,
            // jadi batal di tengah tidak menyentuh apa pun.
            session = s
            s.connect(connectTimeoutMs)
            // Sabuk pengaman: dengan StrictHostKeyChecking=yes
            // JSch melempar sendiri saat host key berubah,
            // sebelum auth. Kalau perilaku itu berubah di
            // versi JSch mendatang dan connect lolos padahal
            // repository menolak, batalkan di sini juga —
            // SOCKS/TUN tidak pernah naik untuk key yang beda.
            hostKeyRepo.failureReason?.let { reason ->
                throw IllegalStateException(reason)
            }
            lastAttemptAuthOk = true
            val proxy = SocksProxyServer(
                s, config.socksPort, onLog,
                udpGwHost = config.effectiveUdpGwHost,
                udpGwPort = config.effectiveUdpGwPort,
                authUser = config.localSocksUser,
                authPass = config.localSocksPass
            )
            proxy.start()
            socksProxy = proxy
            val ms = System.currentTimeMillis() - t0
            // Point 1 audit v0.2.44: auth OK belum bukti
            // forwarding jalan — server bisa menolak
            // direct-tcpip dan status jadi CONNECTED palsu.
            // Buktikan lewat SOCKS lokal SEBELUM Started
            // (status masih CONNECTING, TUN belum naik);
            // gagal = Failed jujur lewat catch di bawah yang
            // membersihkan SOCKS + sesi. Berlaku 4 mode SSH
            // dan SlowDNS (runner internalnya subclass ini).
            // lastAttemptAuthOk sudah true, jadi kegagalan
            // probe tidak memicu retry handshake TLS.
            probeForwarding(config, onLog)
            afterConnect(config, onLog, ms)
            EngineResult.Started
        } catch (e: Exception) {
            try { socksProxy?.stop() } catch (_: Exception) { }
            socksProxy = null
            // Hanya bersihkan session milik percobaan ini —
            // stop()/connect baru bisa saja sudah menggantinya.
            val current = session
            if (current != null) {
                try { current.disconnect() } catch (_: Exception) { }
                if (session === current) session = null
            }
            // Penolakan host key (berubah/gagal simpan pin)
            // membawa pesan jelas sendiri; pesan generik JSch
            // ("HostKey has been changed: ...") tidak dipakai.
            val rawReason = hostKeyRepo.failureReason
                ?: e.message ?: genericFailure
            val reason = if (rawReason.contains(
                    "closed by foreign host", ignoreCase = true
                )
            ) {
                rawReason + " — server menutup koneksi " +
                    "sebelum SSH masuk; cek SNI/port dan " +
                    "akun masih aktif, atau coba server lain"
            } else if (hostKeyRepo.failureReason != null) {
                // Pesan host-key membawa panduan reset
                // lengkap: jangan diringkas.
                rawReason
            } else {
                conciseSshFailure(rawReason)
            }
            if (!stopRequested) {
                onLog(
                    LogLine(
                        "Connection failed: $reason",
                        LogKind.PINK
                    )
                )
            }
            EngineResult.Failed(
                if (stopRequested) {
                    "Dibatalkan user saat handshake"
                } else {
                    reason
                }
            )
        }
    }

    /**
     * Buktikan TCP forwarding (direct-tcpip) benar-benar
     * jalan lewat SOCKS lokal sesi ini (point 1 audit
     * v0.2.44, pola probe Xray/Hysteria2): HTTP GET dua
     * host cek konektivitas; bila HTTP gagal, DNS lewat
     * SOCKS UDP (di jalur SSH diteruskan sebagai
     * DNS-over-TCP, jadi tetap membuktikan channel
     * direct-tcpip) sebagai cadangan supaya server yang
     * memblokir port 80/host probe tidak langsung divonis
     * mati. Keduanya gagal -> lempar alasan jujur
     * [SshForwardingProbe.failureReason]; pemanggil
     * (startOnce) membersihkan SOCKS + sesi dan
     * mengembalikan Failed, status tidak pernah CONNECTED.
     *
     * Blocking di thread background service; tiap socket
     * ber-timeout ([SshForwardingProbe.timeoutMs], lebih
     * longgar untuk SlowDNS). Batal user menang: stop()
     * menutup SOCKS + sesi sehingga probe ikut gagal, dan
     * stopRequested diperiksa sebelum/sesudah probe supaya
     * sebabnya dilaporkan sebagai dibatalkan, bukan
     * forwarding ditolak.
     */
    private fun probeForwarding(
        config: LuwakConfig,
        onLog: (LogLine) -> Unit
    ) {
        if (stopRequested) {
            throw IllegalStateException(
                "Dibatalkan user saat membuktikan forwarding SSH"
            )
        }
        val slowDns = slowDnsListenerPort != null
        val timeoutMs = SshForwardingProbe.timeoutMs(slowDns)
        onLog(
            LogLine(
                "Auth SSH OK. Membuktikan forwarding lewat " +
                    "SOCKS lokal sebelum TERHUBUNG" +
                    if (slowDns) {
                        " (SlowDNS lambat, batas probe " +
                            "${timeoutMs / 1000} detik per tes)"
                    } else {
                        ""
                    } +
                    " — DISCONNECT untuk membatalkan",
                LogKind.CYAN
            )
        )
        val http = try {
            ConnectivityTest.httpViaSocks(
                config.socksPort,
                config.localSocksUser,
                config.localSocksPass,
                timeoutMs
            )
        } catch (e: Exception) {
            false to "HTTP gagal: " +
                (e.message ?: e.javaClass.simpleName)
        }
        if (stopRequested) {
            throw IllegalStateException(
                "Dibatalkan user saat membuktikan forwarding SSH"
            )
        }
        if (http.first) {
            onLog(
                LogLine(
                    "Forwarding terbukti jalan (${http.second})",
                    LogKind.CYAN
                )
            )
            return
        }
        onLog(
            LogLine(
                "Probe forwarding HTTP belum lolos " +
                    "(${http.second}) — mencoba probe DNS " +
                    "lewat tunnel, status tetap CONNECTING",
                LogKind.NORMAL
            )
        )
        val dns = try {
            ConnectivityTest.dnsViaSocksUdp(
                config.socksPort,
                SshForwardingProbe.dnsServerFor(config.dnsServer),
                config.localSocksUser,
                config.localSocksPass,
                timeoutMs
            )
        } catch (e: Exception) {
            false to "DNS gagal: " +
                (e.message ?: e.javaClass.simpleName)
        }
        if (stopRequested) {
            throw IllegalStateException(
                "Dibatalkan user saat membuktikan forwarding SSH"
            )
        }
        when (SshForwardingProbe.verdict(http.first, dns.first)) {
            SshForwardingProbe.Verdict.HTTP_OK -> Unit
            SshForwardingProbe.Verdict.DNS_OK_HTTP_FAILED ->
                onLog(
                    LogLine(
                        "Forwarding terbukti jalan lewat DNS " +
                            "(${dns.second}); probe HTTP tadi " +
                            "gagal — TCP/port 80 atau host " +
                            "probe mungkin diblokir " +
                            "konfig/server",
                        LogKind.CYAN
                    )
                )
            SshForwardingProbe.Verdict.FAILED ->
                throw IllegalStateException(
                    SshForwardingProbe.failureReason(
                        modeName, http.second, dns.second
                    )
                )
        }
    }

    /** Counter trafik SOCKS lokal untuk log diagnostik. */
    fun socksCountersText(): String? = socksProxy?.countersText()

    /**
     * Kematian sesi SSH sesudah CONNECTED: hanya sinyal
     * definitif — JSch isConnected=false pada sesi yang
     * mencapai Started (socket EOF/error atau keep-alive
     * 30dtk x3 habis; sekali false tidak kembali true),
     * atau SOCKS lokal berhenti menerima. Read-only, tidak
     * menyuntik trafik dan tidak mengetatkan keep-alive,
     * jadi jalur SSH TLS/SNI terbukti tidak disentuh.
     * stopRequested = stop disengaja, bukan kematian.
     * Sisi jujur: putus half-open baru ketahuan sesudah
     * keep-alive habis (s.d. ~30 detik, point 8).
     */
    override fun deathReason(): String? {
        if (stopRequested) return null
        val s = session ?: return "sesi SSH tidak ada lagi"
        if (!s.isConnected) {
            return "sesi SSH terputus (JSch isConnected=false)"
        }
        val proxy = socksProxy
            ?: return "SOCKS lokal SSH tidak ada lagi"
        if (!proxy.isAccepting()) {
            return "SOCKS lokal SSH berhenti menerima koneksi"
        }
        return null
    }

    final override fun stop() {
        stopRequested = true
        try { socksProxy?.stop() } catch (_: Exception) { }
        socksProxy = null
        try { session?.disconnect() } catch (_: Exception) { }
        session = null
        // Lepas referensi service; start berikutnya selalu
        // didahului init() dari TunnelEngineManager.
        vpnServiceRef = null
        protectExpected = false
        slowDnsListenerPort = null
    }

    /** Kombinasi metode yang mustahil/ambigu -> pesan presisi. */
    private fun combinationProblem(config: LuwakConfig): String? = when {
        config.sshMode == SshMode.HCR &&
            config.proxyHost.isNotBlank() ->
            "SSH HCR + Proxy Host ambigu: HCR mengirim HTTP " +
                "CONNECT ke host:port akun itu sendiri. Kosongkan " +
                "Proxy Host, atau pakai SSH Standard + proxy."
        (config.mode == TunnelMode.SSH_WEBSOCKET ||
            config.mode == TunnelMode.SSH_PAYLOAD) &&
            !config.usePayload ->
            "Mode ini butuh metode Payload — tanpa itu " +
                "koneksi jalan tanpa payload (SSH polos), " +
                "beda dari nama modenya. Nyalakan Payload " +
                "di editor (Lanjutan > Metode Gabungan) " +
                "atau ganti mode."
        // Versi SNI hanya memblokir bila TLS benar-benar
        // dipakai; TLS mati = tersimpan saja (0.1.68).
        config.useTls && config.sniVersion.isNotBlank() &&
            config.sniVersion !in setOf("TLSv1.2", "TLSv1.3") ->
            "Versi SNI/TLS '${config.sniVersion}' tidak dikenal — " +
                "kosongkan (otomatis), TLSv1.2, atau TLSv1.3."
        else -> null
    }

    /**
     * Factory efektif: kombinasi metode di luar kanonis mode
     * (atau jalur dasar SlowDNS) memakai lapisan gabungan;
     * kanonis lama memakai factory mode apa adanya supaya
     * perilaku config lama tidak berubah.
     */
    private fun effectiveSocketFactory(
        config: LuwakConfig,
        onLog: (LogLine) -> Unit,
        openSocket: (host: String, port: Int) -> Socket
    ): SocketFactory {
        val listenerPort = slowDnsListenerPort
        val canonicalTls = config.mode == TunnelMode.SSH_SSL_TLS
        val canonicalPayload =
            config.mode == TunnelMode.SSH_PAYLOAD ||
                config.mode == TunnelMode.SSH_WEBSOCKET
        // Enhanced (0.1.32) di luar payload kanonis memakai
        // lapisan gabungan supaya drain banner-nya satu
        // jalur; payload kanonis menanganinya sendiri di
        // PayloadSocketFactory.
        val enhancedNeedsCombined =
            (config.useEnhanced || config.payloadEnhanced) &&
                config.mode != TunnelMode.SSH_PAYLOAD
        val combined = listenerPort != null ||
            config.sshMode == SshMode.HCR ||
            config.useTls != canonicalTls ||
            config.usePayload != canonicalPayload ||
            enhancedNeedsCombined
        if (!combined) return socketFactory(
            config, onLog, { stopRequested }, openSocket
        )
        val protect: (Socket) -> Boolean = { socket ->
            protectSocket(socket)
        }
        return CombinedSshSocketFactory(
            config = config,
            onLog = onLog,
            openSocket = openSocket,
            openDirectTcp = { host, port ->
                SshSocketConnector.openDirectTcp(
                    config, host, port, protect, onLog
                )
            },
            // Lapisan gabungan di atas SlowDNS mengikuti
            // batas percobaan SlowDNS; TCP biasa null =
            // timeout lama per lapisan di factory.
            layerTimeoutMs = if (listenerPort != null) {
                connectTimeoutMs
            } else {
                null
            },
            establishedTimeoutMs = if (listenerPort != null) {
                connectTimeoutMs
            } else {
                null
            },
            isCancelled = { stopRequested },
            openSlowDnsStream = listenerPort?.let { port ->
                {
                    onLog(
                        LogLine(
                            "Menghubungkan SSH ke listener dnstt " +
                                "lokal 127.0.0.1:$port",
                            LogKind.CYAN
                        )
                    )
                    // Socket loopback ke listener dnstt; proxy/
                    // customIp tidak dipakai di jalur ini
                    // (SlowDnsEngine menolak proxy+SlowDNS).
                    SshSocketConnector.openDirectTcp(
                        config.copy(proxyHost = "", proxyPort = 0,
                            customIp = ""),
                        "127.0.0.1", port, protect, onLog
                    )
                }
            }
        )
    }
}

/**
 * Baca header HTTP sampai baris kosong (\r\n\r\n), maks 8 KB.
 * Dipakai factory Websocket + Payload. Byte setelah header TIDAK
 * dibaca — stream mentah sesudahnya milik SSH.
 */
internal fun readHttpHeaderBlock(input: InputStream): String {
    val bytes = mutableListOf<Byte>()
    val window = ArrayDeque<Byte>()
    while (bytes.size < 8192) {
        val b = input.read()
        if (b == -1) break
        bytes.add(b.toByte())
        window.addLast(b.toByte())
        if (window.size > 4) window.removeFirst()
        if (window.size == 4 && window.toList() == listOf(13.toByte(), 10.toByte(), 13.toByte(), 10.toByte())) {
            break
        }
    }
    return String(bytes.toByteArray(), Charsets.UTF_8)
}
