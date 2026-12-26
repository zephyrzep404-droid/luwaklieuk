package com.luwaklieuk.tunnel.core.ssh

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.InputStream
import java.net.SocketTimeoutException

class WsTransportPeekTest {

    private fun stream(text: String): ByteArrayInputStream =
        ByteArrayInputStream(text.toByteArray(Charsets.US_ASCII))

    @Test
    fun `blok 200 kedua lalu banner berarti SSH mentah`() {
        val input = stream(
            "HTTP/1.0 200 Connection established\r\n\r\n" +
                "SSH-2.0-dropbear\r\n"
        )
        val result = peekWsTransport(input, fallbackFraming = true)
        assertEquals(WsTransport.RAW, result.transport)
        assertEquals(
            "HTTP/1.0 200 Connection established",
            result.secondStatusLine
        )
        assertEquals(0, result.prefix.size)
        // Banner utuh masih di stream untuk JSch.
        assertEquals(
            "SSH-2.0-dropbear\r\n",
            String(input.readBytes(), Charsets.US_ASCII)
        )
    }

    @Test
    fun `banner SSH langsung berarti mentah dan prefix utuh`() {
        val input = stream("SSH-2.0-OpenSSH\r\n")
        val result = peekWsTransport(input, fallbackFraming = true)
        assertEquals(WsTransport.RAW, result.transport)
        val rest = String(input.readBytes(), Charsets.US_ASCII)
        assertEquals(
            "SSH-2.0-OpenSSH\r\n",
            String(result.prefix, Charsets.US_ASCII) + rest
        )
    }

    @Test
    fun `byte frame binary berarti framing`() {
        val frame = byteArrayOf(0x82.toByte(), 0x05, 1, 2, 3, 4, 5)
        val result = peekWsTransport(
            ByteArrayInputStream(frame), fallbackFraming = false
        )
        assertEquals(WsTransport.FRAMED, result.transport)
        assertEquals(1, result.prefix.size)
        assertEquals(0x82.toByte(), result.prefix[0])
    }

    @Test
    fun `tidak ada byte awal ikut fallback konfig`() {
        val timeout = object : InputStream() {
            override fun read(): Int =
                throw SocketTimeoutException("peek")
        }
        val framed = peekWsTransport(timeout, fallbackFraming = true)
        assertEquals(WsTransport.FRAMED, framed.transport)
        assertTrue(framed.usedFallback)
        val raw = peekWsTransport(timeout, fallbackFraming = false)
        assertEquals(WsTransport.RAW, raw.transport)
        assertTrue(raw.usedFallback)
    }

    @Test
    fun `server tutup sesudah 101 tetap mentah kosong`() {
        val result = peekWsTransport(
            ByteArrayInputStream(ByteArray(0)),
            fallbackFraming = true
        )
        assertEquals(WsTransport.RAW, result.transport)
        assertEquals(0, result.prefix.size)
    }
}
