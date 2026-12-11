package com.luwaklieuk.tunnel.core

/**
 * Konfigurasi aktif yang ditampilkan di Home.
 * Ini hanya data contoh untuk UI — bukan kredensial asli.
 * Teks di bawah disalin persis dari gambar referensi awal.
 */
data class TunnelConfig(
    val fileName: String = "SG-VIP-LUWAK.lwk",
    val protocol: String = "SSH + WS",
    val expiredInDays: Int = 12,
    val mode: TunnelMode = TunnelMode.SSH_WEBSOCKET,
    val port: Int = 443,
    val customIp: String = "14.25.88 (Tunnel) (Telkomsel, ID)",
    val serverHost: String = "sg-01.luwaklieuk.id",
    val serverPort: Int = 443,
    val payload: String = "GET / HTTP/1.1[crlf]Host: m.tiktok.com[crlf][crlf]",
    val sni: String = "m.tiktok.com"
) {
    val currentTunnelModeText: String
        get() = "Current Tunnel Mode: ${mode.engineName} • Port: $serverPort"
}

enum class LogKind { NORMAL, CYAN, PINK }

data class LogLine(val text: String, val kind: LogKind = LogKind.CYAN)

/**
 * Log persis dari gambar referensi, termasuk urutannya yang
 * tidak kronologis di bagian bawah (TLS/Route muncul setelah
 * latency, lalu Status Idle pink di baris terakhir).
 * Baris 1-2 putih (NORMAL), sisanya cyan, terakhir pink.
 */
val sampleLogs = listOf(
    LogLine("[02:24:01] Luwaklieuk v8.1.5-AIO Tunnel", LogKind.NORMAL),
    LogLine("[02:24:02] Core initialized • Mode: SSH Over Websocket", LogKind.NORMAL),
    LogLine("[02:24:03] Payload loaded: Custom HTTP Header (m.tiktok.com)", LogKind.CYAN),
    LogLine("[02:24:04] Ready to connect to Singapore 01 (32 ms)", LogKind.CYAN),
    LogLine("[02:24:04] Handshake initialized... waiting for server response", LogKind.CYAN),
    LogLine("[02:24:05] Status: Idle • Waiting for user action...", LogKind.CYAN),
    LogLine("[02:24:07] latency 28ms", LogKind.CYAN),
    LogLine("[02:24:06] TLS handshake completed • Cipher: AES-256-GCM", LogKind.CYAN),
    LogLine("[02:24:07] Route established • latency: 28ms", LogKind.CYAN),
    LogLine("[02:24:05] Status: Idle • Waiting for user action...", LogKind.PINK)
)
