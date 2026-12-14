package com.luwaklieuk.tunnel.core.ssh

import android.util.Base64
import com.jcraft.jsch.SocketFactory
import com.luwaklieuk.tunnel.core.LogKind
import com.luwaklieuk.tunnel.core.LogLine
import com.luwaklieuk.tunnel.core.config.LuwakConfig
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.net.Socket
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
 *
 * TCP mentahnya dibuka openSocket (SshSocketConnector): Custom
 * IP mengganti alamat tujuan, Proxy Host/Port lewat HTTP
 * CONNECT dulu — payload/Host header tetap memakai host asli.
 */
class WebSocketSocketFactory(
    private val config: LuwakConfig,
    private val onLog: (LogLine) -> Unit,
    private val openSocket: (host: String, port: Int) -> Socket
) : SocketFactory {

    private val streams = Collections.synchronizedMap(
        WeakHashMap<Socket, Pair<InputStream, OutputStream>>()
    )

    override fun createSocket(host: String, port: Int): Socket {
        val socket = openSocket(host, port)
        val wsKey = Base64.encodeToString(
            ByteArray(16).also { SecureRandom().nextBytes(it) },
            Base64.NO_WRAP
        )
        val expanded = PayloadExpander.expandParts(
            config.payload, config, wsKey
        )
        if (expanded.isBlank) {
            val request = PayloadExpander.defaultRequest(config, wsKey)
            socket.getOutputStream()
                .write(request.toByteArray(Charsets.UTF_8))
            socket.getOutputStream().flush()
        } else {
            if (!expanded.text.contains("Upgrade", ignoreCase = true)) {
                onLog(LogLine("Warning: payload tidak berisi header Upgrade websocket", LogKind.PINK))
            }
            val parts = if (expanded.text.endsWith("\r\n\r\n")) {
                expanded
            } else {
                expanded.copy(
                    parts = expanded.parts +
                        PayloadExpander.Part("\r\n\r\n")
                )
            }
            PayloadExpander.writeParts(socket, parts, onLog)
        }
        val header = readHttpHeaderBlock(socket.getInputStream())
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

    override fun getInputStream(socket: Socket): InputStream =
        streams[socket]?.first ?: socket.getInputStream()

    override fun getOutputStream(socket: Socket): OutputStream =
        streams[socket]?.second ?: socket.getOutputStream()
}
