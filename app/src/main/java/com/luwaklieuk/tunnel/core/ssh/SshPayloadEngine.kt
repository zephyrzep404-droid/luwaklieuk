package com.luwaklieuk.tunnel.core.ssh

import com.jcraft.jsch.SocketFactory
import com.luwaklieuk.tunnel.core.LogKind
import com.luwaklieuk.tunnel.core.LogLine
import com.luwaklieuk.tunnel.core.config.LuwakConfig
import java.io.InputStream
import java.io.OutputStream
import java.net.Socket

/**
 * SSH + Payload BENERAN: TCP polos ke host:port (biasanya 80),
 * kirim payload HTTP hasil PayloadExpander, baca header respons
 * sampai baris kosong, lalu JSch di atas stream MENTAH (tanpa
 * framing WebSocket — itu bedanya dengan SSH + Websocket).
 * Inject-nya bersama metode gabungan (injectPayload di
 * CombinedSshSocketFactory.kt): payload kosong -> default
 * WebSocket GET, respons diterima hanya 101/200.
 * Enhanced ON (0.1.32): sesudah payload, banner SSH
 * server dibaca & dilepas sebelum handshake JSch lalu
 * disajikan kembali di depan stream JSch
 * (EnhancedBanner.kt) — untuk server yang macet di banner.
 */
class SshPayloadEngine : SshTunnelEngine() {
    override val modeName = "SSH Custom Payload"

    override fun socketFactory(
        config: LuwakConfig,
        onLog: (LogLine) -> Unit,
        isCancelled: () -> Boolean,
        openSocket: (host: String, port: Int) -> Socket
    ): SocketFactory = PayloadSocketFactory(
        config, onLog, isCancelled, openSocket
    )
}

private class PayloadSocketFactory(
    private val config: LuwakConfig,
    private val onLog: (LogLine) -> Unit,
    private val isCancelled: () -> Boolean,
    private val openSocket: (host: String, port: Int) -> Socket
) : SocketFactory {

    // Banner hasil drain Enhanced; di-prepend ke stream
    // yang dibaca JSch (getInputStream).
    private var enhancedSocket: Socket? = null
    private var enhancedPrefix: ByteArray? = null

    override fun createSocket(host: String, port: Int): Socket {
        onLog(
            LogLine(
                "Menghubungkan TCP ke $host:$port • kirim payload",
                LogKind.CYAN
            )
        )
        // TCP mentah dari openSocket (SshSocketConnector):
        // Custom IP mengganti alamat tujuan, Proxy lewat HTTP
        // CONNECT; payload [host] tetap host asli.
        val socket = openSocket(host, port)
        return try {
            val (_, prefix) = injectPayload(socket, config, onLog, isCancelled)
            if (prefix.isNotEmpty()) {
                // Awal banner SSH terbaca saat memeriksa
                // blok HTTP kedua: sajikan kembali ke JSch.
                enhancedPrefix = prefix
                enhancedSocket = socket
            }
            if (config.useEnhanced || config.payloadEnhanced) {
                enhancedPrefix = drainSshBanner(socket, onLog)
                enhancedSocket = socket
            }
            socket
        } catch (e: Exception) {
            try { socket.close() } catch (_: Exception) { }
            throw e
        }
    }

    override fun getInputStream(socket: Socket): InputStream =
        if (socket === enhancedSocket) {
            prependStream(enhancedPrefix, socket.getInputStream())
        } else {
            socket.getInputStream()
        }

    override fun getOutputStream(socket: Socket): OutputStream =
        socket.getOutputStream()
}
