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

/**
 * SSH + Payload BENERAN: TCP polos ke host:port (biasanya 80),
 * kirim payload HTTP hasil PayloadExpander, baca header respons
 * sampai baris kosong, lalu JSch di atas stream MENTAH (tanpa
 * framing WebSocket — itu bedanya dengan SSH + Websocket).
 *
 * Payload kosong -> default WebSocket GET (PayloadExpander.
 * defaultRequest), sama seperti factory Websocket.
 * Respons diterima hanya status 101 atau 200; status asli
 * selalu ditulis ke log, status lain = gagal jujur.
 */
class SshPayloadEngine : SshTunnelEngine() {
    override val modeName = "SSH Custom Payload"

    override fun socketFactory(
        config: LuwakConfig,
        onLog: (LogLine) -> Unit,
        openSocket: (host: String, port: Int) -> Socket
    ): SocketFactory = PayloadSocketFactory(config, onLog, openSocket)
}

private class PayloadSocketFactory(
    private val config: LuwakConfig,
    private val onLog: (LogLine) -> Unit,
    private val openSocket: (host: String, port: Int) -> Socket
) : SocketFactory {

    override fun createSocket(host: String, port: Int): Socket {
        onLog(LogLine("Menghubungkan TCP ke $host:$port • kirim payload", LogKind.CYAN))
        // TCP mentah dari openSocket (SshSocketConnector):
        // Custom IP mengganti alamat tujuan, Proxy lewat HTTP
        // CONNECT; payload [host] tetap host asli.
        val socket = openSocket(host, port)
        val expanded = PayloadExpander.expand(config.payload, config)
        val request = if (expanded.isBlank()) {
            val wsKey = Base64.encodeToString(
                ByteArray(16).also { SecureRandom().nextBytes(it) },
                Base64.NO_WRAP
            )
            PayloadExpander.defaultRequest(config, wsKey)
        } else {
            if (expanded.endsWith("\r\n\r\n")) expanded else expanded + "\r\n\r\n"
        }
        socket.getOutputStream().write(request.toByteArray(Charsets.UTF_8))
        socket.getOutputStream().flush()
        val header = readHttpHeaderBlock(socket.getInputStream())
        val statusLine = header.lineSequence().firstOrNull()?.trim() ?: ""
        // Status asli dari server, mis. "HTTP/1.1 200 OK".
        val statusCode = Regex("""^HTTP/\S+\s+(\d{3})""")
            .find(statusLine)?.groupValues?.get(1)?.toIntOrNull()
        onLog(
            LogLine(
                "Payload terkirim • respons server: ${statusLine.ifBlank { "(kosong)" }}",
                if (statusCode == 101 || statusCode == 200) LogKind.CYAN else LogKind.PINK
            )
        )
        if (statusCode != 101 && statusCode != 200) {
            socket.close()
            throw IOException(
                "Payload ditolak server: ${statusLine.ifBlank { "tidak ada respons HTTP" }}"
            )
        }
        return socket
    }

    override fun getInputStream(socket: Socket): InputStream =
        socket.getInputStream()

    override fun getOutputStream(socket: Socket): OutputStream =
        socket.getOutputStream()
}
