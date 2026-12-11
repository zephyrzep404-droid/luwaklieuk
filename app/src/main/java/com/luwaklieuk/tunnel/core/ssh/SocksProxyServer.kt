package com.luwaklieuk.tunnel.core.ssh

import com.jcraft.jsch.ChannelDirectTCPIP
import com.jcraft.jsch.Session
import com.luwaklieuk.tunnel.core.LogKind
import com.luwaklieuk.tunnel.core.LogLine
import java.io.DataInputStream
import java.io.InputStream
import java.io.OutputStream
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicBoolean

/**
 * SOCKS5 proxy lokal (127.0.0.1:{port}) di atas session JSch.
 *
 * Kenapa file ini ada: JSch (termasuk fork mwiede) TIDAK punya
 * setPortForwardingD — dynamic forwarding tidak ada di API-nya.
 * Dicek langsung di jar aslinya (javap): jsch 0.2.18, 0.2.21,
 * 2.28.9, dan com.jcraft 0.1.55 — semuanya hanya punya L/R.
 * Jadi SOCKS-nya diimplementasi di sini: tiap koneksi SOCKS
 * dibuka sebagai channel "direct-tcpip" ke host tujuan.
 *
 * Dukungan: CONNECT saja, alamat IPv4 / domain / IPv6, tanpa
 * autentikasi (proxy lokal, hanya diakses tun2socks di perangkat
 * yang sama).
 *
 * Batasan jujur: UDP ASSOCIATE belum diimplementasi. hev
 * memakai SOCKS5 UDP ASSOCIATE untuk paket UDP dari TUN
 * (mis. DNS), jadi trafik UDP belum lewat proxy ini — hanya
 * TCP yang jalan sampai UDP associate ditambahkan.
 *
 * start() tidak blocking (accept jalan di thread sendiri).
 * stop() menutup server socket + semua koneksi aktif.
 */
class SocksProxyServer(
    private val session: Session,
    private val port: Int,
    private val onLog: (LogLine) -> Unit
) {
    private var serverSocket: ServerSocket? = null
    private var acceptThread: Thread? = null
    private val running = AtomicBoolean(false)
    private val activeSockets = CopyOnWriteArrayList<Socket>()
    private val activeChannels = CopyOnWriteArrayList<ChannelDirectTCPIP>()

    fun start() {
        if (running.getAndSet(true)) return
        val server = ServerSocket(port, 50, InetAddress.getByName("127.0.0.1"))
        serverSocket = server
        val thread = Thread({
            while (running.get()) {
                try {
                    val client = server.accept()
                    activeSockets.add(client)
                    Thread({ handleClient(client) }, "luwak-socks-client").apply {
                        isDaemon = true
                        start()
                    }
                } catch (_: Exception) {
                    // accept() gagal saat stop() menutup server socket — keluar.
                    if (running.get()) {
                        onLog(LogLine("SOCKS accept error", LogKind.PINK))
                    }
                    break
                }
            }
        }, "luwak-socks-accept").apply { isDaemon = true }
        acceptThread = thread
        thread.start()
        onLog(LogLine("SOCKS proxy: 127.0.0.1:$port", LogKind.CYAN))
    }

    fun stop() {
        running.set(false)
        try { serverSocket?.close() } catch (_: Exception) { }
        serverSocket = null
        acceptThread = null
        for (socket in activeSockets) {
            try { socket.close() } catch (_: Exception) { }
        }
        activeSockets.clear()
        for (channel in activeChannels) {
            try { channel.disconnect() } catch (_: Exception) { }
        }
        activeChannels.clear()
    }

    private fun handleClient(socket: Socket) {
        var channel: ChannelDirectTCPIP? = null
        try {
            val input = DataInputStream(socket.getInputStream())
            val output = socket.getOutputStream()

            // --- SOCKS5 greeting: VER, NMETHODS, METHODS ---
            val version = input.readUnsignedByte()
            val nMethods = input.readUnsignedByte()
            if (version != 5 || nMethods <= 0) {
                replyError(output, 0xFF)
                return
            }
            val methods = ByteArray(nMethods)
            input.readFully(methods) // metode auth diabaikan: no-auth
            output.write(byteArrayOf(0x05, 0x00))
            output.flush()

            // --- SOCKS5 request: VER, CMD, RSV, ATYP, ADDR, PORT ---
            val reqVersion = input.readUnsignedByte()
            val cmd = input.readUnsignedByte()
            input.readUnsignedByte() // RSV
            val atyp = input.readUnsignedByte()
            if (reqVersion != 5 || cmd != 0x01) { // hanya CONNECT
                replyError(output, 0x07)
                return
            }
            val host = when (atyp) {
                0x01 -> { // IPv4
                    val b = ByteArray(4)
                    input.readFully(b)
                    b.joinToString(".") { (it.toInt() and 0xFF).toString() }
                }
                0x03 -> { // domain
                    val len = input.readUnsignedByte()
                    val b = ByteArray(len)
                    input.readFully(b)
                    String(b, Charsets.UTF_8)
                }
                0x04 -> { // IPv6
                    val b = ByteArray(16)
                    input.readFully(b)
                    val parts = (0 until 8).map {
                        ((b[it * 2].toInt() and 0xFF) shl 8) or (b[it * 2 + 1].toInt() and 0xFF)
                    }
                    parts.joinToString(":") { it.toString(16) }
                }
                else -> {
                    replyError(output, 0x08)
                    return
                }
            }
            val destPort = input.readUnsignedShort()

            // --- Buka channel direct-tcpip ke tujuan ---
            try {
                val ch = session.openChannel("direct-tcpip") as ChannelDirectTCPIP
                channel = ch
                activeChannels.add(ch)
                ch.setHost(host)
                ch.setPort(destPort)
                ch.setOrgIPAddress("127.0.0.1")
                ch.setOrgPort(socket.localPort)
                ch.connect(10_000)
            } catch (e: Exception) {
                replyError(output, 0x05)
                onLog(LogLine("SOCKS $host:$destPort gagal: ${e.message}", LogKind.PINK))
                return
            }

            // --- Sukses: balas BND.ADDR 0.0.0.0:0, lalu pompa data ---
            output.write(byteArrayOf(0x05, 0x00, 0x00, 0x01, 0, 0, 0, 0, 0, 0))
            output.flush()
            val ch = channel
            val channelIn: InputStream = ch.inputStream
            val channelOut: OutputStream = ch.outputStream
            val socketIn: InputStream = socket.getInputStream()
            val socketOut: OutputStream = socket.getOutputStream()
            val pumpOut = Thread({ pump(socketIn, channelOut) }, "luwak-socks-pump-out").apply { isDaemon = true }
            val pumpIn = Thread({ pump(channelIn, socketOut) }, "luwak-socks-pump-in").apply { isDaemon = true }
            pumpOut.start()
            pumpIn.start()
            pumpOut.join()
            // Satu arah selesai (klien putus / channel tutup) — tutup
            // sisi lain supaya pump satunya juga berhenti.
            try { socket.close() } catch (_: Exception) { }
            try { ch.disconnect() } catch (_: Exception) { }
            pumpIn.join(2000)
        } catch (_: Exception) {
            // Koneksi klien putus / handshake gagal — tutup saja.
        } finally {
            try { channel?.disconnect() } catch (_: Exception) { }
            channel?.let { activeChannels.remove(it) }
            try { socket.close() } catch (_: Exception) { }
            activeSockets.remove(socket)
        }
    }

    private fun replyError(output: OutputStream, code: Int) {
        try {
            output.write(byteArrayOf(0x05, code.toByte(), 0x00, 0x01, 0, 0, 0, 0, 0, 0))
            output.flush()
        } catch (_: Exception) { }
    }

    /** Salin byte dari [input] ke [output] sampai EOF/error. */
    private fun pump(input: InputStream, output: OutputStream) {
        val buf = ByteArray(8192)
        try {
            while (true) {
                val n = input.read(buf)
                if (n < 0) break
                output.write(buf, 0, n)
                output.flush()
            }
        } catch (_: Exception) {
            // Sisi lain menutup — pump berhenti.
        }
    }
}
