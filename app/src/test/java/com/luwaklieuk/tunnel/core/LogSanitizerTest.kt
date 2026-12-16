package com.luwaklieuk.tunnel.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class LogSanitizerTest {
    @Test
    fun `ip dan hostname disamarkan status tetap terbaca`() {
        val out = LogSanitizer.sanitize(
            "TERHUBUNG • 203.0.113.7:443 • sni contoh-server.com • Ping: 120 ms"
        )
        assertFalse(out.contains("203.0.113.7"))
        assertFalse(out.contains("contoh-server.com"))
        assertEquals(true, out.contains("TERHUBUNG"))
        assertEquals(true, out.contains("Ping: 120 ms"))
    }

    @Test
    fun `username disamarkan`() {
        val out = LogSanitizer.sanitize("Auth OK username: dummyuser")
        assertFalse(out.contains("dummyuser"))
    }
}
