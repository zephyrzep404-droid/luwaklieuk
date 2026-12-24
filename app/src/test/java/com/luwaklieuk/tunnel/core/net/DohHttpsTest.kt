package com.luwaklieuk.tunnel.core.net

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** URL DoH per penyedia + ringkasan HTTPS (0.2.70). */
class DohHttpsTest {

    @Test
    fun `google memakai endpoint json resolve`() {
        val google = DohTest.PROVIDERS
            .first { it.first == "Google" }.second
        assertEquals(
            "https://dns.google/resolve" +
                "?name=example.com&type=A",
            google
        )
    }

    @Test
    fun `cloudflare memakai endpoint json dns-query`() {
        val cloudflare = DohTest.PROVIDERS
            .first { it.first == "Cloudflare" }.second
        assertEquals(
            "https://cloudflare-dns.com/dns-query" +
                "?name=example.com&type=A",
            cloudflare
        )
    }

    @Test
    fun `host https umum dan ringkasan per host`() {
        assertTrue(HttpsTunnelTest.HOSTS.isNotEmpty())
        assertTrue(
            HttpsTunnelTest.HOSTS.all {
                it.isNotBlank() && "/" !in it
            }
        )
        val text = HttpsTunnelTest.summary(
            listOf(
                HttpsTunnelTest.HostResult(
                    "www.google.com", true, "OK 210ms"
                ),
                HttpsTunnelTest.HostResult(
                    "sfile.co", false, "reset • 90ms"
                )
            )
        )
        assertEquals(
            "www.google.com OK 210ms · " +
                "sfile.co reset • 90ms",
            text
        )
    }
}
