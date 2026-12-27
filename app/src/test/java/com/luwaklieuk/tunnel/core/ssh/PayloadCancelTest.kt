package com.luwaklieuk.tunnel.core.ssh

import com.luwaklieuk.tunnel.core.LogLine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.IOException
import java.net.ServerSocket
import java.net.Socket

/**
 * Bug HP v0.2.95: batal saat jeda payload terpotong,
 * potongan berikutnya tetap terkirim sesudah sesi
 * berakhir. writeParts harus berhenti sebelum byte dan
 * log kirim berikutnya.
 */
class PayloadCancelTest {

    private fun socketPair(): Pair<Socket, Socket> {
        val server = ServerSocket(0)
        val client = Socket("127.0.0.1", server.localPort)
        val accepted = server.accept()
        server.close()
        accepted.soTimeout = 300
        return client to accepted
    }

    private fun readAvailable(socket: Socket): String {
        val out = StringBuilder()
        val buf = ByteArray(1024)
        try {
            while (true) {
                val n = socket.getInputStream().read(buf)
                if (n < 0) break
                out.append(String(buf, 0, n, Charsets.UTF_8))
            }
        } catch (_: Exception) {
            // Timeout = tidak ada byte lagi.
        }
        return out.toString()
    }

    @Test
    fun `batal sebelum kirim tidak mengirim byte apa pun`() {
        val (client, accepted) = socketPair()
        val logs = mutableListOf<LogLine>()
        try {
            PayloadExpander.writeParts(
                client,
                PayloadExpander.Expanded(
                    listOf(PayloadExpander.Part("GET / HTTP/1.1\r\n\r\n")),
                    emptyList()
                ),
                { logs.add(it) },
                isCancelled = { true }
            )
            fail("harus melempar IOException batal")
        } catch (e: IOException) {
            assertTrue(e.message!!.contains("Dibatalkan user"))
        }
        assertEquals("", readAvailable(accepted))
        assertTrue(logs.none { "Sending payload" in it.text })
        client.close(); accepted.close()
    }

    @Test
    fun `batal saat jeda menghentikan potongan berikutnya`() {
        val (client, accepted) = socketPair()
        val logs = mutableListOf<LogLine>()
        val start = System.currentTimeMillis()
        try {
            PayloadExpander.writeParts(
                client,
                PayloadExpander.Expanded(
                    listOf(
                        PayloadExpander.Part("GET / HTTP/1.1\r\n"),
                        PayloadExpander.Part(
                            "Host: x\r\n\r\n", delayBeforeMs = 5_000
                        )
                    ),
                    emptyList()
                ),
                { logs.add(it) },
                // Batal ~150ms sesudah mulai, di tengah jeda.
                isCancelled = {
                    System.currentTimeMillis() - start > 150
                }
            )
            fail("harus melempar IOException batal")
        } catch (e: IOException) {
            assertTrue(e.message!!.contains("Dibatalkan user"))
        }
        val elapsed = System.currentTimeMillis() - start
        assertTrue("berhenti cepat, bukan 5 dtk: ${elapsed}ms", elapsed < 2_000)
        assertEquals("GET / HTTP/1.1\r\n", readAvailable(accepted))
        assertTrue(logs.none { "Sending payload" in it.text })
        client.close(); accepted.close()
    }

    @Test
    fun `tanpa batal semua potongan tetap terkirim`() {
        val (client, accepted) = socketPair()
        val logs = mutableListOf<LogLine>()
        PayloadExpander.writeParts(
            client,
            PayloadExpander.Expanded(
                listOf(
                    PayloadExpander.Part("GET / HTTP/1.1\r\n"),
                    PayloadExpander.Part(
                        "Host: x\r\n\r\n", delayBeforeMs = 50
                    )
                ),
                emptyList()
            ),
            { logs.add(it) },
            isCancelled = { false }
        )
        assertEquals(
            "GET / HTTP/1.1\r\nHost: x\r\n\r\n",
            readAvailable(accepted)
        )
        assertTrue(logs.any { "Sending payload" in it.text })
        client.close(); accepted.close()
    }
}
