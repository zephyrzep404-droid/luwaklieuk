package com.luwaklieuk.tunnel.core.net

import java.io.DataInputStream
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket

/**
 * Tes koneksi internal sesudah Connected (0.1.30, dari tes
 * perangkat 0.1.29: SSH auth OK + status Connected tapi
 * aplikasi tidak bisa internetan — status Connected saja
 * TIDAK membuktikan trafik jalan).
 *
 * Dua tes nyata, hasil dilaporkan apa adanya di log:
 * 1. DNS: query A "example.com" ke server DNS config lewat
 *    SOCKS5 UDP ASSOCIATE (jalur yang sama dengan DNS sistem
 *    dari TUN: hev -> SOCKS UDP). Untuk OpenVPN (tanpa
 *    SOCKS) query UDP langsung — trafik app sendiri masuk
 *    TUN OpenVPN, jadi tetap menguji tunnel.
 * 2. HTTP: SOCKS5 CONNECT ke connectivitycheck.gstatic.com:80
 *    (endpoint cek konektivitas Android, balas 204), cadangan
 *    example.com:80 bila host pertama gagal. OpenVPN: socket
 *    langsung lewat TUN.
 *
 * Semua socket dibatasi timeout; fungsi ini blocking dan
 * WAJIB dipanggil dari thread background. Tidak ada
 * kredensial yang terlibat/dikirim.
 */
object ConnectivityTest {

    data class Result(
        val dnsOk: Boolean,
        val dnsDetail: String,
        val httpOk: Boolean,
        val httpDetail: String
    ) {
        val allOk: Boolean get() = dnsOk && httpOk
    }

    private const val TIMEOUT_MS = 8_000
    private const val DNS_QUERY_NAME = "example.com"

    /**
     * Jalankan kedua tes. [socksPort] null = jalur langsung
     * (OpenVPN). [dnsServer] = IP literal server DNS config.
     */
    fun run(socksPort: Int?, dnsServer: String): Result {
        val dns = try {
            if (socksPort != null) {
                dnsViaSocksUdp(socksPort, dnsServer)
            } else {
                dnsDirect(dnsServer)
            }
        } catch (e: Exception) {
            false to "DNS gagal: ${e.message ?: e.javaClass.simpleName}"
        }
        val http = try {
            if (socksPort != null) {
                httpViaSocks(socksPort)
            } else {
                httpDirect()
            }
        } catch (e: Exception) {
            false to "HTTP gagal: ${e.message ?: e.javaClass.simpleName}"
        }
        return Result(dns.first, dns.second, http.first, http.second)
    }

    // ------------------------------------------------------------ DNS ---

    /** Query DNS A lewat SOCKS5 UDP ASSOCIATE ke [dnsServer]:53. */
    fun dnsViaSocksUdp(socksPort: Int, dnsServer: String): Pair<Boolean, String> {
        val t0 = System.currentTimeMillis()
        Socket().use { control ->
            control.connect(InetSocketAddress("127.0.0.1", socksPort), TIMEOUT_MS)
            control.soTimeout = TIMEOUT_MS
            val out = control.getOutputStream()
            val input = DataInputStream(control.getInputStream())
            // Greeting no-auth.
            out.write(byteArrayOf(0x05, 0x01, 0x00))
            out.flush()
            val greeting = ByteArray(2)
            input.readFully(greeting)
            if (greeting[0] != 0x05.toByte() || greeting[1] != 0x00.toByte()) {
                return false to "DNS gagal: SOCKS menolak greeting UDP"
            }
            // UDP ASSOCIATE, alamat klien 0.0.0.0:0.
            out.write(byteArrayOf(0x05, 0x03, 0x00, 0x01, 0, 0, 0, 0, 0, 0))
            out.flush()
            val reply = readSocksReply(input)
                ?: return false to "DNS gagal: UDP ASSOCIATE ditolak SOCKS"
            val relayPort = reply.second
            DatagramSocket().use { udp ->
                udp.soTimeout = TIMEOUT_MS
                val query = buildDnsQuery()
                val dnsBytes = ipv4Bytes(dnsServer)
                    ?: return false to "DNS gagal: server DNS \"$dnsServer\" bukan IP literal"
                val packet = ByteArray(4 + 4 + 2 + query.size)
                packet[3] = 0x01
                dnsBytes.copyInto(packet, 4)
                packet[8] = 0
                packet[9] = 53
                query.copyInto(packet, 10)
                udp.send(
                    DatagramPacket(
                        packet, packet.size,
                        InetAddress.getByName("127.0.0.1"), relayPort
                    )
                )
                val buf = ByteArray(2048)
                val responsePacket = DatagramPacket(buf, buf.size)
                udp.receive(responsePacket)
                // Lewati header SOCKS UDP (RSV/FRAG/ATYP/ADDR/PORT).
                val headerLen = socksUdpHeaderLength(buf, responsePacket.length)
                    ?: return false to "DNS gagal: balasan UDP SOCKS tidak valid"
                val dnsResponse = buf.copyOfRange(headerLen, responsePacket.length)
                return parseDnsResponse(dnsResponse, dnsServer, t0)
            }
        }
    }

    /** Query DNS A langsung UDP ke [dnsServer]:53 (OpenVPN). */
    fun dnsDirect(dnsServer: String): Pair<Boolean, String> {
        val t0 = System.currentTimeMillis()
        DatagramSocket().use { udp ->
            udp.soTimeout = TIMEOUT_MS
            val query = buildDnsQuery()
            udp.send(
                DatagramPacket(
                    query, query.size,
                    InetAddress.getByName(dnsServer), 53
                )
            )
            val buf = ByteArray(2048)
            val responsePacket = DatagramPacket(buf, buf.size)
            udp.receive(responsePacket)
            val dnsResponse = buf.copyOfRange(0, responsePacket.length)
            return parseDnsResponse(dnsResponse, dnsServer, t0)
        }
    }

    private fun buildDnsQuery(): ByteArray {
        // Header: id acak-ish tetap, RD=1, QDCOUNT=1.
        val id = (System.currentTimeMillis() and 0xFFFF).toInt()
        val out = mutableListOf<Byte>()
        out.add((id shr 8).toByte())
        out.add(id.toByte())
        out.add(0x01) // flags hi: RD
        out.add(0x00) // flags lo
        out.add(0); out.add(1) // QDCOUNT
        out.add(0); out.add(0) // ANCOUNT
        out.add(0); out.add(0) // NSCOUNT
        out.add(0); out.add(0) // ARCOUNT
        for (label in DNS_QUERY_NAME.split('.')) {
            out.add(label.length.toByte())
            for (c in label) out.add(c.code.toByte())
        }
        out.add(0)
        out.add(0); out.add(1) // QTYPE A
        out.add(0); out.add(1) // QCLASS IN
        return out.toByteArray()
    }

    private fun parseDnsResponse(
        response: ByteArray,
        dnsServer: String,
        t0: Long
    ): Pair<Boolean, String> {
        if (response.size < 12) {
            return false to "DNS gagal: balasan terlalu pendek (${response.size}B)"
        }
        val flags = ((response[2].toInt() and 0xFF) shl 8) or
            (response[3].toInt() and 0xFF)
        val rcode = flags and 0x0F
        val answers = ((response[6].toInt() and 0xFF) shl 8) or
            (response[7].toInt() and 0xFF)
        val ms = System.currentTimeMillis() - t0
        return if (rcode == 0 && answers > 0) {
            true to "DNS OK • $DNS_QUERY_NAME via $dnsServer • " +
                "$answers jawaban • ${ms}ms"
        } else {
            false to "DNS gagal: rcode=$rcode jawaban=$answers via $dnsServer"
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

    // ----------------------------------------------------------- HTTP ---

    /** HTTP GET lewat SOCKS5 CONNECT (domain, diresolusi server). */
    fun httpViaSocks(socksPort: Int): Pair<Boolean, String> {
        val hosts = listOf("connectivitycheck.gstatic.com", "example.com")
        var lastError = ""
        for (host in hosts) {
            try {
                val t0 = System.currentTimeMillis()
                Socket().use { socket ->
                    socket.connect(InetSocketAddress("127.0.0.1", socksPort), TIMEOUT_MS)
                    socket.soTimeout = TIMEOUT_MS
                    val out = socket.getOutputStream()
                    val input = DataInputStream(socket.getInputStream())
                    out.write(byteArrayOf(0x05, 0x01, 0x00))
                    out.flush()
                    val greeting = ByteArray(2)
                    input.readFully(greeting)
                    if (greeting[1] != 0x00.toByte()) {
                        lastError = "SOCKS menolak greeting"
                        return@use
                    }
                    val hostBytes = host.toByteArray(Charsets.UTF_8)
                    val request = ByteArray(4 + 1 + hostBytes.size + 2)
                    request[0] = 0x05
                    request[1] = 0x01 // CONNECT
                    request[2] = 0x00
                    request[3] = 0x03 // domain
                    request[4] = hostBytes.size.toByte()
                    hostBytes.copyInto(request, 5)
                    request[5 + hostBytes.size] = 0
                    request[5 + hostBytes.size + 1] = 80
                    out.write(request)
                    out.flush()
                    if (readSocksReply(input) == null) {
                        lastError = "SOCKS CONNECT $host:80 ditolak"
                        return@use
                    }
                    val statusLine = httpGet(socket, host)
                    val ms = System.currentTimeMillis() - t0
                    if (statusLine != null) {
                        return true to "HTTP OK • $host • $statusLine • ${ms}ms"
                    }
                    lastError = "$host tidak membalas HTTP"
                }
            } catch (e: Exception) {
                lastError = "$host: ${e.message ?: e.javaClass.simpleName}"
            }
        }
        return false to "HTTP gagal: $lastError"
    }

    /**
     * Ping tunnel satu tembakan untuk ping otomatis berkala:
     * HTTP GET connectivitycheck.gstatic.com lewat SOCKS
     * ([socksPort] non-null) atau langsung lewat TUN OpenVPN
     * (null). Return (ok, "123ms" / alasan gagal). Timeout
     * lebih pendek (5 detik) supaya siklus ping tidak
     * menumpuk. Blocking — thread background saja.
     */
    fun httpPing(socksPort: Int?): Pair<Boolean, String> {
        val host = "connectivitycheck.gstatic.com"
        val t0 = System.currentTimeMillis()
        return try {
            Socket().use { socket ->
                if (socksPort != null) {
                    socket.connect(InetSocketAddress("127.0.0.1", socksPort), 5_000)
                    socket.soTimeout = 5_000
                    val out = socket.getOutputStream()
                    val input = DataInputStream(socket.getInputStream())
                    out.write(byteArrayOf(0x05, 0x01, 0x00))
                    out.flush()
                    val greeting = ByteArray(2)
                    input.readFully(greeting)
                    if (greeting[1] != 0x00.toByte()) {
                        return false to "SOCKS menolak greeting"
                    }
                    val hostBytes = host.toByteArray(Charsets.UTF_8)
                    val request = ByteArray(4 + 1 + hostBytes.size + 2)
                    request[0] = 0x05
                    request[1] = 0x01
                    request[3] = 0x03
                    request[4] = hostBytes.size.toByte()
                    hostBytes.copyInto(request, 5)
                    request[5 + hostBytes.size + 1] = 80
                    out.write(request)
                    out.flush()
                    if (readSocksReply(input) == null) {
                        return false to "SOCKS CONNECT ditolak"
                    }
                } else {
                    socket.connect(InetSocketAddress(host, 80), 5_000)
                    socket.soTimeout = 5_000
                }
                val statusLine = httpGet(socket, host)
                val ms = System.currentTimeMillis() - t0
                if (statusLine != null) {
                    true to "${ms}ms"
                } else {
                    false to "tidak ada balasan HTTP"
                }
            }
        } catch (e: Exception) {
            false to (e.message ?: e.javaClass.simpleName)
        }
    }

    /** HTTP GET langsung (OpenVPN: lewat TUN). */
    fun httpDirect(): Pair<Boolean, String> {
        val hosts = listOf("connectivitycheck.gstatic.com", "example.com")
        var lastError = ""
        for (host in hosts) {
            try {
                val t0 = System.currentTimeMillis()
                Socket().use { socket ->
                    socket.connect(InetSocketAddress(host, 80), TIMEOUT_MS)
                    socket.soTimeout = TIMEOUT_MS
                    val statusLine = httpGet(socket, host)
                    val ms = System.currentTimeMillis() - t0
                    if (statusLine != null) {
                        return true to "HTTP OK • $host • $statusLine • ${ms}ms"
                    }
                    lastError = "$host tidak membalas HTTP"
                }
            } catch (e: Exception) {
                lastError = "$host: ${e.message ?: e.javaClass.simpleName}"
            }
        }
        return false to "HTTP gagal: $lastError"
    }

    /** Kirim GET / HTTP/1.0, baca baris status. Null bila bukan HTTP. */
    private fun httpGet(socket: Socket, host: String): String? {
        val out = socket.getOutputStream()
        out.write(
            "GET / HTTP/1.0\r\nHost: $host\r\nConnection: close\r\n\r\n"
                .toByteArray(Charsets.UTF_8)
        )
        out.flush()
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

    /**
     * Baca balasan SOCKS5 (VER REP RSV ATYP ADDR PORT).
     * Return (rep, boundPort) atau null bila REP != 0 / rusak.
     */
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
}
