package com.luwaklieuk.tunnel.core.tools

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.ServerSocket
import java.net.Socket
import kotlin.concurrent.thread

class LoadBalanceShareTest {

    @Test
    fun `failover selalu profil A utama`() {
        assertTrue(
            loadBalancePrimaryIsA(
                LoadBalanceStrategy.FAILOVER, 900, 10, true
            )
        )
    }

    @Test
    fun `tercepat memilih ping lebih kecil`() {
        assertTrue(
            loadBalancePrimaryIsA(
                LoadBalanceStrategy.FASTEST, 50, 200, false
            )
        )
        assertFalse(
            loadBalancePrimaryIsA(
                LoadBalanceStrategy.FASTEST, 200, 50, false
            )
        )
    }

    @Test
    fun `tercepat ping belum terukur dianggap paling lambat`() {
        assertFalse(
            loadBalancePrimaryIsA(
                LoadBalanceStrategy.FASTEST, null, 500, false
            )
        )
        assertTrue(
            loadBalancePrimaryIsA(
                LoadBalanceStrategy.FASTEST, null, null, false
            )
        )
    }

    @Test
    fun `bergantian mengikuti giliran tersimpan`() {
        assertTrue(
            loadBalancePrimaryIsA(
                LoadBalanceStrategy.ALTERNATE, null, null, false
            )
        )
        assertFalse(
            loadBalancePrimaryIsA(
                LoadBalanceStrategy.ALTERNATE, null, null, true
            )
        )
    }

    @Test
    fun `siap hanya bila aktif dan dua profil berbeda`() {
        assertFalse(LoadBalanceSettings().ready)
        assertFalse(
            LoadBalanceSettings(
                enabled = true, profileAId = "a",
                profileBId = "a"
            ).ready
        )
        assertTrue(
            LoadBalanceSettings(
                enabled = true, profileAId = "a",
                profileBId = "b"
            ).ready
        )
    }

    @Test
    fun `kode akses harus persis di username dan password`() {
        assertTrue(
            ShareTunnelServer.codeMatches(
                "luwak-abc123", "luwak-abc123",
                "luwak-abc123"
            )
        )
        assertFalse(
            ShareTunnelServer.codeMatches(
                "luwak-abc123", "salah", "luwak-abc123"
            )
        )
        assertFalse(
            ShareTunnelServer.codeMatches("", "", "")
        )
    }

    @Test
    fun `kode akses acak berawalan luwak`() {
        val code = ShareTunnelServer.newAccessCode()
        assertTrue(code.startsWith("luwak-"))
        assertEquals(14, code.length)
    }

    /**
     * Rantai nyata: server bagikan -> SOCKS sesi palsu ->
     * server tujuan palsu. Kode benar meneruskan byte,
     * kode salah ditolak sebelum CONNECT.
     */
    @Test
    fun `proxy meneruskan lewat sesi dan menolak kode salah`() {
        // Tujuan palsu: echo satu baris.
        val target = ServerSocket(0)
        val targetThread = thread(isDaemon = true) {
            runCatching {
                target.accept().use { socket ->
                    val input = socket.getInputStream()
                    val output = socket.getOutputStream()
                    val buffer = ByteArray(64)
                    val read = input.read(buffer)
                    if (read > 0) {
                        output.write(buffer, 0, read)
                        output.flush()
                    }
                }
            }
        }
        // SOCKS sesi palsu: terima tanpa auth, dial tujuan.
        val session = ServerSocket(0)
        val sessionThread = thread(isDaemon = true) {
            runCatching {
                session.accept().use { client ->
                    val input = client.getInputStream()
                    val output = client.getOutputStream()
                    // greeting
                    input.read(); val n = input.read()
                    repeat(n) { input.read() }
                    output.write(byteArrayOf(5, 0))
                    output.flush()
                    // request: ver cmd rsv atyp len host port
                    val head = ByteArray(4)
                    readFully(input, head)
                    val len = input.read()
                    val host = ByteArray(len)
                    readFully(input, host)
                    val portBytes = ByteArray(2)
                    readFully(input, portBytes)
                    val port =
                        ((portBytes[0].toInt() and 0xFF) shl 8) or
                            (portBytes[1].toInt() and 0xFF)
                    Socket(
                        String(host, Charsets.UTF_8), port
                    ).use { upstream ->
                        output.write(
                            byteArrayOf(
                                5, 0, 0, 1, 127, 0, 0, 1, 0, 0
                            )
                        )
                        output.flush()
                        val t = thread(isDaemon = true) {
                            runCatching {
                                input.copyTo(
                                    upstream.getOutputStream()
                                )
                            }
                        }
                        runCatching {
                            upstream.getInputStream()
                                .copyTo(output)
                        }
                        t.join(1_000)
                    }
                }
            }
        }
        val share = ShareTunnelServer(
            sessionPort = session.localPort,
            sessionUser = null,
            sessionPass = null,
            accessCode = "luwak-test12"
        )
        share.start(0)
        try {
            // Kode salah ditolak.
            Socket("127.0.0.1", share.boundPort).use { s ->
                s.soTimeout = 5_000
                val out = s.getOutputStream()
                val inp = s.getInputStream()
                out.write(byteArrayOf(5, 1, 2)); out.flush()
                assertEquals(5, inp.read())
                assertEquals(2, inp.read())
                writeAuth(out, "luwak-test12", "salah")
                assertEquals(1, inp.read())
                assertEquals(1, inp.read()) // gagal
            }
            // Kode benar: CONNECT ke tujuan, echo kembali.
            Socket("127.0.0.1", share.boundPort).use { s ->
                s.soTimeout = 5_000
                val out = s.getOutputStream()
                val inp = s.getInputStream()
                out.write(byteArrayOf(5, 1, 2)); out.flush()
                assertEquals(5, inp.read())
                assertEquals(2, inp.read())
                writeAuth(out, "luwak-test12", "luwak-test12")
                assertEquals(1, inp.read())
                assertEquals(0, inp.read()) // ok
                val host = "127.0.0.1"
                    .toByteArray(Charsets.UTF_8)
                out.write(
                    byteArrayOf(
                        5, 1, 0, 3, host.size.toByte()
                    )
                )
                out.write(host)
                out.write(target.localPort shr 8)
                out.write(target.localPort)
                out.flush()
                val reply = ByteArray(10)
                readFully(inp, reply)
                assertEquals(0, reply[1].toInt())
                out.write("halo".toByteArray())
                out.flush()
                val echo = ByteArray(4)
                readFully(inp, echo)
                assertEquals("halo", String(echo))
            }
        } finally {
            share.stop()
            runCatching { session.close() }
            runCatching { target.close() }
            sessionThread.join(1_000)
            targetThread.join(1_000)
        }
    }

    @Test
    fun `lima kode salah mengunci alamat klien`() {
        val share = ShareTunnelServer(
            sessionPort = 9,
            sessionUser = null,
            sessionPass = null,
            accessCode = "luwak-test12"
        )
        share.start(0)
        try {
            repeat(5) {
                Socket("127.0.0.1", share.boundPort).use { s ->
                    s.soTimeout = 5_000
                    val out = s.getOutputStream()
                    val inp = s.getInputStream()
                    out.write(byteArrayOf(5, 1, 2)); out.flush()
                    assertEquals(5, inp.read())
                    assertEquals(2, inp.read())
                    writeAuth(out, "luwak-test12", "salah")
                    assertEquals(1, inp.read())
                    assertEquals(1, inp.read())
                }
            }
            // Percobaan berikutnya ditolak sebelum greeting,
            // walau kodenya benar.
            Socket("127.0.0.1", share.boundPort).use { s ->
                s.soTimeout = 5_000
                val out = s.getOutputStream()
                val inp = s.getInputStream()
                out.write(byteArrayOf(5, 1, 2)); out.flush()
                assertEquals(-1, inp.read())
            }
        } finally {
            share.stop()
        }
    }

    private fun writeAuth(
        out: java.io.OutputStream,
        user: String,
        pass: String
    ) {
        val u = user.toByteArray(Charsets.UTF_8)
        val p = pass.toByteArray(Charsets.UTF_8)
        out.write(1); out.write(u.size); out.write(u)
        out.write(p.size); out.write(p); out.flush()
    }

    private fun readFully(
        input: java.io.InputStream,
        target: ByteArray
    ) {
        var offset = 0
        while (offset < target.size) {
            val read = input.read(
                target, offset, target.size - offset
            )
            check(read >= 0) { "EOF" }
            offset += read
        }
    }
}
