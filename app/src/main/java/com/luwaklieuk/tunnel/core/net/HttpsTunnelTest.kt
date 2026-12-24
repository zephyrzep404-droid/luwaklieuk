package com.luwaklieuk.tunnel.core.net

import java.net.InetSocketAddress
import java.net.Proxy
import java.net.Socket
import javax.net.ssl.SSLSocket
import javax.net.ssl.SSLSocketFactory

/**
 * Tes HTTPS via tunnel nyata (0.2.70).
 *
 * TCP 443 + handshake TLS sungguhan ke beberapa host
 * umum lewat SOCKS sesi tunnel. Isi TLS tidak dibuka:
 * tidak ada permintaan HTTP, tidak ada intersepsi.
 * Hasil per host jujur: OK + ms, reset, timeout, atau
 * gagal + kelas sebabnya. Membedakan reset per-situs
 * dari reset semua jalur.
 */
object HttpsTunnelTest {

    data class HostResult(
        val host: String,
        val ok: Boolean,
        val detail: String
    )

    val HOSTS = listOf(
        "www.google.com",
        "www.youtube.com",
        "example.com",
        "sfile.co"
    )

    /** Tes semua host berurutan lewat [proxy] SOCKS sesi. */
    fun run(proxy: Proxy): List<HostResult> =
        HOSTS.map { host -> testOne(host, proxy) }

    private fun testOne(
        host: String,
        proxy: Proxy
    ): HostResult {
        val started = System.currentTimeMillis()
        var plain: Socket? = null
        var tls: SSLSocket? = null
        return try {
            plain = Socket(proxy)
            // Alamat belum ter-resolve: nama host dikirim
            // ke SOCKS sesi, resolve terjadi di ujung
            // tunnel, bukan jaringan fisik.
            plain.connect(
                InetSocketAddress.createUnresolved(host, 443),
                8_000
            )
            plain.soTimeout = 8_000
            tls = (SSLSocketFactory.getDefault()
                as SSLSocketFactory)
                .createSocket(plain, host, 443, true)
                as SSLSocket
            tls.soTimeout = 8_000
            tls.startHandshake()
            val ms = System.currentTimeMillis() - started
            HostResult(host, true, "OK ${ms}ms")
        } catch (e: Exception) {
            val ms = System.currentTimeMillis() - started
            HostResult(
                host, false,
                "${DohTest.classifyFailure(e)} • ${ms}ms"
            )
        } finally {
            runCatching { tls?.close() }
            runCatching { plain?.close() }
        }
    }

    /** Satu baris: "www.google.com OK 210ms · ...". */
    fun summary(results: List<HostResult>): String =
        results.joinToString(" · ") {
            "${it.host} ${it.detail}"
        }
}
