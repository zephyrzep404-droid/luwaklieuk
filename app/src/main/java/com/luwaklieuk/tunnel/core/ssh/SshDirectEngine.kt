package com.luwaklieuk.tunnel.core.ssh

import com.jcraft.jsch.SocketFactory
import com.luwaklieuk.tunnel.core.LogKind
import com.luwaklieuk.tunnel.core.LogLine
import com.luwaklieuk.tunnel.core.config.LuwakConfig
import java.io.InputStream
import java.io.OutputStream
import java.net.Socket

/**
 * SSH Direct BENERAN: TCP polos ke host:port, JSch di atasnya.
 * Tanpa Websocket, tanpa TLS, tanpa payload — mode paling dasar
 * khas Luwaklieuk (biasanya port 22, tapi port ikut config).
 * Sesi/auth/SOCKS/latensi: SshTunnelEngine. Alamat TCP-nya
 * dibuka openSocket (SshSocketConnector): Custom IP mengganti
 * alamat tujuan dan Proxy Host/Port lewat HTTP CONNECT, sama
 * seperti tiga mode SSH lain — log connector menyebut jalurnya
 * apa adanya, jadi baris di sini tidak mengklaim "langsung"
 * kalau ternyata lewat proxy.
 */
class SshDirectEngine : SshTunnelEngine() {
    override val modeName = "SSH Direct"

    override fun socketFactory(
        config: LuwakConfig,
        onLog: (LogLine) -> Unit,
        isCancelled: () -> Boolean,
        openSocket: (host: String, port: Int) -> Socket
    ): SocketFactory = DirectSocketFactory(onLog, openSocket)
}

private class DirectSocketFactory(
    private val onLog: (LogLine) -> Unit,
    private val openSocket: (host: String, port: Int) -> Socket
) : SocketFactory {

    override fun createSocket(host: String, port: Int): Socket {
        onLog(LogLine("Menghubungkan TCP ke $host:$port", LogKind.CYAN))
        return openSocket(host, port)
    }

    override fun getInputStream(socket: Socket): InputStream =
        socket.getInputStream()

    override fun getOutputStream(socket: Socket): OutputStream =
        socket.getOutputStream()
}
