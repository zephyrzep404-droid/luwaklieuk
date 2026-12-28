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
 *
 * Format isi dipilih server berdasarkan User-Agent
 * (0.3.11): bukti HP 0.3.10, UA "Luwaklieuk" diberi
 * kerangka JSON sing-box berisi direct/selector/urltest
 * saja, tanpa konfig asli. Jadi unduh dicoba berurutan
 * dengan UA klien langganan umum: daftar URI dulu,
 * lalu sing-box, terakhir bawaan; berhenti pada hasil
 * pertama yang benar-benar menghasilkan konfig bisa
 * diimpor. Ini hanya memilih format langganan milik
 * user sendiri, bukan melewati paywall/akses.
 */
object SubscriptionLink {

    sealed class Result {
        data class Ok(
            val bytes: ByteArray,
            val strategy: String = ""
        ) : Result()

        data class Fail(val reason: String) : Result()
    }

    /** Satu cara minta format ke server langganan. */
    data class Strategy(val label: String, val userAgent: String)

    val STRATEGIES = listOf(
        Strategy("daftar URI", "v2rayNG/1.10.11"),
        Strategy("sing-box", "sing-box/1.11.0"),
        Strategy("bawaan Luwaklieuk", "Luwaklieuk")
    )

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

    /**
     * Unduh isi link langganan, coba tiap strategi UA
     * berurutan sampai ada yang menghasilkan konfig bisa
     * diimpor. Panggil dari thread IO.
     */
    fun fetch(url: String): Result =
        fetchWithStrategies(
            url,
            fetchOne = { u, ua -> fetchOne(u, ua) },
            unusableReason = { bytes ->
                when {
                    looksLikeHtml(bytes) ->
                        "halaman web, bukan daftar konfig"
                    else -> when (
                        val parsed = ConfigDetector.import(
                            "link-langganan.txt", bytes
                        )
                    ) {
                        is ImportResult.Success -> null
                        is ImportResult.Failure -> parsed.reason
                    }
                }
            }
        )

    /**
     * Inti strategi, terpisah supaya bisa diuji dengan
     * fetcher mock. [unusableReason] null = isi bisa
     * diimpor; selain itu sebab singkatnya untuk pesan
     * gagal akhir yang menyebut semua yang dicoba.
     */
    fun fetchWithStrategies(
        url: String,
        fetchOne: (String, String) -> Result,
        unusableReason: (ByteArray) -> String?,
        strategies: List<Strategy> = STRATEGIES
    ): Result {
        val attempts = mutableListOf<String>()
        for (strategy in strategies) {
            when (val result = fetchOne(url, strategy.userAgent)) {
                is Result.Ok -> {
                    val reason = unusableReason(result.bytes)
                    if (reason == null) {
                        return Result.Ok(
                            result.bytes, strategy.label
                        )
                    }
                    attempts.add(
                        "format ${strategy.label}: $reason"
                    )
                }
                is Result.Fail -> attempts.add(
                    "format ${strategy.label}: ${result.reason}"
                )
            }
        }
        return Result.Fail(
            "tidak ada format yang menghasilkan konfig bisa " +
                "diimpor — dicoba " +
                attempts.joinToString("; ") +
                ". Periksa link langganannya masih aktif, " +
                "atau minta format link URI (hysteria2://, " +
                "vless://, ss://) ke penyedianya"
        )
    }

    /** Satu unduhan dengan satu User-Agent. Thread IO. */
    private fun fetchOne(url: String, userAgent: String): Result {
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
                        setRequestProperty("User-Agent", userAgent)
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
