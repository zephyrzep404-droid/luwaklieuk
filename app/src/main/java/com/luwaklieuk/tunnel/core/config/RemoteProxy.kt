package com.luwaklieuk.tunnel.core.config

/**
 * Remote proxy SSH (0.1.23): format yang diterima editor +
 * importer, pola panduan HTTP Custom:
 * - "host:port" / "user:pass@host:port" / "[ipv6]:port"
 * - skema "http://", "https://", "socks://", "socks4://",
 *   "socks4a://", "socks5://" (socks = socks5)
 * - port kosong: http 80, https 443, socks* 1080; tanpa
 *   skema: 80, atau 443 bila jalur SSL/SNI (useTls)
 * Engine SSH menjalankan semuanya nyata (SshSocketConnector):
 * http = HTTP CONNECT, https = TLS ke proxy lalu CONNECT,
 * socks5/socks4/socks4a = handshake SOCKS. Skema lain
 * ditandai apa adanya dan CONNECT gagal presisi menyebutnya.
 */
data class RemoteProxy(
    val scheme: String,
    val host: String,
    val port: Int,
    val username: String = "",
    val password: String = ""
) {
    val isSupported: Boolean
        get() = scheme in SUPPORTED_SCHEMES

    companion object {
        val SUPPORTED_SCHEMES = setOf(
            "", "http", "https", "socks4", "socks4a", "socks5"
        )

        /** Port default per skema; tanpa skema ikut jalur TLS. */
        fun defaultPort(scheme: String, sslPath: Boolean): Int =
            when (scheme.lowercase()) {
                "https" -> 443
                "socks", "socks4", "socks4a", "socks5" -> 1080
                "http" -> 80
                else -> if (sslPath) 443 else 80
            }

        fun normalizeScheme(raw: String): String =
            when (val scheme = raw.trim().lowercase()) {
                "socks" -> "socks5"
                else -> scheme
            }

        /**
         * Parse string proxy utuh. [sslPath] hanya untuk port
         * default tanpa skema. Host kosong = hasil host
         * kosong (pemanggil yang menolak/mencatat).
         */
        fun parse(text: String, sslPath: Boolean = false): RemoteProxy {
            var rest = text.trim()
            var scheme = ""
            val schemeEnd = rest.indexOf("://")
            if (schemeEnd > 0) {
                scheme = normalizeScheme(rest.substring(0, schemeEnd))
                rest = rest.substring(schemeEnd + 3)
            }
            rest = rest.substringBefore('/')
            var username = ""
            var password = ""
            val at = rest.lastIndexOf('@')
            if (at > 0) {
                val userinfo = rest.substring(0, at)
                rest = rest.substring(at + 1)
                val colon = userinfo.indexOf(':')
                if (colon >= 0) {
                    username = percentDecode(userinfo.substring(0, colon))
                    password = percentDecode(userinfo.substring(colon + 1))
                } else {
                    username = percentDecode(userinfo)
                }
            }
            val (host, port) = splitHostPort(rest)
            return RemoteProxy(
                scheme = scheme,
                host = host,
                port = if (port in 1..65535) {
                    port
                } else {
                    defaultPort(scheme, sslPath)
                },
                username = username,
                password = password
            )
        }

        /** Pisah "host:port" / "[ipv6]:port"; port 0 bila absen. */
        fun splitHostPort(text: String): Pair<String, Int> {
            val trimmed = text.trim().substringBefore('/')
            if (trimmed.startsWith("[")) {
                val close = trimmed.indexOf(']')
                if (close > 0) {
                    val host = trimmed.substring(1, close)
                    val rest = trimmed.substring(close + 1)
                    val port = if (rest.startsWith(":")) {
                        rest.substring(1).toIntOrNull() ?: 0
                    } else {
                        0
                    }
                    return host to port
                }
            }
            val colon = trimmed.lastIndexOf(':')
            if (colon <= 0) return trimmed to 0
            val port = trimmed.substring(colon + 1).toIntOrNull()
                ?: return trimmed to 0
            // IPv6 tanpa kurung: segmen terakhir bukan port.
            if (trimmed.count { it == ':' } > 1) return trimmed to 0
            return trimmed.substring(0, colon) to port
        }

        /** Percent-decode UTF-8; '+' tetap '+' (bukan spasi). */
        fun percentDecode(text: String): String {
            if ('%' !in text) return text
            val bytes = mutableListOf<Byte>()
            var i = 0
            while (i < text.length) {
                val c = text[i]
                if (c == '%' && i + 2 < text.length) {
                    val hex = text.substring(i + 1, i + 3)
                        .toIntOrNull(16)
                    if (hex != null) {
                        bytes.add(hex.toByte())
                        i += 3
                        continue
                    }
                }
                c.toString().toByteArray(Charsets.UTF_8)
                    .forEach { bytes.add(it) }
                i++
            }
            return bytes.toByteArray().decodeToString()
        }
    }
}
