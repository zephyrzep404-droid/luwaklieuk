package com.luwaklieuk.tunnel.core.ssh

/**
 * Kebijakan probe forwarding SSH (point 1 audit v0.2.44):
 * auth SSH berhasil TIDAK cukup untuk CONNECTED — server
 * bisa menolak TCP forwarding (direct-tcpip) sehingga
 * status hijau tapi internet mati. SshTunnelEngine
 * membuktikan forwarding lewat SOCKS lokal (HTTP, cadangan
 * DNS-over-TCP lewat SOCKS UDP) SEBELUM Started, pola yang
 * sama dengan probe Xray/Hysteria2.
 *
 * File ini logika murni (tanpa Android/socket) supaya bisa
 * di-unit-test: pilihan timeout, server DNS probe, vonis
 * hasil, dan teks gagal jujur. Eksekusi socket-nya di
 * ConnectivityTest, pemanggilnya SshTunnelEngine — jadi
 * keempat mode SSH dan SlowDNS (runner SSH internalnya
 * subclass SshTunnelEngine) semuanya terprobe.
 */
object SshForwardingProbe {

    /**
     * Timeout per socket probe. Harus di atas timeout
     * channel direct-tcpip SocksProxyServer (10 detik),
     * kalau tidak channel yang lambat tapi sehat divonis
     * mati. SlowDNS berjalan di atas tunnel DNS yang
     * lambat, jadi batasnya lebih longgar — tetap terbatas
     * dan bisa dibatalkan user (stop() menutup SOCKS +
     * sesi SSH, probe ikut gagal).
     */
    fun timeoutMs(slowDns: Boolean): Int =
        if (slowDns) 30_000 else 15_000

    /**
     * Server DNS untuk probe cadangan: DNS konfig bila IPv4
     * literal valid, selain itu 1.1.1.1 (pola probe
     * Xray/Hysteria2). Hostname tidak dipakai: probe tidak
     * boleh bergantung resolusi DNS di luar tunnel.
     */
    fun dnsServerFor(configDns: String): String {
        val candidate = configDns.trim()
        return if (isIpv4Literal(candidate)) candidate else "1.1.1.1"
    }

    private fun isIpv4Literal(value: String): Boolean {
        val parts = value.split('.')
        return parts.size == 4 && parts.all { part ->
            part.isNotEmpty() && part.length <= 3 &&
                part.all { it.isDigit() } &&
                (part.toIntOrNull() ?: -1) in 0..255
        }
    }

    /** Vonis probe dari hasil HTTP dan DNS cadangan. */
    enum class Verdict {
        /** HTTP lolos: forwarding TCP terbukti penuh. */
        HTTP_OK,

        /**
         * HTTP gagal tapi DNS lewat tunnel lolos:
         * forwarding terbukti, port 80/host probe mungkin
         * diblokir — CONNECTED dengan catatan jujur.
         */
        DNS_OK_HTTP_FAILED,

        /** Keduanya gagal: forwarding tidak terbukti. */
        FAILED
    }

    fun verdict(httpOk: Boolean, dnsOk: Boolean): Verdict = when {
        httpOk -> Verdict.HTTP_OK
        dnsOk -> Verdict.DNS_OK_HTTP_FAILED
        else -> Verdict.FAILED
    }

    /**
     * Alasan gagal jujur saat forwarding tidak terbukti.
     * Tidak mengklaim pasti forwarding ditolak: host probe
     * dan DNS bisa saja diblokir konfig/server — dua
     * kemungkinan disebut, CONNECT tetap dibatalkan supaya
     * tidak tampil CONNECTED palsu.
     */
    fun failureReason(
        modeName: String,
        httpDetail: String,
        dnsDetail: String
    ): String =
        "Auth SSH OK tapi forwarding tidak terbukti jalan " +
            "di $modeName ($httpDetail; $dnsDetail) — " +
            "CONNECT dibatalkan agar tidak tampil CONNECTED " +
            "palsu. Server/akun mungkin menolak TCP " +
            "forwarding, atau host probe dan DNS diblokir " +
            "konfig/server; periksa akun masih aktif dan " +
            "forwarding diizinkan, atau coba server lain."
}
