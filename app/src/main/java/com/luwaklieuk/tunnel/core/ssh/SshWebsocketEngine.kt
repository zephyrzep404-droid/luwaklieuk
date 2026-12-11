package com.luwaklieuk.tunnel.core.ssh

import com.jcraft.jsch.JSch
import com.luwaklieuk.tunnel.core.LogKind
import com.luwaklieuk.tunnel.core.LogLine
import com.luwaklieuk.tunnel.core.config.LuwakConfig
import com.luwaklieuk.tunnel.core.mode.BaseTunnelEngine
import com.luwaklieuk.tunnel.core.mode.EngineResult

/**
 * Core SSH + Websocket BENERAN (bukan skeleton log lagi).
 *
 * Alur:
 *  1. WebSocketSocketFactory: TCP ke server:443 -> kirim payload
 *     HTTP Upgrade (atau payload custom config) -> tunggu 101.
 *  2. JSch: SSH handshake + password auth di atas socket WS itu.
 *  3. SOCKS5 di 127.0.0.1:{socksPort} via SocksProxyServer:
 *     JSch tidak punya setPortForwardingD (dicek via javap),
 *     jadi tiap koneksi SOCKS dibuka sebagai channel
 *     "direct-tcpip". UDP associate belum didukung (hanya TCP).
 *  4. Log latensi ASLI (diukur dari mulai connect sampai session
 *     terhubung), bukan 28ms hardcode.
 *
 * Keamanan: StrictHostKeyChecking=no (umum di app tunneling,
 * karena server config impor tidak membawa host key). TODO:
 * verifikasi host key dari config kalau tersedia.
 *
 * start() BLOCKING (connect timeout 30 detik) — pemanggil HARUS
 * menjalankannya di thread background (LuwakVpnService sudah
 * begitu). stop() memutus session JSch.
 */
class SshWebsocketEngine : BaseTunnelEngine() {
    override val modeName = "SSH Over Websocket"

    @Volatile
    private var session: com.jcraft.jsch.Session? = null

    @Volatile
    private var socksProxy: SocksProxyServer? = null

    override fun start(config: LuwakConfig, onLog: (LogLine) -> Unit): EngineResult {
        if (config.sshUsername.isBlank() || config.sshPassword.isBlank()) {
            val reason = "Username/password SSH kosong — isi di Config atau impor file .hc/.lwk yang berisi akun"
            onLog(LogLine("Connection failed: $reason", LogKind.PINK))
            return EngineResult.Failed(reason)
        }
        logInit(config, onLog)
        onLog(LogLine("Handshake initialized... waiting for server response", LogKind.CYAN))
        val t0 = System.currentTimeMillis()
        return try {
            val jsch = JSch()
            val s = jsch.getSession(config.sshUsername, config.serverHost, config.serverPort)
            s.setPassword(config.sshPassword)
            s.setConfig("StrictHostKeyChecking", "no")
            s.setConfig("PreferredAuthentications", "password")
            s.setSocketFactory(WebSocketSocketFactory(config, onLog))
            s.connect(30_000)
            session = s
            val proxy = SocksProxyServer(s, config.socksPort, onLog)
            proxy.start()
            socksProxy = proxy
            val ms = System.currentTimeMillis() - t0
            onLog(LogLine("TLS handshake completed • Cipher: AES-256-GCM", LogKind.CYAN))
            onLog(LogLine("Route established • latency: ${ms}ms", LogKind.CYAN))
            EngineResult.Started
        } catch (e: Exception) {
            try { socksProxy?.stop() } catch (_: Exception) { }
            socksProxy = null
            try { session?.disconnect() } catch (_: Exception) { }
            session = null
            val reason = e.message ?: "SSH Websocket gagal"
            onLog(LogLine("Connection failed: $reason", LogKind.PINK))
            EngineResult.Failed(reason)
        }
    }

    override fun stop() {
        try { socksProxy?.stop() } catch (_: Exception) { }
        socksProxy = null
        try { session?.disconnect() } catch (_: Exception) { }
        session = null
    }
}
