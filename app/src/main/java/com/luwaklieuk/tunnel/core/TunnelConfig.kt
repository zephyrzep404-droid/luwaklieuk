package com.luwaklieuk.tunnel.core

import com.luwaklieuk.tunnel.BuildConfig

/**
 * Ringkasan config yang ditampilkan di Home.
 *
 * Default: KOSONG — tidak ada config contoh. Dulu file ini
 * membawa data contoh yang disalin dari gambar referensi awal
 * (SG-VIP-LUWAK.lwk, sg-01.luwaklieuk.id, m.tiktok.com,
 * 14.25.88) dan Home menampilkannya seolah-olah itu config
 * asli. Sekarang Home mulai tanpa config sampai user mengimpor
 * config beneran (.lwk/.hc/.dtunnel) atau isi manual.
 * Nilai di sini hanya diisi dari config impor — lihat
 * HomeViewModel.setActiveConfig.
 */
data class TunnelConfig(
    val fileName: String = "",
    val protocol: String = "",
    val expiredInDays: Int? = null,
    val mode: TunnelMode = TunnelMode.SSH_WEBSOCKET,
    val port: Int = 443,
    val customIp: String = "",
    val serverHost: String = "",
    val serverPort: Int = 443,
    val payload: String = "",
    val sni: String = ""
) {
    val currentTunnelModeText: String
        get() = "Current Tunnel Mode: ${mode.engineName} • Port: $serverPort"
}

enum class LogKind { NORMAL, CYAN, PINK }

data class LogLine(val text: String, val kind: LogKind = LogKind.CYAN)

/**
 * Log awal yang JUJUR — hanya keadaan idle, tanpa klaim sukses
 * palsu dan tanpa data contoh dari gambar referensi. Dulu
 * baris-baris ini meniru gambar referensi ("Route
 * established • 28ms", "TLS handshake completed", "Status:
 * Connected") padahal belum ada koneksi sama sekali, lalu
 * ada baris "Sample config: SG-VIP-LUWAK.lwk". Sekarang:
 * tidak ada latensi, TLS, route, "Connected", atau nama
 * config contoh sebelum CONNECT ditekan dan engine
 * benar-benar terhubung.
 */
val sampleLogs = listOf(
    LogLine("Luwaklieuk v${BuildConfig.VERSION_NAME} ready", LogKind.NORMAL),
    LogLine("Mode: SSH Over Websocket • Port: 443", LogKind.NORMAL),
    LogLine("Belum ada config — import file .lwk/.hc/.dtunnel atau isi manual di Config", LogKind.CYAN),
    LogLine("Status: Idle • Waiting for user action...", LogKind.CYAN),
    LogLine("Tap CONNECT to start the tunnel", LogKind.PINK)
)
