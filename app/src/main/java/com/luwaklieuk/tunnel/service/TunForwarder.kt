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
    )
    fun stop()

    /**
     * Counter traffic native [txPackets, txBytes, rxPackets,
     * rxBytes], atau null kalau tidak tersedia (fallback NoOp /
     * native belum jalan). tx = perangkat -> tunnel (upload),
     * rx = tunnel -> perangkat (download); lihat TunnelStats.
     */
    fun stats(): LongArray? = null
}

/**
 * Fallback: TIDAK meneruskan paket — jujur di log.
 * Dipakai TunForwarderFactory kalau library native hev belum
 * ter-build / tidak ada di APK. TUN sudah dibuka dan SOCKS
 * sudah jalan, tapi traffic sistem belum dialihkan. Jangan
 * mengira traffic aplikasi sudah lewat tunnel hanya karena
 * status CONNECTED.
 */
class NoOpTunForwarder : TunForwarder {
    override fun start(
        tunFd: ParcelFileDescriptor,
        socksPort: Int,
        ipv6Tun: Boolean,
        onLog: (LogLine) -> Unit,
        socksUser: String,
        socksPass: String
    ) {
        onLog(LogLine("TUN opened, SOCKS 127.0.0.1:$socksPort ready", LogKind.CYAN))
        onLog(LogLine("Packet routing needs tun2socks native (not installed yet)", LogKind.PINK))
    }
    override fun stop() { }
}
