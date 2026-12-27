package com.luwaklieuk.tunnel.core.ssh

import com.jcraft.jsch.SocketFactory
import com.luwaklieuk.tunnel.core.LogLine
import com.luwaklieuk.tunnel.core.config.LuwakConfig
import java.io.InputStream
import java.io.OutputStream
import java.net.Socket

/**
 * SSH + SSL/TLS BENERAN: SSLSocket ke host:port (biasanya 443),
 * JSch di atasnya. Mode config semi-terbaca DIRECT_SNI masuk sini.
 * Lapisan TLS-nya bersama metode gabungan (wrapTls di
 * CombinedSshSocketFactory.kt): SNI = config.sni / host,
 * trust manager sistem kecuali allowInsecure ON (verifikasi
 * dilewati + log peringatan), sniVersion memaksa versi TLS.
 * Verifikasi hostname ON hanya bila SNI == host domain;
 * SNI bug-host/host IP digerbang InsecureGate (lihat wrapTls).
 * Kombinasi metode lain (payload/SlowDNS/HCR) ditangani
 * CombinedSshSocketFactory lewat SshTunnelEngine.
 */
class SshSslEngine : SshTunnelEngine() {
    override val modeName = "SSH Over SSL/TLS"

    override fun socketFactory(
        config: LuwakConfig,
        onLog: (LogLine) -> Unit,
        isCancelled: () -> Boolean,
        openSocket: (host: String, port: Int) -> Socket
    ): SocketFactory = SslSocketFactory(config, onLog, openSocket)
}

private class SslSocketFactory(
    private val config: LuwakConfig,
    private val onLog: (LogLine) -> Unit,
    private val openSocket: (host: String, port: Int) -> Socket
) : SocketFactory {

    override fun createSocket(host: String, port: Int): Socket {
        // TCP mentah dari openSocket (SshSocketConnector):
        // Custom IP mengganti alamat tujuan, Proxy lewat HTTP
        // CONNECT; SNI tetap dari config/host asli.
        val plain = openSocket(host, port)
        return try {
            wrapTls(plain, config, host, port, onLog)
        } catch (e: Exception) {
            try { plain.close() } catch (_: Exception) { }
            throw e
        }
    }

    override fun getInputStream(socket: Socket): InputStream =
        socket.getInputStream()

    override fun getOutputStream(socket: Socket): OutputStream =
        socket.getOutputStream()
}
