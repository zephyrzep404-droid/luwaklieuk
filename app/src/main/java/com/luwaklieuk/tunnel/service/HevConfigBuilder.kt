package com.luwaklieuk.tunnel.service

/**
 * Config YAML hev-socks5-tunnel (format dari conf/main.yml
 * upstream). Ditulis ke filesDir/hev-socks5-tunnel.yaml oleh
 * HevTunForwarder sebelum TProxyStartService dipanggil.
 *
 * tunnel.ipv4/ipv6 HARUS sama dengan alamat yang dipakai
 * VpnService.Builder.addAddress() di LuwakVpnService
 * (10.8.0.2, plus fd00::2 hanya mode dual-stack
 * V2Ray/SS/WG/Hysteria2; jalur SSH IPv4 saja sejak
 * 0.1.42). socks5 menunjuk ke SOCKS lokal
 * yang dibuat engine (127.0.0.1:{socksPort}, udp relay:
 * DNS UDP diteruskan SOCKS SSH sebagai DNS-over-TCP,
 * lihat SocksProxyServer).
 */
object HevConfigBuilder {
    fun build(
        tunIpv4: String,
        mtu: Int,
        socksPort: Int,
        dnsServer: String,
        ipv6: Boolean = true,
        socksUser: String = "",
        socksPass: String = ""
    ): String {
        return buildString {
            appendLine("tunnel:")
            appendLine("  name: tun0")
            appendLine("  mtu: $mtu")
            appendLine("  multi-queue: false")
            appendLine("  ipv4: $tunIpv4")
            // IPv6 hanya bila TUN memang dual-stack
            // (mode SSH/SlowDNS IPv4 saja, 0.1.42).
            if (ipv6) appendLine("  ipv6: 'fd00::2'")
            appendLine("  icmp: 'off'")
            appendLine()
            appendLine("socks5:")
            appendLine("  address: 127.0.0.1")
            appendLine("  port: $socksPort")
            appendLine("  udp: 'udp'")
            if (socksUser.isNotEmpty()) {
                appendLine("  username: '$socksUser'")
                appendLine("  password: '$socksPass'")
            }
            appendLine("  tcp-fastopen: false")
            appendLine()
            appendLine("misc:")
            appendLine("  task-stack-size: 81920")
            appendLine("  connect-timeout: 5000")
            appendLine("  read-write-timeout: 300000")
            appendLine("  log-level: warn")
            // DNS sistem diarahkan VpnService ke dnsServer;
            // query UDP/53 masuk TUN -> hev -> SOCKS UDP
            // ASSOCIATE (mode SSH: DNS-over-TCP, 0.1.30).
            appendLine("  # dns: $dnsServer (via VpnService addDnsServer)")
        }
    }
}
