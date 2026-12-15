package com.luwaklieuk.tunnel.core.net

import com.luwaklieuk.tunnel.core.settings.AutoPingMethod
import com.luwaklieuk.tunnel.core.settings.AutoPingSettings
import java.io.DataInputStream
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket
import java.net.URL
import java.security.SecureRandom
import javax.net.ssl.SSLSocket
import javax.net.ssl.SSLSocketFactory

/**
 * Satu tembakan ping Auto Ping 0.1.31 — SEMUA metode lewat
 * tunnel: SOCKS5 lokal engine ([socksPort] non-null) atau
 * socket langsung yang masuk TUN OpenVPN ([socksPort]
 * null). Tidak ada jalur jaringan asli di sini; hasil
 * membuktikan trafik tunnel benar-benar sampai target.
 *
 * - STUN: Binding Request RFC 5389 via UDP; balasan
 *   divalidasi (tipe sukses, magic cookie, transaction ID
 *   sama) dan XOR-MAPPED-ADDRESS dibaca bila ada.
 *   Butuh UDP umum — pemanggil memberi [udpSupported]
 *   false untuk mode SSH/SlowDNS (SOCKS-nya hanya
 *   meneruskan DNS port 53), dan metode ini gagal jujur
 *   tanpa mengirim apa pun.
 * - DNS: query A host URL ke server DNS config port 53
 *   via UDP (jalan juga di mode SSH).
 * - TCP: TCP connect ke host:port URL.
 * - HTTP: HTTP(S) GET ke URL; HTTPS = TLS handshake
 *   beneran + verifikasi hostname, lalu baris status.
 *
 * Semua socket dibatasi [AutoPingSettings.timeoutSec];
 * fungsi blocking, WAJIB thread background. Tidak ada
 * kredensial yang terlibat/dikirim.
 */
object AutoPingEngine {

    data class Outcome(val ok: Boolean, val detail: String, val latencyMs: Long? = null)

    /**
     * @param dnsServer server DNS config (metode DNS).
     * @param udpSupported engine meneruskan UDP umum
     *   (V2Ray/Shadowsocks/WireGuard/Hysteria2/OpenVPN);
     *   false = SSH/SlowDNS, STUN gagal jujur.
     * @param modeLabel label mode tunnel untuk pesan gagal
     *   STUN yang presisi.
     */
    fun ping(
        settings: AutoPingSettings,
        socksPort: Int?,
        dnsServer: String,
        udpSupported: Boolean,
        modeLabel: String
    ): Outcome {
        val timeoutMs = settings.timeoutSec * 1000
        return try {
            when (settings.method) {
                AutoPingMethod.STUN -> stun(
                    settings, socksPort, udpSupported, modeLabel, timeoutMs
                )
                AutoPingMethod.DNS -> dns(
                    settings, socksPort, dnsServer, timeoutMs
                )
                AutoPingMethod.TCP -> tcp(settings, socksPort, timeoutMs)
                AutoPingMethod.HTTP -> http(settings, socksPort, timeoutMs)
            }
        } catch (e: Exception) {
            Outcome(
                false,
                "${settings.method.label} gagal: " +
                    (e.message ?: e.javaClass.simpleName)
            )
        }
    }

    // ------------------------------------------------------------- STUN ---

    private fun stun(
        settings: AutoPingSettings,
        socksPort: Int?,
        udpSupported: Boolean,
        modeLabel: String,
        timeoutMs: Int
    ): Outcome {
        if (!udpSupported) {
            return Outcome(
                false,
                "STUN gagal: mode $modeLabel hanya meneruskan " +
                    "DNS (UDP port 53), UDP umum ke " +
                    "${settings.stunHost}:${settings.stunPort} " +
                    "tidak bisa lewat — pilih metode DNS/TCP/HTTP " +
                    "untuk mode ini"
            )
        }
        val transactionId = ByteArray(12).also {
            SecureRandom().nextBytes(it)
        }
        val request = ByteArray(20)
        request[0] = 0x00
        request[1] = 0x01 // Binding Request
        request[2] = 0x00
        request[3] = 0x00 // panjang atribut 0
        // Magic cookie 0x2112A442.
        request[4] = 0x21
        request[5] = 0x12
        request[6] = 0xA4.toByte()
        request[7] = 0x42
        transactionId.copyInto(request, 8)
        val t0 = System.currentTimeMillis()
        val response = udpExchange(
            socksPort, settings.stunHost, settings.stunPort,
            request, timeoutMs
        ) ?: return Outcome(
            false,
            "STUN gagal: tidak ada balasan dari " +
                "${settings.stunHost}:${settings.stunPort} " +
                "dalam ${settings.timeoutSec} detik"
        )
        val ms = System.currentTimeMillis() - t0
        if (response.size < 20) {
            return Outcome(
                false,
                "STUN gagal: balasan terlalu pendek (${response.size}B)"
            )
        }
        val type = u16(response, 0)
        val magicOk = response[4] == 0x21.toByte() &&
            response[5] == 0x12.toByte() &&
            response[6] == 0xA4.toByte() &&
            response[7] == 0x42.toByte()
        val idOk = transactionId.indices.all {
            response[8 + it] == transactionId[it]
        }
        if (type != 0x0101 || !magicOk || !idOk) {
            return Outcome(
                false,
                "STUN gagal: balasan bukan Binding Success " +
                    "yang cocok (tipe=0x${type.toString(16)})"
            )
        }
        val mapped = parseXorMappedAddress(response)
        return Outcome(
            true,
            "STUN OK • ${settings.stunHost}:${settings.stunPort} • " +
                "${ms}ms" +
                (if (mapped != null) " • alamat publik $mapped" else ""),
            ms
        )
    }

    /** XOR-MAPPED-ADDRESS (0x0020) IPv4 dari balasan STUN. */
    private fun parseXorMappedAddress(response: ByteArray): String? {
        var offset = 20
        val totalLength = 20 + u16(response, 2)
        val limit = minOf(totalLength, response.size)
        while (offset + 4 <= limit) {
            val attrType = u16(response, offset)
            val attrLength = u16(response, offset + 2)
            val valueStart = offset + 4
            if (valueStart + attrLength > limit) return null
            if (attrType == 0x0020 && attrLength >= 8 &&
                response[valueStart + 1].toInt() == 0x01
            ) {
                val xPort = u16(response, valueStart + 2) xor 0x2112
                val octets = (0..3).map { i ->
                    (response[valueStart + 4 + i].toInt() and 0xFF) xor
                        ((0x2112A442 shr (24 - i * 8)) and 0xFF)
                }
                return octets.joinToString(".") + ":$xPort"
            }
            // Atribut diratakan ke kelipatan 4 byte.
            offset = valueStart + ((attrLength + 3) / 4) * 4
        }
        return null
    }

    // -------------------------------------------------------------- DNS ---

    private fun dns(
        settings: AutoPingSettings,
        socksPort: Int?,
        dnsServer: String,
        timeoutMs: Int
    ): Outcome {
        val host = urlHost(settings.url)
            ?: return Outcome(false, "DNS gagal: URL tidak valid")
        val server = dnsServer.ifBlank { "1.1.1.1" }
        val query = buildDnsQuery(host)
        val t0 = System.currentTimeMillis()
        val response = udpExchange(socksPort, server, 53, query, timeoutMs)
            ?: return Outcome(
                false,
                "DNS gagal: tidak ada balasan dari $server:53 " +
                    "dalam ${settings.timeoutSec} detik"
            )
        val ms = System.currentTimeMillis() - t0
        if (response.size < 12) {
            return Outcome(
                false,
                "DNS gagal: balasan terlalu pendek (${response.size}B)"
            )
        }
        val rcode = response[3].toInt() and 0x0F
        val answers = u16(response, 6)
        return if (rcode == 0 && answers > 0) {
            Outcome(
                true,
                "DNS OK • $host via $server • $answers jawaban • ${ms}ms",
                ms
            )
        } else {
            Outcome(
                false,
                "DNS gagal: rcode=$rcode jawaban=$answers via $server"
            )
        }
    }

    private fun buildDnsQuery(host: String): ByteArray {
        val id = (System.currentTimeMillis() and 0xFFFF).toInt()
        val out = mutableListOf<Byte>()
        out.add((id shr 8).toByte())
        out.add(id.toByte())
        out.add(0x01) // flags hi: RD
        out.add(0x00)
        out.add(0); out.add(1) // QDCOUNT
        out.add(0); out.add(0) // ANCOUNT
        out.add(0); out.add(0) // NSCOUNT
        out.add(0); out.add(0) // ARCOUNT
        for (label in host.split('.')) {
            if (label.isEmpty()) continue
            out.add(label.length.toByte())
            for (c in label) out.add(c.code.toByte())
        }
        out.add(0)
        out.add(0); out.add(1) // QTYPE A
        out.add(0); out.add(1) // QCLASS IN
        return out.toByteArray()
    }

    // -------------------------------------------------------------- TCP ---

    private fun tcp(
        settings: AutoPingSettings,
        socksPort: Int?,
        timeoutMs: Int
    ): Outcome {
        val target = urlTarget(settings.url)
            ?: return Outcome(false, "TCP gagal: URL tidak valid")
        val t0 = System.currentTimeMillis()
        connectThroughTunnel(
            socksPort, target.first, target.second, timeoutMs
        ).use {
            val ms = System.currentTimeMillis() - t0
            return Outcome(
                true,
                "TCP OK • ${target.first}:${target.second} • ${ms}ms",
                ms
            )
        }
    }

    // ------------------------------------------------------------- HTTP ---

    private fun http(
        settings: AutoPingSettings,
        socksPort: Int?,
        timeoutMs: Int
    ): Outcome {
        val url = try {
            URL(settings.url.trim())
        } catch (_: Exception) {
            return Outcome(false, "HTTP gagal: URL tidak valid")
        }
        val host = url.host
        if (host.isNullOrBlank()) {
            return Outcome(false, "HTTP gagal: URL tanpa host")
        }
        val https = url.protocol == "https"
        val port = if (url.port > 0) url.port else if (https) 443 else 80
        val path = buildString {
            append(url.path.ifBlank { "/" })
            if (!url.query.isNullOrBlank()) append("?").append(url.query)
        }
        val t0 = System.currentTimeMillis()
        val plain = connectThroughTunnel(socksPort, host, port, timeoutMs)
        val socket: Socket = if (https) {
            val factory = SSLSocketFactory.getDefault() as SSLSocketFactory
            val ssl = factory.createSocket(plain, host, port, true)
                as SSLSocket
            ssl.soTimeout = timeoutMs
            // Verifikasi hostname beneran (API 24+ = minSdk).
            ssl.sslParameters = ssl.sslParameters.apply {
                endpointIdentificationAlgorithm = "HTTPS"
            }
            ssl.startHandshake()
            ssl
        } else {
            plain
        }
        socket.use {
            val out = it.getOutputStream()
            out.write(
                ("GET $path HTTP/1.0\r\nHost: $host\r\n" +
                    "Connection: close\r\n\r\n")
                    .toByteArray(Charsets.UTF_8)
            )
            out.flush()
            val statusLine = readStatusLine(it)
            val ms = System.currentTimeMillis() - t0
            return if (statusLine != null) {
                Outcome(
                    true,
                    "HTTP OK • ${settings.url.trim()} • " +
                        "$statusLine • ${ms}ms",
                    ms
                )
            } else {
                Outcome(
                    false,
                    "HTTP gagal: ${settings.url.trim()} " +
                        "tidak membalas HTTP"
                )
            }
        }
    }

    private fun readStatusLine(socket: Socket): String? {
        val input = socket.getInputStream()
        val line = StringBuilder()
        while (line.length < 128) {
            val b = input.read()
            if (b < 0 || b == '\n'.code) break
            if (b != '\r'.code) line.append(b.toChar())
        }
        val status = line.toString().trim()
        return if (status.startsWith("HTTP/")) status else null
    }

    // -------------------------------------------------------- transport ---

    /**
     * Socket TCP tersambung ke host:port lewat SOCKS lokal,
     * atau langsung (OpenVPN: masuk TUN). Pemanggil menutup.
     */
    private fun connectThroughTunnel(
        socksPort: Int?,
        host: String,
        port: Int,
        timeoutMs: Int
    ): Socket {
        val socket = Socket()
        try {
            if (socksPort == null) {
                socket.connect(InetSocketAddress(host, port), timeoutMs)
                socket.soTimeout = timeoutMs
                return socket
            }
            socket.connect(InetSocketAddress("127.0.0.1", socksPort), timeoutMs)
            socket.soTimeout = timeoutMs
            val out = socket.getOutputStream()
            val input = DataInputStream(socket.getInputStream())
            out.write(byteArrayOf(0x05, 0x01, 0x00))
            out.flush()
            val greeting = ByteArray(2)
            input.readFully(greeting)
            check(greeting[1] == 0x00.toByte()) {
                "SOCKS menolak greeting"
            }
            out.write(socksAddressRequest(0x01, host, port))
            out.flush()
            check(readSocksReply(input) != null) {
                "SOCKS CONNECT $host:$port ditolak"
            }
            return socket
        } catch (e: Exception) {
            try { socket.close() } catch (_: Exception) { }
            throw e
        }
    }

    /**
     * Kirim satu datagram UDP ke host:port lewat SOCKS UDP
     * ASSOCIATE (atau langsung untuk OpenVPN) dan tunggu
     * satu balasan. Null = timeout/tidak ada balasan.
     */
    private fun udpExchange(
        socksPort: Int?,
        host: String,
        port: Int,
        payload: ByteArray,
        timeoutMs: Int
    ): ByteArray? {
        if (socksPort == null) {
            DatagramSocket().use { udp ->
                udp.soTimeout = timeoutMs
                udp.send(
                    DatagramPacket(
                        payload, payload.size,
                        InetAddress.getByName(host), port
                    )
                )
                val buf = ByteArray(2048)
                val packet = DatagramPacket(buf, buf.size)
                return try {
                    udp.receive(packet)
                    buf.copyOfRange(0, packet.length)
                } catch (_: Exception) {
                    null
                }
            }
        }
        Socket().use { control ->
            control.connect(
                InetSocketAddress("127.0.0.1", socksPort), timeoutMs
            )
            control.soTimeout = timeoutMs
            val out = control.getOutputStream()
            val input = DataInputStream(control.getInputStream())
            out.write(byteArrayOf(0x05, 0x01, 0x00))
            out.flush()
            val greeting = ByteArray(2)
            input.readFully(greeting)
            check(
                greeting[0] == 0x05.toByte() &&
                    greeting[1] == 0x00.toByte()
            ) { "SOCKS menolak greeting UDP" }
            // UDP ASSOCIATE, alamat klien 0.0.0.0:0.
            out.write(byteArrayOf(0x05, 0x03, 0x00, 0x01, 0, 0, 0, 0, 0, 0))
            out.flush()
            val relayPort = readSocksReply(input)?.second
                ?: throw IllegalStateException(
                    "UDP ASSOCIATE ditolak SOCKS"
                )
            DatagramSocket().use { udp ->
                udp.soTimeout = timeoutMs
                val header = socksUdpHeader(host, port)
                val packetBytes = header + payload
                udp.send(
                    DatagramPacket(
                        packetBytes, packetBytes.size,
                        InetAddress.getByName("127.0.0.1"), relayPort
                    )
                )
                val buf = ByteArray(2048)
                val packet = DatagramPacket(buf, buf.size)
                return try {
                    udp.receive(packet)
                    val headerLength = socksUdpHeaderLength(
                        buf, packet.length
                    ) ?: return null
                    buf.copyOfRange(headerLength, packet.length)
                } catch (_: Exception) {
                    null
                }
            }
        }
    }

    /** Header request SOCKS5: VER CMD RSV ATYP ADDR PORT. */
    private fun socksAddressRequest(
        command: Int,
        host: String,
        port: Int
    ): ByteArray {
        val ipv4 = ipv4Bytes(host)
        return if (ipv4 != null) {
            byteArrayOf(
                0x05, command.toByte(), 0x00, 0x01
            ) + ipv4 + byteArrayOf(
                (port shr 8).toByte(), port.toByte()
            )
        } else {
            val hostBytes = host.toByteArray(Charsets.UTF_8)
            byteArrayOf(
                0x05, command.toByte(), 0x00, 0x03,
                hostBytes.size.toByte()
            ) + hostBytes + byteArrayOf(
                (port shr 8).toByte(), port.toByte()
            )
        }
    }

    /** Header datagram UDP SOCKS5: RSV FRAG ATYP ADDR PORT. */
    private fun socksUdpHeader(host: String, port: Int): ByteArray {
        val ipv4 = ipv4Bytes(host)
        return if (ipv4 != null) {
            byteArrayOf(0x00, 0x00, 0x00, 0x01) + ipv4 + byteArrayOf(
                (port shr 8).toByte(), port.toByte()
            )
        } else {
            val hostBytes = host.toByteArray(Charsets.UTF_8)
            byteArrayOf(
                0x00, 0x00, 0x00, 0x03, hostBytes.size.toByte()
            ) + hostBytes + byteArrayOf(
                (port shr 8).toByte(), port.toByte()
            )
        }
    }

    private fun socksUdpHeaderLength(data: ByteArray, length: Int): Int? {
        if (length < 4) return null
        return when (data[3].toInt() and 0xFF) {
            0x01 -> if (length >= 10) 10 else null
            0x03 -> {
                if (length < 5) null
                else {
                    val header = 4 + 1 + (data[4].toInt() and 0xFF) + 2
                    if (length >= header) header else null
                }
            }
            0x04 -> if (length >= 22) 22 else null
            else -> null
        }
    }

    /** Balasan SOCKS5 -> (rep, boundPort), null bila ditolak. */
    private fun readSocksReply(input: DataInputStream): Pair<Int, Int>? {
        val version = input.readUnsignedByte()
        val rep = input.readUnsignedByte()
        input.readUnsignedByte() // RSV
        val atyp = input.readUnsignedByte()
        if (version != 5) return null
        when (atyp) {
            0x01 -> input.skipBytes(4)
            0x03 -> input.skipBytes(input.readUnsignedByte())
            0x04 -> input.skipBytes(16)
            else -> return null
        }
        val boundPort = input.readUnsignedShort()
        return if (rep == 0) rep to boundPort else null
    }

    private fun urlHost(url: String): String? = try {
        URL(url.trim()).host?.takeIf { it.isNotBlank() }
    } catch (_: Exception) {
        null
    }

    private fun urlTarget(url: String): Pair<String, Int>? {
        val parsed = try {
            URL(url.trim())
        } catch (_: Exception) {
            return null
        }
        val host = parsed.host
        if (host.isNullOrBlank()) return null
        val port = if (parsed.port > 0) {
            parsed.port
        } else if (parsed.protocol == "https") {
            443
        } else {
            80
        }
        return host to port
    }

    private fun ipv4Bytes(value: String): ByteArray? {
        val parts = value.trim().split('.')
        if (parts.size != 4) return null
        val out = ByteArray(4)
        for ((index, part) in parts.withIndex()) {
            val octet = part.toIntOrNull() ?: return null
            if (octet !in 0..255) return null
            out[index] = octet.toByte()
        }
        return out
    }

    private fun u16(data: ByteArray, offset: Int): Int =
        ((data[offset].toInt() and 0xFF) shl 8) or
            (data[offset + 1].toInt() and 0xFF)
}
