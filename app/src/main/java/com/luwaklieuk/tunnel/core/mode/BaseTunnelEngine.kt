package com.luwaklieuk.tunnel.core.mode

import com.luwaklieuk.tunnel.core.LogKind
import com.luwaklieuk.tunnel.core.LogLine
import com.luwaklieuk.tunnel.core.TunnelMode
import com.luwaklieuk.tunnel.core.V2RayProtocol
import com.luwaklieuk.tunnel.core.config.LuwakConfig

/**
 * Langkah umum khas Luwaklieuk. Engine BENERAN (4 mode SSH + V2Ray + Shadowsocks +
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
        // Log ringkas (koreksi mock v0.2.51): baris versi +
        // "Core initialized" berulang tiap percobaan
        // handshake dibuang — "Connecting • mode" dari
        // service + "Metode:" di bawah sudah menyebutnya.
        // Metode gabungan 0.1.23: sebut apa adanya, termasuk
        // mana yang nyata dipakai engine ini dan mana yang
        // hanya tersimpan.
        val isSsh = config.mode in SSH_MODES
        val slowDnsPath = config.mode == TunnelMode.SLOW_DNS ||
            ((isSsh || config.mode == TunnelMode.V2RAY) &&
                config.useSlowDns)
        onLog(
            LogLine(
                "Metode: ${qualifiedMethodText(config, isSsh)}" +
                    if (isSsh || config.mode == TunnelMode.SLOW_DNS) {
                        " • SSH ${config.sshMode.label}"
                    } else {
                        ""
                    },
                LogKind.NORMAL
            )
        )
        val payloadUsed = (isSsh || slowDnsPath) && config.usePayload
        if (config.payload.isNotBlank() && !payloadUsed) {
            onLog(
                LogLine(
                    "Payload tersimpan di konfig tapi mode $modeName " +
                        "tidak memakainya — diabaikan" +
                        if (config.usePayload) {
                            " (metode Payload di mode ini belum " +
                                "dipakai engine)"
                        } else {
                            ""
                        },
                    LogKind.PINK
                )
            )
        } else if (payloadUsed) {
            onLog(
                LogLine(
                    "Payload loaded: Custom HTTP Header " +
                        "(${config.sni.ifBlank { "—" }})",
                    LogKind.CYAN
                )
            )
        }
        if (config.useSlowDns && !slowDnsPath) {
            onLog(
                LogLine(
                    "Metode SlowDNS tersimpan tapi mode $modeName " +
                        "belum memakainya — koneksi jalan tanpa " +
                        "DNSTT (SlowDNS nyata jalur SSH/V2Ray)",
                    LogKind.PINK
                )
            )
        }
        if (config.useTls && config.mode == TunnelMode.OPEN_VPN) {
            onLog(
                LogLine(
                    "Metode TLS/SNI tersimpan tapi OpenVPN memakai " +
                        "TLS dari profil .ovpn-nya sendiri — SNI/" +
                        "allowInsecure konfig tidak dipakai",
                    LogKind.PINK
                )
            )
        }
        // TLS stored-only 0.1.66: SS/WG/Hysteria2 standalone
        // tidak membangun TLS dari useTls — katakan apa adanya.
        if (config.useTls && config.mode in setOf(
                TunnelMode.SHADOWSOCKS,
                TunnelMode.WIREGUARD,
                TunnelMode.HYSTERIA2
            )
        ) {
            onLog(
                LogLine(
                    "Metode TLS/SNI tersimpan tapi mode $modeName " +
                        "tidak memakainya — koneksi jalan tanpa " +
                        "TLS tambahan dari konfig",
                    LogKind.PINK
                )
            )
        }
        // localHttpPort (0.1.67): port HTTP proxy lokal dari
        // config impor hanya tersimpan — Luwaklieuk tidak
        // membuka proxy HTTP lokal. Umumkan jujur supaya
        // user tidak mengira port itu hidup.
        if (config.localHttpPort > 0) {
            onLog(
                LogLine(
                    "Port HTTP lokal ${config.localHttpPort} " +
                        "tersimpan saja dari konfig — proxy " +
                        "HTTP lokal tidak dibuka, diabaikan",
                    LogKind.PINK
                )
            )
        }
        if (config.allowInsecure && !config.useTls &&
            config.mode != TunnelMode.V2RAY
        ) {
            onLog(
                LogLine(
                    "allowInsecure ON tapi metode TLS mati — " +
                        "tidak berpengaruh",
                    LogKind.PINK
                )
            )
        }
        if (slowDnsPath) {
            // Tujuan nyata SlowDNS adalah nameserver DNSTT via
            // resolver; serverHost:serverPort hanya info akun
            // SSH (upstream ditentukan server DNSTT).
            val resolver = config.effectiveSlowDnsResolver
                .ifBlank {
                    "${SlowDnsEngine.DEFAULT_RESOLVER_HOST}:" +
                        SlowDnsEngine.DEFAULT_RESOLVER_PORT +
                        " (default)"
                }
            onLog(
                LogLine(
                    "Ready to connect via DNSTT nameserver " +
                        "${config.dnsttServerName.ifBlank { "—" }} " +
                        "(resolver ${config.effectiveSlowDnsType.label} " +
                        "$resolver)",
                    LogKind.CYAN
                )
            )
        } else if (config.mode == TunnelMode.PSIPHON) {
            onLog(
                LogLine(
                    "Psiphon region " +
                        config.psiphonRegion.ifBlank { "otomatis" } +
                        " — engine belum aktif (server sendiri/VPS belum siap)",
                    LogKind.CYAN
                )
            )
        }
        // "Ready to connect to host (port)" generik dibuang
        // (log ringkas): Handshaking + Metode sudah jelas,
        // alamat mentah tidak perlu berulang tiap percobaan.
        // Jalur SlowDNS/Psiphon di atas tetap di-log karena
        // isinya keterangan jalur, bukan pengulangan.
        // Enhanced (nyata sejak 0.1.32): banner SSH dilepas
        // sebelum handshake. Hanya jalur SSH yang punya
        // banner; mode lain dikatakan apa adanya.
        if (config.useEnhanced || config.payloadEnhanced) {
            if (isSsh || slowDnsPath) {
                onLog(
                    LogLine(
                        "Enhanced ON: banner SSH dilepas " +
                            "sebelum handshake",
                        LogKind.CYAN
                    )
                )
            } else {
                onLog(
                    LogLine(
                        "Enhanced ON tapi mode $modeName bukan " +
                            "SSH — tidak dipakai (Enhanced hanya " +
                            "melepas banner SSH)",
                        LogKind.PINK
                    )
                )
            }
        }
        if (!isSsh && !slowDnsPath &&
            config.mode != TunnelMode.OPEN_VPN &&
            config.proxyHost.isNotBlank()
        ) {
            onLog(
                LogLine(
                    "Proxy ${config.proxyHost}:${config.proxyPort} tersimpan di konfig " +
                        "tapi mode $modeName tidak memakai proxy HTTP CONNECT " +
                        "(hanya mode SSH) — koneksi jalan langsung",
                    LogKind.PINK
                )
            )
        }
        // SlowDNS mengumumkan Custom IP-nya sendiri di
        // SlowDnsEngine; mode lain non-SSH di sini.
        if (!isSsh && config.mode != TunnelMode.SLOW_DNS &&
            config.customIp.isNotBlank()
        ) {
            onLog(
                LogLine(
                    "Custom IP ${config.customIp} tersimpan di konfig tapi " +
                        "mode $modeName tidak memakainya (hanya mode SSH)",
                    LogKind.PINK
                )
            )
        }
        // Versi TLS/SNI (0.1.68): hanya lapisan TLS SSH
        // (termasuk SSH di atas SlowDNS) yang memaksanya.
        // V2Ray TLS/REALITY tidak meneruskannya ke Xray,
        // mode lain tidak membangun TLS dari config —
        // tersimpan saja, dikatakan apa adanya.
        if (config.sniVersion.isNotBlank() &&
            !((isSsh || slowDnsPath) && config.useTls)
        ) {
            onLog(
                LogLine(
                    "Versi SNI/TLS ${config.sniVersion} " +
                        "tersimpan saja — tidak dipakai mode " +
                        "$modeName" +
                        if (config.mode == TunnelMode.V2RAY) {
                            " (TLS Xray negosiasi sendiri)"
                        } else {
                            ""
                        } + ", diabaikan",
                    LogKind.PINK
                )
            )
        }
    }

    /**
     * Label metode yang jujur per mode (0.1.68): methodText
     * mentah mengklaim "TLS/SNI" juga untuk V2Ray
     * SS/WG/SOCKS5/HTTP dan mode non-SSH yang metodenya
     * hanya tersimpan. Di sini bagian yang tidak dibangun
     * engine mode ini ditandai "(tersimpan saja)"; detail
     * per field tetap di log sesudahnya.
     */
    private fun qualifiedMethodText(
        config: LuwakConfig,
        isSsh: Boolean
    ): String {
        if (isSsh || config.mode == TunnelMode.SLOW_DNS) {
            return config.methodText
        }
        if (config.mode == TunnelMode.V2RAY &&
            config.rawV2rayJson.isNotBlank()
        ) {
            return "dari JSON mentah (field metode diabaikan)"
        }
        val streamV2Ray = config.mode == TunnelMode.V2RAY &&
            config.v2rayProtocol in setOf(
                V2RayProtocol.VMESS,
                V2RayProtocol.VLESS,
                V2RayProtocol.TROJAN
            )
        val parts = listOfNotNull(
            if (config.usePayload) {
                "Payload (tersimpan saja)"
            } else {
                null
            },
            if (config.useEnhanced) {
                "Enhanced (tersimpan saja)"
            } else {
                null
            },
            if (config.useTls) {
                if (streamV2Ray && !config.v2rayReality) {
                    "TLS/SNI"
                } else if (streamV2Ray) {
                    "TLS/SNI (REALITY yang dipakai)"
                } else {
                    "TLS/SNI (tersimpan saja)"
                }
            } else {
                null
            },
            if (config.useSlowDns) {
                if (streamV2Ray) {
                    "SlowDNS"
                } else {
                    "SlowDNS (tersimpan saja)"
                }
            } else {
                null
            }
        )
        return parts.joinToString("+").ifBlank { "Standar" }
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
