package com.luwaklieuk.tunnel.core.tools

import java.io.InputStream
import java.io.OutputStream
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.security.SecureRandom
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger

/**
 * Bagikan Tunnel (0.2.28, poin 8): proxy SOCKS5 di jaringan
 * lokal yang meneruskan tiap koneksi lewat SOCKS sesi tunnel
 * aktif (127.0.0.1:port sesi + auth sesi). Perangkat lain di
 * jaringan yang sama mengisi alamat IP lokal HP ini + port
 * bagikan, username/password = kode akses yang tampil.
 *
 * Keamanan jujur:
 * - Wajib kode akses (auth SOCKS5 username/password);
 *   kode salah ditolak, tidak ada mode tanpa kode.
 * - Hanya meneruskan bila tunnel CONNECTED dan sesi SOCKS
 *   tersedia; pemanggil memeriksa itu sebelum start dan
 *   menghentikan server saat tunnel putus.
 * - Kode akses dibuat acak tiap server dinyalakan dan
 *   tidak disimpan.
 * - UDP ASSOCIATE tidak didukung: ditolak jujur (reply
 *   command not supported), hanya CONNECT TCP.
 */
class ShareTunnelServer(
    private val sessionPort: Int,
    private val sessionUser: String?,
    private val sessionPass: String?,
    val accessCode: String = newAccessCode()
) {
    private val running = AtomicBoolean(false)
    private var serverSocket: ServerSocket? = null
    private val pool = Executors.newCachedThreadPool { r ->
        Thread(r, "luwak-share-tunnel").apply { isDaemon = true }
    }
    val clientCount = AtomicInteger(0)

    /** Port yang benar-benar terikat, 0 bila belum jalan. */
    @Volatile
    var boundPort: Int = 0
        private set

    val isRunning: Boolean get() = running.get()

    /** Mulai dengar di semua antarmuka lokal. Port 0 = bebas
     * dipilih OS. Melempar bila port terpakai — pemanggil
     * melaporkan jujur, tidak pura-pura jalan. */
    fun start(port: Int = DEFAULT_PORT) {
        check(!running.get()) { "Bagikan Tunnel sudah jalan" }
        val socket = ServerSocket(port, 50)
        serverSocket = socket
        boundPort = socket.localPort
        running.set(true)
        pool.execute {
            while (running.get()) {
                val client = try {
                    socket.accept()
                } catch (_: Exception) {
                    break
                }
                pool.execute { handle(client) }
            }
        }
    }

    fun stop() {
        running.set(false)
        runCatching { serverSocket?.close() }
        serverSocket = null
        boundPort = 0
        pool.shutdownNow()
    }

    private fun handle(client: Socket) {
        clientCount.incrementAndGet()
        var upstream: Socket? = null
        try {
            client.soTimeout = HANDSHAKE_TIMEOUT_MS
            val input = client.getInputStream()
            val output = client.getOutputStream()
            if (!authenticate(input, output)) return
            val target = readConnectRequest(input, output)
                ?: return
            upstream = dialThroughSession(target.first, target.second)
            if (upstream == null) {
                writeReply(output, REP_GENERAL_FAILURE)
                return
            }
            writeReply(output, REP_SUCCESS)
            client.soTimeout = 0
            upstream.soTimeout = 0
            relay(client, upstream)
        } catch (_: Exception) {
            // Klien putus / handshake rusak: tutup saja,
            // tidak ada status palsu yang dilaporkan.
        } finally {
            clientCount.decrementAndGet()
            runCatching { upstream?.close() }
            runCatching { client.close() }
        }
    }

    /** SOCKS5 greeting + username/password auth (RFC 1928/1929).
     * Hanya metode auth yang diterima; kode harus persis. */
    private fun authenticate(
        input: InputStream,
        output: OutputStream
    ): Boolean {
        val version = input.read()
        if (version != 5) return false
        val methodCount = input.read()
        if (methodCount <= 0) return false
        val methods = ByteArray(methodCount)
        if (!readFully(input, methods)) return false
        if (methods.none { it.toInt() == METHOD_USER_PASS }) {
            output.write(byteArrayOf(5, METHOD_NONE.toByte()))
            output.flush()
            return false
        }
        output.write(byteArrayOf(5, METHOD_USER_PASS.toByte()))
        output.flush()
        // Sub-negosiasi username/password.
        if (input.read() != 1) return false
        val userLen = input.read()
        if (userLen <= 0) return false
        val user = ByteArray(userLen)
        if (!readFully(input, user)) return false
        val passLen = input.read()
        if (passLen <= 0) return false
        val pass = ByteArray(passLen)
        if (!readFully(input, pass)) return false
        val ok = codeMatches(
            String(user, Charsets.UTF_8),
            String(pass, Charsets.UTF_8),
            accessCode
        )
        output.write(byteArrayOf(1, if (ok) 0 else 1))
        output.flush()
        return ok
    }

    /** Baca request CONNECT; kembalikan host+port tujuan.
     * Perintah lain (BIND/UDP) ditolak jujur. */
    private fun readConnectRequest(
        input: InputStream,
        output: OutputStream
    ): Pair<String, Int>? {
        val header = ByteArray(4)
        if (!readFully(input, header)) return null
        if (header[0].toInt() != 5) return null
        if (header[1].toInt() != CMD_CONNECT) {
            writeReply(output, REP_COMMAND_NOT_SUPPORTED)
            return null
        }
        val host = when (header[3].toInt()) {
            ATYP_IPV4 -> {
                val bytes = ByteArray(4)
                if (!readFully(input, bytes)) return null
                InetAddress.getByAddress(bytes).hostAddress
            }
            ATYP_DOMAIN -> {
                val len = input.read()
                if (len <= 0) return null
                val bytes = ByteArray(len)
                if (!readFully(input, bytes)) return null
                String(bytes, Charsets.UTF_8)
            }
            ATYP_IPV6 -> {
                val bytes = ByteArray(16)
                if (!readFully(input, bytes)) return null
                InetAddress.getByAddress(bytes).hostAddress
            }
            else -> {
                writeReply(output, REP_ATYP_NOT_SUPPORTED)
                return null
            }
        } ?: return null
        val portBytes = ByteArray(2)
        if (!readFully(input, portBytes)) return null
        val port = ((portBytes[0].toInt() and 0xFF) shl 8) or
            (portBytes[1].toInt() and 0xFF)
        if (port <= 0) return null
        return host to port
    }

    /** Dial tujuan lewat SOCKS sesi tunnel (auth sesi bila ada). */
    private fun dialThroughSession(
        host: String,
        port: Int
    ): Socket? {
        val socket = Socket()
        return try {
            socket.connect(
                java.net.InetSocketAddress("127.0.0.1", sessionPort),
                HANDSHAKE_TIMEOUT_MS
            )
            socket.soTimeout = HANDSHAKE_TIMEOUT_MS
            val input = socket.getInputStream()
            val output = socket.getOutputStream()
            val useAuth = !sessionUser.isNullOrBlank()
            output.write(
                if (useAuth) {
                    byteArrayOf(5, 2, 0, METHOD_USER_PASS.toByte())
                } else {
                    byteArrayOf(5, 1, 0)
                }
            )
            output.flush()
            val greet = ByteArray(2)
            if (!readFully(input, greet) || greet[0].toInt() != 5) {
                socket.close(); return null
            }
            if (greet[1].toInt() == METHOD_USER_PASS) {
                val user = (sessionUser ?: "")
                    .toByteArray(Charsets.UTF_8)
                val pass = (sessionPass ?: "")
                    .toByteArray(Charsets.UTF_8)
                output.write(1)
                output.write(user.size)
                output.write(user)
                output.write(pass.size)
                output.write(pass)
                output.flush()
                val authReply = ByteArray(2)
                if (!readFully(input, authReply) ||
                    authReply[1].toInt() != 0
                ) {
                    socket.close(); return null
                }
            } else if (greet[1].toInt() != 0) {
                socket.close(); return null
            }
            val hostBytes = host.toByteArray(Charsets.UTF_8)
            val request = mutableListOf<Byte>(
                5, CMD_CONNECT.toByte(), 0, ATYP_DOMAIN.toByte(),
                hostBytes.size.toByte()
            )
            hostBytes.forEach { request.add(it) }
            request.add((port shr 8).toByte())
            request.add(port.toByte())
            output.write(request.toByteArray())
            output.flush()
            val replyHead = ByteArray(4)
            if (!readFully(input, replyHead) ||
                replyHead[1].toInt() != REP_SUCCESS
            ) {
                socket.close(); return null
            }
            // Lewati alamat terikat sesuai tipe.
            val skip = when (replyHead[3].toInt()) {
                ATYP_IPV4 -> 4
                ATYP_IPV6 -> 16
                ATYP_DOMAIN -> {
                    val len = input.read()
                    if (len < 0) {
                        socket.close(); return null
                    }
                    len
                }
                else -> {
                    socket.close(); return null
                }
            }
            if (!readFully(input, ByteArray(skip + 2))) {
                socket.close(); return null
            }
            socket
        } catch (_: Exception) {
            runCatching { socket.close() }
            null
        }
    }

    private fun relay(a: Socket, b: Socket) {
        val t = Thread {
            pump(a, b)
            runCatching { b.close() }
        }.apply { isDaemon = true; start() }
        pump(b, a)
        runCatching { a.close() }
        t.join(2_000)
    }

    private fun pump(from: Socket, to: Socket) {
        try {
            val input = from.getInputStream()
            val output = to.getOutputStream()
            val buffer = ByteArray(16 * 1024)
            while (true) {
                val read = input.read(buffer)
                if (read < 0) break
                output.write(buffer, 0, read)
                output.flush()
            }
        } catch (_: Exception) {
            // Salah satu sisi tutup: relay selesai.
        }
    }

    private fun writeReply(output: OutputStream, rep: Int) {
        output.write(
            byteArrayOf(
                5, rep.toByte(), 0, ATYP_IPV4.toByte(),
                0, 0, 0, 0, 0, 0
            )
        )
        output.flush()
    }

    private fun readFully(
        input: InputStream,
        target: ByteArray
    ): Boolean {
        var offset = 0
        while (offset < target.size) {
            val read = input.read(
                target, offset, target.size - offset
            )
            if (read < 0) return false
            offset += read
        }
        return true
    }

    companion object {
        const val DEFAULT_PORT = 10808
        private const val HANDSHAKE_TIMEOUT_MS = 15_000
        private const val METHOD_NONE = 0xFF
        private const val METHOD_USER_PASS = 0x02
        private const val CMD_CONNECT = 0x01
        private const val ATYP_IPV4 = 0x01
        private const val ATYP_DOMAIN = 0x03
        private const val ATYP_IPV6 = 0x04
        private const val REP_SUCCESS = 0x00
        private const val REP_GENERAL_FAILURE = 0x01
        private const val REP_COMMAND_NOT_SUPPORTED = 0x07
        private const val REP_ATYP_NOT_SUPPORTED = 0x08

        /** Kode akses acak 8 karakter, mudah dibaca/diketik. */
        fun newAccessCode(): String {
            val alphabet = "abcdefghjkmnpqrstuvwxyz23456789"
            val random = SecureRandom()
            return "luwak-" + (1..6).map {
                alphabet[random.nextInt(alphabet.length)]
            }.joinToString("")
        }

        /** Username dan password dua-duanya harus kode akses
         * persis (satu kode yang ditampilkan ke user). */
        fun codeMatches(
            username: String,
            password: String,
            accessCode: String
        ): Boolean = accessCode.isNotBlank() &&
            username == accessCode && password == accessCode
    }
}
