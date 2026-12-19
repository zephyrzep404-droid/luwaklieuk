package com.luwaklieuk.tunnel.core

import com.luwaklieuk.tunnel.BuildConfig
import com.luwaklieuk.tunnel.core.config.JalurTerpilih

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
    val sni: String = "",
    // Proxy HTTP CONNECT mode SSH (0.1.12): ditampilkan di
    // ringkasan Home bila terisi. HomeViewModel.setActiveConfig
    // yang menyalinnya dari LuwakConfig.
    val proxyHost: String = "",
    val proxyPort: Int = 0,
    // Field ringkasan adaptif per mode (audit 0.1.10):
    val detailLabel: String = "",
    val detailValue: String = "",
    val detail2Label: String = "",
    val detail2Value: String = "",
    // Metode gabungan 0.1.23 untuk baris ringkasan Home:
    // mis. "Payload+TLS" / "Standar", plus SSH Standard/HCR.
    val methodText: String = "",
    val sshModeText: String = "",
    // Masa berlaku absolut konfig aktif (0.1.49 kartu status
    // Home); 0 = tanpa masa berlaku.
    val expiresAtEpochMs: Long = 0L,
    // Teks promo HTML konfig aktif (0.1.84 kolom PESAN
    // KONFIG Home; disalin setActiveConfig dari LuwakConfig).
    val promoHtml: String = "",
    // Ringkasan Jalur Terpilih 0.1.109 dari LuwakConfig
    // aktif (mode + lapisan aktif nyata + TCP/UDP).
    val jalur: JalurTerpilih? = null
) {
    val currentTunnelModeText: String
        get() = "Current Tunnel Mode: ${mode.engineName} • Port: $serverPort"
}

enum class LogKind { NORMAL, CYAN, PINK, GREEN }

/**
 * Satu baris log. [timestampMillis] terisi otomatis saat baris
 * dibuat (default parameter), jadi SEMUA pemanggil lama —
 * engine SSH/V2Ray, service, ViewModel — langsung punya
 * timestamp tanpa diubah satu-satu. Ditampilkan sebagai
 * "HH:mm:ss" di tab LOG / halaman Logs dan ikut tersalin
 * saat log di-copy.
 */
data class LogLine(
    val text: String,
    val kind: LogKind = LogKind.CYAN,
    val timestampMillis: Long = System.currentTimeMillis()
) {
    /** Jam pembuatan baris ini, format HH:mm:ss (24 jam). */
    val timeText: String
        get() = java.text.SimpleDateFormat("HH:mm:ss", java.util.Locale.US)
            .format(java.util.Date(timestampMillis))

    /** Baris lengkap untuk tampilan + clipboard: "HH:mm:ss teks". */
    val displayText: String
        get() = "$timeText $text"
}

/**
 * Log awal yang JUJUR — hanya keadaan idle, tanpa klaim sukses
 * palsu dan tanpa data contoh dari gambar referensi.
 *
 * Perbaikan log basi (redesign 0.1.4): dulu log awal hardcoded
 * ("Mode: SSH Over Websocket • Port: 443", "Belum ada config")
 * dan tetap tampil begitu walau config aktif sudah dimuat —
 * user melihat "Belum ada config" padahal config-nya aktif.
 * Sekarang log awal dibangun dari config aktif SEBENARNYA:
 * [config] null = memang belum ada config; [config] terisi =
 * baris config aktif yang nyata (nama file + mode + server).
 * HomeViewModel mengganti log awal ini saat config dimuat,
 * selama belum ada log aktivitas lain.
 */
fun initialLogs(config: TunnelConfig?): List<LogLine> {
    val lines = mutableListOf(
        LogLine("Luwaklieuk v${BuildConfig.VERSION_NAME} ready", LogKind.NORMAL)
    )
    if (config == null) {
        lines += LogLine(
            "Belum ada konfig — impor ekspor terbuka/link URI/.lwk atau isi manual di Konfig",
            LogKind.CYAN
        )
    } else {
        lines += LogLine(
            "Konfig aktif: ${config.fileName} • ${config.mode.label} • " +
                "${config.serverHost}:${config.serverPort}",
            LogKind.CYAN
        )
    }
    lines += LogLine("Status: diam • menunggu CONNECT", LogKind.CYAN)
    lines += LogLine("Ketuk CONNECT untuk mulai tunnel", LogKind.PINK)
    return lines
}
