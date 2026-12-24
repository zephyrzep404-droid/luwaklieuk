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

    // Antrean keamanan A: semua nilai dummy.
    @Test
    fun `uuid ipv6 dan hostname tld baru disamarkan`() {
        val out = LogSanitizer.sanitize(
            "id 123e4567-e89b-12d3-a456-426614174000 " +
                "ipv6 2001:db8::1 host server.contoh.internal " +
                "jam 12:34:56 versi 0.1.112"
        )
        assertFalse(out.contains("123e4567"))
        assertFalse(out.contains("2001:db8"))
        assertFalse(out.contains("server.contoh.internal"))
        // Jam dan versi bukan identitas: tetap terbaca.
        assertEquals(true, out.contains("12:34:56"))
        assertEquals(true, out.contains("0.1.112"))
    }

    @Test
    fun `password token bearer dan userinfo disamarkan`() {
        val out = LogSanitizer.sanitize(
            "password=dummypass token: dummytoken " +
                "\"secret\": \"dummysecret\" " +
                "Authorization: Bearer dummytokenvalue " +
                "proxy https://dummyuser:dummypass@proxy.contoh.com:8080"
        )
        assertFalse(out.contains("dummypass"))
        assertFalse(out.contains("dummytoken"))
        assertFalse(out.contains("dummysecret"))
        assertFalse(out.contains("dummyuser"))
        assertFalse(out.contains("proxy.contoh.com"))
    }

    @Test
    fun `link konfig dan token kunci panjang disamarkan`() {
        val out = LogSanitizer.sanitize(
            "impor vless://dummyuuid@server.contoh.com:443?security=tls " +
                "pin abcdef0123456789abcdef0123456789abcdef01 " +
                "email dummy@contoh.com"
        )
        assertFalse(out.contains("vless://"))
        assertFalse(out.contains("server.contoh.com"))
        assertFalse(out.contains("abcdef0123456789"))
        assertFalse(out.contains("dummy@contoh.com"))
    }

    @Test
    fun `kata kerja sesudah server tidak ikut tersamar`() {
        val out = LogSanitizer.sanitize(
            "server menutup koneksi sebelum SSH masuk; " +
                "banner SSH server dilepas sebelum handshake; " +
                "connect to serverku (443)"
        )
        assertEquals(
            true,
            out.contains("server menutup koneksi")
        )
        assertEquals(
            true,
            out.contains("server dilepas")
        )
        // Host asli satu label tetap disamarkan.
        assertFalse(out.contains("serverku"))
    }
}
