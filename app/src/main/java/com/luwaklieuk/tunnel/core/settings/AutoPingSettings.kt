package com.luwaklieuk.tunnel.core.settings

import java.net.URL

/**
 * Pengaturan Auto Ping Luwaklieuk (0.1.31): ping berkala
 * lewat tunnel selama Connected, hasil selalu ditulis ke
 * log. Menggantikan ping otomatis sederhana 0.1.30
 * (toggle + interval, HTTP saja) — nilai lama dimigrasikan
 * di [AppSettingsStore.readAutoPingSettings], bukan dibuang.
 *
 * Mode:
 * - [OFF] Nonaktif: tidak ada ping sama sekali.
 * - [KEEP_ALIVE] Keep-alive: ping berkala metode terpilih
 *   lewat tunnel, hasil ke log, tidak menyentuh koneksi.
 * - [RESET] Reset: seperti Keep-alive, tapi gagal
 *   [AutoPingSettings.failThreshold] kali berturut-turut
 *   menyambung ulang tunnel otomatis (config yang sama).
 * - [AGGRESSIVE] Agresif: seperti Reset, ditambah jeda
 *   coba ulang berkala — bila sambung ulangnya sendiri
 *   gagal, dicoba lagi tiap
 *   [AutoPingSettings.retryDelaySec] detik. Semua sambung
 *   ulang dibatasi [MAX_RECONNECT_ATTEMPTS] kali berturut-
 *   turut tanpa satu ping sukses di antaranya, supaya
 *   tidak jadi loop reconnect tanpa ujung; batas tercapai
 *   ditulis jujur di log dan ping lanjut sebagai
 *   Keep-alive sampai ada ping sukses (penghitung reset).
 */
enum class AutoPingMode(val label: String, val description: String) {
    OFF(
        "Nonaktif",
        "Tidak ada ping otomatis. Tunnel dibiarkan apa adanya."
    ),
    KEEP_ALIVE(
        "Keep-alive",
        "Ping berkala lewat tunnel, hasil tampil di log. " +
            "Koneksi tidak disentuh walau ping gagal."
    ),
    RESET(
        "Reset",
        "Ping berkala; gagal mencapai ambang berturut-turut " +
            "menyambung ulang tunnel otomatis."
    ),
    AGGRESSIVE(
        "Agresif",
        "Seperti Reset, plus coba ulang berkala bila sambung " +
            "ulangnya sendiri gagal, sampai batas percobaan."
    )
}

/**
 * Metode ping — semuanya LEWAT tunnel (SOCKS lokal, atau
 * TUN langsung untuk OpenVPN), bukan jalur jaringan asli:
 * - [STUN]: STUN Binding Request UDP ke target STUN.
 *   Butuh UDP umum: jalan di V2Ray/Shadowsocks/WireGuard/
 *   Hysteria2/OpenVPN. Mode SSH + SlowDNS hanya
 *   meneruskan DNS (UDP port 53), jadi STUN di sana gagal
 *   jujur di log — tidak pura-pura sukses.
 * - [DNS]: query DNS A host URL ke server DNS config
 *   (UDP port 53, jalan juga di mode SSH).
 * - [TCP]: TCP connect ke host:port URL.
 * - [HTTP]: HTTP(S) GET ke URL, baris status dibaca.
 */
enum class AutoPingMethod(val label: String) {
    STUN("STUN"),
    DNS("DNS"),
    TCP("TCP"),
    HTTP("HTTP")
}

/** Batas sambung ulang berturut-turut tanpa ping sukses. */
const val AUTO_PING_MAX_RECONNECT_ATTEMPTS = 5

data class AutoPingSettings(
    val mode: AutoPingMode = AutoPingMode.KEEP_ALIVE,
    val method: AutoPingMethod = AutoPingMethod.HTTP,
    val stunHost: String = DEFAULT_STUN_HOST,
    val stunPort: Int = DEFAULT_STUN_PORT,
    val url: String = DEFAULT_URL,
    val intervalSec: Int = DEFAULT_INTERVAL_SEC,
    val timeoutSec: Int = DEFAULT_TIMEOUT_SEC,
    val failThreshold: Int = DEFAULT_FAIL_THRESHOLD,
    val retryDelaySec: Int = DEFAULT_RETRY_DELAY_SEC,
    /** Tampilkan baris laporan Auto Ping + kecepatan di log. */
    val showReportInLog: Boolean = true
) {
    /** Nilai dirapikan ke rentang aman; teks di-trim. */
    fun sanitized(): AutoPingSettings = copy(
        stunHost = stunHost.trim().ifBlank { DEFAULT_STUN_HOST },
        stunPort = stunPort.coerceIn(1, 65535),
        url = url.trim().ifBlank { DEFAULT_URL },
        intervalSec = intervalSec.coerceIn(MIN_INTERVAL_SEC, MAX_INTERVAL_SEC),
        timeoutSec = timeoutSec.coerceIn(MIN_TIMEOUT_SEC, MAX_TIMEOUT_SEC),
        failThreshold = failThreshold.coerceIn(1, MAX_FAIL_THRESHOLD),
        retryDelaySec = retryDelaySec.coerceIn(
            MIN_RETRY_DELAY_SEC, MAX_RETRY_DELAY_SEC
        )
    )

    /**
     * Alasan pengaturan tidak bisa disimpan, atau null bila
     * sah. Dipakai layar Pengaturan sebelum simpan — nilai
     * rusak tidak pernah sampai ke service.
     */
    fun validationProblem(): String? {
        if (stunHost.isBlank() || stunHost.any { it.isWhitespace() }) {
            return "Target STUN harus host tanpa spasi " +
                "(mis. $DEFAULT_STUN_HOST)"
        }
        if (stunPort !in 1..65535) {
            return "Port STUN harus 1-65535"
        }
        val parsed = try {
            URL(url.trim())
        } catch (_: Exception) {
            return "URL tidak valid (mis. $DEFAULT_URL)"
        }
        if (parsed.protocol != "http" && parsed.protocol != "https") {
            return "URL harus http:// atau https://"
        }
        if (parsed.host.isNullOrBlank()) {
            return "URL harus punya host (mis. $DEFAULT_URL)"
        }
        if (intervalSec !in MIN_INTERVAL_SEC..MAX_INTERVAL_SEC) {
            return "Interval harus $MIN_INTERVAL_SEC-$MAX_INTERVAL_SEC detik"
        }
        if (timeoutSec !in MIN_TIMEOUT_SEC..MAX_TIMEOUT_SEC) {
            return "Batas waktu harus $MIN_TIMEOUT_SEC-$MAX_TIMEOUT_SEC detik"
        }
        if (failThreshold !in 1..MAX_FAIL_THRESHOLD) {
            return "Ambang kegagalan harus 1-$MAX_FAIL_THRESHOLD kali"
        }
        if (retryDelaySec !in MIN_RETRY_DELAY_SEC..MAX_RETRY_DELAY_SEC) {
            return "Jeda coba ulang harus " +
                "$MIN_RETRY_DELAY_SEC-$MAX_RETRY_DELAY_SEC detik"
        }
        return null
    }

    /** Target aktif sesuai metode, untuk baris laporan log. */
    fun targetLabel(): String = when (method) {
        AutoPingMethod.STUN -> "$stunHost:$stunPort"
        AutoPingMethod.DNS, AutoPingMethod.HTTP ->
            runCatching { URL(url.trim()).host }
                .getOrNull()?.ifBlank { null } ?: url.trim()
        AutoPingMethod.TCP -> runCatching {
            val parsed = URL(url.trim())
            val port = if (parsed.port > 0) parsed.port
                else if (parsed.protocol == "https") 443 else 80
            "${parsed.host}:$port"
        }.getOrDefault(url.trim())
    }

    /** Ringkasan satu baris untuk log/drawer. */
    fun summary(): String =
        "${mode.label} • ${method.label} • tiap ${intervalSec} dtk"

    companion object {
        const val DEFAULT_STUN_HOST = "stun.cloudflare.com"
        const val DEFAULT_STUN_PORT = 3478
        const val DEFAULT_URL = "https://www.google.com"
        const val DEFAULT_INTERVAL_SEC = 10
        const val DEFAULT_TIMEOUT_SEC = 5
        const val DEFAULT_FAIL_THRESHOLD = 3
        const val DEFAULT_RETRY_DELAY_SEC = 10

        const val MIN_INTERVAL_SEC = 3
        const val MAX_INTERVAL_SEC = 300
        const val MIN_TIMEOUT_SEC = 1
        const val MAX_TIMEOUT_SEC = 30
        const val MAX_FAIL_THRESHOLD = 20
        const val MIN_RETRY_DELAY_SEC = 3
        const val MAX_RETRY_DELAY_SEC = 300
    }
}
