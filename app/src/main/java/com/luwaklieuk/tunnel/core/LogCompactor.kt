package com.luwaklieuk.tunnel.core

/**
 * Log ringkas (koreksi mock v0.2.51): baris SOCKS
 * "channel is not opened" yang berulang (sebagian channel
 * ditolak server, sesi tetap hidup) digabung jadi SATU
 * baris hitungan, bukan memenuhi Panel Log tiap beberapa
 * menit. Arti Indonesianya ditulis di baris itu sendiri.
 *
 * Murni tanpa Android supaya bisa diuji unit. Baris lain
 * diteruskan apa adanya — sebab putus, TERHUBUNG, dan
 * sebab gagal final TIDAK diringkas/dihapus.
 */
object LogCompactor {

    const val CHANNEL_REJECTED_TEXT: String =
        "SOCKS gagal: channel ditolak server " +
            "(channel is not opened) — sebagian koneksi " +
            "gagal, sesi tetap jalan"

    private val countedRegex =
        Regex("^" + Regex.escape(CHANNEL_REJECTED_TEXT) +
            " \\(×(\\d+), diringkas\\)$")

    /** True bila baris mentah dari engine adalah penolakan channel. */
    fun isChannelRejected(text: String): Boolean =
        text.contains("channel is not opened", ignoreCase = true) ||
            text == CHANNEL_REJECTED_TEXT ||
            countedRegex.matches(text)

    private fun countOf(text: String): Int =
        countedRegex.matchEntire(text)
            ?.groupValues?.get(1)?.toIntOrNull() ?: 1

    /**
     * Tambahkan [line] ke [lines]. Penolakan channel kedua
     * dan seterusnya memperbarui baris ringkasan yang sudah
     * ada (posisi + jam pertama dipertahankan, hitungan
     * naik), bukan menambah baris baru.
     */
    fun append(lines: List<LogLine>, line: LogLine): List<LogLine> {
        if (!isChannelRejected(line.text)) return lines + line
        val index = lines.indexOfLast { isChannelRejected(it.text) }
        if (index < 0) {
            return lines + line.copy(text = CHANNEL_REJECTED_TEXT)
        }
        val previous = lines[index]
        val count = countOf(previous.text) + 1
        val updated = previous.copy(
            text = "$CHANNEL_REJECTED_TEXT (×$count, diringkas)"
        )
        return lines.toMutableList().also { it[index] = updated }
    }

    /**
     * Tampilan Panel Log Mini (tambahan conk 0.2.52):
     * teks teknis yang tidak jelas TIDAK ditampilkan,
     * hanya yang perlu — status, tahap penting, sebab
     * gagal/putus, kill switch, sambung ulang, bukti
     * internet, total trafik. Detail ringkas: beberapa
     * baris panjang dipadatkan jadi kalimat jelas.
     *
     * Ini saringan TAMPILAN mini saja. Daftar log penuh
     * tetap utuh untuk Salin/Ekspor (diagnosis), tidak
     * ada baris yang dibuang dari data log.
     */
    fun miniDisplay(lines: List<LogLine>): List<LogLine> {
        val mapped = lines.mapNotNull { line ->
            miniText(line.text)?.let { line.copy(text = it) }
        }
        // Baris perlu yang sama beruntun (mis. OpenVPN
        // gagal verifikasi tiap percobaan ulang core)
        // digabung satu baris hitungan, jam pertama
        // dipertahankan — mini tidak banjir duplikat dan
        // tidak kosong hanya karena baris awal terdesak
        // keluar batas simpan log oleh banjir baris core.
        val collapsed = mutableListOf<LogLine>()
        var runCount = 0
        for (line in mapped) {
            val last = collapsed.lastOrNull()
            if (last != null &&
                runBaseText(last.text) == line.text
            ) {
                runCount += 1
                collapsed[collapsed.lastIndex] = last.copy(
                    text = "${line.text} (×$runCount, diringkas)"
                )
            } else {
                runCount = 1
                collapsed.add(line)
            }
        }
        return collapsed
    }

    private fun runBaseText(text: String): String =
        text.replace(Regex(" \\(×\\d+, diringkas\\)$"), "")

    private fun miniText(text: String): String? {
        // Status HTTP (mis. "HTTP/1.0 404 Not Found")
        // tidak tampil di log mini (tambahan conk).
        val t = text.trim().replace(
            Regex(" • HTTP/\\d\\.\\d \\d{3}[^•]*"), ""
        )
        return when {
            // Tambahan conk: log cukup TERHUBUNG saja.
            t.startsWith("TERHUBUNG") -> "TERHUBUNG"
            t.startsWith("IP tunnel:") -> t
            t.startsWith("Engine mati sesudah CONNECTED") ->
                "Tunnel terputus"
            // Teks perlu saja, dipadatkan (tambahan conk):
            t.startsWith("Connecting •") ->
                "Menghubungkan • " +
                    t.removePrefix("Connecting •").trim()
            t.startsWith("Connection failed:") ->
                "Gagal: " +
                    t.removePrefix("Connection failed:").trim()
            t.startsWith("Kill switch aktif sejak awal") ->
                "Kill switch aktif — internet ditahan " +
                    "sampai tunnel siap"
            t.startsWith("Kill switch aktif:") ->
                "Kill switch aktif — internet ditahan " +
                    "sampai tersambung lagi"
            // Baris sambutan/petunjuk awal tidak perlu
            // memenuhi log mini.
            t.startsWith("Luwaklieuk v") &&
                t.endsWith("ready") -> null
            t == "Ketuk CONNECT untuk mulai tunnel" -> null
            t.startsWith("Status: Idle") ->
                "Status: diam • menunggu CONNECT"
            // Tes internal sudah diringkas baris TERHUBUNG.
            t.startsWith("Tes koneksi") -> null
            t.startsWith("Tunnel naik") -> null
            // Channel/QUIC/IPv6 counter: detail log
            // lengkap saja, tidak tampil di mini.
            isChannelRejected(t) -> null
            t.startsWith("Auto Ping: HTTP OK") -> null
            t.startsWith("Ping:") -> t
            // OpenVPN (bukti HP 2026-12-28): baris core
            // teknis menyaring habis mini sampai kosong.
            // Yang perlu saja: tahap menghubungkan,
            // terhubung, sambung ulang, sebab gagal.
            t.startsWith("OpenVPN: menghubungkan") ->
                "Menghubungkan • OpenVPN"
            t.startsWith("OpenVPN terhubung:") -> "TERHUBUNG"
            t == "OpenVPN event: RECONNECTING" ||
                t == "OpenVPN event: CLIENT_RESTART" ->
                "Sambung ulang • OpenVPN"
            t.startsWith("OpenVPN: Client exception") ->
                "Gagal: OpenVPN ditolak core — " +
                    t.removePrefix(
                        "OpenVPN: Client exception in " +
                            "transport_recv_excode: "
                    ).take(120)
            t.startsWith("OpenVPN: timeout") ->
                "Gagal: " + t.removePrefix("OpenVPN: ")
            t.startsWith("OpenVPN: DISCONNECTED") ||
                t.startsWith("OpenVPN: sesi berakhir") ||
                t.startsWith("OpenVPN: connect berakhir") ->
                "Tunnel terputus • OpenVPN"
            ESSENTIAL_PREFIXES.any { t.startsWith(it) } -> t
            else -> null
        }
    }

    private val ESSENTIAL_PREFIXES = listOf(
        "Belum ada konfig",
        "Status: diam",
        "Menghubungkan •",
        "Auth gagal",
        "Gagal:",
        "Handshake belum dapat",
        "Kill switch",
        "Sambung ulang",
        "Tunnel terputus",
        "Sesi SSH terputus",
        "Sesi berakhir:",
        "CONNECT dibatalkan",
        "Dibatalkan",
        "Auto Ping Agresif:",
        "Auto Ping Reset:",
        "SlowDNS gagal:",
        "Handshake SlowDNS tidak dijawab",
        "Koneksi gagal",
        "Koneksi terputus",
        "Konfig sudah lewat masa berlaku",
        "Menunggu engine sesi sebelumnya",
        "Service tidak mengonfirmasi berhenti"
    )
}
