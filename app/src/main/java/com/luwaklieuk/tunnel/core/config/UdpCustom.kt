package com.luwaklieuk.tunnel.core.config

/**
 * Persiapan jujur mode UDP Custom (0.1.14) — BUKAN engine.
 *
 * Fakta riset: UDP Custom HTTP Custom adalah fork tertutup
 * Hysteria v1 (ePro) dengan auth PAM username/password akun
 * SSH, format akun `host:1-65535@username:password` (range
 * port UDP di-redirect server ke port layanannya), serta
 * obfs + sertifikat hard-coded di client tertutup dan control
 * message login yang diubah — client Hysteria stok lolos
 * handshake QUIC tapi macet di login. Tidak ada source,
 * lisensi, atau biner Android yang bisa dipakai.
 *
 * Karena itu Luwaklieuk TIDAK membuat engine palsu, TIDAK
 * mengekstrak kunci obfs dari client tertutup, dan TIDAK
 * melabeli Hysteria stok sebagai UDP Custom. Yang dikerjakan
 * batch ini hanya: model/editor/importer/ringkasan/log yang
 * menyimpan dan menampilkan akun UDP Custom apa adanya,
 * supaya config tidak hilang dan siap dipakai bila kelak ada
 * source/izin ePro atau akun/server uji dari user.
 */
object UdpCustom {

    /** Catatan impor/editor: engine belum jalan + alasannya. */
    const val ENGINE_NOTE: String =
        "UDP Custom tersimpan, tapi engine-nya belum jalan: " +
            "client resmi UDP Custom tertutup (fork Hysteria v1 " +
            "ePro, obfs/sertifikat hard-coded, login diubah), " +
            "jadi belum bisa dibuat tanpa source/izin ePro atau " +
            "akun/server uji — CONNECT akan gagal jujur."

    /** Pesan gagal presisi engine skeleton UDP Custom. */
    const val ENGINE_FAIL_REASON: String =
        "UDP Custom engine belum bisa dibuat: client resminya " +
            "tertutup (fork Hysteria v1 ePro dengan obfs + " +
            "sertifikat hard-coded dan control message login " +
            "yang diubah; client Hysteria stok macet di login). " +
            "Butuh source/izin ePro atau akun/server uji dari " +
            "user — config tetap tersimpan apa adanya."

    /**
     * Range port UDP ternormalisasi dari teks "awal-akhir"
     * (spasi boleh, pemisah ':' ala sing-box diterima).
     * Null kalau format salah / di luar 1-65535 / awal > akhir.
     */
    fun parsePortRange(text: String): Pair<Int, Int>? {
        val compact = text.trim().replace(" ", "")
        val match = Regex("""^(\d{1,5})[-:](\d{1,5})$""")
            .matchEntire(compact) ?: return null
        val start = match.groupValues[1].toIntOrNull() ?: return null
        val end = match.groupValues[2].toIntOrNull() ?: return null
        if (start !in 1..65535 || end !in 1..65535 || start > end) {
            return null
        }
        return start to end
    }

    /** "1-65535" ternormalisasi, atau teks trim apa adanya. */
    fun normalizePortRange(text: String): String =
        parsePortRange(text)?.let { "${it.first}-${it.second}" }
            ?: text.trim()

    /** True kalau kosong (opsional) atau range yang valid. */
    fun isValidPortRangeOrBlank(text: String): Boolean =
        text.isBlank() || parsePortRange(text) != null

    /** Akun UDP Custom hasil parse format teks polos. */
    data class Account(
        val host: String,
        /** Port tunggal, atau awal range bila [portRange] ada. */
        val port: Int,
        /** "awal-akhir"; kosong untuk bentuk host:port. */
        val portRange: String,
        val username: String,
        val password: String
    )

    /**
     * Parse satu baris akun UDP Custom:
     * `host:1-65535@username:password` (bentuk resmi: range
     * port UDP server) atau `host:port@username:password`.
     * Host boleh hostname/IP tanpa spasi (IPv6 polos tanpa
     * kurung juga terbaca karena pemisah port diambil dari
     * ':' terakhir sebelum '@'). Username tidak boleh kosong
     * / mengandung '@'/spasi; password boleh mengandung ':'
     * dan '@' (diambil utuh sesudah ':' pertama) tapi tidak
     * boleh kosong; di teks polos password juga tidak boleh
     * berspasi (spasi memutus akun di baris teks), sedangkan
     * nilai string JSON boleh membawa spasi di password
     * ([allowWhitespaceInPassword] — perilaku lama akun
     * gabungan SSH di JSON dipertahankan). Null kalau bukan
     * bentuk itu — teks bebas/payload tidak boleh salah
     * dikenali akun.
     */
    fun parseAccountLine(
        line: String,
        allowWhitespaceInPassword: Boolean = false
    ): Account? {
        val text = line.trim()
        if (text.isEmpty()) return null
        if (!allowWhitespaceInPassword &&
            text.any { it.isWhitespace() }
        ) {
            return null
        }
        val at = text.indexOf('@')
        if (at <= 0 || at == text.length - 1) return null
        val hostPort = text.substring(0, at)
        val credentials = text.substring(at + 1)
        val username = credentials.substringBefore(':')
        val password = credentials.substringAfter(':', "")
        if (username.isBlank() ||
            username.any { it.isWhitespace() } ||
            '@' in username || password.isBlank()
        ) {
            return null
        }
        val colon = hostPort.lastIndexOf(':')
        if (colon <= 0 || colon == hostPort.length - 1) return null
        val host = hostPort.substring(0, colon).trim()
            .removePrefix("[").removeSuffix("]")
        if (host.isBlank() || host.any { it.isWhitespace() }) return null
        val portPart = hostPort.substring(colon + 1)
        val range = parsePortRange(portPart)
        if (range != null) {
            return Account(
                host = host,
                port = range.first,
                portRange = "${range.first}-${range.second}",
                username = username,
                password = password
            )
        }
        if ('-' in portPart || ':' in portPart) return null
        val port = portPart.toIntOrNull() ?: return null
        if (port !in 1..65535) return null
        return Account(
            host = host,
            port = port,
            portRange = "",
            username = username,
            password = password
        )
    }

    /**
     * Akun UDP Custom pertama di teks multi-baris (file teks /
     * clipboard-like). Baris URI (mengandung "://") dan baris
     * JSON dilewati — itu jalur importer lain.
     */
    fun findAccount(text: String): Account? {
        for (line in text.lineSequence()) {
            val trimmed = line.trim()
            if (trimmed.isEmpty() || "://" in trimmed ||
                trimmed.startsWith("{") || trimmed.startsWith("#")
            ) {
                continue
            }
            parseAccountLine(trimmed)?.let { return it }
        }
        return null
    }
}
