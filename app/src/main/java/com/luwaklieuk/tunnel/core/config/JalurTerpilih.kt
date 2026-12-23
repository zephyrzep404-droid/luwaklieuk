package com.luwaklieuk.tunnel.core.config

import com.luwaklieuk.tunnel.core.SlowDnsType
import com.luwaklieuk.tunnel.core.SshMode
import com.luwaklieuk.tunnel.core.TunnelMode
import com.luwaklieuk.tunnel.core.V2RayProtocol
import com.luwaklieuk.tunnel.core.V2RayTransport

/**
 * Ringkasan "Jalur Terpilih" satu baris (0.1.109, mock
 * disetujui conk): mode + lapisan yang BENAR-BENAR akan
 * jalan + lencana TCP/UDP, ditampilkan di Home (bawah
 * kartu status) dan editor (bawah kotak keterangan mode,
 * berubah langsung saat chip diketuk).
 *
 * Aturan jujur: lapisan tersimpan-saja TIDAK ditulis
 * sebagai aktif — mis. transport/TLS V2Ray untuk
 * sub-protokol non-stream (SS/WG/SOCKS5/HTTP) tidak
 * disebut, metode gabungan non-SSH tidak disebut.
 * UDP Custom & Psiphon tetap "mesin belum tersedia",
 * badge-nya pun "belum tersedia" (0.2.40 point 7),
 * bukan TCP/UDP seolah mesinnya jalan. Badge mengikuti
 * transport nyata di kabel: V2Ray Hysteria2 (QUIC) dan
 * transport mKCP itu UDP, WireGuard UDP, Shadowsocks
 * TCP (UDP lewat UoT di atas TCP), SlowDNS mengikuti
 * jenis resolver efektif (UDP vs TCP/DoH/DoT).
 */
data class JalurTerpilih(
    val modeText: String,
    val layersText: String,
    val protocolBadge: String,
    val engineReady: Boolean,
    // Status verifikasi sertifikat TLS (0.1.111), kosong
    // bila jalur ini tidak memakai TLS SSH.
    val certText: String = ""
)

/** Teks sertifikat TLS SSH; cermin wrapTls+InsecureGate. */
private fun LuwakConfig.tlsCertText(): String {
    val host = serverHost.trim()
    val sniEfektif = sni.trim().ifBlank { host }
    return when {
        allowInsecure ->
            "Sertifikat: verifikasi OFF (allowInsecure)"
        sniEfektif.equals(host, ignoreCase = true) &&
            !host.contains(':') &&
            !host.matches(
                Regex("\\d{1,3}(\\.\\d{1,3}){3}")
            ) &&
            InsecureGate.isValidSniHostname(sniEfektif) ->
            "Sertifikat: rantai CA sistem + " +
                "hostname terverifikasi"
        else ->
            "Sertifikat: rantai CA sistem, hostname " +
                "TIDAK terverifikasi (peringatan saat " +
                "CONNECT)"
    }
}

fun LuwakConfig.jalurTerpilih(): JalurTerpilih = when (mode) {
    TunnelMode.SSH_DIRECT,
    TunnelMode.SSH_WEBSOCKET,
    TunnelMode.SSH_SSL_TLS,
    TunnelMode.SSH_PAYLOAD -> {
        val layers = listOfNotNull(
            if (sshMode == SshMode.HCR) "HCR" else null,
            if (proxyHost.isNotBlank()) {
                "Proxy " + proxyScheme.ifBlank { "http" }
                    .uppercase()
            } else {
                null
            },
            if (useSlowDns) "SlowDNS" else null,
            // Antrean 2 pilihan A (0.2.8): engine SSH
            // SSL/TLS selalu mencoba payload otomatis
            // (retry maks 6), jadi Jalur menyebutnya
            // jujur — bukan "stunnel polos". Perilaku
            // koneksi tidak diubah.
            if (mode == TunnelMode.SSH_SSL_TLS) {
                "TLS/SNI + Payload otomatis"
            } else if (useTls) {
                "TLS/SNI"
            } else {
                null
            },
            if (usePayload &&
                mode != TunnelMode.SSH_SSL_TLS
            ) {
                "Payload"
            } else {
                null
            },
            if (useEnhanced &&
                mode != TunnelMode.SSH_SSL_TLS
            ) {
                "Enhanced"
            } else {
                null
            }
        )
        JalurTerpilih(
            modeText = mode.label,
            layersText = layers.joinToString(" + "),
            protocolBadge = if (useSlowDns &&
                effectiveSlowDnsType == SlowDnsType.UDP
            ) {
                "UDP"
            } else {
                "TCP"
            },
            engineReady = true,
            certText = if (useTls ||
                mode == TunnelMode.SSH_SSL_TLS
            ) {
                tlsCertText()
            } else {
                ""
            }
        )
    }
    TunnelMode.V2RAY -> {
        if (rawV2rayJson.isNotBlank()) {
            JalurTerpilih(
                modeText = "V2Ray",
                layersText = "Raw JSON",
                protocolBadge = "TCP/UDP",
                engineReady = true
            )
        } else {
            val stream = v2rayProtocol in setOf(
                V2RayProtocol.VMESS,
                V2RayProtocol.VLESS,
                V2RayProtocol.TROJAN
            )
            val layers = if (stream) {
                listOfNotNull(
                    if (useSlowDns) {
                        "SlowDNS · " +
                            effectiveSlowDnsType.label
                    } else {
                        null
                    },
                    if (v2rayReality) {
                        "REALITY"
                    } else if (v2rayTls || useTls) {
                        "TLS"
                    } else {
                        null
                    }
                )
            } else {
                emptyList()
            }
            JalurTerpilih(
                modeText = if (stream) {
                    "V2Ray · ${v2rayProtocol.label} · " +
                        v2rayTransport.label
                } else {
                    "V2Ray · ${v2rayProtocol.label}"
                },
                layersText = layers.joinToString(" + "),
                // 0.2.40 point 7: Hysteria2 (QUIC) dan
                // mKCP berjalan di atas UDP, bukan TCP.
                // mKCP hanya nyata untuk protokol stream
                // (transport tersimpan protokol lain tidak
                // dibangun streamSettings-nya).
                // H1 point 4: Hysteria2 di dalam V2Ray
                // selalu ditolak core — badge jujur
                // "belum tersedia", bukan UDP seolah siap.
                protocolBadge = if (
                    v2rayProtocol ==
                        V2RayProtocol.HYSTERIA2
                ) {
                    "belum tersedia"
                } else if (
                    v2rayProtocol ==
                        V2RayProtocol.WIREGUARD ||
                    (stream &&
                        v2rayTransport ==
                            V2RayTransport.MKCP) ||
                    (useSlowDns &&
                        effectiveSlowDnsType ==
                            SlowDnsType.UDP)
                ) {
                    "UDP"
                } else {
                    "TCP"
                },
                engineReady = v2rayProtocol !=
                    V2RayProtocol.HYSTERIA2
            )
        }
    }
    TunnelMode.SLOW_DNS -> JalurTerpilih(
        modeText = mode.label,
        layersText = "DNSTT + SSH · " +
            effectiveSlowDnsType.label,
        protocolBadge = if (
            effectiveSlowDnsType == SlowDnsType.UDP
        ) {
            "UDP"
        } else {
            "TCP"
        },
        engineReady = true,
        // 0.2.39 point 5: SlowDNS+TLS menampilkan
        // status sertifikat yang sama seperti SSH.
        certText = if (useTls) tlsCertText() else ""
    )
    TunnelMode.OPEN_VPN -> JalurTerpilih(
        modeText = mode.label,
        layersText = "Profil .ovpn",
        // Proto efektif dari parser bersama: baris
        // proto, token proto di remote, tcp-client
        // dinormalisasi, tidak ditulis = bawaan udp.
        protocolBadge = if (
            OpenVpn.parse(rawOvpnConfig)
                .effectiveProto == "tcp"
        ) {
            "TCP"
        } else {
            "UDP"
        },
        engineReady = true
    )
    TunnelMode.SHADOWSOCKS -> JalurTerpilih(
        modeText = mode.label,
        layersText = if (ssPlugin.isNotBlank()) {
            "plugin belum didukung"
        } else {
            v2rayMethod
        },
        // Tanpa plugin: TCP (UDP lewat UoT). Plugin
        // SIP003 tidak didukung core -> badge jujur
        // "belum tersedia", bukan TCP.
        protocolBadge = if (ssPlugin.isBlank()) {
            "TCP"
        } else {
            "belum tersedia"
        },
        engineReady = ssPlugin.isBlank()
    )
    TunnelMode.WIREGUARD -> JalurTerpilih(
        modeText = mode.label,
        layersText = "",
        protocolBadge = "UDP",
        engineReady = true
    )
    TunnelMode.HYSTERIA2 -> JalurTerpilih(
        modeText = mode.label,
        layersText = if (hysteriaObfsType.isNotBlank()) {
            "Obfs " + hysteriaObfsType.replaceFirstChar {
                it.uppercase()
            }
        } else {
            ""
        },
        protocolBadge = "UDP",
        engineReady = true
    )
    TunnelMode.UDP_CUSTOM -> JalurTerpilih(
        modeText = mode.label,
        layersText = "mesin belum tersedia",
        protocolBadge = "belum tersedia",
        engineReady = false
    )
    TunnelMode.PSIPHON -> JalurTerpilih(
        modeText = mode.label,
        layersText = "mesin belum tersedia",
        protocolBadge = "belum tersedia",
        engineReady = false
    )
}
