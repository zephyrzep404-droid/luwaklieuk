package com.luwaklieuk.tunnel.core.openvpn

/**
 * Diagnostik jalur data OpenVPN (v0.3.17): bukti HP dua
 * server VPN Gate berbeda pola sama — CONNECTED, DNS
 * timeout, download 0, KEEPALIVE_TIMEOUT ~10 detik.
 * Sebab belum terbukti, jadi batch ini mengukur, bukan
 * menebak: nilai ping/ping-restart push dan statistik
 * transport vs TUN ditampilkan apa adanya.
 */
object OpenVpnDiagnostics {

    private val pingOption =
        Regex("""\[ping]\s+(\d+)""")
    private val pingRestartOption =
        Regex("""\[ping-restart]\s+(\d+)""")

    /**
     * Alamat jaringan IPv4 dari alamat TUN + prefix, untuk
     * route subnet di Builder (referensi resmi menambah
     * route ini di tun_builder_add_address; kita dulu
     * tidak). Null bila alamat/prefix tidak valid.
     */
    fun networkAddressV4(address: String, prefix: Int): String? {
        if (prefix !in 0..32) return null
        val parts = address.split(".")
        if (parts.size != 4) return null
        var value = 0L
        for (part in parts) {
            val octet = part.toIntOrNull() ?: return null
            if (octet !in 0..255) return null
            value = (value shl 8) or octet.toLong()
        }
        val mask = if (prefix == 0) 0L else {
            (0xFFFFFFFFL shl (32 - prefix)) and 0xFFFFFFFFL
        }
        val network = value and mask
        return listOf(24, 16, 8, 0).joinToString(".") {
            ((network shr it) and 0xFF).toString()
        }
    }

    /** Nilai ping push (detik) dari baris OPTIONS core. */
    fun pingPushSec(line: String): Int? =
        pingOption.find(line)?.groupValues?.get(1)?.toIntOrNull()

    /** Nilai ping-restart push (detik) dari baris OPTIONS. */
    fun pingRestartPushSec(line: String): Int? =
        pingRestartOption.find(line)?.groupValues?.get(1)
            ?.toIntOrNull()

    /**
     * Baris ringkas statistik satu interval. Transport =
     * socket ke server, TUN = paket aplikasi. Transport
     * masuk 0 + TUN keluar naik = server/jalur tidak
     * mengembalikan; transport masuk naik + TUN masuk 0 =
     * core tidak meneruskan ke TUN.
     */
    fun statsLine(
        tunBytesIn: Long,
        tunBytesOut: Long,
        transportBytesIn: Long,
        transportBytesOut: Long,
        lastPacketReceivedMs: Long,
        nowMs: Long,
        tunErrorsIn: Long = 0,
        tunErrorsOut: Long = 0
    ): String {
        // Core mengembalikan epoch DETIK, bukan ms (bukti HP
        // v0.3.17: umur terbaca 1,7 miliar detik). Nilai di
        // bawah 10^11 diperlakukan sebagai detik.
        val lastMs = if (lastPacketReceivedMs in 1 until 100_000_000_000L) {
            lastPacketReceivedMs * 1000
        } else {
            lastPacketReceivedMs
        }
        val lastAge = if (lastMs > 0) {
            "${(nowMs - lastMs).coerceAtLeast(0) / 1000} dtk lalu"
        } else {
            "belum ada"
        }
        return "OpenVPN diagnostik data: TUN masuk " +
            "$tunBytesIn B keluar $tunBytesOut B • transport " +
            "masuk $transportBytesIn B keluar " +
            "$transportBytesOut B • error TUN masuk " +
            "$tunErrorsIn keluar $tunErrorsOut • paket " +
            "server terakhir " + lastAge
    }
}
