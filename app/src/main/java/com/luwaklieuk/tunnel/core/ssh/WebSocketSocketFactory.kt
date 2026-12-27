package com.luwaklieuk.tunnel.core.ssh

import android.util.Base64
import com.jcraft.jsch.SocketFactory
import com.luwaklieuk.tunnel.core.LogKind
import com.luwaklieuk.tunnel.core.LogLine
import com.luwaklieuk.tunnel.core.config.LuwakConfig
import java.io.ByteArrayInputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.io.SequenceInputStream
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
    private val isCancelled: () -> Boolean = { false },
    private val openSocket: (host: String, port: Int) -> Socket
) : SocketFactory {

    private val streams = Collections.synchronizedMap(
        WeakHashMap<Socket, Pair<InputStream, OutputStream>>()
    )

    /**
     * Transport hasil deteksi sesudah 101 (null = belum
     * handshake). Dipakai lapisan Enhanced: banner hanya
     * dilepas terpisah pada transport mentah.
     */
    var lastTransportFramed: Boolean? = null
        private set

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
            PayloadExpander.writeParts(socket, parts, onLog, isCancelled)
        }
        if (isCancelled()) {
            socket.close()
            throw IOException(
                "Dibatalkan user saat mengirim payload"
            )
        }
        val header = readHttpHeaderBlock(socket.getInputStream())
        if (isCancelled()) {
            socket.close()
            throw IOException(
                "Dibatalkan user saat mengirim payload"
            )
        }
        val statusLine = header.lineSequence().firstOrNull() ?: ""
        if (!statusLine.contains("101")) {
            socket.close()
            throw IOException("WebSocket handshake gagal: $statusLine")
        }
        // Deteksi transport dari byte sesudah 101: server
        // SSH WS umum mengirim blok 200 + banner SSH
        // mentah (tanpa framing); memasang framing ke
        // stream mentah membunuhnya sebelum auth.
        // Peek dibatasi 2,5 dtk; server yang menunggu
        // banner client jatuh ke wsUseFraming config.
        val previousTimeout = socket.soTimeout
        val peek = try {
            socket.soTimeout = 2_500
            peekWsTransport(
                socket.getInputStream(), config.wsUseFraming
            )
        } finally {
            socket.soTimeout = previousTimeout
        }
        val framed = peek.transport == WsTransport.FRAMED
        lastTransportFramed = framed
        onLog(
            LogLine(
                "WebSocket: 101 OK" +
                    (peek.secondStatusLine?.let {
                        " • respons kedua: $it"
                    } ?: "") +
                    if (framed) {
                        " • framing WebSocket aktif"
                    } else {
                        " • SSH mentah sesudah upgrade " +
                            "(tanpa framing)"
                    } +
                    if (peek.usedFallback) {
                        " • tidak ada byte awal, ikut konfig"
                    } else if (peek.prefix.isNotEmpty()) {
                        val head = String(
                            peek.prefix, Charsets.US_ASCII
                        )
                        if (head.startsWith("SSH-")) {
                            " • banner SSH terbaca"
                        } else {
                            " • byte awal: " + head.map {
                                if (it.code in 32..126) it else '.'
                            }.joinToString("")
                        }
                    } else {
                        ""
                    },
                LogKind.CYAN
            )
        )
        val prefixed: InputStream = if (peek.prefix.isEmpty()) {
            socket.getInputStream()
        } else {
            SequenceInputStream(
                ByteArrayInputStream(peek.prefix),
                socket.getInputStream()
            )
        }
        if (framed) {
            val wsOut = WsOutputStream(socket.getOutputStream())
            val wsIn = WsInputStream(prefixed) { payload ->
                try { wsOut.sendControl(10, payload) } catch (_: Exception) { }
            }
            streams[socket] = wsIn to wsOut
        } else {
            streams[socket] = prefixed to socket.getOutputStream()
        }
        return socket
    }

    override fun getInputStream(socket: Socket): InputStream =
        streams[socket]?.first ?: socket.getInputStream()

    override fun getOutputStream(socket: Socket): OutputStream =
        streams[socket]?.second ?: socket.getOutputStream()
}
