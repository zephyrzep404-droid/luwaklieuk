package com.luwaklieuk.tunnel.service

/**
 * Config YAML hev-socks5-tunnel (format dari conf/main.yml
 * upstream). Ditulis ke filesDir/hev-socks5-tunnel.yaml oleh
 * HevTunForwarder sebelum TProxyStartService dipanggil.
 *
 * tunnel.ipv4 HARUS sama dengan alamat yang dipakai
 * VpnService.Builder.addAddress() di LuwakVpnService
 * (10.8.0.2). socks5 menunjuk ke SOCKS lokal yang dibuat
 * engine (127.0.0.1:{socksPort}, udp relay).
 */
object HevConfigBuilder {
    fun build(
        tunIpv4: String,
        mtu: Int,
        socksPort: Int,
        dnsServer: String
    ): String {
        return buildString {
            appendLine("tunnel:")
            appendLine("  name: tun0")
            appendLine("  mtu: $mtu")
            appendLine("  multi-queue: false")
            appendLine("  ipv4: $tunIpv4")
            appendLine("  icmp: 'off'")
            appendLine()
            appendLine("socks5:")
            appendLine("  address: 127.0.0.1")
            appendLine("  port: $socksPort")
            appendLine("  udp: 'udp'")
            appendLine("  tcp-fastopen: false")
            appendLine()
            appendLine("misc:")
            appendLine("  task-stack-size: 81920")
            appendLine("  connect-timeout: 5000")
            appendLine("  read-write-timeout: 300000")
            appendLine("  log-level: warn")
            // DNS sistem sudah diarahkan VpnService ke dnsServer;
            // hev meneruskan query DNS (UDP/53) lewat SOCKS relay.
            appendLine("  # dns: $dnsServer (via VpnService addDnsServer)")
        }
    }
}
