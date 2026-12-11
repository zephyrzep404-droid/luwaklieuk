package com.luwaklieuk.tunnel.core

/** Mode tunneling yang ditampilkan di Home. Belum ada implementasi koneksi. */
enum class TunnelMode(val label: String) {
    SSH_WEBSOCKET("SSH + Websocket"),
    V2RAY("V2Ray"),
    UDP_CUSTOM("UDP Custom"),
    SLOW_DNS("SlowDNS"),
    OPEN_VPN("OpenVPN"),
    PSIPHON("Psiphon")
}
