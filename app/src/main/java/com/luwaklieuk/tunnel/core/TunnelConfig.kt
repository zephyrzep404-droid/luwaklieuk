package com.luwaklieuk.tunnel.core

import com.luwaklieuk.tunnel.BuildConfig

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
 * Log awal yang JUJUR — hanya keadaan idle, tanpa klaim sukses
 * palsu. Dulu baris-baris ini meniru gambar referensi ("Route
 * established • 28ms", "TLS handshake completed", "Status:
 * Connected") padahal belum ada koneksi sama sekali. Sekarang:
 * tidak ada latensi, TLS, route, atau "Connected" sebelum
 * CONNECT ditekan dan engine benar-benar terhubung.
 */
val sampleLogs = listOf(
    LogLine("Luwaklieuk v${BuildConfig.VERSION_NAME} ready", LogKind.NORMAL),
    LogLine("Mode: SSH Over Websocket • Port: 443", LogKind.NORMAL),
    LogLine("Sample config: SG-VIP-LUWAK.lwk (no SSH account — import a real config to connect)", LogKind.CYAN),
    LogLine("Status: Idle • Waiting for user action...", LogKind.CYAN),
    LogLine("Tap CONNECT to start the tunnel", LogKind.PINK)
)
