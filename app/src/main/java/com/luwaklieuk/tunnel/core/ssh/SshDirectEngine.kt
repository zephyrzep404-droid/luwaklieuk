package com.luwaklieuk.tunnel.core.ssh

import com.jcraft.jsch.SocketFactory
import com.luwaklieuk.tunnel.core.LogKind
import com.luwaklieuk.tunnel.core.LogLine
import com.luwaklieuk.tunnel.core.config.LuwakConfig
import java.io.InputStream
import java.io.OutputStream
import java.net.InetSocketAddress
import java.net.Socket

/**
 * SSH Direct BENERAN: TCP polos ke host:port, JSch di atasnya.
 * Tanpa Websocket, tanpa TLS, tanpa payload — mode paling dasar
 * ala HTTP Custom (biasanya port 22, tapi port ikut config).
 * Sesi/auth/SOCKS/latensi: SshTunnelEngine.
 */
class SshDirectEngine : SshTunnelEngine() {
    override val modeName = "SSH Direct"

    override fun socketFactory(
        config: LuwakConfig,
        onLog: (LogLine) -> Unit
    ): SocketFactory = DirectSocketFactory(onLog)
}

private class DirectSocketFactory(
    private val onLog: (LogLine) -> Unit
) : SocketFactory {

    override fun createSocket(host: String, port: Int): Socket {
        onLog(LogLine("Menghubungkan TCP langsung ke $host:$port", LogKind.CYAN))
        val socket = Socket()
        socket.connect(InetSocketAddress(host, port), 15_000)
        socket.soTimeout = 30_000
        return socket
    }

    override fun getInputStream(socket: Socket): InputStream =
        socket.getInputStream()

    override fun getOutputStream(socket: Socket): OutputStream =
        socket.getOutputStream()
}
