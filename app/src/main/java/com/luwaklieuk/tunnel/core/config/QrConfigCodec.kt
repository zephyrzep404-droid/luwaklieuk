package com.luwaklieuk.tunnel.core.config

import android.util.Base64
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream

/**
 * Isi QR konfig Luwaklieuk (0.2.23): JSON .lwk (polos
 * atau terkunci kata sandi) dikompresi gzip lalu
 * Base64 URL-safe dengan awalan penanda, supaya satu QR
 * muat lebih banyak dan impor tahu ini QR Luwaklieuk,
 * bukan teks acak. QR link URI / JSON terbuka dari luar
 * tetap diterima apa adanya oleh jalur impor tempel.
 *
 * Batas jujur: satu QR ada kapasitas maksimumnya. Isi
 * yang sesudah kompresi masih terlalu panjang ditolak
 * dengan pesan jelas (pakai ekspor file .lwk / pendekkan
 * promo), QR tidak pernah dibuat setengah.
 */
object QrConfigCodec {

    const val PREFIX = "luwaklieuk-qr-v1:"

    /** Batas aman satu QR koreksi kesalahan M. */
    const val MAX_QR_CHARS = 2_300

    /** Hasil encode: teks QR, atau null bila terlalu besar. */
    fun encode(json: String): String? {
        val compressed = ByteArrayOutputStream().use { out ->
            GZIPOutputStream(out).use { gzip ->
                gzip.write(json.toByteArray(Charsets.UTF_8))
            }
            out.toByteArray()
        }
        val text = PREFIX + Base64.encodeToString(
            compressed,
            Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING
        )
        return text.takeIf { it.length <= MAX_QR_CHARS }
    }

    fun isQrConfig(text: String): Boolean =
        text.trim().startsWith(PREFIX)

    /**
     * Decode QR Luwaklieuk -> bytes JSON .lwk, atau null
     * bila bukan QR Luwaklieuk / rusak / hasil buka
     * melewati batas impor 2 MB (anti zip-bomb QR jahat).
     */
    fun decode(text: String): ByteArray? {
        val trimmed = text.trim()
        if (!trimmed.startsWith(PREFIX)) return null
        return runCatching {
            val compressed = Base64.decode(
                trimmed.removePrefix(PREFIX),
                Base64.URL_SAFE or Base64.NO_WRAP
            )
            GZIPInputStream(ByteArrayInputStream(compressed))
                .use { gzip ->
                    val out = ByteArrayOutputStream()
                    val buffer = ByteArray(8 * 1024)
                    var total = 0
                    while (true) {
                        val read = gzip.read(buffer)
                        if (read < 0) break
                        total += read
                        require(
                            total <= ConfigDetector.MAX_IMPORT_BYTES
                        ) { "isi QR terlalu besar" }
                        out.write(buffer, 0, read)
                    }
                    out.toByteArray()
                }
        }.getOrNull()
    }
}
