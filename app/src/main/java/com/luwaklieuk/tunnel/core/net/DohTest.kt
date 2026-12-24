package com.luwaklieuk.tunnel.core.net

import java.io.IOException
import java.net.Proxy
import java.net.SocketTimeoutException
import java.net.URL
import javax.net.ssl.HttpsURLConnection

/**
 * Tes DNS Aman / DoH nyata (0.2.68).
 *
 * Koneksi TLS sungguhan ke endpoint DoH Google dan
 * Cloudflare lewat SOCKS sesi tunnel — jalur yang sama
 * yang dipakai Chrome DNS aman. Hasilnya jujur:
 * OK + ms, reset, timeout, atau gagal + sebab kelasnya.
 * Tidak mencegat TLS, tidak mengalihkan DoH ke DNS
 * biasa, tidak mengubah setelan Chrome.
 */
object DohTest {

    data class ProviderResult(
        val provider: String,
        val ok: Boolean,
        val detail: String
    )

    // 0.2.70: endpoint JSON Google adalah /resolve;
    // /dns-query Google format kawat RFC 8484 dan
    // menjawab HTTP 400 untuk query name/type (terbukti
    // HP conk). Cloudflare JSON memang di /dns-query.
    val PROVIDERS = listOf(
        "Google" to
            "https://dns.google/resolve?name=example.com&type=A",
        "Cloudflare" to
            "https://cloudflare-dns.com/dns-query" +
            "?name=example.com&type=A"
    )

    /** Klasifikasi kegagalan untuk teks hasil yang jujur. */
    fun classifyFailure(error: Throwable): String {
        val message = (error.message ?: "").lowercase()
        return when {
            error is SocketTimeoutException ||
                "timed out" in message ||
                "timeout" in message -> "timeout"
            "reset" in message ||
                "refused" in message ||
                "broken pipe" in message ||
                "connection closed" in message -> "reset"
            else -> "gagal: ${error.javaClass.simpleName}"
        }
    }

    /**
     * Tes kedua penyedia berurutan lewat [proxy] SOCKS
     * sesi. Panggil dari thread latar.
     */
    fun run(proxy: Proxy): List<ProviderResult> =
        PROVIDERS.map { (name, url) ->
            testOne(name, url, proxy)
        }

    private fun testOne(
        provider: String,
        url: String,
        proxy: Proxy
    ): ProviderResult {
        val started = System.currentTimeMillis()
        var connection: HttpsURLConnection? = null
        return try {
            connection = URL(url).openConnection(proxy)
                as HttpsURLConnection
            connection.connectTimeout = 8_000
            connection.readTimeout = 8_000
            connection.requestMethod = "GET"
            connection.setRequestProperty(
                "Accept", "application/dns-json"
            )
            val code = connection.responseCode
            // Baca sedikit badan jawaban supaya koneksi
            // benar-benar terbukti membawa data, bukan
            // hanya handshake.
            val body = runCatching {
                (if (code in 200..299) {
                    connection.inputStream
                } else {
                    connection.errorStream
                })?.bufferedReader()?.use {
                    it.readText().take(512)
                }
            }.getOrNull().orEmpty()
            val ms = System.currentTimeMillis() - started
            if (code in 200..299 && body.contains("Answer")) {
                ProviderResult(provider, true, "OK ${ms}ms")
            } else {
                ProviderResult(
                    provider, false,
                    "gagal: HTTP $code • ${ms}ms"
                )
            }
        } catch (e: IOException) {
            val ms = System.currentTimeMillis() - started
            ProviderResult(
                provider, false,
                "${classifyFailure(e)} • ${ms}ms"
            )
        } catch (e: Exception) {
            val ms = System.currentTimeMillis() - started
            ProviderResult(
                provider, false,
                "${classifyFailure(e)} • ${ms}ms"
            )
        } finally {
            connection?.disconnect()
        }
    }

    /** Satu baris ringkas: "Google OK 210ms · Cloudflare reset". */
    fun summary(results: List<ProviderResult>): String =
        results.joinToString(" · ") {
            "${it.provider} ${it.detail}"
        }
}
