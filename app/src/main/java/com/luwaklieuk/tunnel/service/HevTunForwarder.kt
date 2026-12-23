package com.luwaklieuk.tunnel.service

import android.content.Context
import android.os.ParcelFileDescriptor
import com.luwaklieuk.tunnel.core.LogKind
import com.luwaklieuk.tunnel.core.LogLine
import com.luwaklieuk.tunnel.core.SessionSecretFiles
import java.io.File

/**
 * TunForwarder beneran: hev-socks5-tunnel (native, C) lewat JNI.
 * Membaca paket IP dari TUN fd, meneruskannya sebagai koneksi
 * TCP/UDP lewat SOCKS5 127.0.0.1:{socksPort}, dan mengembalikan
 * balasannya ke TUN. Ini yang bikin traffic SEMUA aplikasi
 * lewat tunnel, bukan cuma SOCKS.
 *
 * Kalau library native belum ter-build / tidak ada di APK
 * (UnsatisfiedLinkError), start() mengembalikan false dan
 * TunForwarderFactory jatuh ke NoOpTunForwarder dengan log
 * yang jelas — app tidak crash.
 */
class HevTunForwarder(private val context: Context) : TunForwarder {

    @Volatile
    private var started = false

    override fun start(
        tunFd: ParcelFileDescriptor,
        socksPort: Int,
        ipv6Tun: Boolean,
        onLog: (LogLine) -> Unit,
        socksUser: String,
        socksPass: String
    ): Boolean {
        return try {
            val config = HevConfigBuilder.build(
                tunIpv4 = "10.8.0.2",
                mtu = 1500,
                socksPort = socksPort,
                dnsServer = "1.1.1.1",
                ipv6 = ipv6Tun,
                socksUser = socksUser,
                socksPass = socksPass
            )
            val configFile = File(
                context.filesDir, SessionSecretFiles.HEV_YAML
            ).also { SessionSecretFiles.writeOwnerOnly(it, config) }
            val ok = TProxyService.TProxyStartService(configFile.absolutePath, tunFd.fd) &&
                TProxyService.TProxyIsRunning()
            started = ok
            if (ok) {
                onLog(LogLine("tun2socks (hev) started • SOCKS 127.0.0.1:$socksPort", LogKind.CYAN))
            } else {
                onLog(LogLine("tun2socks (hev) gagal start", LogKind.PINK))
            }
            ok
        } catch (e: UnsatisfiedLinkError) {
            onLog(LogLine("tun2socks native tidak ada di APK: ${e.message}", LogKind.PINK))
            started = false
            false
        } catch (e: Exception) {
            onLog(LogLine("tun2socks (hev) error: ${e.message}", LogKind.PINK))
            started = false
            false
        }
    }

    override fun stop() {
        if (started) {
            try { TProxyService.TProxyStopService() } catch (_: Exception) { }
        }
        started = false
        // YAML berisi user/pass SOCKS sesi: jangan tinggalkan
        // kredensial basi di filesDir sesudah disconnect.
        try {
            File(context.filesDir, SessionSecretFiles.HEV_YAML).delete()
        } catch (_: Exception) { }
    }

    override fun isRunning(): Boolean {
        if (!started) return false
        return try {
            TProxyService.TProxyIsRunning()
        } catch (_: Exception) {
            false
        }
    }

    override fun stats(): LongArray? {
        return try {
            // hev mati diam-diam = statistik null (UI tampil
            // "—"), bukan angka basi yang terlihat hidup.
            if (!TProxyService.TProxyIsRunning()) {
                null
            } else {
                TProxyService.TProxyGetStats()
            }
        } catch (_: Exception) {
            null
        }
    }
}
