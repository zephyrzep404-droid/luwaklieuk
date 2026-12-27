package com.luwaklieuk.tunnel.core.ssh

/**
 * Urutan percobaan handshake SSH Websocket / SSH Payload.
 *
 * Bukti HP conk 2026-12-27: payload struktur
 * "GET wss://<bug> [protocol][crlf]Host: <server>[crlf]
 * Upgrade: websocket[crlf][crlf]" mendapat 101 lalu server
 * menutup sebelum SSH, berulang, di dua mode itu; profil
 * tersimpan di aplikasi referensi konek sesudah 101 + blok
 * 200 + banner, sedangkan setting manual yang sama di sana
 * juga ditutup server. Jadi yang beda bukan akun/payload
 * teksnya, melainkan cara kirim/handshake-nya — kandidat:
 * header WebSocket standar yang belum ada di payload
 * (Connection: Upgrade, Sec-WebSocket-Key/Version) dan
 * payload yang dikirim terpotong (split/delay_split).
 *
 * Daripada menebak satu, satu CONNECT mencoba berurutan
 * (maks 5, jeda tetap, DISCONNECT user menang, auth/host-key
 * tidak di-retry):
 *  1. payload apa adanya (perilaku lama),
 *  2. + header WebSocket standar bila belum ada,
 *  3. header standar + [split] sesudah baris request,
 *  4. payload apa adanya + [delay_split] (jeda 1 dtk),
 *  5. payload apa adanya lagi (server jenis ini terbukti
 *     menutup beberapa kali dulu baru menerima).
 * Varian yang menang terlihat dari log percobaan; payload
 * tersimpan user tidak diubah, transformasi hanya per
 * percobaan di memori.
 */
internal object PayloadAttemptPolicy {

    enum class Variant(val label: String) {
        AS_IS("payload apa adanya"),
        WS_HEADERS("payload + header WebSocket standar"),
        SPLIT_HEADERS("header WebSocket + payload terpotong"),
        DELAY_SPLIT("payload terpotong jeda 1 dtk"),
        AS_IS_AGAIN("payload apa adanya lagi")
    }

    const val MAX_ATTEMPTS = 5

    fun variantFor(attempt: Int): Variant = when (attempt) {
        1 -> Variant.AS_IS
        2 -> Variant.WS_HEADERS
        3 -> Variant.SPLIT_HEADERS
        4 -> Variant.DELAY_SPLIT
        else -> Variant.AS_IS_AGAIN
    }

    fun transform(template: String, variant: Variant): String {
        if (template.isBlank()) return template
        return when (variant) {
            Variant.AS_IS, Variant.AS_IS_AGAIN -> template
            Variant.WS_HEADERS -> withWsHeaders(template)
            Variant.SPLIT_HEADERS ->
                insertAfterRequestLine(withWsHeaders(template), "[split]")
            Variant.DELAY_SPLIT ->
                insertAfterRequestLine(template, "[delay_split]")
        }
    }

    /**
     * Tambah header WebSocket standar yang belum ada di
     * payload ber-Upgrade. Payload tanpa Upgrade (payload
     * HTTP biasa) tidak disentuh.
     */
    private fun withWsHeaders(template: String): String {
        val lower = template.lowercase()
        if ("upgrade" !in lower) return template
        val extra = StringBuilder()
        if ("connection:" !in lower) {
            extra.append("Connection: Upgrade[crlf]")
        }
        if ("sec-websocket-key" !in lower) {
            extra.append("Sec-WebSocket-Key: [ws_key][crlf]")
        }
        if ("sec-websocket-version" !in lower) {
            extra.append("Sec-WebSocket-Version: 13[crlf]")
        }
        if (extra.isEmpty()) return template
        val trimmed = template.trimEnd()
        val lowerTrimmed = trimmed.lowercase()
        return when {
            lowerTrimmed.endsWith("[crlf][crlf]") ->
                trimmed.dropLast("[crlf]".length) +
                    extra.toString() + "[crlf]"
            trimmed.endsWith("\r\n\r\n") ->
                trimmed.dropLast(2) +
                    extra.toString().replace("[crlf]", "\r\n") +
                    "\r\n"
            lowerTrimmed.endsWith("[crlf]") ->
                trimmed + extra.toString() + "[crlf]"
            else -> trimmed + "[crlf]" + extra.toString() + "[crlf]"
        }
    }

    /** Sisipkan token split tepat sesudah baris request. */
    private fun insertAfterRequestLine(
        template: String,
        token: String
    ): String {
        val crlfToken = Regex("""\[crlf]""", RegexOption.IGNORE_CASE)
            .find(template)
        if (crlfToken != null) {
            val at = crlfToken.range.last + 1
            return template.substring(0, at) + token +
                template.substring(at)
        }
        val literal = template.indexOf("\r\n")
        if (literal >= 0) {
            val at = literal + 2
            return template.substring(0, at) + token +
                template.substring(at)
        }
        return template
    }
}
