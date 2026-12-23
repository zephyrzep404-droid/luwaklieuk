package com.luwaklieuk.tunnel.core.ssh

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ConciseSshFailureTest {

    @Test
    fun `timeout connect ringkas tanpa alamat port mentah`() {
        val out = conciseSshFailure(
            "contoh.invalid: failed to connect to " +
                "/203.0.113.7 (port 443) from /192.0.2.5 " +
                "(port 32999) after 15000ms"
        )
        assertEquals(
            "server tidak menjawab dalam 15 detik " +
                "(timeout connect)",
            out
        )
        assertFalse(out.contains("203.0.113.7"))
        assertFalse(out.contains("32999"))
    }

    @Test
    fun `auth fail tetap jelas`() {
        val out = conciseSshFailure(
            "Auth fail for methods 'publickey,password'"
        )
        assertTrue(out.contains("Auth gagal"))
        assertTrue(out.contains("ditolak server"))
    }

    @Test
    fun `sebab tidak dikenal diteruskan apa adanya`() {
        assertEquals(
            "sebab khusus server",
            conciseSshFailure("sebab khusus server")
        )
    }
}
