package com.luwaklieuk.tunnel.core.ssh

import com.jcraft.jsch.SocketFactory
import com.luwaklieuk.tunnel.core.LogKind
import com.luwaklieuk.tunnel.core.LogLine
import com.luwaklieuk.tunnel.core.config.LuwakConfig
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.net.InetSocketAddress
import java.net.Socket
import javax.net.ssl.SNIHostName
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLHandshakeException
import javax.net.ssl.SSLSocket

/**
 * SSH + SSL/TLS BENERAN: SSLSocket ke host:port (biasanya 443),
 * JSch di atasnya. Mode config DarkTunnel DIRECT_SNI masuk sini.
 *
 * SNI: config.sni kalau ada; kalau kosong (mis. config .dark
 * semi-terkunci yang SNI-nya di dalam encryptedLockedConfig)
 * pakai host. Log selalu menyebut SNI yang benar-benar dikirim.
 *
 * Keputusan jujur soal verifikasi:
 * - Trust manager BAWAAN SISTEM: sertifikat harus valid menurut
 *   Android. Sertifikat self-signed server akan GAGAL handshake
 *   dan pesan gagalnya menyebut TLS/sertifikat.
 * - Verifikasi hostname TIDAK dilakukan terhadap SNI: SNI di
 *   mode ini sering bug-host (domain lain), jadi mencocokkan
 *   sertifikat ke SNI pasti gagal. endpointIdentificationAlgorithm
 *   sengaja tidak diset (default SSLSocket mentah memang kosong).
 *
 * API dicek via javap android.jar 34: SSLSocket.setServerNames
 * + SNIHostName(String) ada sejak API 24 (minSdk 24 aman),
 * SSLContext.getDefault().socketFactory.createSocket(socket,
 * host, port, autoClose) untuk membungkus TCP yang sudah connect.
 */
class SshSslEngine : SshTunnelEngine() {
    override val modeName = "SSH Over SSL/TLS"

    override fun socketFactory(
        config: LuwakConfig,
        onLog: (LogLine) -> Unit
    ): SocketFactory = SslSocketFactory(config, onLog)
}

private class SslSocketFactory(
    private val config: LuwakConfig,
    private val onLog: (LogLine) -> Unit
) : SocketFactory {

    override fun createSocket(host: String, port: Int): Socket {
        val sni = config.sni.ifBlank { host }
        val sniSource = if (config.sni.isBlank()) "SNI kosong di config, pakai host" else "SNI dari config"
        onLog(LogLine("Menghubungkan TLS ke $host:$port • SNI: $sni ($sniSource)", LogKind.CYAN))
        val plain = Socket()
        plain.connect(InetSocketAddress(host, port), 15_000)
        plain.soTimeout = 30_000
        val ssl = try {
            SSLContext.getDefault().socketFactory
                .createSocket(plain, host, port, true) as SSLSocket
        } catch (e: Exception) {
            try { plain.close() } catch (_: Exception) { }
            throw IOException("TLS gagal dibuat ke $host:$port: ${e.message}", e)
        }
        ssl.soTimeout = 30_000
        // SNI harus diset SEBELUM handshake. SNIHostName menolak
        // IP literal / nama tidak valid — kalau begitu lanjut
        // tanpa SNI dan bilang terus terang di log.
        try {
            val params = ssl.sslParameters
            params.serverNames = listOf(SNIHostName(sni))
            ssl.sslParameters = params
        } catch (e: IllegalArgumentException) {
            onLog(LogLine("SNI '$sni' bukan hostname valid — handshake TLS tanpa SNI", LogKind.PINK))
        }
        onLog(
            LogLine(
                "Trust manager sistem • verifikasi hostname terhadap SNI: OFF",
                LogKind.NORMAL
            )
        )
        try {
            ssl.startHandshake()
        } catch (e: SSLHandshakeException) {
            try { ssl.close() } catch (_: Exception) { }
            throw IOException(
                "TLS handshake gagal ke $host:$port (SNI: $sni) — " +
                    "sertifikat server tidak dipercaya sistem atau server bukan TLS: ${e.message}",
                e
            )
        } catch (e: IOException) {
            try { ssl.close() } catch (_: Exception) { }
            throw IOException("TLS handshake gagal ke $host:$port (SNI: $sni): ${e.message}", e)
        }
        val session = ssl.session
        onLog(
            LogLine(
                "TLS handshake OK • ${session.protocol} • cipher: ${session.cipherSuite}",
                LogKind.CYAN
            )
        )
        return ssl
    }

    override fun getInputStream(socket: Socket): InputStream =
        socket.getInputStream()

    override fun getOutputStream(socket: Socket): OutputStream =
        socket.getOutputStream()
}
