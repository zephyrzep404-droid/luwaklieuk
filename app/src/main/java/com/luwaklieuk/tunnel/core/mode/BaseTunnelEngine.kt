package com.luwaklieuk.tunnel.core.mode

import com.luwaklieuk.tunnel.BuildConfig
import com.luwaklieuk.tunnel.core.LogKind
import com.luwaklieuk.tunnel.core.LogLine
import com.luwaklieuk.tunnel.core.config.LuwakConfig

/**
 * Langkah umum ala HTTP Custom. Engine BENERAN (4 mode SSH + V2Ray + Shadowsocks +
 * WireGuard + Hysteria2) memanggil logInit() lalu menghubungkan socket/core
 * sungguhan.
 *
 * Engine SKELETON (4 mode lain) TIDAK BOLEH mengklaim sukses:
 * dulu logHandshake() menulis "TLS handshake completed" dan
 * "Route established • latency: 28ms" padahal tidak ada koneksi,
 * lalu start() mengembalikan Started sehingga VpnService menulis
 * "Status: Connected". Sekarang skeleton memanggil
 * notImplemented() dan mengembalikan Failed — log + status
 * berkata jujur bahwa mode itu belum bisa konek.
 */
abstract class BaseTunnelEngine : TunnelEngine {

    protected fun logInit(config: LuwakConfig, onLog: (LogLine) -> Unit) {
        onLog(LogLine("Luwaklieuk v${BuildConfig.VERSION_NAME} Tunnel", LogKind.NORMAL))
        onLog(LogLine("Core initialized • Mode: $modeName", LogKind.NORMAL))
        if (config.payload.isNotBlank()) {
            onLog(LogLine("Payload loaded: Custom HTTP Header (${config.sni.ifBlank { "—" }})", LogKind.CYAN))
        }
        onLog(LogLine("Ready to connect to ${config.serverHost} (${config.serverPort})", LogKind.CYAN))
    }

    /** Dipakai engine skeleton: jujur bilang mode ini belum
     * diimplementasikan, dan kembalikan Failed supaya VpnService
     * menulis "Status: Idle" (bukan "Connected") lalu berhenti. */
    protected fun notImplemented(onLog: (LogLine) -> Unit): EngineResult {
        val reason = "$modeName engine not implemented yet — mode ini belum bisa konek"
        onLog(LogLine(reason, LogKind.PINK))
        return EngineResult.Failed(reason)
    }

    override fun stop() {
        // TODO: tutup socket / core native di tiap engine.
    }
}
