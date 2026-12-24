package com.luwaklieuk.tunnel.service

/**
 * Jembatan JNI ke hev-socks5-tunnel (native tun2socks).
 *
 * Nama class + method HARUS sama persis dengan yang didaftarkan
 * hev-jni.c (PKGNAME=com/luwaklieuk/tunnel/service,
 * CLSNAME=TProxyService, lihat app/src/main/cpp/CMakeLists.txt):
 *   TProxyStartService(configPath: String, fd: Int): Boolean
 *   TProxyStopService(): Boolean
 *   TProxyIsRunning(): Boolean
 *   TProxyGetStats(): LongArray?  [txPackets, txBytes, rxPackets, rxBytes]
 *
 * hev_socks5_tunnel_main(config_path, tun_fd) jalan di thread
 * native sampai TProxyStopService() dipanggil.
 */
class TProxyService {
    companion object {
        @JvmStatic
        external fun TProxyStartService(configPath: String, fd: Int): Boolean

        @JvmStatic
        external fun TProxyStopService(): Boolean

        @JvmStatic
        external fun TProxyIsRunning(): Boolean

        @JvmStatic
        external fun TProxyGetStats(): LongArray?

        /** Tolak QUIC cepat runtime (0.2.71). */
        @JvmStatic
        external fun TProxySetQuicReject(enabled: Boolean)

        /** ICMP port-unreachable QUIC sesi ini (0.2.71). */
        @JvmStatic
        external fun TProxyGetQuicRejectedCount(): Long

        /** Tolak TCP IPv6 cepat runtime (0.2.72). */
        @JvmStatic
        external fun TProxySetIpv6TcpReject(enabled: Boolean)

        /** RST SYN TCP IPv6 sesi ini (0.2.72). */
        @JvmStatic
        external fun TProxyGetIpv6TcpRejectedCount(): Long

        init {
            System.loadLibrary("hev-socks5-tunnel")
        }
    }
}
