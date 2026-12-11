package com.luwaklieuk.tunnel.core.ssh

import android.util.Base64
import com.jcraft.jsch.SocketFactory
import com.luwaklieuk.tunnel.core.LogKind
import com.luwaklieuk.tunnel.core.LogLine
import com.luwaklieuk.tunnel.core.config.LuwakConfig
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.net.InetSocketAddress
import java.net.Socket
import java.net.UnknownHostException
import java.security.SecureRandom
import java.util.Collections
import java.util.WeakHashMap

/**
 * SocketFactory untuk JSch: TCP ke server:443, lalu handshake
 * WebSocket (HTTP Upgrade) dengan payload config, lalu — kalau
 * wsUseFraming=true — semua byte SSH dibungkus frame WebSocket
 * (WsInputStream/WsOutputStream). Kalau false, byte SSH mengalir
 * mentah setelah handshake (untuk server WS-to-TCP mentah).
 *
 * JSch memanggil createSocket() lalu getInputStream()/getOutputStream()
 * pada socket yang dikembalikan, jadi framing dipasang di sini.
 */
class WebSocketSocketFactory(
    private val config: LuwakConfig,
    private val onLog: (LogLine) -> Unit
) : SocketFactory {

    private val streams = Collections.synchronizedMap(
        WeakHashMap<Socket, Pair<InputStream, OutputStream>>()
    )

    override fun createSocket(host: String, port: Int): Socket {
        val socket = Socket()
        socket.connect(InetSocketAddress(host, port), 15_000)
        socket.soTimeout = 30_000
        val wsKey = Base64.encodeToString(
            ByteArray(16).also { SecureRandom().nextBytes(it) },
            Base64.NO_WRAP
        )
        val expanded = PayloadExpander.expand(config.payload, config)
        val request = if (expanded.isBlank()) {
            PayloadExpander.defaultRequest(config, wsKey)
        } else {
            if (!expanded.contains("Upgrade", ignoreCase = true)) {
                onLog(LogLine("Warning: payload tidak berisi header Upgrade websocket", LogKind.PINK))
            }
            if (expanded.endsWith("\r\n\r\n")) expanded else expanded + "\r\n\r\n"
        }
        socket.getOutputStream().write(request.toByteArray(Charsets.UTF_8))
        socket.getOutputStream().flush()
        val header = readHeader(socket.getInputStream())
        val statusLine = header.lineSequence().firstOrNull() ?: ""
        if (!statusLine.contains("101")) {
            socket.close()
            throw IOException("WebSocket handshake gagal: $statusLine")
        }
        if (config.wsUseFraming) {
            val wsOut = WsOutputStream(socket.getOutputStream())
            val wsIn = WsInputStream(socket.getInputStream()) { payload ->
                try { wsOut.sendControl(10, payload) } catch (_: Exception) { }
            }
            streams[socket] = wsIn to wsOut
        }
        return socket
    }

    private fun readHeader(input: InputStream): String {
        val bytes = mutableListOf<Byte>()
        val window = ArrayDeque<Byte>()
        while (bytes.size < 8192) {
            val b = input.read()
            if (b == -1) break
            bytes.add(b.toByte())
            window.addLast(b.toByte())
            if (window.size > 4) window.removeFirst()
            if (window.size == 4 && window.toList() == listOf(13.toByte(), 10.toByte(), 13.toByte(), 10.toByte())) {
                break
            }
        }
        return String(bytes.toByteArray(), Charsets.UTF_8)
    }

    override fun getInputStream(socket: Socket): InputStream =
        streams[socket]?.first ?: socket.getInputStream()

    override fun getOutputStream(socket: Socket): OutputStream =
        streams[socket]?.second ?: socket.getOutputStream()
}
