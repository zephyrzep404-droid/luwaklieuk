package com.luwaklieuk.tunnel.core

/**
 * Konfigurasi aktif yang ditampilkan di Home.
 * Ini hanya data contoh untuk UI — bukan kredensial asli.
 */
data class TunnelConfig(
    val fileName: String = "SG-VIP-LUWAK.lwk",
    val protocol: String = "SSH + WS",
    val expiredInDays: Int = 12,
    val mode: TunnelMode = TunnelMode.SSH_WEBSOCKET,
    val port: Int = 443,
    val customIp: String = "14.25.88 (Tunnel) (Telkomsel, ID)"
) {
    val currentTunnelModeText: String
        get() = "Current Tunnel Mode: SSH Over Websocket • Port: $port"
}

val sampleLogs = listOf(
    "[02:24:01] Luwaklieuk v8.1.5-AIO Tunnel",
    "[02:24:02] Core initialized • Mode: SSH Over Websocket",
    "[02:24:03] Payload loaded: Custom HTTP Header (m.tiktok.com)",
    "[02:24:04] Ready to connect to Singapore 01 (32 ms)",
    "[02:24:04] Handshake initialized... waiting for server response",
    "[02:24:05] Status: Idle • Waiting for user action...",
    "[02:24:06] TLS handshake completed • Cipher: AES-256-GCM",
    "[02:24:07] Route established • latency: 28ms"
)
