package com.luwaklieuk.tunnel.core

/**
 * Mode tunneling di menu Home — gaya Luwaklieuk, cara kerja ala HTTP Custom.
 * Setiap mode punya engine sendiri di core/mode/, tapi alur log-nya sama.
 */
enum class TunnelMode(
    val label: String,
    val engineName: String,
    val defaultPort: Int,
    val needsPayload: Boolean
) {
    SSH_WEBSOCKET("SSH + Websocket", "SSH Over Websocket", 443, true),
    V2RAY("V2Ray", "V2Ray", 443, false),
    UDP_CUSTOM("UDP Custom", "UDP Custom", 443, false),
    SLOW_DNS("SlowDNS", "SlowDNS", 53, false),
    OPEN_VPN("OpenVPN", "OpenVPN", 1194, false),
    PSIPHON("Psiphon", "Psiphon", 443, false)
}
