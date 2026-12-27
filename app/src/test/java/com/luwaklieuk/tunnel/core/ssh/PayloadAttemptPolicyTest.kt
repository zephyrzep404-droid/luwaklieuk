package com.luwaklieuk.tunnel.core.ssh

import com.luwaklieuk.tunnel.core.TunnelMode
import com.luwaklieuk.tunnel.core.config.ConfigFormat
import com.luwaklieuk.tunnel.core.config.LuwakConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PayloadAttemptPolicyTest {

    private val template =
        "GET wss://bug.example [protocol][crlf]" +
            "Host: server.example[crlf]" +
            "Upgrade: websocket[crlf][crlf]"

    private val config = LuwakConfig(
        name = "dummy",
        mode = TunnelMode.SSH_WEBSOCKET,
        serverHost = "server.example",
        serverPort = 443,
        payload = template,
        sourceFormat = ConfigFormat.LUWAK,
        sourceFileName = ""
    )

    @Test
    fun `payload apa adanya byte persis seperti sebelumnya`() {
        val expanded = PayloadExpander.expandParts(
            PayloadAttemptPolicy.transform(
                template, PayloadAttemptPolicy.Variant.AS_IS
            ),
            config, wsKey = "dummykey"
        )
        assertEquals(1, expanded.parts.size)
        assertEquals(
            "GET wss://bug.example HTTP/1.1\r\n" +
                "Host: server.example\r\n" +
                "Upgrade: websocket\r\n\r\n",
            expanded.text
        )
    }

    @Test
    fun `varian header menambah header websocket standar`() {
        val expanded = PayloadExpander.expandParts(
            PayloadAttemptPolicy.transform(
                template, PayloadAttemptPolicy.Variant.WS_HEADERS
            ),
            config, wsKey = "dummykey"
        )
        assertEquals(
            "GET wss://bug.example HTTP/1.1\r\n" +
                "Host: server.example\r\n" +
                "Upgrade: websocket\r\n" +
                "Connection: Upgrade\r\n" +
                "Sec-WebSocket-Key: dummykey\r\n" +
                "Sec-WebSocket-Version: 13\r\n\r\n",
            expanded.text
        )
    }

    @Test
    fun `varian split memotong sesudah baris request`() {
        val expanded = PayloadExpander.expandParts(
            PayloadAttemptPolicy.transform(
                template, PayloadAttemptPolicy.Variant.SPLIT_HEADERS
            ),
            config, wsKey = "dummykey"
        )
        assertTrue(expanded.parts.size >= 2)
        assertEquals(
            "GET wss://bug.example HTTP/1.1\r\n",
            expanded.parts[0].text
        )
        assertTrue(
            expanded.text.contains("Sec-WebSocket-Version: 13\r\n\r\n")
        )
    }

    @Test
    fun `varian delay split memberi jeda satu detik`() {
        val expanded = PayloadExpander.expandParts(
            PayloadAttemptPolicy.transform(
                template, PayloadAttemptPolicy.Variant.DELAY_SPLIT
            ),
            config, wsKey = "dummykey"
        )
        assertTrue(expanded.parts.size >= 2)
        assertEquals(1_000L, expanded.parts[1].delayBeforeMs)
        assertEquals(
            "GET wss://bug.example HTTP/1.1\r\n" +
                "Host: server.example\r\n" +
                "Upgrade: websocket\r\n\r\n",
            expanded.text
        )
    }

    @Test
    fun `payload tanpa upgrade tidak ditambah header`() {
        val plain = "GET / [protocol][crlf]Host: [host][crlf][crlf]"
        assertEquals(
            plain,
            PayloadAttemptPolicy.transform(
                plain, PayloadAttemptPolicy.Variant.WS_HEADERS
            )
        )
    }

    @Test
    fun `header yang sudah ada tidak digandakan`() {
        val full = template.replace(
            "Upgrade: websocket[crlf][crlf]",
            "Upgrade: websocket[crlf]Connection: Upgrade[crlf]" +
                "Sec-WebSocket-Key: abc[crlf]" +
                "Sec-WebSocket-Version: 13[crlf][crlf]"
        )
        assertEquals(
            full,
            PayloadAttemptPolicy.transform(
                full, PayloadAttemptPolicy.Variant.WS_HEADERS
            )
        )
    }
}
