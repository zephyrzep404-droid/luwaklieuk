package com.luwaklieuk.tunnel.core.ss

import com.luwaklieuk.tunnel.core.LogKind
import com.luwaklieuk.tunnel.core.LogLine
import com.luwaklieuk.tunnel.core.config.LuwakConfig
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.InputStream
import java.io.OutputStream
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicBoolean
import javax.crypto.Cipher
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * Shadowsocks cipher lama (stream cipher) + plugin
 * obfs-local (simple-obfs http/tls) — 0.3.1.
 *
 * Kenapa file ini ada: akun provider umum memakai
 * aes-256-cfb + plugin obfs; Xray-core modern menolak
 * cipher itu ("unknown cipher method", terbukti HP
 * 2026-12-27) dan tidak menjalankan plugin SIP003.
 * Jalur ini DITAMBAHKAN di samping outbound Xray:
 * cipher AEAD/2022 tanpa plugin tetap lewat Xray
 * persis seperti sebelumnya, tidak dikurangi.
 *
 * Protokol stream Shadowsocks klasik: IV acak di depan,
 * lalu AES-CFB/CTR terenkripsi dari header alamat
 * (ATYP + alamat + port) + payload. Kunci diturunkan
 * EVP_BytesToKey (MD5 berantai) dari password.
 * UDP: tiap paket IV + header + payload terenkripsi
 * sendiri, tanpa obfs (plugin hanya membungkus TCP).
 *
 * obfs http: bungkus HTTP Upgrade (Host = obfs-host),
 * header respons server dikonsumsi sebelum dekripsi.
 * obfs tls: ClientHello TLS palsu sederhana dengan
 * SNI obfs-host; respons awal server (ServerHello
 * palsu) dikonsumsi sebatas record TLS pertama.
 * Keduanya belum terbukti di HP sampai tes akun nyata.
 */
object LegacyShadowsocks {

    val LEGACY_METHODS = listOf(
        "aes-128-cfb", "aes-192-cfb", "aes-256-cfb",
        "aes-128-ctr", "aes-192-ctr", "aes-256-ctr"
    )

    fun isLegacy(method: String): Boolean =
        method.trim().lowercase() in LEGACY_METHODS

    data class Plugin(val obfsType: String, val obfsHost: String)

    /**
     * Parse plugin SIP003. Return plugin to null bila
     * didukung (kosong = tanpa plugin), atau null to
     * alasan jujur bila tidak didukung.
     */
    fun parsePlugin(raw: String): Pair<Plugin?, String?> {
        val text = raw.trim()
        if (text.isBlank()) return null to null
        val parts = text.split(';').map { it.trim() }
            .filter { it.isNotEmpty() }
        val name = parts.firstOrNull()?.lowercase() ?: ""
        if (name != "obfs-local" && name != "simple-obfs" &&
            name != "obfs"
        ) {
            return null to "Plugin Shadowsocks \"$name\" belum " +
                "didukung — yang didukung obfs-local " +
                "(obfs=http/tls). Hapus plugin atau pakai " +
                "server tanpa plugin."
        }
        var obfsType = ""
        var obfsHost = ""
        for (part in parts.drop(1)) {
            val key = part.substringBefore('=').trim().lowercase()
            val value = part.substringAfter('=', "").trim()
            when (key) {
                "obfs" -> obfsType = value.lowercase()
                "obfs-host" -> obfsHost = value
            }
        }
        if (obfsType != "http" && obfsType != "tls") {
            return null to "Plugin obfs type \"$obfsType\" " +
                "tidak dikenal — yang didukung http dan tls."
        }
        return Plugin(obfsType, obfsHost) to null
    }

    /** Jalur legacy dipakai bila cipher lama ATAU plugin obfs. */
    fun usesLegacyPath(config: LuwakConfig): Boolean =
        isLegacy(config.v2rayMethod) ||
            config.ssPlugin.isNotBlank()

    /** EVP_BytesToKey MD5: D_i = MD5(D_{i-1} + password). */
    fun evpBytesToKey(password: ByteArray, keyLen: Int): ByteArray {
        val out = ByteArrayOutputStream()
        var prev = ByteArray(0)
        while (out.size() < keyLen) {
            val md = MessageDigest.getInstance("MD5")
            md.update(prev)
            md.update(password)
            prev = md.digest()
            out.write(prev)
        }
        return out.toByteArray().copyOf(keyLen)
    }

    fun keyLength(method: String): Int = when {
        method.contains("128") -> 16
        method.contains("192") -> 24
        else -> 32
    }

    fun newCipher(
        method: String,
        password: String,
        iv: ByteArray,
        encrypt: Boolean
    ): Cipher {
        val m = method.trim().lowercase()
        val transformation = if (m.endsWith("-ctr")) {
            "AES/CTR/NoPadding"
        } else {
            "AES/CFB/NoPadding"
        }
        val key = evpBytesToKey(
            password.toByteArray(Charsets.UTF_8),
            keyLength(m)
        )
        val cipher = Cipher.getInstance(transformation)
        cipher.init(
            if (encrypt) Cipher.ENCRYPT_MODE
            else Cipher.DECRYPT_MODE,
            SecretKeySpec(key, "AES"),
            IvParameterSpec(iv)
        )
        return cipher
    }

    /** Header alamat Shadowsocks dari alamat SOCKS. */
    fun addressHeader(
        atyp: Int,
        address: ByteArray,
        port: Int
    ): ByteArray {
        val out = ByteArrayOutputStream()
        out.write(atyp)
        if (atyp == 3) out.write(address.size)
        out.write(address)
        out.write((port shr 8) and 0xFF)
        out.write(port and 0xFF)
        return out.toByteArray()
    }
}

/**
 * Server SOCKS5 lokal untuk jalur legacy: CONNECT TCP
 * diteruskan sebagai stream Shadowsocks (+ obfs bila
 * ada), UDP ASSOCIATE diteruskan sebagai paket UDP
 * Shadowsocks. Socket keluar lewat jaringan fisik
 * (app dikecualikan dari TUN, pola sama dnstt-client).
 */
class LegacySsSocksServer(
    private val config: LuwakConfig,
    private val plugin: LegacyShadowsocks.Plugin?,
    private val onLog: (LogLine) -> Unit
) {
    private val running = AtomicBoolean(false)
    private var serverSocket: ServerSocket? = null
    private val active = CopyOnWriteArrayList<Socket>()
    private val random = SecureRandom()

    val isRunning: Boolean
        get() = running.get() &&
            serverSocket?.isClosed == false

    fun start(): String? {
        return try {
            val ss = ServerSocket()
            ss.reuseAddress = true
            ss.bind(
                java.net.InetSocketAddress(
                    "127.0.0.1", config.socksPort
                )
            )
            serverSocket = ss
            running.set(true)
            Thread {
                while (running.get()) {
                    try {
                        val client = ss.accept()
                        active.add(client)
                        Thread { handle(client) }
                            .apply { isDaemon = true }.start()
                    } catch (_: Exception) {
                        if (running.get()) {
                            // accept gagal sesaat; lanjut.
                        }
                    }
                }
            }.apply {
                isDaemon = true
                name = "luwak-ss-legacy-accept"
            }.start()
            null
        } catch (e: Exception) {
            running.set(false)
            "Shadowsocks legacy: SOCKS lokal " +
                "127.0.0.1:${config.socksPort} gagal dibuka: " +
                (e.message ?: e.javaClass.simpleName)
        }
    }

    fun stop() {
        running.set(false)
        try {
            serverSocket?.close()
        } catch (_: Exception) {
        }
        serverSocket = null
        active.forEach {
            try {
                it.close()
            } catch (_: Exception) {
            }
        }
        active.clear()
    }

    private fun handle(client: Socket) {
        try {
            client.soTimeout = 30_000
            val input = DataInputStream(client.getInputStream())
            val output = client.getOutputStream()
            // Greeting SOCKS5.
            val version = input.readUnsignedByte()
            if (version != 5) return
            val nMethods = input.readUnsignedByte()
            val methods = ByteArray(nMethods)
            input.readFully(methods)
            val wantAuth = config.localSocksUser.isNotEmpty()
            if (wantAuth) {
                if (2 !in methods.map { it.toInt() }) {
                    output.write(byteArrayOf(5, 0xFF.toByte()))
                    return
                }
                output.write(byteArrayOf(5, 2))
                val authVersion = input.readUnsignedByte()
                if (authVersion != 1) return
                val userLen = input.readUnsignedByte()
                val user = ByteArray(userLen)
                input.readFully(user)
                val passLen = input.readUnsignedByte()
                val pass = ByteArray(passLen)
                input.readFully(pass)
                val ok = String(user, Charsets.UTF_8) ==
                    config.localSocksUser &&
                    String(pass, Charsets.UTF_8) ==
                    config.localSocksPass
                output.write(
                    byteArrayOf(1, if (ok) 0 else 1)
                )
                if (!ok) return
            } else {
                output.write(byteArrayOf(5, 0))
            }
            val reqVersion = input.readUnsignedByte()
            val command = input.readUnsignedByte()
            input.readUnsignedByte() // RSV
            if (reqVersion != 5) return
            val atyp = input.readUnsignedByte()
            val address: ByteArray = when (atyp) {
                1 -> ByteArray(4).also { input.readFully(it) }
                3 -> {
                    val len = input.readUnsignedByte()
                    ByteArray(len).also { input.readFully(it) }
                }
                4 -> ByteArray(16).also { input.readFully(it) }
                else -> {
                    reply(output, 8)
                    return
                }
            }
            val port = input.readUnsignedShort()
            when (command) {
                1 -> connectTcp(
                    client, input, output, atyp, address, port
                )
                3 -> udpAssociate(client, output)
                else -> reply(output, 7)
            }
        } catch (_: Exception) {
        } finally {
            active.remove(client)
            try {
                client.close()
            } catch (_: Exception) {
            }
        }
    }

    private fun reply(output: OutputStream, code: Int) {
        output.write(
            byteArrayOf(
                5, code.toByte(), 0, 1, 0, 0, 0, 0, 0, 0
            )
        )
        output.flush()
    }

    private fun connectTcp(
        client: Socket,
        clientIn: InputStream,
        clientOut: OutputStream,
        atyp: Int,
        address: ByteArray,
        port: Int
    ) {
        val remote = Socket()
        active.add(remote)
        try {
            remote.connect(
                java.net.InetSocketAddress(
                    config.serverHost, config.serverPort
                ),
                15_000
            )
            remote.soTimeout = 0
            client.soTimeout = 0
            val remoteIn = remote.getInputStream()
            val remoteOut = remote.getOutputStream()
            // Bungkus obfs sebelum stream SS.
            var leftover = ByteArray(0)
            when (plugin?.obfsType) {
                "http" -> {
                    val host = plugin.obfsHost.ifBlank {
                        config.serverHost
                    }
                    val request = "GET / HTTP/1.1\r\n" +
                        "Host: $host\r\n" +
                        "User-Agent: Mozilla/5.0\r\n" +
                        "Upgrade: websocket\r\n" +
                        "Connection: Upgrade\r\n\r\n"
                    remoteOut.write(
                        request.toByteArray(Charsets.US_ASCII)
                    )
                    remoteOut.flush()
                }
                "tls" -> {
                    remoteOut.write(
                        fakeClientHello(
                            plugin.obfsHost.ifBlank {
                                config.serverHost
                            }
                        )
                    )
                    remoteOut.flush()
                }
            }
            val iv = ByteArray(16).also { random.nextBytes(it) }
            val encrypt = LegacyShadowsocks.newCipher(
                config.v2rayMethod, config.v2rayPassword,
                iv, encrypt = true
            )
            val header = LegacyShadowsocks.addressHeader(
                atyp, address, port
            )
            remoteOut.write(iv)
            remoteOut.write(encrypt.update(header))
            remoteOut.flush()
            // Konsumsi bungkus respons obfs sebelum IV server.
            when (plugin?.obfsType) {
                "http" -> leftover = consumeHttpHeaders(remoteIn)
                "tls" -> leftover = consumeTlsRecords(remoteIn)
            }
            val serverIv = ByteArray(16)
            readFullyFrom(leftover, remoteIn, serverIv)
            val decrypt = LegacyShadowsocks.newCipher(
                config.v2rayMethod, config.v2rayPassword,
                serverIv, encrypt = false
            )
            reply(clientOut, 0)
            val up = Thread {
                try {
                    val buf = ByteArray(16_384)
                    while (true) {
                        val n = clientIn.read(buf)
                        if (n < 0) break
                        val enc = encrypt.update(buf, 0, n)
                        if (enc != null && enc.isNotEmpty()) {
                            remoteOut.write(enc)
                            remoteOut.flush()
                        }
                    }
                } catch (_: Exception) {
                } finally {
                    try {
                        remote.shutdownOutput()
                    } catch (_: Exception) {
                    }
                }
            }.apply { isDaemon = true }
            up.start()
            try {
                val buf = ByteArray(16_384)
                // Sisa byte sesudah header obfs yang sudah
                // terbaca lebih dari IV ikut didekripsi.
                var pending = leftoverAfterIv
                while (true) {
                    val chunk: ByteArray
                    val n: Int
                    if (pending.isNotEmpty()) {
                        chunk = pending
                        n = pending.size
                        pending = ByteArray(0)
                    } else {
                        n = remoteIn.read(buf)
                        if (n < 0) break
                        chunk = buf
                    }
                    val dec = decrypt.update(chunk, 0, n)
                    if (dec != null && dec.isNotEmpty()) {
                        clientOut.write(dec)
                        clientOut.flush()
                    }
                }
            } catch (_: Exception) {
            }
        } catch (e: Exception) {
            try {
                reply(clientOut, 5)
            } catch (_: Exception) {
            }
        } finally {
            active.remove(remote)
            try {
                remote.close()
            } catch (_: Exception) {
            }
        }
    }

    // Diisi readFullyFrom: byte terbaca melebihi IV.
    @Volatile
    private var leftoverAfterIv: ByteArray = ByteArray(0)

    private fun readFullyFrom(
        first: ByteArray,
        input: InputStream,
        target: ByteArray
    ) {
        var offset = 0
        if (first.isNotEmpty()) {
            val take = minOf(first.size, target.size)
            System.arraycopy(first, 0, target, 0, take)
            offset = take
            leftoverAfterIv = if (first.size > take) {
                first.copyOfRange(take, first.size)
            } else {
                ByteArray(0)
            }
        } else {
            leftoverAfterIv = ByteArray(0)
        }
        while (offset < target.size) {
            val n = input.read(
                target, offset, target.size - offset
            )
            if (n < 0) throw java.io.EOFException(
                "server menutup koneksi sebelum IV"
            )
            offset += n
        }
    }

    /** Baca sampai akhir header HTTP; return sisa byte. */
    private fun consumeHttpHeaders(
        input: InputStream
    ): ByteArray {
        val buf = ByteArrayOutputStream()
        val window = ArrayDeque<Int>()
        val deadline = System.currentTimeMillis() + 15_000
        while (System.currentTimeMillis() < deadline) {
            val b = input.read()
            if (b < 0) break
            buf.write(b)
            window.addLast(b)
            if (window.size > 4) window.removeFirst()
            if (window.toList() == listOf(13, 10, 13, 10)) {
                return ByteArray(0)
            }
            if (buf.size() > 16_384) break
        }
        // Bukan header HTTP: anggap byte mentah stream SS.
        return buf.toByteArray()
    }

    /**
     * Konsumsi record TLS palsu server (ServerHello +
     * ChangeCipherSpec/Finished simple-obfs). Berhenti
     * sesudah record pertama yang bukan handshake awal
     * tidak bisa dibedakan dari data — jadi hanya
     * record-record awal berurutan yang dikonsumsi
     * selama byte berikutnya masih header record TLS.
     */
    private fun consumeTlsRecords(
        input: InputStream
    ): ByteArray {
        var pending = ByteArray(0)
        var consumed = 0
        while (consumed < 4) {
            val header = ByteArray(5)
            readFullyFrom(pending, input, header)
            pending = leftoverAfterIv
            val type = header[0].toInt() and 0xFF
            val len = ((header[3].toInt() and 0xFF) shl 8) or
                (header[4].toInt() and 0xFF)
            if (type !in 20..23 || len > 18_432) {
                return header + pending
            }
            val body = ByteArray(len)
            readFullyFrom(pending, input, body)
            pending = leftoverAfterIv
            consumed++
            // Sesudah Finished (record handshake kedua)
            // data SS menyusul mentah.
            if (consumed >= 2) break
        }
        return pending
    }

    /** ClientHello TLS palsu minimal dengan SNI. */
    private fun fakeClientHello(host: String): ByteArray {
        val hostBytes = host.toByteArray(Charsets.US_ASCII)
        val body = ByteArrayOutputStream()
        body.write(byteArrayOf(0x03, 0x03)) // TLS 1.2
        val randomBytes = ByteArray(32)
            .also { random.nextBytes(it) }
        body.write(randomBytes)
        body.write(0) // session id kosong
        // Cipher suites: ECDHE+AESGCM umum.
        val suites = byteArrayOf(
            0xC0.toByte(), 0x2F, 0xC0.toByte(), 0x30,
            0xC0.toByte(), 0x2B, 0xC0.toByte(), 0x2C,
            0xCC.toByte(), 0xA9.toByte(),
            0xCC.toByte(), 0xA8.toByte(),
            0x00, 0x9C.toByte(), 0x00, 0x9D.toByte()
        )
        body.write((suites.size shr 8) and 0xFF)
        body.write(suites.size and 0xFF)
        body.write(suites)
        body.write(byteArrayOf(1, 0)) // compression null
        // Extensions: SNI saja.
        val sni = ByteArrayOutputStream()
        val sniListLen = hostBytes.size + 3
        sni.write((sniListLen shr 8) and 0xFF)
        sni.write(sniListLen and 0xFF)
        sni.write(0)
        sni.write((hostBytes.size shr 8) and 0xFF)
        sni.write(hostBytes.size and 0xFF)
        sni.write(hostBytes)
        val ext = ByteArrayOutputStream()
        ext.write(byteArrayOf(0, 0)) // server_name
        val sniBytes = sni.toByteArray()
        ext.write((sniBytes.size shr 8) and 0xFF)
        ext.write(sniBytes.size and 0xFF)
        ext.write(sniBytes)
        val extBytes = ext.toByteArray()
        body.write((extBytes.size shr 8) and 0xFF)
        body.write(extBytes.size and 0xFF)
        body.write(extBytes)
        val bodyBytes = body.toByteArray()
        val handshake = ByteArrayOutputStream()
        handshake.write(1) // ClientHello
        handshake.write((bodyBytes.size shr 16) and 0xFF)
        handshake.write((bodyBytes.size shr 8) and 0xFF)
        handshake.write(bodyBytes.size and 0xFF)
        handshake.write(bodyBytes)
        val hsBytes = handshake.toByteArray()
        val record = ByteArrayOutputStream()
        record.write(22)
        record.write(byteArrayOf(0x03, 0x01))
        record.write((hsBytes.size shr 8) and 0xFF)
        record.write(hsBytes.size and 0xFF)
        record.write(hsBytes)
        return record.toByteArray()
    }

    private fun udpAssociate(
        client: Socket,
        clientOut: OutputStream
    ) {
        val udp = DatagramSocket()
        try {
            val bind = udp.localAddress
            val replyBytes = ByteArrayOutputStream()
            replyBytes.write(byteArrayOf(5, 0, 0, 1))
            replyBytes.write(
                (bind?.address ?: byteArrayOf(127, 0, 0, 1))
            )
            replyBytes.write((udp.localPort shr 8) and 0xFF)
            replyBytes.write(udp.localPort and 0xFF)
            clientOut.write(replyBytes.toByteArray())
            clientOut.flush()
            val serverAddr = InetAddress.getByName(
                config.serverHost
            )
            var clientUdpAddr: InetAddress? = null
            var clientUdpPort = 0
            val buf = ByteArray(65_535)
            udp.soTimeout = 60_000
            while (running.get() && !client.isClosed) {
                val packet = DatagramPacket(buf, buf.size)
                try {
                    udp.receive(packet)
                } catch (_: Exception) {
                    break
                }
                val data = packet.data.copyOf(packet.length)
                if (data.size < 4) continue
                // SOCKS UDP header: RSV2 + FRAG + ATYP...
                if (data[2].toInt() != 0) continue
                val atyp = data[3].toInt() and 0xFF
                val headerLen = when (atyp) {
                    1 -> 4 + 4 + 2
                    3 -> 4 + 1 + (data[4].toInt() and 0xFF) + 2
                    4 -> 4 + 16 + 2
                    else -> continue
                }
                if (data.size < headerLen) continue
                val isReply = packet.address == serverAddr &&
                    packet.port == config.serverPort
                if (!isReply) {
                    clientUdpAddr = packet.address
                    clientUdpPort = packet.port
                    // Client -> server: enkripsi IV+header+payload.
                    val iv = ByteArray(16)
                        .also { random.nextBytes(it) }
                    val cipher = LegacyShadowsocks.newCipher(
                        config.v2rayMethod,
                        config.v2rayPassword, iv,
                        encrypt = true
                    )
                    val plain = data.copyOfRange(3, data.size)
                    val enc = cipher.doFinal(plain)
                    val outPacket = DatagramPacket(
                        iv + enc, iv.size + enc.size,
                        serverAddr, config.serverPort
                    )
                    udp.send(outPacket)
                } else {
                    // Server -> client: dekripsi, bungkus SOCKS.
                    if (data.size < 17) continue
                    val iv = data.copyOfRange(0, 16)
                    val cipher = LegacyShadowsocks.newCipher(
                        config.v2rayMethod,
                        config.v2rayPassword, iv,
                        encrypt = false
                    )
                    val plain = try {
                        cipher.doFinal(
                            data.copyOfRange(16, data.size)
                        )
                    } catch (_: Exception) {
                        continue
                    }
                    val wrapped = byteArrayOf(0, 0, 0) + plain
                    val dest = clientUdpAddr ?: continue
                    udp.send(
                        DatagramPacket(
                            wrapped, wrapped.size,
                            dest, clientUdpPort
                        )
                    )
                }
            }
        } catch (_: Exception) {
        } finally {
            try {
                udp.close()
            } catch (_: Exception) {
            }
        }
    }
}
