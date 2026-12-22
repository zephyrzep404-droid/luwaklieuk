package com.luwaklieuk.tunnel.core.config

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class QrConfigCodecTest {

    @Test
    fun roundTripPlainJson() {
        val json = """{"name":"Tes","mode":"SSH_SSL","server_host":"contoh.invalid"}"""
        val qr = QrConfigCodec.encode(json)
        assertTrue(qr != null && QrConfigCodec.isQrConfig(qr))
        assertArrayEquals(
            json.toByteArray(Charsets.UTF_8),
            QrConfigCodec.decode(qr!!)
        )
    }

    @Test
    fun rejectsNonQrAndBroken() {
        assertFalse(QrConfigCodec.isQrConfig("vmess://contoh"))
        assertNull(QrConfigCodec.decode("vmess://contoh"))
        assertNull(
            QrConfigCodec.decode(
                QrConfigCodec.PREFIX + "bukan-base64!!!"
            )
        )
    }

    @Test
    fun tooLargeReturnsNull() {
        // Teks acak sukar dikompresi: hasil QR melewati
        // batas satu QR, encode harus menolak jujur.
        val random = kotlin.random.Random(42)
        val big = buildString {
            repeat(20_000) {
                append(('a'.code + random.nextInt(26)).toChar())
            }
        }
        assertNull(QrConfigCodec.encode(big))
    }

    @Test
    fun prefixIsStable() {
        assertEquals("luwaklieuk-qr-v1:", QrConfigCodec.PREFIX)
    }
}
