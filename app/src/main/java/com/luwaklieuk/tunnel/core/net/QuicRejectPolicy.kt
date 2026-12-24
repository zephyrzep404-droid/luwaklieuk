package com.luwaklieuk.tunnel.core.net

/**
 * Kebijakan Tolak QUIC cepat (0.2.71): paket UDP 443
 * dijawab ICMP port-unreachable di TUN supaya Chrome
 * langsung jatuh ke TCP, alih-alih menunggu paket yang
 * dibuang diam-diam saat server SSH tanpa UDPGW.
 *
 * - AUTO (bawaan): hanya jalur SSH/SlowDNS dan hanya
 *   sesudah UDPGW terbukti tidak tersedia di sesi ini.
 *   Server ber-UDPGW meneruskan QUIC normal.
 * - ALWAYS: jalur SSH/SlowDNS sejak TUN naik, untuk
 *   tes A/B atau server UDPGW-nya ada tapi QUIC tetap
 *   bermasalah.
 * - OFF: perilaku lama (QUIC dibuang diam-diam).
 *
 * Mode non-SSH tidak pernah ditolak di sini: core
 * V2Ray/Hysteria2/OpenVPN menangani UDP sendiri.
 * Murni tanpa Android supaya bisa diuji unit.
 */
object QuicRejectPolicy {
    const val AUTO = "AUTO"
    const val ALWAYS = "ALWAYS"
    const val OFF = "OFF"

    fun sanitized(value: String?): String =
        when (value) {
            ALWAYS, OFF -> value
            else -> AUTO
        }

    /**
     * [udpGwAvailable] null = belum terbukti apa-apa
     * (belum ada paket UDP non-DNS / connect UDPGW belum
     * selesai); AUTO menunggu bukti gagal dulu, jujur
     * tidak mengklaim aktif sejak paket pertama.
     */
    fun shouldReject(
        setting: String,
        isSshPath: Boolean,
        udpGwAvailable: Boolean?
    ): Boolean {
        if (!isSshPath) return false
        return when (sanitized(setting)) {
            ALWAYS -> true
            OFF -> false
            else -> udpGwAvailable == false
        }
    }
}
