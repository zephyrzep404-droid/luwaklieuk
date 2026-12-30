package com.luwaklieuk.tunnel.core.ssh

import com.jcraft.jsch.ChannelDirectTCPIP
import com.jcraft.jsch.Session
import com.luwaklieuk.tunnel.core.LogKind
import com.luwaklieuk.tunnel.core.LogLine
import com.luwaklieuk.tunnel.core.mode.TunnelLogBus
import java.io.DataInputStream
import java.io.InputStream
import java.io.OutputStream
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong

/**
 * SOCKS5 proxy lokal (127.0.0.1:{port}) di atas session JSch.
 *
 * Kenapa file ini ada: JSch (termasuk fork mwiede) TIDAK punya
 * setPortForwardingD — dynamic forwarding tidak ada di API-nya.
 * Dicek langsung di jar aslinya (javap): jsch 0.2.18, 0.2.21,
 * 2.28.9, dan com.jcraft 0.1.55 — semuanya hanya punya L/R.
 * Jadi SOCKS-nya diimplementasi di sini: tiap koneksi SOCKS
 * dibuka sebagai channel "direct-tcpip" ke host tujuan.
 *
 * Dukungan:
 * - CONNECT (TCP), alamat IPv4 / domain, tanpa
 *   autentikasi (proxy lokal, hanya diakses tun2socks di
 *   perangkat yang sama).
 * - UDP ASSOCIATE (0.1.30) KHUSUS DNS (port tujuan 53):
 *   query DNS UDP dari TUN diteruskan sebagai DNS-over-TCP
 *   lewat channel direct-tcpip ke server DNS tujuan:53
 *   (prefix panjang 2 byte sesuai RFC 1035), balasannya
 *   dibungkus lagi sebagai paket UDP SOCKS. Ini akar
 *   perbaikan tes 0.1.29: sebelumnya UDP ASSOCIATE ditolak
 *   (0x07), jadi DNS sistem (UDP/53 ke 1.1.1.1 lewat TUN ->
 *   hev -> SOCKS) mati total dan aplikasi tidak bisa
 *   internetan walau SSH auth + status Connected.
 *
 * - UDP non-DNS (0.1.32): diteruskan via UDPGW (protokol
 *   badvpn udpgw, UdpGwClient) bila server SSH menjalankan
 *   badvpn-udpgw — channel direct-tcpip ke
 *   [udpGwHost]:[udpGwPort] (default 127.0.0.1:7300),
 *   dibuka malas saat paket UDP non-DNS pertama datang.
 *   Tanpa udpgw di server, paket dibuang + dihitung dan
 *   kegagalannya di-log jelas (percobaan ulang otomatis
 *   berjeda 30 dtk). Tujuan domain dibuang: protokol
 *   udpgw hanya membawa alamat IP, dan resolve lokal akan
 *   membocorkan DNS di luar tunnel.
 *
 * IPv6 (0.1.42): CONNECT/UDP ke alamat IPv6 ditolak
 * CEPAT dan query DNS AAAA dijawab kosong (NOERROR tanpa
 * jawaban) supaya aplikasi langsung jatuh ke IPv4.
 * Alasan bukti log perangkat 0.1.39: server SSH akun
 * tidak membuka channel direct-tcpip IPv6 ("channel is
 * not opened" berulang) sementara IPv4/DNS/HTTP sehat —
 * aplikasi yang prefer IPv6 terasa tidak bisa
 * internetan. Sejak point 2 audit v0.2.44 TUN jalur
 * SSH/SlowDNS membawa blackhole ::/0 (TunIpv6Policy):
 * IPv6 aplikasi masuk TUN -> hev -> SOCKS ini, dan
 * penolakan cepat di sinilah yang membuatnya jatuh ke
 * IPv4 alih-alih bocor ke jaringan asli; sekaligus
 * jaring pengaman untuk klien SOCKS langsung.
 *
 * Batas jujur: UDPGW BUKAN protokol UDP Custom dan akun
 * UDP Custom tidak kompatibel dengannya. Tanpa udpgw di
 * server, UDP non-DNS (QUIC/game/VoIP) tetap tidak jalan
 * di mode SSH — aplikasi yang patuh jatuh ke TCP. Mode
 * V2Ray/Hysteria2 memakai SOCKS core masing-masing yang
 * mendukung UDP penuh.
 *
 * start() tidak blocking (accept jalan di thread sendiri).
 * stop() menutup server socket + semua koneksi aktif.
 */
class SocksProxyServer(
    private val session: Session,
    private val port: Int,
    private val onLog: (LogLine) -> Unit,
    private val udpGwHost: String = "127.0.0.1",
    private val udpGwPort: Int = 7300,
    private val authUser: String = "",
    private val authPass: String = ""
) {
    private var serverSocket: ServerSocket? = null
    private var acceptThread: Thread? = null
    private val running = AtomicBoolean(false)
    private val activeSockets = CopyOnWriteArrayList<Socket>()
    private val activeChannels = CopyOnWriteArrayList<ChannelDirectTCPIP>()
    private val activeUdpSockets = CopyOnWriteArrayList<DatagramSocket>()

    // Counter diagnostik trafik (0.1.30): byte TCP dua arah,
    // DNS UDP berhasil/gagal, UDP non-DNS dibuang. Dibaca
    // lewat countersText() untuk log setelah tes koneksi.
    private val tcpUpBytes = AtomicLong(0)
    private val tcpDownBytes = AtomicLong(0)
    private val dnsOkCount = AtomicLong(0)
    private val dnsFailCount = AtomicLong(0)
    private val udpDroppedCount = AtomicLong(0)
    // 0.2.70: subset UDP dibuang khusus port 443/QUIC.
    private val quicDroppedCount = AtomicLong(0)
    private val udpGwUpCount = AtomicLong(0)
    private val udpGwDownCount = AtomicLong(0)

    // 0.2.68: percobaan channel direct-tcpip yang
    // ditolak/gagal sesi ini, termasuk yang akhirnya
    // berhasil sesudah coba ulang. Ditampilkan
    // Diagnostik/Utilitas lewat TunnelLogBus, tanpa
    // host/IP tujuan.
    private val channelRejectedCount = AtomicLong(0)
    // 0.2.71: diagnostik channel + IPv6 terpisah.
    private val tcpIpv6RejectedCount = AtomicLong(0)
    private val channelFailedAfterRetryCount = AtomicLong(0)
    private val udpDomainDropLogged = AtomicBoolean(false)
    private val ipv6RejectLogged = AtomicBoolean(false)
    private val aaaaFilterLogged = AtomicBoolean(false)

    // --- UDPGW (0.1.32) ---
    // Client dibuka malas; null = belum/gagal tersambung.
    @Volatile
    private var udpGw: UdpGwClient? = null
    private val udpGwConnecting = AtomicBoolean(false)
    // 0.1.46: kegagalan UDPGW dicatat SEKALI per sesi,
    // percobaan ulang tetap jalan diam-diam.
    private val udpGwFailLogged = AtomicBoolean(false)

    @Volatile
    private var udpGwLastFailMs: Long = 0L

    // Flow UDP -> conid udpgw, dan conid -> klien SOCKS
    // tujuan balasan. nextConid monoton (tidak direset saat
    // map dibersihkan) supaya conid tidak menabrak flow
    // yang masih hidup di server; paket pertama tiap conid
    // baru selalu memakai flag rebind.
    private val udpGwConidByFlow = ConcurrentHashMap<String, Int>()
    private val udpGwFlowByConid =
        ConcurrentHashMap<Int, UdpGwFlow>()
    private val udpGwNextConid = AtomicInteger(1)

    private class UdpGwFlow(
        val udp: DatagramSocket,
        val clientAddress: InetAddress,
        val clientPort: Int
    )

    /**
     * SOCKS lokal benar-benar masih menerima koneksi:
     * accept thread hidup + server socket belum tertutup.
     * Accept error membuat thread break permanen (running
     * tetap true), jadi running saja tidak cukup jujur.
     */
    fun isAccepting(): Boolean =
        running.get() &&
            serverSocket?.isClosed == false &&
            acceptThread?.isAlive == true

    fun countersText(): String =
        "SOCKS TCP ↑${tcpUpBytes.get()}B ↓${tcpDownBytes.get()}B • " +
            "DNS UDP ok ${dnsOkCount.get()} gagal ${dnsFailCount.get()} • " +
            "UDPGW ↑${udpGwUpCount.get()} ↓${udpGwDownCount.get()} paket • " +
            "UDP non-DNS dibuang ${udpDroppedCount.get()} • " +
            "UDP 443/QUIC dibuang ${quicDroppedCount.get()} • " +
            "TCP IPv6 ditolak cepat " +
            "${TunnelLogBus.tcpIpv6RejectedCount.value}× • " +
            "channel aktif ${activeChannels.size} " +
            "puncak ${TunnelLogBus.channelPeakCount.value} • " +
            "channel ditolak ${channelRejectedCount.get()}× " +
            "(gagal sesudah coba ulang " +
            "${channelFailedAfterRetryCount.get()}×)"

    fun start() {
        if (running.getAndSet(true)) return
        // Sesi SOCKS baru = hitungan channel ditolak
        // mulai dari nol lagi (0.2.68).
        channelRejectedCount.set(0)
        TunnelLogBus.resetChannelRejectedCount()
        quicDroppedCount.set(0)
        TunnelLogBus.resetQuicDroppedCount()
        tcpIpv6RejectedCount.set(0)
        TunnelLogBus.resetTcpIpv6RejectedCount()
        channelFailedAfterRetryCount.set(0)
        TunnelLogBus.resetChannelDiagnostics()
        TunnelLogBus.setQuicRejectedCount(0)
        val server = ServerSocket(port, 50, InetAddress.getByName("127.0.0.1"))
        serverSocket = server
        val thread = Thread({
            while (running.get()) {
                try {
                    val client = server.accept()
                    activeSockets.add(client)
                    Thread({ handleClient(client) }, "luwak-socks-client").apply {
                        isDaemon = true
                        start()
                    }
                } catch (_: Exception) {
                    // accept() gagal saat stop() menutup server socket — keluar.
                    if (running.get()) {
                        onLog(LogLine("SOCKS accept error", LogKind.PINK))
                    }
                    break
                }
            }
        }, "luwak-socks-accept").apply { isDaemon = true }
        acceptThread = thread
        thread.start()
        onLog(LogLine("SOCKS proxy: 127.0.0.1:$port", LogKind.CYAN))
    }

    fun stop() {
        running.set(false)
        try { udpGw?.close() } catch (_: Exception) { }
        udpGw = null
        udpGwConidByFlow.clear()
        udpGwFlowByConid.clear()
        try { serverSocket?.close() } catch (_: Exception) { }
        serverSocket = null
        acceptThread = null
        for (socket in activeSockets) {
            try { socket.close() } catch (_: Exception) { }
        }
        activeSockets.clear()
        for (udp in activeUdpSockets) {
            try { udp.close() } catch (_: Exception) { }
        }
        activeUdpSockets.clear()
        for (channel in activeChannels) {
            try { channel.disconnect() } catch (_: Exception) { }
        }
        activeChannels.clear()
    }

    private fun handleClient(socket: Socket) {
        var channel: ChannelDirectTCPIP? = null
        try {
            val input = DataInputStream(socket.getInputStream())
            val output = socket.getOutputStream()

            // --- SOCKS5 greeting: VER, NMETHODS, METHODS ---
            val version = input.readUnsignedByte()
            val nMethods = input.readUnsignedByte()
            if (version != 5 || nMethods <= 0) {
                replyError(output, 0xFF)
                return
            }
            val methods = ByteArray(nMethods)
            input.readFully(methods)
            // Auth per sesi (0.1.83): bila user/pass sesi
            // diisi, hanya metode username/password (0x02)
            // diterima — aplikasi lain di HP yang sama tidak
            // bisa ikut memakai tunnel lewat port lokal.
            if (authUser.isNotEmpty()) {
                if (methods.none { it == 0x02.toByte() }) {
                    output.write(byteArrayOf(0x05, 0xFF.toByte()))
                    output.flush()
                    return
                }
                output.write(byteArrayOf(0x05, 0x02))
                output.flush()
                val authVer = input.readUnsignedByte()
                val ulen = input.readUnsignedByte()
                val ubytes = ByteArray(ulen); input.readFully(ubytes)
                val plen = input.readUnsignedByte()
                val pbytes = ByteArray(plen); input.readFully(pbytes)
                val ok = authVer == 0x01 &&
                    String(ubytes, Charsets.UTF_8) == authUser &&
                    String(pbytes, Charsets.UTF_8) == authPass
                output.write(byteArrayOf(0x01, if (ok) 0x00 else 0x01))
                output.flush()
                if (!ok) return
            } else {
                output.write(byteArrayOf(0x05, 0x00))
            }
            output.flush()

            // --- SOCKS5 request: VER, CMD, RSV, ATYP, ADDR, PORT ---
            val reqVersion = input.readUnsignedByte()
            val cmd = input.readUnsignedByte()
            input.readUnsignedByte() // RSV
            val atyp = input.readUnsignedByte()
            if (reqVersion != 5) {
                replyError(output, 0x07)
                return
            }
            val host = when (atyp) {
                0x01 -> { // IPv4
                    val b = ByteArray(4)
                    input.readFully(b)
                    b.joinToString(".") { (it.toInt() and 0xFF).toString() }
                }
                0x03 -> { // domain
                    val len = input.readUnsignedByte()
                    val b = ByteArray(len)
                    input.readFully(b)
                    String(b, Charsets.UTF_8)
                }
                0x04 -> { // IPv6
                    val b = ByteArray(16)
                    input.readFully(b)
                    val parts = (0 until 8).map {
                        ((b[it * 2].toInt() and 0xFF) shl 8) or (b[it * 2 + 1].toInt() and 0xFF)
                    }
                    parts.joinToString(":") { it.toString(16) }
                }
                else -> {
                    replyError(output, 0x08)
                    return
                }
            }
            val destPort = input.readUnsignedShort()

            when (cmd) {
                0x01 -> channel = handleConnect(socket, input, output, host, destPort, atyp == 0x04)
                0x03 -> handleUdpAssociate(socket, input, output)
                else -> replyError(output, 0x07)
            }
        } catch (_: Exception) {
            // Koneksi klien putus / handshake gagal — tutup saja.
        } finally {
            try { channel?.disconnect() } catch (_: Exception) { }
            channel?.let {
                activeChannels.remove(it)
                TunnelLogBus.setChannelActiveCount(
                    activeChannels.size
                )
            }
            try { socket.close() } catch (_: Exception) { }
            activeSockets.remove(socket)
        }
    }

    /** CONNECT: channel direct-tcpip + pompa dua arah. */
    private fun handleConnect(
        socket: Socket,
        input: DataInputStream,
        output: OutputStream,
        host: String,
        destPort: Int,
        isIpv6: Boolean = false
    ): ChannelDirectTCPIP? {
        if (isIpv6) {
            tcpIpv6RejectedCount.incrementAndGet()
            TunnelLogBus.incrementTcpIpv6RejectedCount()
            // Tolak cepat (0.1.42): channel IPv6 ke server
            // SSH akun gagal berulang di perangkat; balas
            // connection refused sekarang juga supaya
            // aplikasi fallback IPv4, bukan menunggu.
            replyError(output, 0x05)
            if (ipv6RejectLogged.compareAndSet(false, true)) {
                onLog(
                    LogLine(
                        "SOCKS IPv6 ditolak cepat — jalur SSH " +
                            "memakai IPv4 (server SSH tidak " +
                            "membuka channel IPv6); aplikasi " +
                            "jatuh ke IPv4",
                        LogKind.CYAN
                    )
                )
            }
            return null
        }
        // Coba ulang channel yang ditolak cepat (0.2.68):
        // bukti HP conk, satu channel ditolak server
        // membuat Chrome DNS aman reset total padahal
        // tunnel sehat. Penolakan cepat dicoba sampai
        // ChannelRetryPolicy.MAX_ATTEMPTS kali jeda
        // pendek; kegagalan lama (timeout) dan
        // DISCONNECT/batal user tidak dicoba ulang.
        // Host/IP tujuan tidak ditulis ke log.
        var opened: Triple<
            ChannelDirectTCPIP, InputStream, OutputStream
            >? = null
        var lastError: Exception? = null
        var attempt = 0
        while (attempt < ChannelRetryPolicy.MAX_ATTEMPTS) {
            attempt++
            val attemptStarted = System.currentTimeMillis()
            var candidate: ChannelDirectTCPIP? = null
            try {
                candidate = session.openChannel(
                    "direct-tcpip"
                ) as ChannelDirectTCPIP
                activeChannels.add(candidate)
                TunnelLogBus.setChannelActiveCount(
                    activeChannels.size
                )
                candidate.setHost(host)
                candidate.setPort(destPort)
                candidate.setOrgIPAddress("127.0.0.1")
                candidate.setOrgPort(socket.localPort)
                // Stream diambil SEBELUM connect (0.1.30):
                // pola contoh resmi JSch. Diambil sesudah
                // connect, byte pertama dari server
                // (banner/ServerHello) bisa tiba sebelum
                // io channel terpasang dan hilang.
                val candidateIn = candidate.inputStream
                val candidateOut = candidate.outputStream
                candidate.connect(10_000)
                opened = Triple(
                    candidate, candidateIn, candidateOut
                )
                break
            } catch (e: Exception) {
                lastError = e
                candidate?.let {
                    activeChannels.remove(it)
                    TunnelLogBus.setChannelActiveCount(
                        activeChannels.size
                    )
                    try { it.disconnect() } catch (_: Exception) { }
                }
                channelRejectedCount.incrementAndGet()
                TunnelLogBus.incrementChannelRejectedCount()
                val elapsed =
                    System.currentTimeMillis() - attemptStarted
                val stillRunning = running.get() &&
                    !socket.isClosed
                if (!ChannelRetryPolicy.shouldRetry(
                        attempt, elapsed, stillRunning
                    )
                ) {
                    break
                }
                try {
                    Thread.sleep(
                        ChannelRetryPolicy.delayAfter(attempt)
                    )
                } catch (_: InterruptedException) {
                    Thread.currentThread().interrupt()
                    break
                }
            }
        }
        val (ch, channelIn, channelOut) = opened ?: run {
            channelFailedAfterRetryCount.incrementAndGet()
            TunnelLogBus
                .incrementChannelFailedAfterRetryCount()
            replyError(output, 0x05)
            // v0.3.42: log sesi lama jangan muncul sesudah
            // DISCONNECT (bukti HP conk: SOCKS gagal telat
            // 10 dtk sesudah putus, keterangan "sesi tetap
            // jalan" salah). Hanya log bila server SOCKS
            // dan sesi SSH masih hidup.
            if (running.get() && session.isConnected) onLog(
                LogLine(
                    "SOCKS gagal: channel ditolak server " +
                        "sesudah $attempt percobaan " +
                        "(${lastError?.message ?: "tanpa sebab"})" +
                        " — sebagian koneksi gagal, " +
                        "sesi tetap jalan",
                    LogKind.PINK
                )
            )
            return null
        }

        // Sukses: balas BND.ADDR 0.0.0.0:0, lalu pompa data.
        output.write(byteArrayOf(0x05, 0x00, 0x00, 0x01, 0, 0, 0, 0, 0, 0))
        output.flush()
        val socketOut: OutputStream = socket.getOutputStream()
        val pumpOut = Thread(
            { pump(input, channelOut, tcpUpBytes) },
            "luwak-socks-pump-out"
        ).apply { isDaemon = true }
        val pumpIn = Thread(
            { pump(channelIn, socketOut, tcpDownBytes) },
            "luwak-socks-pump-in"
        ).apply { isDaemon = true }
        pumpOut.start()
        pumpIn.start()
        pumpOut.join()
        // Satu arah selesai (klien putus / channel tutup) — tutup
        // sisi lain supaya pump satunya juga berhenti.
        try { socket.close() } catch (_: Exception) { }
        try { ch.disconnect() } catch (_: Exception) { }
        pumpIn.join(2000)
        return ch
    }

    /**
     * UDP ASSOCIATE: bind socket UDP loopback, balas
     * BND.ADDR 127.0.0.1:BND.PORT, relay paket di thread
     * sendiri, dan tahan koneksi kontrol TCP sampai klien
     * (hev) menutupnya — sesuai RFC 1928 asosiasi UDP hidup
     * selama koneksi TCP kontrolnya hidup.
     */
    private fun handleUdpAssociate(
        socket: Socket,
        input: DataInputStream,
        output: OutputStream
    ) {
        val udp = try {
            DatagramSocket(0, InetAddress.getByName("127.0.0.1"))
        } catch (e: Exception) {
            replyError(output, 0x01)
            onLog(LogLine("SOCKS UDP ASSOCIATE gagal bind: ${e.message}", LogKind.PINK))
            return
        }
        activeUdpSockets.add(udp)
        val boundPort = udp.localPort
        output.write(
            byteArrayOf(
                0x05, 0x00, 0x00, 0x01, 127, 0, 0, 1,
                (boundPort shr 8).toByte(), boundPort.toByte()
            )
        )
        output.flush()
        val relay = Thread({ udpRelayLoop(udp) }, "luwak-socks-udp").apply {
            isDaemon = true
        }
        relay.start()
        try {
            // Tahan sampai klien menutup koneksi kontrol.
            val buf = ByteArray(256)
            while (input.read(buf) >= 0) {
                // Data apa pun di koneksi kontrol diabaikan.
            }
        } catch (_: Exception) {
            // Klien putus — asosiasi selesai.
        } finally {
            try { udp.close() } catch (_: Exception) { }
            activeUdpSockets.remove(udp)
        }
    }

    /**
     * Loop terima paket UDP SOCKS:
     * RSV(2) FRAG(1) ATYP ADDR PORT DATA. FRAG != 0 dibuang
     * (fragmentasi SOCKS tidak didukung). Port 53 diteruskan
     * sebagai DNS-over-TCP; selain itu via UDPGW (0.1.32)
     * atau dibuang + dihitung bila server tidak mendukung.
     */
    private fun udpRelayLoop(udp: DatagramSocket) {
        val buf = ByteArray(65535)
        while (running.get() && !udp.isClosed) {
            val packet = DatagramPacket(buf, buf.size)
            try {
                udp.receive(packet)
            } catch (_: Exception) {
                break // socket ditutup (stop / kontrol putus)
            }
            try {
                handleUdpPacket(udp, packet)
            } catch (_: Exception) {
                // Satu paket rusak tidak mematikan relay.
            }
        }
    }

    /** Hitung UDP dibuang; port 443 juga counter QUIC. */
    private fun noteUdpDropped(destPort: Int) {
        udpDroppedCount.incrementAndGet()
        if (destPort == 443) {
            quicDroppedCount.incrementAndGet()
            TunnelLogBus.incrementQuicDroppedCount()
        }
    }

    private fun handleUdpPacket(udp: DatagramSocket, packet: DatagramPacket) {
        val data = packet.data
        val length = packet.length
        if (length < 4) return
        val frag = data[2].toInt() and 0xFF
        if (frag != 0) {
            udpDroppedCount.incrementAndGet()
            return
        }
        val atyp = data[3].toInt() and 0xFF
        var offset = 4
        val host: String
        val addrBytes: ByteArray
        when (atyp) {
            0x01 -> {
                if (length < offset + 4 + 2) return
                addrBytes = data.copyOfRange(offset, offset + 4)
                host = addrBytes.joinToString(".") { (it.toInt() and 0xFF).toString() }
                offset += 4
            }
            0x03 -> {
                if (length < offset + 1) return
                val len = data[offset].toInt() and 0xFF
                if (length < offset + 1 + len + 2) return
                addrBytes = data.copyOfRange(offset, offset + 1 + len)
                host = String(data, offset + 1, len, Charsets.UTF_8)
                offset += 1 + len
            }
            0x04 -> {
                if (length < offset + 16 + 2) return
                addrBytes = data.copyOfRange(offset, offset + 16)
                val parts = (0 until 8).map {
                    ((addrBytes[it * 2].toInt() and 0xFF) shl 8) or
                        (addrBytes[it * 2 + 1].toInt() and 0xFF)
                }
                host = parts.joinToString(":") { it.toString(16) }
                offset += 16
            }
            else -> return
        }
        val destPort = ((data[offset].toInt() and 0xFF) shl 8) or
            (data[offset + 1].toInt() and 0xFF)
        offset += 2
        val payload = data.copyOfRange(offset, length)
        if (destPort != 53) {
            // UDP non-DNS (0.1.32): via UDPGW bila server
            // mendukung; selain itu dibuang + dihitung.
            if (atyp == 0x04) {
                // IPv6 UDP dibuang cepat (0.1.42) supaya
                // aplikasi (mis. QUIC) jatuh ke IPv4.
                noteUdpDropped(destPort)
                if (ipv6RejectLogged.compareAndSet(false, true)) {
                    onLog(
                        LogLine(
                            "UDP IPv6 dibuang — jalur SSH " +
                                "memakai IPv4; aplikasi jatuh " +
                                "ke IPv4",
                            LogKind.CYAN
                        )
                    )
                }
                return
            }
            if (atyp == 0x03) {
                noteUdpDropped(destPort)
                if (udpDomainDropLogged.compareAndSet(false, true)) {
                    onLog(
                        LogLine(
                            "UDP non-DNS ke nama domain ($host) " +
                                "dibuang — protokol UDPGW hanya " +
                                "membawa alamat IP dan resolve " +
                                "lokal akan membocorkan DNS di " +
                                "luar tunnel",
                            LogKind.PINK
                        )
                    )
                }
                return
            }
            forwardUdpGw(
                udp, packet.address, packet.port,
                addrBytes, host, destPort, payload
            )
            return
        }
        // DNS: satu thread per query supaya query lambat tidak
        // memblokir query lain; tiap query dibatasi timeout
        // di dnsOverTcp.
        val clientAddress = packet.address
        val clientPort = packet.port
        Thread({
            // Saring AAAA (0.1.42): jawab kosong NOERROR
            // lokal, jangan diteruskan — aplikasi langsung
            // memakai A/IPv4. Query lain diteruskan biasa.
            val filtered = emptyAaaaResponse(payload)
            val response = if (filtered != null) {
                if (aaaaFilterLogged.compareAndSet(false, true)) {
                    onLog(
                        LogLine(
                            "DNS AAAA disaring di tunnel SSH — " +
                                "aplikasi memakai IPv4",
                            LogKind.CYAN
                        )
                    )
                }
                filtered
            } else if (atyp == 0x04) {
                // Server DNS tujuan IPv6: channel-nya akan
                // gagal seperti CONNECT IPv6; buang saja.
                null
            } else {
                dnsOverTcp(host, payload)
            }
            if (response == null) {
                dnsFailCount.incrementAndGet()
                return@Thread
            }
            dnsOkCount.incrementAndGet()
            val header = ByteArray(4 + addrBytes.size + 2)
            header[0] = 0
            header[1] = 0
            header[2] = 0
            header[3] = atyp.toByte()
            addrBytes.copyInto(header, 4)
            header[4 + addrBytes.size] = (destPort shr 8).toByte()
            header[4 + addrBytes.size + 1] = destPort.toByte()
            val out = header + response
            try {
                udp.send(DatagramPacket(out, out.size, clientAddress, clientPort))
            } catch (_: Exception) {
                // Klien UDP sudah pergi — abaikan.
            }
        }, "luwak-socks-dns").apply {
            isDaemon = true
            start()
        }
    }

    /**
     * Teruskan satu datagram UDP non-DNS via UDPGW.
     * Client belum tersambung = mulai connect di thread
     * sendiri (paket ini dibuang + dihitung; aplikasi UDP
     * akan mengirim ulang) — loop relay tidak boleh
     * terblokir connect channel sampai 10 dtk karena DNS
     * ikut antre di loop yang sama.
     */
    private fun forwardUdpGw(
        udp: DatagramSocket,
        clientAddress: InetAddress,
        clientPort: Int,
        destIp: ByteArray,
        destHost: String,
        destPort: Int,
        payload: ByteArray
    ) {
        val client = udpGw
        if (client == null) {
            noteUdpDropped(destPort)
            startUdpGwConnect()
            return
        }
        val flowKey = "$clientAddress:$clientPort|" +
            "$destHost:$destPort"
        var rebind = false
        val conid = udpGwConidByFlow.getOrPut(flowKey) {
            rebind = true
            if (udpGwConidByFlow.size >= MAX_UDPGW_FLOWS) {
                udpGwConidByFlow.clear()
                udpGwFlowByConid.clear()
            }
            udpGwNextConid.getAndUpdate { next ->
                if (next >= 0xFFFF) 1 else next + 1
            }
        }
        udpGwFlowByConid[conid] =
            UdpGwFlow(udp, clientAddress, clientPort)
        if (client.send(conid, destIp, destPort, payload, rebind)) {
            udpGwUpCount.incrementAndGet()
        } else {
            noteUdpDropped(destPort)
            // Koneksi mati; reader memanggil onUdpGwClosed
            // yang me-log + menjadwalkan percobaan ulang.
            try { client.close() } catch (_: Exception) { }
            if (udpGw === client) {
                udpGw = null
                udpGwLastFailMs = System.currentTimeMillis()
            }
        }
    }

    /**
     * Mulai connect UDPGW (sekali jalan, berjeda
     * [UDPGW_RETRY_COOLDOWN_MS] sesudah kegagalan supaya
     * server tanpa udpgw tidak dihujani percobaan channel
     * tiap paket UDP). Kegagalan di-log jelas setiap
     * percobaan yang benar-benar jalan.
     */
    private fun startUdpGwConnect() {
        if (!running.get()) return
        val now = System.currentTimeMillis()
        if (now - udpGwLastFailMs < UDPGW_RETRY_COOLDOWN_MS) {
            return
        }
        if (!udpGwConnecting.compareAndSet(false, true)) return
        Thread({
            try {
                val client = UdpGwClient(
                    session = session,
                    host = udpGwHost,
                    port = udpGwPort,
                    onPacket = { conid, srcIp, srcPort, data ->
                        onUdpGwPacket(conid, srcIp, srcPort, data)
                    },
                    onClosed = { reason -> onUdpGwClosed(reason) }
                )
                client.connect()
                if (!running.get()) {
                    client.close()
                    return@Thread
                }
                udpGw = client
                TunnelLogBus.notifyUdpGwAvailability(true)
                onLog(
                    LogLine(
                        "UDPGW tersambung — UDP non-DNS " +
                            "diteruskan lewat SSH",
                        LogKind.CYAN
                    )
                )
            } catch (e: Exception) {
                udpGwLastFailMs = System.currentTimeMillis()
                TunnelLogBus.notifyUdpGwAvailability(false)
                if (udpGwFailLogged.compareAndSet(false, true)) {
                    onLog(
                        LogLine(
                            "UDPGW tidak tersedia di server — " +
                                "UDP non-DNS dibuang, TCP + DNS tetap jalan",
                            LogKind.PINK
                        )
                    )
                }
            } finally {
                udpGwConnecting.set(false)
            }
        }, "luwak-udpgw-connect").apply {
            isDaemon = true
            start()
        }
    }

    /** Balasan UDPGW -> bungkus header SOCKS -> klien. */
    private fun onUdpGwPacket(
        conid: Int,
        srcIp: ByteArray,
        srcPort: Int,
        data: ByteArray
    ) {
        val flow = udpGwFlowByConid[conid] ?: return
        val atyp = if (srcIp.size == 16) 0x04 else 0x01
        val header = ByteArray(4 + srcIp.size + 2)
        header[3] = atyp.toByte()
        srcIp.copyInto(header, 4)
        header[4 + srcIp.size] = (srcPort shr 8).toByte()
        header[4 + srcIp.size + 1] = srcPort.toByte()
        val out = header + data
        try {
            flow.udp.send(
                DatagramPacket(
                    out, out.size,
                    flow.clientAddress, flow.clientPort
                )
            )
            udpGwDownCount.incrementAndGet()
        } catch (_: Exception) {
            // Asosiasi SOCKS sudah tutup — abaikan.
        }
    }

    private fun onUdpGwClosed(reason: String) {
        udpGw = null
        TunnelLogBus.notifyUdpGwAvailability(false)
        udpGwLastFailMs = System.currentTimeMillis()
        if (!running.get()) return
        onLog(
            LogLine(
                "$reason — UDP non-DNS dibuang sampai UDPGW " +
                    "tersambung lagi (percobaan ulang otomatis " +
                    "saat paket UDP berikutnya, jeda " +
                    "${UDPGW_RETRY_COOLDOWN_MS / 1000} dtk)",
                LogKind.PINK
            )
        )
    }

    /**
     * Bila [query] adalah query AAAA (qtype 28) satu
     * pertanyaan, buat respons kosong NOERROR: header
     * disalin, QR+RA diset, ancount/nscount/arcount = 0,
     * pertanyaan dipertahankan. Null bila bukan AAAA /
     * bentuk query tidak dikenali (diteruskan apa adanya).
     */
    private fun emptyAaaaResponse(query: ByteArray): ByteArray? {
        if (query.size < 12) return null
        val qdCount = ((query[4].toInt() and 0xFF) shl 8) or
            (query[5].toInt() and 0xFF)
        if (qdCount != 1) return null
        var offset = 12
        while (offset < query.size) {
            val len = query[offset].toInt() and 0xFF
            if (len == 0) {
                offset += 1
                break
            }
            if (len and 0xC0 != 0) return null // pointer: tidak di query
            offset += 1 + len
        }
        // qtype(2) + qclass(2) sesudah nama.
        if (offset + 4 > query.size) return null
        val qtype = ((query[offset].toInt() and 0xFF) shl 8) or
            (query[offset + 1].toInt() and 0xFF)
        if (qtype != 28) return null
        val questionEnd = offset + 4
        val response = query.copyOf(questionEnd)
        // Flags: QR=1, opcode+RD dari query, RA=1, rcode=0.
        response[2] = (response[2].toInt() or 0x80).toByte()
        response[3] = (response[3].toInt() and 0x70 or 0x80).toByte()
        // ancount, nscount, arcount = 0.
        for (i in 6..11) response[i] = 0
        return response
    }

    /**
     * Satu query DNS lewat TCP (channel direct-tcpip ke
     * [host]:53): kirim prefix panjang 2 byte + query, baca
     * prefix + respons. Null bila gagal/timeout (6 detik;
     * channel diputus paksa supaya read yang menggantung
     * lepas). Channel selalu dibersihkan.
     */
    private fun dnsOverTcp(host: String, query: ByteArray): ByteArray? {
        var ch: ChannelDirectTCPIP? = null
        return try {
            val channel = session.openChannel("direct-tcpip") as ChannelDirectTCPIP
            ch = channel
            activeChannels.add(channel)
            TunnelLogBus.setChannelActiveCount(
                activeChannels.size
            )
            channel.setHost(host)
            channel.setPort(53)
            channel.setOrgIPAddress("127.0.0.1")
            channel.setOrgPort(0)
            val channelIn = channel.inputStream
            val channelOut = channel.outputStream
            channel.connect(6_000)
            channelOut.write(
                byteArrayOf(
                    (query.size shr 8).toByte(),
                    query.size.toByte()
                )
            )
            channelOut.write(query)
            channelOut.flush()
            // Baca dengan watchdog: PipedInputStream JSch tidak
            // punya timeout baca, jadi baca di thread anak dan
            // putus channel bila lewat 6 detik.
            var result: ByteArray? = null
            val reader = Thread({
                try {
                    val lenHi = channelIn.read()
                    val lenLo = channelIn.read()
                    if (lenHi >= 0 && lenLo >= 0) {
                        val len = (lenHi shl 8) or lenLo
                        if (len in 1..65535) {
                            val body = ByteArray(len)
                            var read = 0
                            while (read < len) {
                                val n = channelIn.read(body, read, len - read)
                                if (n < 0) break
                                read += n
                            }
                            if (read == len) result = body
                        }
                    }
                } catch (_: Exception) {
                    // Channel diputus watchdog / server tutup.
                }
            }, "luwak-socks-dns-read").apply {
                isDaemon = true
                start()
            }
            reader.join(6_000)
            if (reader.isAlive) {
                try { channel.disconnect() } catch (_: Exception) { }
                reader.join(1_000)
            }
            result
        } catch (_: Exception) {
            null
        } finally {
            try { ch?.disconnect() } catch (_: Exception) { }
            ch?.let { activeChannels.remove(it) }
        }
    }

    private fun replyError(output: OutputStream, code: Int) {
        try {
            output.write(byteArrayOf(0x05, code.toByte(), 0x00, 0x01, 0, 0, 0, 0, 0, 0))
            output.flush()
        } catch (_: Exception) { }
    }

    /** Salin byte dari [input] ke [output] sampai EOF/error. */
    private fun pump(input: InputStream, output: OutputStream, counter: AtomicLong) {
        val buf = ByteArray(8192)
        try {
            while (true) {
                val n = input.read(buf)
                if (n < 0) break
                counter.addAndGet(n.toLong())
                output.write(buf, 0, n)
                output.flush()
            }
        } catch (_: Exception) {
            // Sisi lain menutup — pump berhenti.
        }
    }

    private companion object {
        const val MAX_UDPGW_FLOWS = 2048
        const val UDPGW_RETRY_COOLDOWN_MS = 30_000L
    }
}
