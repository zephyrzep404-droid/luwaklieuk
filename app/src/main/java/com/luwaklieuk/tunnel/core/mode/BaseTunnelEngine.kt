package com.luwaklieuk.tunnel.core.mode

import com.luwaklieuk.tunnel.BuildConfig
import com.luwaklieuk.tunnel.core.LogKind
import com.luwaklieuk.tunnel.core.LogLine
import com.luwaklieuk.tunnel.core.TunnelMode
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
        // Field config yang TIDAK dipakai mode ini harus disebut
        // terus terang di log, bukan diam-diam diabaikan (audit
        // field mati 0.1.12). Proxy HTTP CONNECT + Custom IP
        // hanya jalan di 4 mode SSH (SshSocketConnector) —
        // connector sendiri yang me-log pemakaiannya di sana.
        // Payload Enhanced: semantiknya di DarkTunnel/HTTP
        // Custom tidak terverifikasi dari bedah (hanya nama
        // toggle-nya yang terbaca), jadi tidak dikarang —
        // payload biasa yang dikirim, dan itu dikatakan.
        val isSsh = config.mode in SSH_MODES
        if (config.payloadEnhanced) {
            onLog(
                LogLine(
                    "Payload Enhanced ON di config — belum dipakai engine " +
                        "(semantiknya belum terverifikasi), payload biasa yang dikirim",
                    LogKind.PINK
                )
            )
        }
        if (!isSsh && config.proxyHost.isNotBlank()) {
            onLog(
                LogLine(
                    "Proxy ${config.proxyHost}:${config.proxyPort} tersimpan di config " +
                        "tapi mode $modeName tidak memakai proxy HTTP CONNECT " +
                        "(hanya mode SSH) — koneksi jalan langsung",
                    LogKind.PINK
                )
            )
        }
        if (!isSsh && config.mode != TunnelMode.UDP_CUSTOM &&
            config.customIp.isNotBlank()
        ) {
            onLog(
                LogLine(
                    "Custom IP ${config.customIp} tersimpan di config tapi " +
                        "mode $modeName belum memakainya (hanya mode SSH)",
                    LogKind.PINK
                )
            )
        }
    }

    private companion object {
        val SSH_MODES = setOf(
            TunnelMode.SSH_DIRECT, TunnelMode.SSH_WEBSOCKET,
            TunnelMode.SSH_SSL_TLS, TunnelMode.SSH_PAYLOAD
        )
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
