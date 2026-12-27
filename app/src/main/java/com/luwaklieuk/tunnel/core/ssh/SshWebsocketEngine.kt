package com.luwaklieuk.tunnel.core.ssh

import com.jcraft.jsch.SocketFactory
import com.luwaklieuk.tunnel.core.LogKind
import com.luwaklieuk.tunnel.core.LogLine
import com.luwaklieuk.tunnel.core.config.LuwakConfig
import java.net.Socket

/**
 * Core SSH + Websocket BENERAN (bukan skeleton log lagi).
 *
 * Alur:
 *  1. WebSocketSocketFactory: TCP ke server:443 -> kirim payload
 *     HTTP Upgrade (atau payload custom config) -> tunggu 101.
 *  2. JSch: SSH handshake + password auth di atas socket WS itu.
 *  3. SOCKS5 di 127.0.0.1:{socksPort} via SocksProxyServer.
 *  4. Log latensi ASLI (diukur dari mulai connect sampai session
 *     terhubung), bukan 28ms hardcode.
 *
 * Langkah 2-4 + penolakan username/password kosong + stop()
 * sekarang di runner bersama SshTunnelEngine (dipakai juga SSH
 * Direct / SSL/TLS / Payload). Perilaku + baris log mode ini
 * TIDAK berubah dari sebelum refactor.
 */
class SshWebsocketEngine : SshTunnelEngine() {
    override val modeName = "SSH Over Websocket"

    override val genericFailure: String
        get() = "SSH Websocket gagal"

    override fun socketFactory(
        config: LuwakConfig,
        onLog: (LogLine) -> Unit,
        isCancelled: () -> Boolean,
        openSocket: (host: String, port: Int) -> Socket
    ): SocketFactory = WebSocketSocketFactory(
        config, onLog, isCancelled, openSocket
    )

    override fun beforeConnect(config: LuwakConfig, onLog: (LogLine) -> Unit) {
        onLog(LogLine("Mode WebSocket • payload upgrade HTTP disiapkan", LogKind.CYAN))
    }

    override fun afterConnect(
        config: LuwakConfig,
        onLog: (LogLine) -> Unit,
        latencyMs: Long
    ) {
        onLog(LogLine("Auth OK • SSH masuk via WebSocket", LogKind.CYAN))
        onLog(LogLine("Route established • latency: ${latencyMs}ms", LogKind.CYAN))
    }
}
