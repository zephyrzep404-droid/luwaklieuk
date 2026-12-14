package com.luwaklieuk.tunnel.core.ssh

import com.luwaklieuk.tunnel.core.LogKind
import com.luwaklieuk.tunnel.core.LogLine
import com.luwaklieuk.tunnel.core.config.LuwakConfig
import com.luwaklieuk.tunnel.core.config.RemoteProxy
import java.io.DataInputStream
import java.io.IOException
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket
import android.util.Base64

/**
 * Pembuka socket TCP bersama keempat mode SSH (Direct, Websocket,
 * SSL/TLS, Payload) — satu-satunya tempat yang memutuskan alamat
 * TCP tujuan, supaya Proxy + Custom IP berlaku konsisten di
 * semua mode SSH dan tidak ada factory yang diam-diam beda.
 *
 * Urutan keputusan:
 *  1. Custom IP (config.customIp terisi): alamat TCP tujuan
 *     DIGANTI custom IP itu; host asli tetap dipakai untuk
 *     SNI (SSH SSL/TLS), payload [host]/Host header (Websocket/
 *     Payload), dan authority CONNECT proxy. Custom IP harus
 *     IP literal valid (IPv4/IPv6) — bukan hostname; tidak valid
 *     = gagal jujur, BUKAN diam-diam fallback ke host (user yang
 *     mengisi custom IP memang tidak mau DNS/host aslinya).
 *  2. Proxy (config.proxyHost terisi): TCP dibuka ke proxy,
 *     lalu HTTP CONNECT ke tujuan (custom IP atau host asli).
 *     Respons harus 2xx (RFC 9110: 2xx = tunnel terbentuk;
 *     umumnya "200 Connection established"). 407 = proxy minta
 *     auth — proxyUsername/proxyPassword (0.1.19) dikirim
 *     sebagai Proxy-Authorization Basic, tidak di-log.
 *     proxyHost terisi tapi proxyPort di luar 1..65535 = gagal
 *     jujur (niat memakai proxy jelas; jalan langsung diam-diam
 *     akan membocorkan koneksi di luar proxy). Sebaliknya
 *     proxyPort terisi tanpa proxyHost = tidak ada tujuan proxy,
 *     diabaikan DENGAN log peringatan.
 *  3. Selain itu: TCP langsung ke host:port (perilaku lama).
 *
 * protect(): socket di-protect SEBELUM connect lewat callback
 * dari SshTunnelEngine (VpnService.protect) supaya trafik socket
 * SSH sendiri tidak masuk TUN yang baru naik (loop). Ini berlaku
 * sama untuk tujuan langsung/proxy/custom IP — yang berubah
 * hanya alamat tujuan, bukan pemilik socket-nya.
 *
 * AKAR BUG tes perangkat 0.1.23 ("protect() socket SSH gagal"
 * tiap CONNECT, lalu TLS handshake reset): Socket() yang belum
 * bind/connect BELUM punya file descriptor (fd = -1), dan
 * VpnService.protect(Socket) meneruskan fd itu ke sistem —
 * protect(-1) selalu gagal. Urutan service sebenarnya sudah
 * benar (izin prepare -> establish TUN -> engine start), yang
 * salah hanya socket-nya belum ber-fd. Perbaikan 0.1.28:
 * bind() ke port ephemeral dulu (fd tercipta), baru protect(),
 * baru connect(). protect tetap gagal sesudah itu (izin VPN
 * dicabut / service bukan pemilik VPN aktif) = CONNECT
 * DIGAGALKAN jujur di tahap ini — lanjut tanpa protect hanya
 * akan memasukkan socket SSH ke TUN sendiri (loop/reset),
 * bukan koneksi yang bisa berhasil.
 *
 * Timeout: connect TCP 15 detik (sama seperti factory lama),
 * handshake CONNECT proxy dibatasi soTimeout 15 detik, sesudah
 * socket jadi soTimeout 30 detik (sama seperti sebelumnya —
 * JSch yang mengatur sesudahnya).
 *
 * Log tidak pernah menulis kredensial: yang ditulis hanya
 * host/port proxy + tujuan, bukan username/password SSH.
 */
internal object SshSocketConnector {

    fun open(
        config: LuwakConfig,
        host: String,
        port: Int,
        protect: (Socket) -> Boolean,
        onLog: (LogLine) -> Unit
    ): Socket {
        val targetHost = resolveTargetHost(config, host, port, onLog)
        // Proxy Host boleh bentuk utuh skema://user:pass@host:port
        // (impor lama/manual) — di-parse di sini juga, field
        // eksplisit config menang atas isi string.
        var proxyHost = config.proxyHost.trim()
        var proxyScheme = RemoteProxy.normalizeScheme(config.proxyScheme)
        var proxyPort = config.proxyPort
        var proxyUsername = config.proxyUsername
        var proxyPassword = config.proxyPassword
        if (proxyHost.contains("://") || proxyHost.contains('@')) {
            val parsed = RemoteProxy.parse(proxyHost, config.useTls)
            if (parsed.scheme.isNotBlank()) proxyScheme = parsed.scheme
            proxyHost = parsed.host
            if (proxyPort == 0) proxyPort = parsed.port
            if (proxyUsername.isBlank()) proxyUsername = parsed.username
            if (proxyPassword.isEmpty()) proxyPassword = parsed.password
        }
        if (proxyHost.isBlank()) {
            if (proxyPort != 0) {
                onLog(
                    LogLine(
                        "Proxy Port $proxyPort terisi tapi Proxy Host " +
                            "kosong — proxy diabaikan, koneksi langsung",
                        LogKind.PINK
                    )
                )
            }
            return connectTcp(targetHost, port, protect, onLog)
        }
        if (proxyPort == 0) {
            proxyPort = RemoteProxy.defaultPort(proxyScheme, config.useTls)
            onLog(
                LogLine(
                    "Proxy Port kosong — memakai default " +
                        "${proxyScheme.ifBlank { "http" }} $proxyPort",
                    LogKind.NORMAL
                )
            )
        }
        if (proxyPort !in 1..65535) {
            throw IOException(
                "Proxy Host '$proxyHost' terisi tapi Proxy Port " +
                    "$proxyPort tidak valid (harus 1-65535) — " +
                    "perbaiki atau kosongkan Proxy Host"
            )
        }
        return when (proxyScheme) {
            "", "http" -> connectViaProxy(
                proxyHost, proxyPort, targetHost, port,
                proxyUsername, proxyPassword, protect, onLog
            )
            "https" -> connectViaHttpsProxy(
                config, proxyHost, proxyPort, targetHost, port,
                proxyUsername, proxyPassword, protect, onLog
            )
            "socks5" -> connectViaSocks5(
                proxyHost, proxyPort, targetHost, port,
                proxyUsername, proxyPassword, protect, onLog
            )
            "socks4", "socks4a" -> connectViaSocks4(
                proxyScheme == "socks4a",
                proxyHost, proxyPort, targetHost, port,
                proxyUsername, protect, onLog
            )
            else -> throw IOException(
                "Skema proxy '$proxyScheme' tidak didukung — " +
                    "yang jalan: http, https, socks4, socks4a, " +
                    "socks5. Perbaiki skema proxy di editor."
            )
        }
    }

    /**
     * TCP polos ke host:port (Custom IP tetap berlaku, proxy
     * TIDAK) — jalur dasar HCR, yang mengirim HTTP CONNECT-nya
     * sendiri ke akun (CombinedSshSocketFactory).
     */
    fun openDirectTcp(
        config: LuwakConfig,
        host: String,
        port: Int,
        protect: (Socket) -> Boolean,
        onLog: (LogLine) -> Unit
    ): Socket {
        val targetHost = resolveTargetHost(config, host, port, onLog)
        return connectTcp(targetHost, port, protect, onLog)
    }

    private fun resolveTargetHost(
        config: LuwakConfig,
        host: String,
        port: Int,
        onLog: (LogLine) -> Unit
    ): String {
        val customIp = config.customIp.trim()
            .removePrefix("[").removeSuffix("]")
        if (customIp.isBlank()) return host
        if (!isIpLiteral(customIp)) {
            throw IOException(
                "Custom IP '$customIp' bukan alamat IP valid — " +
                    "isi IPv4/IPv6 literal atau kosongkan"
            )
        }
        onLog(
            LogLine(
                "Custom IP aktif: TCP ke $customIp:$port " +
                    "(host asli $host tetap untuk SNI/payload)",
                LogKind.CYAN
            )
        )
        return customIp
    }

    private fun connectTcp(
        host: String,
        port: Int,
        protect: (Socket) -> Boolean,
        onLog: (LogLine) -> Unit
    ): Socket {
        val socket = Socket()
        try {
            // bind() dulu supaya socket punya fd nyata: tanpa
            // ini protect() menerima fd -1 dan selalu gagal
            // (akar bug 0.1.23, lihat KDoc file). Port 0 =
            // ephemeral pilihan sistem, alamat wildcard.
            socket.bind(InetSocketAddress(0))
            if (!protect(socket)) {
                throw IOException(
                    "protect() socket SSH gagal di tahap sebelum " +
                        "connect ke $host:$port — izin VPN mungkin " +
                        "dicabut atau VPN lain mengambil alih. " +
                        "CONNECT dihentikan supaya socket SSH tidak " +
                        "masuk TUN sendiri (loop). Coba CONNECT lagi " +
                        "dan izinkan VPN bila diminta."
                )
            }
            socket.connect(InetSocketAddress(host, port), 15_000)
            socket.soTimeout = 30_000
            return socket
        } catch (e: Exception) {
            try { socket.close() } catch (_: Exception) { }
            throw e
        }
    }

    private fun connectViaProxy(
        proxyHost: String,
        proxyPort: Int,
        targetHost: String,
        targetPort: Int,
        proxyUsername: String,
        proxyPassword: String,
        protect: (Socket) -> Boolean,
        onLog: (LogLine) -> Unit
    ): Socket {
        val authority = if (':' in targetHost && !targetHost.startsWith("[")) {
            "[$targetHost]:$targetPort"
        } else {
            "$targetHost:$targetPort"
        }
        onLog(
            LogLine(
                "Proxy HTTP CONNECT ke $proxyHost:$proxyPort untuk $authority",
                LogKind.CYAN
            )
        )
        val socket = connectTcp(proxyHost, proxyPort, protect, onLog)
        try {
            // Handshake CONNECT dibatasi 15 detik; soTimeout
            // dikembalikan 30 detik sesudah tunnel terbentuk.
            socket.soTimeout = 15_000
            val authHeader = if (
                proxyUsername.isNotBlank() || proxyPassword.isNotEmpty()
            ) {
                val token = Base64.encodeToString(
                    "$proxyUsername:$proxyPassword"
                        .toByteArray(Charsets.UTF_8),
                    Base64.NO_WRAP
                )
                "Proxy-Authorization: Basic $token\r\n"
            } else {
                ""
            }
            val request = "CONNECT $authority HTTP/1.1\r\n" +
                "Host: $authority\r\n" +
                authHeader +
                "Proxy-Connection: keep-alive\r\n" +
                "\r\n"
            socket.getOutputStream().write(request.toByteArray(Charsets.UTF_8))
            socket.getOutputStream().flush()
            // Baca byte-per-byte sampai baris kosong (maks 8 KB):
            // byte sesudah header adalah milik SSH dan TIDAK
            // boleh ikut ter-buffer di sini.
            val header = readHttpHeaderBlock(socket.getInputStream())
            val statusLine = header.lineSequence().firstOrNull()?.trim() ?: ""
            val statusCode = Regex("""^HTTP/\S+\s+(\d{3})""")
                .find(statusLine)?.groupValues?.get(1)?.toIntOrNull()
            when {
                statusCode != null && statusCode in 200..299 -> {
                    onLog(
                        LogLine(
                            "Proxy CONNECT OK: $statusLine",
                            LogKind.CYAN
                        )
                    )
                }
                statusCode == 407 -> throw IOException(
                    "Proxy $proxyHost:$proxyPort minta autentikasi " +
                        "(407) — " + if (authHeader.isBlank()) {
                            "isi Proxy Username/Password di editor"
                        } else {
                            "auth proxy ditolak, periksa username/password"
                        }
                )
                else -> throw IOException(
                    "Proxy CONNECT ditolak $proxyHost:$proxyPort: " +
                        statusLine.ifBlank { "tidak ada respons HTTP" }
                            .take(120)
                )
            }
            socket.soTimeout = 30_000
            return socket
        } catch (e: Exception) {
            try { socket.close() } catch (_: Exception) { }
            throw e
        }
    }

    /** HTTPS proxy: TLS ke proxy (SNI=host proxy), lalu CONNECT. */
    private fun connectViaHttpsProxy(
        config: LuwakConfig,
        proxyHost: String,
        proxyPort: Int,
        targetHost: String,
        targetPort: Int,
        proxyUsername: String,
        proxyPassword: String,
        protect: (Socket) -> Boolean,
        onLog: (LogLine) -> Unit
    ): Socket {
        onLog(
            LogLine(
                "Proxy HTTPS: TLS ke $proxyHost:$proxyPort lalu " +
                    "HTTP CONNECT ke $targetHost:$targetPort",
                LogKind.CYAN
            )
        )
        val plain = connectTcp(proxyHost, proxyPort, protect, onLog)
        val tlsConfig = config.copy(
            sni = proxyHost,
            sniVersion = ""
        )
        val tls = try {
            wrapTls(plain, tlsConfig, proxyHost, proxyPort, onLog)
        } catch (e: Exception) {
            try { plain.close() } catch (_: Exception) { }
            throw IOException(
                "TLS ke proxy HTTPS $proxyHost:$proxyPort gagal: " +
                    e.message,
                e
            )
        }
        return try {
            sendProxyConnect(
                tls, targetHost, targetPort,
                proxyUsername, proxyPassword, onLog
            )
        } catch (e: Exception) {
            try { tls.close() } catch (_: Exception) { }
            throw e
        }
    }

    /** HTTP CONNECT di atas socket proxy yang sudah terbuka. */
    private fun sendProxyConnect(
        socket: Socket,
        targetHost: String,
        targetPort: Int,
        proxyUsername: String,
        proxyPassword: String,
        onLog: (LogLine) -> Unit
    ): Socket {
        val authority = if (
            ':' in targetHost && !targetHost.startsWith("[")
        ) {
            "[$targetHost]:$targetPort"
        } else {
            "$targetHost:$targetPort"
        }
        socket.soTimeout = 15_000
        val authHeader = if (
            proxyUsername.isNotBlank() || proxyPassword.isNotEmpty()
        ) {
            val token = Base64.encodeToString(
                "$proxyUsername:$proxyPassword"
                    .toByteArray(Charsets.UTF_8),
                Base64.NO_WRAP
            )
            "Proxy-Authorization: Basic $token\r\n"
        } else {
            ""
        }
        val request = "CONNECT $authority HTTP/1.1\r\n" +
            "Host: $authority\r\n" +
            authHeader +
            "Proxy-Connection: keep-alive\r\n" +
            "\r\n"
        socket.getOutputStream().write(request.toByteArray(Charsets.UTF_8))
        socket.getOutputStream().flush()
        val header = readHttpHeaderBlock(socket.getInputStream())
        val statusLine = header.lineSequence().firstOrNull()?.trim() ?: ""
        val statusCode = Regex("""^HTTP/\S+\s+(\d{3})""")
            .find(statusLine)?.groupValues?.get(1)?.toIntOrNull()
        when {
            statusCode != null && statusCode in 200..299 -> onLog(
                LogLine("Proxy CONNECT OK: $statusLine", LogKind.CYAN)
            )
            statusCode == 407 -> throw IOException(
                "Proxy minta autentikasi (407) — " +
                    if (authHeader.isBlank()) {
                        "isi Proxy Username/Password di editor"
                    } else {
                        "auth proxy ditolak, periksa username/password"
                    }
            )
            else -> throw IOException(
                "Proxy CONNECT ditolak: " +
                    statusLine.ifBlank { "tidak ada respons HTTP" }
                        .take(120)
            )
        }
        socket.soTimeout = 30_000
        return socket
    }

    /** SOCKS5 (RFC 1928 + auth RFC 1929) ke target. */
    private fun connectViaSocks5(
        proxyHost: String,
        proxyPort: Int,
        targetHost: String,
        targetPort: Int,
        proxyUsername: String,
        proxyPassword: String,
        protect: (Socket) -> Boolean,
        onLog: (LogLine) -> Unit
    ): Socket {
        onLog(
            LogLine(
                "Proxy SOCKS5 ke $proxyHost:$proxyPort untuk " +
                    "$targetHost:$targetPort",
                LogKind.CYAN
            )
        )
        val socket = connectTcp(proxyHost, proxyPort, protect, onLog)
        try {
            socket.soTimeout = 15_000
            val out = socket.getOutputStream()
            val input = DataInputStream(socket.getInputStream())
            val hasAuth = proxyUsername.isNotBlank() ||
                proxyPassword.isNotEmpty()
            if (hasAuth) {
                out.write(byteArrayOf(5, 2, 0, 2))
            } else {
                out.write(byteArrayOf(5, 1, 0))
            }
            out.flush()
            val version = input.readUnsignedByte()
            val method = input.readUnsignedByte()
            if (version != 5) {
                throw IOException(
                    "Proxy $proxyHost:$proxyPort bukan SOCKS5 " +
                        "(versi balasan $version)"
                )
            }
            when (method) {
                0 -> Unit
                2 -> {
                    val user = proxyUsername.toByteArray(Charsets.UTF_8)
                    val pass = proxyPassword.toByteArray(Charsets.UTF_8)
                    if (user.size > 255 || pass.size > 255) {
                        throw IOException(
                            "Username/password proxy SOCKS5 " +
                                "maksimal 255 byte"
                        )
                    }
                    out.write(1)
                    out.write(user.size)
                    out.write(user)
                    out.write(pass.size)
                    out.write(pass)
                    out.flush()
                    val authVersion = input.readUnsignedByte()
                    val authStatus = input.readUnsignedByte()
                    if (authVersion != 1 || authStatus != 0) {
                        throw IOException(
                            "Auth proxy SOCKS5 ditolak " +
                                "(status $authStatus) — periksa " +
                                "username/password proxy"
                        )
                    }
                }
                0xFF -> throw IOException(
                    "Proxy SOCKS5 menolak metode auth yang " +
                        "ditawarkan" + if (hasAuth) {
                            ""
                        } else {
                            " — isi Proxy Username/Password"
                        }
                )
                else -> throw IOException(
                    "Proxy SOCKS5 memilih metode auth tak " +
                        "dikenal $method"
                )
            }
            // CONNECT: alamat domain (proxy yang resolve),
            // IPv4/IPv6 literal dikirim sebagai IP.
            val request = mutableListOf<Byte>(5, 1, 0)
            val cleanHost = targetHost.removePrefix("[")
                .removeSuffix("]")
            when {
                isIpv4(cleanHost) -> {
                    request.add(1)
                    cleanHost.split('.').forEach {
                        request.add(it.toInt().toByte())
                    }
                }
                ':' in cleanHost -> {
                    val bytes = InetAddress.getByName(cleanHost).address
                    if (bytes.size != 16) {
                        throw IOException(
                            "Alamat IPv6 target tidak valid: $targetHost"
                        )
                    }
                    request.add(4)
                    bytes.forEach { request.add(it) }
                }
                else -> {
                    val domain = cleanHost.toByteArray(Charsets.UTF_8)
                    if (domain.isEmpty() || domain.size > 255) {
                        throw IOException(
                            "Hostname target tidak valid untuk " +
                                "SOCKS5: $targetHost"
                        )
                    }
                    request.add(3)
                    request.add(domain.size.toByte())
                    domain.forEach { request.add(it) }
                }
            }
            request.add((targetPort shr 8).toByte())
            request.add(targetPort.toByte())
            out.write(request.toByteArray())
            out.flush()
            val replyVersion = input.readUnsignedByte()
            val reply = input.readUnsignedByte()
            input.readUnsignedByte() // reserved
            val addressType = input.readUnsignedByte()
            if (replyVersion != 5) {
                throw IOException(
                    "Balasan SOCKS5 tidak valid (versi $replyVersion)"
                )
            }
            // Baca bound address + port apa pun hasilnya,
            // supaya stream bersih sebelum cek reply.
            when (addressType) {
                1 -> input.readFully(ByteArray(4))
                3 -> {
                    val len = input.readUnsignedByte()
                    input.readFully(ByteArray(len))
                }
                4 -> input.readFully(ByteArray(16))
                else -> throw IOException(
                    "Balasan SOCKS5 tipe alamat tak dikenal " +
                        addressType
                )
            }
            input.readUnsignedShort()
            if (reply != 0) {
                throw IOException(
                    "Proxy SOCKS5 menolak CONNECT ke " +
                        "$targetHost:$targetPort (reply $reply: " +
                        socks5ReplyText(reply) + ")"
                )
            }
            onLog(LogLine("Proxy SOCKS5 CONNECT OK", LogKind.CYAN))
            socket.soTimeout = 30_000
            return socket
        } catch (e: Exception) {
            try { socket.close() } catch (_: Exception) { }
            throw e
        }
    }

    private fun socks5ReplyText(reply: Int): String = when (reply) {
        1 -> "kegagalan umum server"
        2 -> "koneksi tidak diizinkan ruleset"
        3 -> "jaringan tidak terjangkau"
        4 -> "host tidak terjangkau"
        5 -> "koneksi ditolak"
        6 -> "TTL kedaluwarsa"
        7 -> "perintah tidak didukung"
        8 -> "tipe alamat tidak didukung"
        else -> "kode tak dikenal"
    }

    /** SOCKS4 (IPv4) / SOCKS4a (domain diteruskan ke proxy). */
    private fun connectViaSocks4(
        useDomain: Boolean,
        proxyHost: String,
        proxyPort: Int,
        targetHost: String,
        targetPort: Int,
        proxyUsername: String,
        protect: (Socket) -> Boolean,
        onLog: (LogLine) -> Unit
    ): Socket {
        val label = if (useDomain) "SOCKS4a" else "SOCKS4"
        onLog(
            LogLine(
                "Proxy $label ke $proxyHost:$proxyPort untuk " +
                    "$targetHost:$targetPort",
                LogKind.CYAN
            )
        )
        val cleanHost = targetHost.removePrefix("[")
            .removeSuffix("]")
        if (':' in cleanHost) {
            throw IOException(
                "$label hanya mendukung target IPv4/domain, " +
                    "bukan IPv6 ($targetHost) — pakai socks5"
            )
        }
        val socket = connectTcp(proxyHost, proxyPort, protect, onLog)
        try {
            socket.soTimeout = 15_000
            val out = socket.getOutputStream()
            val input = DataInputStream(socket.getInputStream())
            val request = mutableListOf<Byte>(
                4, 1,
                (targetPort shr 8).toByte(), targetPort.toByte()
            )
            if (useDomain && !isIpv4(cleanHost)) {
                // 0.0.0.x (x != 0) + domain di ekor = SOCKS4a.
                request.addAll(listOf<Byte>(0, 0, 0, 1))
            } else {
                val ipv4 = if (isIpv4(cleanHost)) {
                    cleanHost
                } else {
                    InetAddress.getAllByName(cleanHost)
                        .firstOrNull { it.address.size == 4 }
                        ?.hostAddress
                        ?: throw IOException(
                            "$label: target $cleanHost tidak punya " +
                                "alamat IPv4 — pakai socks4a/socks5"
                        )
                }
                ipv4.split('.').forEach {
                    request.add(it.toInt().toByte())
                }
            }
            out.write(request.toByteArray())
            out.write(proxyUsername.toByteArray(Charsets.UTF_8))
            out.write(0)
            if (useDomain && !isIpv4(cleanHost)) {
                out.write(cleanHost.toByteArray(Charsets.UTF_8))
                out.write(0)
            }
            out.flush()
            val reply = ByteArray(8)
            input.readFully(reply)
            val status = reply[1].toInt() and 0xFF
            if (status != 0x5A) {
                throw IOException(
                    "Proxy $label menolak CONNECT ke " +
                        "$targetHost:$targetPort (status " +
                        "0x${status.toString(16)})"
                )
            }
            onLog(LogLine("Proxy $label CONNECT OK", LogKind.CYAN))
            socket.soTimeout = 30_000
            return socket
        } catch (e: Exception) {
            try { socket.close() } catch (_: Exception) { }
            throw e
        }
    }

    private fun isIpv4(value: String): Boolean {
        val octets = value.split('.')
        return octets.size == 4 && octets.all { octet ->
            octet.isNotEmpty() && octet.length <= 3 &&
                octet.all { it.isDigit() } &&
                (octet.toIntOrNull() ?: -1) in 0..255
        }
    }

    /**
     * IP literal valid? IPv4: 4 oktet 0-255. IPv6: hanya karakter
     * hex/':'/'.' lalu InetAddress.getByName — string ber-':'
     * tidak pernah di-resolve lewat DNS, jadi aman dan cepat.
     * Zone id (%eth0) sengaja ditolak ('%' tidak diizinkan).
     */
    private fun isIpLiteral(value: String): Boolean {
        if (':' in value) {
            if (!value.all {
                    it.isDigit() || it in 'a'..'f' || it in 'A'..'F' ||
                        it == ':' || it == '.'
                }
            ) {
                return false
            }
            return try {
                InetAddress.getByName(value) != null
            } catch (_: Exception) {
                false
            }
        }
        val octets = value.split('.')
        return octets.size == 4 && octets.all { octet ->
            octet.isNotEmpty() && octet.length <= 3 &&
                octet.all { it.isDigit() } &&
                (octet.toIntOrNull() ?: -1) in 0..255
        }
    }
}
