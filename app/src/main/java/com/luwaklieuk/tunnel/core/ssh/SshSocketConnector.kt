package com.luwaklieuk.tunnel.core.ssh

import com.luwaklieuk.tunnel.core.LogKind
import com.luwaklieuk.tunnel.core.LogLine
import com.luwaklieuk.tunnel.core.config.LuwakConfig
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
 * hanya alamat tujuan, bukan pemilik socket-nya. protect gagal
 * = log peringatan jujur lalu tetap mencoba (perilaku lama tanpa
 * protect sama saja; kegagalan loop akan tampak sebagai timeout
 * connect, bukan sukses palsu).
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
        val customIp = config.customIp.trim()
            .removePrefix("[").removeSuffix("]")
        val targetHost = if (customIp.isBlank()) {
            host
        } else {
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
            customIp
        }

        val proxyHost = config.proxyHost.trim()
        if (proxyHost.isBlank()) {
            if (config.proxyPort != 0) {
                onLog(
                    LogLine(
                        "Proxy Port ${config.proxyPort} terisi tapi Proxy Host " +
                            "kosong — proxy diabaikan, koneksi langsung",
                        LogKind.PINK
                    )
                )
            }
            return connectTcp(targetHost, port, protect, onLog)
        }
        if (config.proxyPort !in 1..65535) {
            throw IOException(
                "Proxy Host '$proxyHost' terisi tapi Proxy Port " +
                    "${config.proxyPort} tidak valid (harus 1-65535) — " +
                    "perbaiki atau kosongkan Proxy Host"
            )
        }
        return connectViaProxy(
            proxyHost, config.proxyPort, targetHost, port,
            config.proxyUsername, config.proxyPassword, protect, onLog
        )
    }

    private fun connectTcp(
        host: String,
        port: Int,
        protect: (Socket) -> Boolean,
        onLog: (LogLine) -> Unit
    ): Socket {
        val socket = Socket()
        try {
            if (!protect(socket)) {
                onLog(
                    LogLine(
                        "protect() socket SSH gagal — trafik bisa masuk " +
                            "TUN sendiri (loop) dan connect timeout",
                        LogKind.PINK
                    )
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
