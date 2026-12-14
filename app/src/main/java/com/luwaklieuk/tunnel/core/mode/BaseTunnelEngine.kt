package com.luwaklieuk.tunnel.core.mode

import com.luwaklieuk.tunnel.BuildConfig
import com.luwaklieuk.tunnel.core.LogKind
import com.luwaklieuk.tunnel.core.LogLine
import com.luwaklieuk.tunnel.core.TunnelMode
import com.luwaklieuk.tunnel.core.config.LuwakConfig

/**
 * Langkah umum ala HTTP Custom. Engine BENERAN (4 mode SSH + V2Ray + Shadowsocks +
 * WireGuard + Hysteria2 + SlowDNS + OpenVPN native) memanggil logInit() lalu
 * menghubungkan socket/core sungguhan.
 *
 * Engine SKELETON (2 mode lain) TIDAK BOLEH mengklaim sukses:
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
        if (config.payload.isNotBlank() &&
            (config.mode == TunnelMode.SLOW_DNS ||
                config.mode == TunnelMode.UDP_CUSTOM ||
                config.mode == TunnelMode.OPEN_VPN ||
                config.mode == TunnelMode.PSIPHON)
        ) {
            // SlowDNS tidak mengirim payload HTTP, engine
            // UDP Custom belum ada, dan OpenVPN tidak memakai
            // payload HTTP — jangan tulis "Payload
            // loaded" seolah payload itu dipakai.
            onLog(
                LogLine(
                    "Payload tersimpan di config tapi mode $modeName " +
                        "tidak memakainya — diabaikan",
                    LogKind.PINK
                )
            )
        } else if (config.payload.isNotBlank()) {
            onLog(LogLine("Payload loaded: Custom HTTP Header (${config.sni.ifBlank { "—" }})", LogKind.CYAN))
        }
        if (config.mode == TunnelMode.SLOW_DNS) {
            // Tujuan nyata SlowDNS adalah nameserver DNSTT via
            // resolver UDP; serverHost:serverPort hanya info
            // akun SSH (upstream ditentukan server DNSTT).
            val resolverHost = config.dnsttUdpDnsHost.trim()
                .ifBlank { SlowDnsEngine.DEFAULT_RESOLVER_HOST }
            val resolverPort = if (config.dnsttUdpDnsPort in 1..65535) {
                config.dnsttUdpDnsPort
            } else {
                SlowDnsEngine.DEFAULT_RESOLVER_PORT
            }
            onLog(
                LogLine(
                    "Ready to connect via DNSTT nameserver " +
                        "${config.dnsttServerName.ifBlank { "—" }} " +
                        "(resolver UDP $resolverHost:$resolverPort)",
                    LogKind.CYAN
                )
            )
        } else if (config.mode == TunnelMode.PSIPHON) {
            onLog(
                LogLine(
                    "Psiphon region " +
                        config.psiphonRegion.ifBlank { "otomatis" } +
                        " — engine belum aktif (GPL+channel)",
                    LogKind.CYAN
                )
            )
        } else {
            onLog(LogLine("Ready to connect to ${config.serverHost} (${config.serverPort})", LogKind.CYAN))
        }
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
                    if (config.mode == TunnelMode.SLOW_DNS) {
                        "Payload Enhanced ON di config — mode SlowDNS " +
                            "tidak memakai payload sama sekali, diabaikan"
                    } else {
                        "Payload Enhanced ON di config — belum dipakai engine " +
                            "(semantiknya belum terverifikasi), payload biasa yang dikirim"
                    },
                    LogKind.PINK
                )
            )
        }
        if (!isSsh && config.mode != TunnelMode.OPEN_VPN &&
            config.proxyHost.isNotBlank()
        ) {
            onLog(
                LogLine(
                    "Proxy ${config.proxyHost}:${config.proxyPort} tersimpan di config " +
                        "tapi mode $modeName tidak memakai proxy HTTP CONNECT " +
                        "(hanya 4 mode SSH langsung) — koneksi jalan langsung",
                    LogKind.PINK
                )
            )
        }
        if (!isSsh && config.customIp.isNotBlank()) {
            onLog(
                LogLine(
                    "Custom IP ${config.customIp} tersimpan di config tapi " +
                        "mode $modeName tidak memakainya (hanya 4 mode SSH langsung)",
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
