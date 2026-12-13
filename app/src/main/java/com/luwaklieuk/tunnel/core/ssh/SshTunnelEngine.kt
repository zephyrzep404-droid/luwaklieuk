package com.luwaklieuk.tunnel.core.ssh

import com.jcraft.jsch.JSch
import com.jcraft.jsch.Session
import com.jcraft.jsch.SocketFactory
import com.luwaklieuk.tunnel.core.LogKind
import com.luwaklieuk.tunnel.core.LogLine
import com.luwaklieuk.tunnel.core.config.LuwakConfig
import com.luwaklieuk.tunnel.core.mode.BaseTunnelEngine
import com.luwaklieuk.tunnel.core.mode.EngineResult
import java.io.InputStream

/**
 * Runner bersama keempat engine SSH (Direct, Websocket, SSL/TLS,
 * Payload). Yang beda antar mode HANYA cara socket dibuka
 * (socketFactory) + log khas mode; sisanya sama persis:
 *
 *  1. Username/password kosong -> Failed jujur, tidak connect.
 *  2. logInit (alur log ala HTTP Custom).
 *  3. JSch session + password auth di atas socket dari factory.
 *     StrictHostKeyChecking=no (umum di app tunneling, karena
 *     config impor tidak membawa host key — risiko MITM dicatat
 *     di docs/SSH_WEBSOCKET_CORE.md, TODO verifikasi host key).
 *  4. SOCKS5 lokal 127.0.0.1:{socksPort} via SocksProxyServer:
 *     JSch tidak punya setPortForwardingD (dicek via javap),
 *     jadi tiap koneksi SOCKS dibuka sebagai channel
 *     "direct-tcpip". UDP associate belum didukung (TCP saja).
 *  5. Latensi ASLI terukur dari mulai connect sampai session
 *     terhubung + SOCKS jalan.
 *
 * start() BLOCKING (connect timeout 30 detik) — pemanggil HARUS
 * menjalankannya di thread background (LuwakVpnService sudah
 * begitu). stop() memutus SOCKS + session JSch.
 */
abstract class SshTunnelEngine : BaseTunnelEngine() {

    @Volatile
    private var session: Session? = null

    @Volatile
    private var socksProxy: SocksProxyServer? = null

    /** Cara membuka socket ke server untuk mode ini. */
    protected abstract fun socketFactory(
        config: LuwakConfig,
        onLog: (LogLine) -> Unit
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
                "SSH auth OK • SOCKS5 127.0.0.1:${config.socksPort}",
                LogKind.CYAN
            )
        )
        onLog(LogLine("Route established • latency: ${latencyMs}ms", LogKind.CYAN))
    }

    /** Pesan gagal generik kalau exception tanpa message. */
    protected open val genericFailure: String
        get() = "$modeName gagal"

    final override fun start(config: LuwakConfig, onLog: (LogLine) -> Unit): EngineResult {
        if (config.sshUsername.isBlank() || config.sshPassword.isBlank()) {
            val reason = "Username/password SSH kosong — isi di Config atau impor file .hc/.lwk yang berisi akun"
            onLog(LogLine("Connection failed: $reason", LogKind.PINK))
            return EngineResult.Failed(reason)
        }
        logInit(config, onLog)
        beforeConnect(config, onLog)
        val t0 = System.currentTimeMillis()
        return try {
            val jsch = JSch()
            val s = jsch.getSession(config.sshUsername, config.serverHost, config.serverPort)
            s.setPassword(config.sshPassword)
            s.setConfig("StrictHostKeyChecking", "no")
            s.setConfig("PreferredAuthentications", "password")
            s.setSocketFactory(socketFactory(config, onLog))
            s.connect(30_000)
            session = s
            val proxy = SocksProxyServer(s, config.socksPort, onLog)
            proxy.start()
            socksProxy = proxy
            val ms = System.currentTimeMillis() - t0
            afterConnect(config, onLog, ms)
            EngineResult.Started
        } catch (e: Exception) {
            try { socksProxy?.stop() } catch (_: Exception) { }
            socksProxy = null
            try { session?.disconnect() } catch (_: Exception) { }
            session = null
            val reason = e.message ?: genericFailure
            onLog(LogLine("Connection failed: $reason", LogKind.PINK))
            EngineResult.Failed(reason)
        }
    }

    final override fun stop() {
        try { socksProxy?.stop() } catch (_: Exception) { }
        socksProxy = null
        try { session?.disconnect() } catch (_: Exception) { }
        session = null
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
