package com.luwaklieuk.tunnel.service

import android.os.ParcelFileDescriptor
import com.luwaklieuk.tunnel.core.LogKind
import com.luwaklieuk.tunnel.core.LogLine

/**
 * Penerus paket TUN -> SOCKS. Interface ini titik colok
 * tun2socks native (misal hev-socks5-tunnel): implementasi
 * native membaca paket IP dari ParcelFileDescriptor TUN dan
 * meneruskannya ke SOCKS 127.0.0.1:{socksPort}.
 */
interface TunForwarder {
    fun start(
        tunFd: ParcelFileDescriptor,
        socksPort: Int,
        ipv6Tun: Boolean,
        onLog: (LogLine) -> Unit,
        socksUser: String = "",
        socksPass: String = ""
    ): Boolean
    fun stop()

    /**
     * Counter traffic native [txPackets, txBytes, rxPackets,
     * rxBytes], atau null kalau tidak tersedia (fallback NoOp /
     * native belum jalan). tx = perangkat -> tunnel (upload),
     * rx = tunnel -> perangkat (download); lihat TunnelStats.
     */
    fun stats(): LongArray? = null

    /**
     * Forwarder benar-benar masih meneruskan paket.
     * Dipakai pengawas kematian engine sesudah CONNECTED:
     * hev mati diam-diam tidak boleh meninggalkan status
     * CONNECTED kosong. Default true (NoOp tidak pernah
     * mencapai CONNECTED, start-nya gagal jujur).
     */
    fun isRunning(): Boolean = true
}

/**
 * Fallback: TIDAK meneruskan paket — jujur di log.
 * Dipakai TunForwarderFactory kalau library native hev belum
 * ter-build / tidak ada di APK. Sejak 0.1.100 start()
 * mengembalikan false dan CONNECT digagalkan jujur: TUN
 * yang menangkap trafik tanpa forwarding adalah blackhole,
 * bukan koneksi.
 */
class NoOpTunForwarder : TunForwarder {
    override fun start(
        tunFd: ParcelFileDescriptor,
        socksPort: Int,
        ipv6Tun: Boolean,
        onLog: (LogLine) -> Unit,
        socksUser: String,
        socksPass: String
    ): Boolean {
        onLog(LogLine("Packet routing needs tun2socks native (not installed yet)", LogKind.PINK))
        return false
    }
    override fun stop() { }
}
