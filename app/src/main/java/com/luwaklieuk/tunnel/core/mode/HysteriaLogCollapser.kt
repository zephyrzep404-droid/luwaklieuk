package com.luwaklieuk.tunnel.core.mode

import com.luwaklieuk.tunnel.core.LogKind
import com.luwaklieuk.tunnel.core.LogLine

/**
 * Perapian log subprocess Hysteria2 (v0.3.14).
 *
 * Bukti HP 2026-12-28: sesi Hysteria2 yang sehat
 * (TERHUBUNG + Chrome/YouTube aman) membanjiri log
 * lengkap dengan puluhan baris WARN berulang dari
 * client: SOCKS5 TCP error "no IPv4 address available"
 * (tujuan IPv6 ditolak server IPv4, aplikasi jatuh ke
 * IPv4) dan "connection reset by peer" (aplikasi
 * mencoba lagi). Semua baris diteruskan apa adanya,
 * jadi log terlihat aneh/menakutkan padahal tunnel
 * jalan.
 *
 * Aturan ringkas di sini, murni tanpa Android supaya
 * bisa diuji unit:
 * - Baris pertama tiap jenis WARN tampil apa adanya
 *   (detail asli tidak hilang).
 * - Ulangan sesudahnya ditahan dan diringkas jadi satu
 *   baris hitungan tiap [SUMMARY_EVERY] kejadian atau
 *   [SUMMARY_AFTER_MS] sejak ringkasan terakhir jenis
 *   itu, mana yang duluan saat baris berikutnya datang.
 * - [flush] mengeluarkan hitungan tertahan saat proses
 *   berhenti/stream berakhir, supaya tidak ada kejadian
 *   yang hilang diam-diam dari log.
 * - Baris fatal/auth/connected to server TIDAK pernah
 *   diringkas atau ditahan: ringkasan tertahan
 *   dikeluarkan dulu, lalu baris itu tampil segera.
 *
 * Baris ringkasan sengaja tidak memakai prefix esensial
 * LogCompactor.miniText, jadi Panel Log Mini tetap hanya
 * connecting/TERHUBUNG/IP/ping/failure; ringkasan hanya
 * hidup di log lengkap.
 */
class HysteriaLogCollapser {

    enum class WarnKind { NO_IPV4, RESET, OTHER_SOCKS }

    private class KindState {
        var firstShown: Boolean = false
        var pending: Int = 0
        var lastSummaryMs: Long = 0L
    }

    private val states = WarnKind.values().associateWith { KindState() }

    /**
     * Klasifikasi satu baris mentah subprocess (sudah
     * di-redact secret oleh pemanggil). Null = bukan WARN
     * berulang yang boleh diringkas (termasuk fatal,
     * authentication error, connected to server, dan
     * baris info biasa).
     */
    fun classify(line: String): WarnKind? {
        val lower = line.lowercase()
        if ("fatal" in lower ||
            "authentication error" in lower ||
            "connected to server" in lower ||
            "failed to initialize" in lower
        ) {
            return null
        }
        if ("socks5 tcp error" !in lower) return null
        return when {
            "no ipv4 address available" in lower ->
                WarnKind.NO_IPV4
            "connection reset by peer" in lower ->
                WarnKind.RESET
            else -> WarnKind.OTHER_SOCKS
        }
    }

    /**
     * Tawarkan satu baris mentah; kembalikan baris log
     * yang harus ditampilkan sekarang (bisa kosong bila
     * baris ditahan sebagai hitungan, bisa lebih dari
     * satu bila ringkasan tertahan dikeluarkan sebelum
     * baris penting).
     */
    fun offer(line: String, nowMs: Long): List<LogLine> {
        val kind = classify(line)
        if (kind == null) {
            // Baris penting/info: keluarkan hitungan
            // tertahan dulu supaya urutan log jujur,
            // lalu baris ini segera.
            val out = flush().toMutableList()
            val logKind = if (
                line.contains("error", ignoreCase = true) ||
                line.contains("fatal", ignoreCase = true)
            ) LogKind.PINK else LogKind.NORMAL
            out.add(LogLine("Hysteria: $line", logKind))
            return out
        }
        val state = states.getValue(kind)
        if (!state.firstShown) {
            state.firstShown = true
            state.lastSummaryMs = nowMs
            return listOf(LogLine("Hysteria: $line", LogKind.PINK))
        }
        state.pending += 1
        val dueByCount = state.pending >= SUMMARY_EVERY
        val dueByTime = nowMs - state.lastSummaryMs >=
            SUMMARY_AFTER_MS
        if (!dueByCount && !dueByTime) return emptyList()
        val summary = summaryLine(kind, state.pending)
        state.pending = 0
        state.lastSummaryMs = nowMs
        return listOf(summary)
    }

    /** Ringkasan akhir untuk semua hitungan tertahan. */
    fun flush(): List<LogLine> {
        val out = mutableListOf<LogLine>()
        for (kind in WarnKind.values()) {
            val state = states.getValue(kind)
            if (state.pending > 0) {
                out.add(summaryLine(kind, state.pending))
                state.pending = 0
            }
        }
        return out
    }

    private fun summaryLine(kind: WarnKind, count: Int): LogLine {
        val text = when (kind) {
            WarnKind.NO_IPV4 ->
                "Hysteria2: $count koneksi tujuan IPv6 " +
                    "ditolak server (tanpa IPv4) — " +
                    "aplikasi jatuh ke IPv4 (diringkas)"
            WarnKind.RESET ->
                "Hysteria2: $count koneksi diputus di " +
                    "tengah jalan (connection reset) — " +
                    "aplikasi mencoba lagi (diringkas)"
            WarnKind.OTHER_SOCKS ->
                "Hysteria2: $count error SOCKS5 TCP " +
                    "lain dari client (diringkas, detail " +
                    "baris pertama di atas)"
        }
        return LogLine(text, LogKind.NORMAL)
    }

    companion object {
        const val SUMMARY_EVERY = 20
        const val SUMMARY_AFTER_MS = 30_000L

        /**
         * Teks diagnostik Hysteria2 yang tahan sanitizer
         * (v0.3.14). Bentuk lama "obfs ada/tidak",
         * "SNI ada/tidak", dan "(bentuk user:pass)"
         * ditelan LogSanitizer jadi "obfs tersamar",
         * "SNI host-tersamar", "(bentuk user: tersamar"
         * — ada/tidaknya jadi tidak terbaca beda di log
         * yang disalin. Bentuk baru menaruh ada/tanpa
         * SEBELUM kata kuncinya dan memakai koma sebagai
         * pemisah, jadi pola kata-kunci+nilai sanitizer
         * tidak memakan kata penentunya. Tanpa nilai
         * kredensial apa pun, hanya panjang + ada/tidak.
         */
        fun diagnosticText(
            authLength: Int,
            authTwoPart: Boolean,
            hasObfs: Boolean,
            hasSni: Boolean,
            insecure: Boolean,
            hasAlpn: Boolean
        ): String {
            val authForm = if (authTwoPart) {
                ", bentuk dua bagian"
            } else {
                ", bentuk satu bagian"
            }
            val obfs = if (hasObfs) "ada obfs" else "tanpa obfs"
            val sni = if (hasSni) "ada SNI" else "tanpa SNI"
            val insecureText =
                if (insecure) "insecure ya" else "insecure tidak"
            val alpn = if (hasAlpn) "ada ALPN" else "tanpa ALPN"
            return "Hysteria2 diagnostik: auth " +
                "$authLength karakter$authForm, $obfs, " +
                "$sni, $insecureText, $alpn"
        }
    }
}
