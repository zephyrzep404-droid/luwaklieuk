package com.luwaklieuk.tunnel.core.config

import com.luwaklieuk.tunnel.core.SlowDnsRecord
import com.luwaklieuk.tunnel.core.SlowDnsType
import com.luwaklieuk.tunnel.core.TunnelMode
import com.luwaklieuk.tunnel.core.V2RayProtocol
import com.luwaklieuk.tunnel.core.V2RayTransport

/**
 * Aturan SlowDNS tempelan V2Ray (0.2.25) + batas biner
 * DNSTT terpin, sebagai fungsi murni supaya editor,
 * engine, dan unit test berkata sama persis.
 *
 * Stream DNSTT diteruskan server ke upstream yang
 * ditentukan SERVER; outbound Xray men-dial listener
 * lokal DNSTT. Karena itu tempelan ini hanya masuk akal
 * untuk VMess/VLESS/Trojan WebSocket tanpa TLS/REALITY/
 * flow — TLS di atas DNSTT tidak tembus ke upstream
 * polos, dan transport lain tidak cocok dengan stream
 * TCP tunggal DNSTT.
 */
object SlowDnsV2Ray {

    /** Masalah kombinasi V2Ray+SlowDNS, atau null bila sah. */
    fun problem(config: LuwakConfig): String? {
        if (config.mode != TunnelMode.V2RAY || !config.useSlowDns) {
            return null
        }
        if (config.rawV2rayJson.isNotBlank()) {
            return "SlowDNS tempelan tidak bisa digabung JSON " +
                "Xray mentah — kosongkan JSON mentah atau matikan " +
                "chip SlowDNS."
        }
        if (config.v2rayProtocol !in setOf(
                V2RayProtocol.VMESS,
                V2RayProtocol.VLESS,
                V2RayProtocol.TROJAN
            )
        ) {
            return "SlowDNS tempelan V2Ray hanya untuk " +
                "VMess/VLESS/Trojan — protokol " +
                "${config.v2rayProtocol.label} tidak didukung."
        }
        if (config.v2rayTransport != V2RayTransport.WEBSOCKET) {
            return "SlowDNS tempelan V2Ray wajib transport " +
                "WebSocket — transport sekarang " +
                "${config.v2rayTransport.label}."
        }
        if (config.v2rayTls || config.useTls || config.v2rayReality) {
            return "SlowDNS tempelan V2Ray wajib tanpa " +
                "TLS/REALITY — matikan TLS/SNI dan REALITY."
        }
        if (config.v2rayFlow.isNotBlank()) {
            return "SlowDNS tempelan V2Ray wajib flow kosong " +
                "(flow sekarang ${config.v2rayFlow})."
        }
        return null
    }

    /**
     * Batas biner DNSTT terpin: flag-nya hanya
     * -udp/-dot/-doh/-pubkey. Resolver TCP dan record
     * NULL/TXT eksplisit belum bisa dijalankan — pilihan
     * tersimpan, CONNECT gagal presisi (bukan diam-diam
     * diganti UDP/record bawaan).
     */
    fun pinnedClientProblem(config: LuwakConfig): String? {
        if (config.effectiveSlowDnsType == SlowDnsType.TCP) {
            return "Resolver SlowDNS TCP tersimpan, tapi client " +
                "DNSTT terpin belum mendukung DNS-over-TCP " +
                "(hanya UDP/DoH/DoT) — ganti Jenis SlowDNS " +
                "ke UDP/DoH/DoT untuk connect."
        }
        if (config.slowDnsRecord != SlowDnsRecord.AUTO) {
            return "Tipe record SlowDNS " +
                "${config.slowDnsRecord.label} tersimpan, tapi " +
                "client DNSTT terpin belum punya pilihan record " +
                "NULL/TXT — pakai Tipe Record Otomatis untuk " +
                "connect."
        }
        return null
    }
}
