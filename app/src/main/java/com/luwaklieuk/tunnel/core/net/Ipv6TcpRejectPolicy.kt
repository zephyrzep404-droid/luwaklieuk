package com.luwaklieuk.tunnel.core.net

/**
 * Kebijakan Tolak TCP IPv6 cepat (0.2.72): SYN TCP IPv6
 * dijawab RST seketika di TUN supaya Chrome langsung
 * memakai IPv4 (Happy Eyeballs), alih-alih reset di
 * tengah koneksi sesudah lwIP menjawab SYN-ACK lalu
 * SOCKS menolak IPv6 (ERR_CONNECTION_RESET, bukti HP
 * conk 2026-12-24: TCP IPv6 ditolak 52x, DNS aman hidup
 * reset, DNS aman mati browsing bisa).
 *
 * Hanya jalur SSH/SlowDNS (blackhole IPv6, IPv6 tidak
 * bisa diteruskan dan tidak bocor ke jaringan asli).
 * Mode dual-stack tidak disentuh. Murni tanpa Android
 * supaya bisa diuji unit.
 */
object Ipv6TcpRejectPolicy {

    fun shouldReject(
        settingEnabled: Boolean,
        isSshPath: Boolean
    ): Boolean = settingEnabled && isSshPath
}
