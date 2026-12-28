package com.luwaklieuk.tunnel.core.config

import java.net.HttpURLConnection
import java.net.URL

/**
 * Link langganan (subscription) HTTPS (0.3.9): satu URL
 * https tunggal yang ditempel di Tempel Link/Akun/JSON
 * diunduh isinya, lalu isi itu masuk jalur impor yang sama
 * persis (ConfigDetector: daftar URI per baris, varian
 * Base64 daftar itu, JSON terbuka). URL-nya sendiri tidak
 * pernah di-log/ditampilkan — biasanya membawa token akun.
 *
 * Hanya https (http polos ditolak: token + isi konfig tidak
 * boleh jalan tanpa enkripsi), redirect hanya ke https,
 * timeout terbatas, ukuran dibatasi batas impor yang sama.
 * Kegagalan = sebab jujur, bukan "tersegel".
 */
object SubscriptionLink {

    sealed class Result {
        data class Ok(val bytes: ByteArray) : Result()
        data class Fail(val reason: String) : Result()
    }

    private const val MAX_REDIRECTS = 5
    private const val TIMEOUT_MS = 15_000

    /**
     * URL langganan bila [text] tepat satu token https://
     * ber-host; selain itu null (jalur impor lama yang
     * menangani: URI mode, multi-baris, Base64, JSON).
     */
    fun detect(text: String): String? {
        val trimmed = text.trim()
        if (trimmed.isEmpty() || trimmed.any { it.isWhitespace() }) {
            return null
        }
        if (!trimmed.startsWith("https://", ignoreCase = true)) {
            return null
        }
        val host = try {
            URL(trimmed).host
        } catch (e: Exception) {
            return null
        }
        if (host.isNullOrBlank()) return null
        return trimmed
    }

    /** Halaman web (HTML) bukan daftar konfig. */
    fun looksLikeHtml(bytes: ByteArray): Boolean {
        val head = bytes.decodeToString().trimStart()
            .take(64).lowercase()
        return head.startsWith("<!doctype html") ||
            head.startsWith("<html")
    }

    /** Unduh isi link langganan. Panggil dari thread IO. */
    fun fetch(url: String): Result {
        var current = url
        repeat(MAX_REDIRECTS + 1) {
            if (!current.startsWith("https://", ignoreCase = true)) {
                return Result.Fail(
                    "link langganan mengarah ke alamat tidak aman " +
                        "(bukan https) — impor dibatalkan"
                )
            }
            val conn = try {
                (URL(current).openConnection() as HttpURLConnection)
                    .apply {
                        requestMethod = "GET"
                        connectTimeout = TIMEOUT_MS
                        readTimeout = TIMEOUT_MS
                        instanceFollowRedirects = false
                        setRequestProperty("User-Agent", "Luwaklieuk")
                        setRequestProperty(
                            "Accept", "text/plain, */*"
                        )
                    }
            } catch (e: Exception) {
                return Result.Fail(
                    "link langganan tidak terbaca alamatnya"
                )
            }
            try {
                val code = conn.responseCode
                if (code in 300..399) {
                    val location = conn.getHeaderField("Location")
                    conn.disconnect()
                    if (location.isNullOrBlank()) {
                        return Result.Fail(
                            "server langganan mengalihkan tanpa alamat tujuan"
                        )
                    }
                    current = URL(URL(current), location).toString()
                    return@repeat
                }
                if (code !in 200..299) {
                    conn.disconnect()
                    return Result.Fail(
                        "server langganan menjawab $code — " +
                            "link mungkin kedaluwarsa/dicabut"
                    )
                }
                val bytes = conn.inputStream.use { input ->
                    val buffer = ByteArray(8192)
                    val out = java.io.ByteArrayOutputStream()
                    while (true) {
                        val read = input.read(buffer)
                        if (read < 0) break
                        out.write(buffer, 0, read)
                        if (out.size() >
                            ConfigDetector.MAX_IMPORT_BYTES
                        ) {
                            return Result.Fail(
                                "isi link langganan terlalu besar " +
                                    "(maksimum 2 MB) — impor ditolak"
                            )
                        }
                    }
                    out.toByteArray()
                }
                conn.disconnect()
                if (bytes.isEmpty()) {
                    return Result.Fail(
                        "server langganan mengembalikan isi kosong"
                    )
                }
                if (looksLikeHtml(bytes)) {
                    return Result.Fail(
                        "server langganan mengembalikan halaman web, " +
                            "bukan daftar konfig — periksa link-nya " +
                            "link langganan yang benar"
                    )
                }
                return Result.Ok(bytes)
            } catch (e: Exception) {
                conn.disconnect()
                return Result.Fail(
                    "tidak bisa mengunduh link langganan " +
                        "(perlu internet): ${e.javaClass.simpleName}"
                )
            }
        }
        return Result.Fail(
            "link langganan mengalihkan terlalu banyak kali"
        )
    }
}
