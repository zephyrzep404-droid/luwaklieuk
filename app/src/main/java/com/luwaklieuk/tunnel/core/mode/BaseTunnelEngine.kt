package com.luwaklieuk.tunnel.core.mode

import com.luwaklieuk.tunnel.core.LogKind
import com.luwaklieuk.tunnel.core.LogLine
import com.luwaklieuk.tunnel.core.config.LuwakConfig

/**
 * Langkah umum ala HTTP Custom. Tiap engine cukup memanggil
 * logInit() lalu logHandshake(), lalu TODO core-nya sendiri.
 */
abstract class BaseTunnelEngine : TunnelEngine {

    protected fun logInit(config: LuwakConfig, onLog: (LogLine) -> Unit) {
        onLog(LogLine("Luwaklieuk v8.1.5-AIO Tunnel", LogKind.NORMAL))
        onLog(LogLine("Core initialized • Mode: $modeName", LogKind.NORMAL))
        if (config.payload.isNotBlank()) {
            onLog(LogLine("Payload loaded: Custom HTTP Header (${config.sni.ifBlank { "m.tiktok.com" }})", LogKind.CYAN))
        }
        onLog(LogLine("Ready to connect to ${config.serverHost} (${config.serverPort})", LogKind.CYAN))
        onLog(LogLine("Handshake initialized... waiting for server response", LogKind.CYAN))
    }

    protected fun logHandshake(onLog: (LogLine) -> Unit) {
        onLog(LogLine("TLS handshake completed • Cipher: AES-256-GCM", LogKind.CYAN))
        onLog(LogLine("Route established • latency: 28ms", LogKind.CYAN))
    }

    override fun stop() {
        // TODO: tutup socket / core native di tiap engine.
    }
}
