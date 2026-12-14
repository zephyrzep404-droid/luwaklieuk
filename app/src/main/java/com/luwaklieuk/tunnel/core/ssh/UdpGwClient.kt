package com.luwaklieuk.tunnel.core.ssh

import com.jcraft.jsch.ChannelDirectTCPIP
import com.jcraft.jsch.Session
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Client badvpn udpgw (0.1.32): UDP lewat tunnel SSH.
 *
 * Server SSH yang mendukung menjalankan badvpn-udpgw
 * (biasanya listen 127.0.0.1:7300 di server); client ini
 * membuka channel SSH "direct-tcpip" ke sana lalu
 * memultipleks banyak flow UDP di atas satu koneksi TCP
 * itu, persis protokol badvpn udpgw:
 *
 *   frame = size uint16 LE (di luar field size)
 *         + flags uint8 + conid uint16 LE
 *         + alamat IP tujuan/sumber (4 atau 16 byte)
 *         + port uint16 network-order + payload UDP
 *   flags: 0x01 keepalive, 0x02 rebind (buang flow lama
 *          conid ini), 0x04 DNS, 0x08 alamat IPv6.
 *
 * Format diverifikasi dari header protokol badvpn
 * (udpgw_proto.h) + implementasi client/server udpgw
 * terbuka yang kompatibel — bukan karangan.
 *
 * Batas jujur:
 * - Ini BUKAN protokol UDP Custom (client resminya
 *   tertutup); akun UDP Custom TIDAK kompatibel dengan
 *   jalur ini. UDPGW hanya jalan bila server SSH memang
 *   menjalankan badvpn-udpgw.
 * - Tujuan hanya alamat IP (protokolnya tidak membawa
 *   nama domain); pemanggil membuang tujuan domain.
 * - connect() blocking (timeout channel 10 dtk) —
 *   pemanggil menjalankannya di thread sendiri.
 */
internal class UdpGwClient(
    private val session: Session,
    private val host: String,
    private val port: Int,
    /** Balasan UDP dari server: conid, IP sumber, port, data. */
    private val onPacket: (
        conid: Int,
        srcIp: ByteArray,
        srcPort: Int,
        data: ByteArray
    ) -> Unit,
    /** Koneksi putus bukan karena close() kita. */
    private val onClosed: (reason: String) -> Unit
) {
    private var channel: ChannelDirectTCPIP? = null
    private var input: InputStream? = null
    private var output: OutputStream? = null
    private val closedByUs = AtomicBoolean(false)
    private val closedNotified = AtomicBoolean(false)
    private val writeLock = Any()

    /**
     * Buka channel direct-tcpip ke udpgw + mulai thread
     * reader & keepalive. Melempar exception apa adanya
     * bila server tidak menjalankan udpgw (channel ditolak)
     * supaya pemanggil bisa me-log kegagalan dengan jelas.
     */
    fun connect() {
        val ch = session.openChannel("direct-tcpip")
            as ChannelDirectTCPIP
        channel = ch
        ch.setHost(host)
        ch.setPort(port)
        ch.setOrgIPAddress("127.0.0.1")
        ch.setOrgPort(0)
        // Stream sebelum connect, pola yang sama dengan
        // SOCKS CONNECT/DNS (byte pertama tidak hilang).
        input = ch.inputStream
        output = ch.outputStream
        ch.connect(10_000)
        Thread({ readerLoop() }, "luwak-udpgw-read").apply {
            isDaemon = true
            start()
        }
        Thread({ keepaliveLoop() }, "luwak-udpgw-keepalive")
            .apply {
                isDaemon = true
                start()
            }
    }

    /**
     * Kirim satu datagram UDP. [rebind] = paket pertama
     * conid ini (server membuang flow lama conid sama).
     * False = koneksi mati; pemanggil membuang paket +
     * menghitungnya, reader akan memanggil onClosed.
     */
    fun send(
        conid: Int,
        destIp: ByteArray,
        destPort: Int,
        payload: ByteArray,
        rebind: Boolean
    ): Boolean {
        val out = output ?: return false
        if (destIp.size != 4 && destIp.size != 16) return false
        var flags = 0
        if (rebind) flags = flags or FLAG_REBIND
        if (destIp.size == 16) flags = flags or FLAG_IPV6
        val size = 3 + destIp.size + 2 + payload.size
        if (size > 0xFFFF) return false
        val frame = ByteArray(2 + size)
        frame[0] = (size and 0xFF).toByte()
        frame[1] = ((size shr 8) and 0xFF).toByte()
        frame[2] = flags.toByte()
        frame[3] = (conid and 0xFF).toByte()
        frame[4] = ((conid shr 8) and 0xFF).toByte()
        destIp.copyInto(frame, 5)
        val portOffset = 5 + destIp.size
        frame[portOffset] = ((destPort shr 8) and 0xFF).toByte()
        frame[portOffset + 1] = (destPort and 0xFF).toByte()
        payload.copyInto(frame, portOffset + 2)
        return try {
            synchronized(writeLock) {
                out.write(frame)
                out.flush()
            }
            true
        } catch (_: Exception) {
            false
        }
    }

    fun close() {
        closedByUs.set(true)
        try { channel?.disconnect() } catch (_: Exception) { }
        channel = null
        input = null
        output = null
    }

    private fun readerLoop() {
        val stream = input ?: return
        var reason = "koneksi UDPGW ditutup server"
        try {
            while (!closedByUs.get()) {
                val sizeLo = stream.read()
                if (sizeLo < 0) break
                val sizeHi = stream.read()
                if (sizeHi < 0) break
                val size = sizeLo or (sizeHi shl 8)
                if (size < 3 || size > MAX_FRAME_SIZE) {
                    reason = "frame UDPGW tidak valid " +
                        "(size $size) — server di $host:$port " +
                        "mungkin bukan badvpn-udpgw"
                    break
                }
                val body = ByteArray(size)
                var read = 0
                while (read < size) {
                    val n = stream.read(body, read, size - read)
                    if (n < 0) break
                    read += n
                }
                if (read < size) break
                val flags = body[0].toInt() and 0xFF
                if (flags and FLAG_KEEPALIVE != 0) continue
                val conid = (body[1].toInt() and 0xFF) or
                    ((body[2].toInt() and 0xFF) shl 8)
                val ipSize = if (flags and FLAG_IPV6 != 0) 16 else 4
                if (size < 3 + ipSize + 2) continue
                val srcIp = body.copyOfRange(3, 3 + ipSize)
                val portOffset = 3 + ipSize
                val srcPort =
                    ((body[portOffset].toInt() and 0xFF) shl 8) or
                        (body[portOffset + 1].toInt() and 0xFF)
                val data = body.copyOfRange(portOffset + 2, size)
                try {
                    onPacket(conid, srcIp, srcPort, data)
                } catch (_: Exception) {
                    // Satu balasan gagal diteruskan tidak
                    // mematikan reader.
                }
            }
        } catch (e: IOException) {
            reason = "koneksi UDPGW putus: ${e.message}"
        } catch (e: Exception) {
            reason = "koneksi UDPGW putus: ${e.message}"
        }
        if (!closedByUs.get() &&
            closedNotified.compareAndSet(false, true)
        ) {
            onClosed(reason)
        }
    }

    /**
     * badvpn-udpgw memutus client yang diam (timer ~20 dtk
     * di server), jadi kirim frame keepalive tiap 10 dtk:
     * size=3, flags=keepalive, conid=0, tanpa alamat/data.
     */
    private fun keepaliveLoop() {
        while (!closedByUs.get()) {
            try {
                Thread.sleep(KEEPALIVE_INTERVAL_MS)
            } catch (_: InterruptedException) {
                return
            }
            if (closedByUs.get()) return
            val out = output ?: return
            try {
                synchronized(writeLock) {
                    out.write(
                        byteArrayOf(
                            3, 0,
                            FLAG_KEEPALIVE.toByte(), 0, 0
                        )
                    )
                    out.flush()
                }
            } catch (_: Exception) {
                // Reader akan melaporkan putusnya koneksi.
                return
            }
        }
    }

    private companion object {
        const val FLAG_KEEPALIVE = 0x01
        const val FLAG_REBIND = 0x02
        const val FLAG_IPV6 = 0x08
        const val MAX_FRAME_SIZE = 65535
        const val KEEPALIVE_INTERVAL_MS = 10_000L
    }
}
