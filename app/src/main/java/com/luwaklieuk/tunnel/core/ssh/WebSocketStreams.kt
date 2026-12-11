package com.luwaklieuk.tunnel.core.ssh

import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.security.SecureRandom

/**
 * WebSocket framing RFC 6455, dipakai JSch sebagai transport SSH.
 * Client WAJIB mask frame yang dikirim; server tidak mask.
 * Opcode: 0 continuation, 1 text, 2 binary, 8 close, 9 ping, 10 pong.
 * Framing diuji spesifikasinya (round-trip, len 126/127, ping/pong,
 * close) sebelum ditulis di sini — lihat docs/SSH_WEBSOCKET_CORE.md.
 */
class WsOutputStream(private val out: OutputStream) : OutputStream() {

    private val random = SecureRandom()
    private val maxChunk = 32768

    override fun write(b: Int) {
        write(byteArrayOf(b.toByte()), 0, 1)
    }

    override fun write(b: ByteArray, off: Int, len: Int) {
        var remaining = len
        var offset = off
        while (remaining > 0) {
            val chunk = minOf(remaining, maxChunk)
            writeFrame(fin = true, opcode = 2, b, offset, chunk)
            offset += chunk
            remaining -= chunk
        }
    }

    fun sendControl(opcode: Int, payload: ByteArray) {
        writeFrame(fin = true, opcode = opcode, payload, 0, payload.size)
    }

    private fun writeFrame(fin: Boolean, opcode: Int, data: ByteArray, off: Int, len: Int) {
        val header = mutableListOf<Byte>()
        header.add(((if (fin) 0x80 else 0) or opcode).toByte())
        val maskKey = ByteArray(4).also { random.nextBytes(it) }
        when {
            len < 126 -> header.add((0x80 or len).toByte())
            len < 65536 -> {
                header.add((0x80 or 126).toByte())
                header.add((len shr 8).toByte())
                header.add(len.toByte())
            }
            else -> {
                header.add((0x80 or 127).toByte())
                for (shift in 56 downTo 0 step 8) header.add((len shr shift).toByte())
            }
        }
        header.addAll(maskKey.toList())
        out.write(header.toByteArray())
        for (i in 0 until len) {
            out.write(data[off + i].toInt() xor maskKey[i % 4].toInt())
        }
        out.flush()
    }

    override fun flush() = out.flush()
    override fun close() {
        try { sendControl(8, ByteArray(0)) } catch (_: Exception) { }
        out.close()
    }
}

class WsInputStream(
    private val input: InputStream,
    private val onPing: (ByteArray) -> Unit = {}
) : InputStream() {

    private var buffer: ByteArray = ByteArray(0)
    private var pos = 0
    private var closed = false

    override fun read(): Int {
        val b = ByteArray(1)
        return if (read(b, 0, 1) == -1) -1 else b[0].toInt() and 0xFF
    }

    override fun read(b: ByteArray, off: Int, len: Int): Int {
        if (closed) return -1
        while (pos >= buffer.size) {
            val next = readFrame() ?: run { closed = true; return -1 }
            buffer = next
            pos = 0
        }
        val n = minOf(len, buffer.size - pos)
        buffer.copyInto(b, off, pos, pos + n)
        pos += n
        return n
    }

    /** Baca satu pesan lengkap (gabungkan continuation), atau null saat close/EOF. */
    private fun readFrame(): ByteArray? {
        var message = ByteArray(0)
        while (true) {
            val first = input.read()
            if (first == -1) return if (message.isEmpty()) null else message
            val second = input.read()
            if (second == -1) return null
            val fin = first and 0x80 != 0
            val opcode = first and 0x0F
            val masked = second and 0x80 != 0
            var length = (second and 0x7F).toLong()
            if (length == 126L) {
                length = ((readByte() shl 8) or readByte()).toLong()
            } else if (length == 127L) {
                length = 0L
                repeat(8) { length = (length shl 8) or readByte().toLong() }
            }
            val maskKey = if (masked) ByteArray(4).also { readFully(it) } else null
            val payload = ByteArray(length.toInt())
            readFully(payload)
            val data = if (maskKey != null) {
                ByteArray(payload.size) { i -> (payload[i].toInt() xor maskKey[i % 4].toInt()).toByte() }
            } else payload
            when (opcode) {
                8 -> return null // close
                9 -> onPing(data) // ping -> pong dibalas pemanggil
                10 -> { /* pong, abaikan */ }
                0, 1, 2 -> {
                    message += data
                    if (fin) return message
                }
                else -> { /* opcode tak dikenal, abaikan */ }
            }
        }
    }

    private fun readByte(): Int {
        val v = input.read()
        if (v == -1) throw IOException("WebSocket: stream berakhir")
        return v
    }

    private fun readFully(buf: ByteArray) {
        var offset = 0
        while (offset < buf.size) {
            val n = input.read(buf, offset, buf.size - offset)
            if (n == -1) throw IOException("WebSocket: stream berakhir")
            offset += n
        }
    }

    override fun close() {
        closed = true
        input.close()
    }
}
