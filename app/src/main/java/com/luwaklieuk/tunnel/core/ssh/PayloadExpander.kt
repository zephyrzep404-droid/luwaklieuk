package com.luwaklieuk.tunnel.core.ssh

import android.util.Base64
import com.luwaklieuk.tunnel.core.LogKind
import com.luwaklieuk.tunnel.core.LogLine
import com.luwaklieuk.tunnel.core.config.LuwakConfig
import com.luwaklieuk.tunnel.core.config.RemoteProxy
import java.net.Socket
import java.security.SecureRandom
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger

/**
 * Payload template ala panduan app lain, gaya Luwaklieuk.
 * Token case-insensitive; nilai dari config NYATA, yang
 * tidak tersedia jadi kosong + catatan log (tidak dikarang).
 *
 * Server: [host] [server] [port] [host_port] [ip] [ip_port]
 *   ([ip] = Custom IP / host bila IP literal, else kosong).
 * Per-protokol: [ssh] [vpn] [openvpn] [v2ray] [psiphon]
 *   [udp_custom]/[udpcustom] [slowdns]/[slow] + varian
 *   _host/_port. Nilai host:port config untuk protokol itu;
 *   SlowDNS host = nameserver DNSTT, port = port resolver.
 * Proxy: [proxy] [proxy_host] [proxy_port].
 * SNI: [sni] [sni_host] (kosong = host) [sni_port] (port
 *   tujuan server).
 * Request: [method]=GET, [protocol]=HTTP/1.1, [ua],
 *   [auth]="Basic ..." dari auth proxy (kosong bila tidak
 *   ada), [ws_key]/[ws-key], [crlf] [lfcr] [cr] [lf],
 *   ulangi [crlf*2] (token*N), escape \r \n.
 * Belum terverifikasi semantiknya -> kosong + catatan:
 *   [raw] [real_raw] [realData] [netData].
 * Pecah kiriman: [split] [splitNoDelay] [instant_split]
 *   tanpa jeda; [delay] [delay_split] [split_delay] jeda
 *   1 detik sebelum potongan berikutnya. Benar-benar
 *   memecah write socket (writeParts).
 * Rotasi: [rotate=a;b;c] berurutan per percobaan (state
 *   per daftar varian, indeks di-log), [random=a;b;c] acak.
 *   [rotate]/[random] tanpa daftar = kosong + catatan.
 * Token tak dikenal dibiarkan apa adanya + catatan.
 */
object PayloadExpander {

    const val USER_AGENT =
        "Mozilla/5.0 (Linux; Android 13; Mobile) " +
            "AppleWebKit/537.36 (KHTML, like Gecko) " +
            "Chrome/120.0.0.0 Mobile Safari/537.36"

    /** Satu potongan kiriman; delay sebelum potongan ini. */
    data class Part(val text: String, val delayBeforeMs: Long = 0)

    data class Expanded(
        val parts: List<Part>,
        val notes: List<String>
    ) {
        val text: String get() = parts.joinToString("") { it.text }
        val isBlank: Boolean get() = text.isBlank()
    }

    private val rotateCounters =
        ConcurrentHashMap<String, AtomicInteger>()
    private val secureRandom = SecureRandom()
    private val tokenRegex = Regex("""\[([^\]]+)\]""")

    fun expand(template: String, config: LuwakConfig): String =
        expandParts(template, config, wsKey = "").text

    fun expandParts(
        template: String,
        config: LuwakConfig,
        wsKey: String,
        depth: Int = 0
    ): Expanded {
        val notes = mutableListOf<String>()
        val parts = mutableListOf<Part>()
        var current = StringBuilder()
        var nextDelayMs = 0L

        fun flush() {
            if (current.isNotEmpty()) {
                parts.add(Part(current.toString(), nextDelayMs))
                current = StringBuilder()
                nextDelayMs = 0
            }
        }

        var lastEnd = 0
        for (match in tokenRegex.findAll(template)) {
            current.append(
                unescape(
                    template.substring(lastEnd, match.range.first)
                )
            )
            lastEnd = match.range.last + 1
            val rawToken = match.groupValues[1].trim()
            val lower = rawToken.lowercase()
            when {
                lower in SPLIT_TOKENS -> flush()
                lower in DELAY_TOKENS -> {
                    flush()
                    nextDelayMs = 1_000
                }
                lower.startsWith("rotate=") ||
                    lower.startsWith("random=") -> {
                    val random = lower.startsWith("random=")
                    val options = rawToken.substringAfter('=')
                        .split(';').map { it.trim() }
                        .filter { it.isNotEmpty() }
                    if (options.isEmpty()) {
                        notes.add(
                            "Token [$rawToken] tanpa varian — kosong"
                        )
                    } else {
                        val index = if (random) {
                            secureRandom.nextInt(options.size)
                        } else {
                            val key = options.joinToString(";")
                            val counter = rotateCounters
                                .getOrPut(key) { AtomicInteger(0) }
                            Math.floorMod(
                                counter.getAndIncrement(),
                                options.size
                            )
                        }
                        notes.add(
                            (if (random) "random" else "rotate") +
                                " memilih varian ${index + 1} dari " +
                                options.size
                        )
                        val nested = if (depth >= 3) {
                            notes.add(
                                "rotate/random bersarang terlalu " +
                                    "dalam — varian dipakai apa adanya"
                            )
                            Expanded(
                                listOf(Part(options[index])),
                                emptyList()
                            )
                        } else {
                            expandParts(
                                options[index], config, wsKey,
                                depth + 1
                            )
                        }
                        notes.addAll(nested.notes)
                        current.append(nested.text)
                    }
                }
                lower == "rotate" || lower == "random" -> {
                    notes.add(
                        "Token [$rawToken] butuh daftar varian " +
                            "[$lower=a;b;c] — kosong"
                    )
                }
                else -> {
                    val star = rawToken.lastIndexOf('*')
                    val repeat = if (star > 0) {
                        rawToken.substring(star + 1).toIntOrNull()
                    } else {
                        null
                    }
                    val name = if (repeat != null) {
                        rawToken.substring(0, star).lowercase()
                    } else {
                        lower
                    }
                    val value = tokenValue(name, config, wsKey, notes)
                    if (value == null) {
                        notes.add(
                            "Token [$rawToken] tidak dikenal — " +
                                "dibiarkan apa adanya"
                        )
                        current.append(match.value)
                    } else {
                        val count = (repeat ?: 1).coerceIn(0, 100)
                        repeat(count) { current.append(value) }
                    }
                }
            }
        }
        current.append(unescape(template.substring(lastEnd)))
        flush()
        if (parts.isEmpty()) parts.add(Part(""))
        return Expanded(parts, notes.distinct())
    }

    /**
     * Tulis potongan ke socket: flush tiap potongan, jeda
     * nyata untuk potongan ber-delay. Catatan token di-log.
     */
    fun writeParts(
        socket: Socket,
        expanded: Expanded,
        onLog: (LogLine) -> Unit,
        isCancelled: () -> Boolean = { false }
    ) {
        // Batal user menang (bug HP v0.2.95): jeda potongan
        // dulu tidur utuh 1 dtk tanpa cek batal, jadi
        // potongan berikutnya tetap terkirim sesudah sesi
        // berakhir. Sekarang dicek sebelum tiap potongan
        // dan selama jeda (irisan 25ms); batal = lempar
        // sebelum byte/log kirim berikutnya.
        fun throwIfCancelled() {
            if (isCancelled()) {
                throw java.io.IOException(
                    "Dibatalkan user saat mengirim payload"
                )
            }
        }
        throwIfCancelled()
        expanded.notes.forEach { note ->
            onLog(LogLine("Payload: $note", LogKind.PINK))
        }
        val out = socket.getOutputStream()
        expanded.parts.forEachIndexed { index, part ->
            throwIfCancelled()
            if (part.delayBeforeMs > 0 && index > 0) {
                onLog(
                    LogLine(
                        "Payload: jeda ${part.delayBeforeMs}ms " +
                            "sebelum potongan ${index + 1}",
                        LogKind.NORMAL
                    )
                )
                var sleptMs = 0L
                while (sleptMs < part.delayBeforeMs) {
                    throwIfCancelled()
                    val slice = minOf(
                        25L, part.delayBeforeMs - sleptMs
                    )
                    Thread.sleep(slice)
                    sleptMs += slice
                }
                throwIfCancelled()
            }
            if (part.text.isNotEmpty()) {
                out.write(part.text.toByteArray(Charsets.UTF_8))
                out.flush()
            }
        }
        throwIfCancelled()
        if (expanded.parts.size > 1) {
            onLog(
                LogLine(
                    "Sending payload • terkirim dalam " +
                        "${expanded.parts.size} potongan",
                    LogKind.NORMAL
                )
            )
        }
    }

    private fun unescape(text: String): String = text
        .replace("\\r", "\r")
        .replace("\\n", "\n")

    /** Nilai token; null = token tak dikenal. */
    private fun tokenValue(
        name: String,
        config: LuwakConfig,
        wsKey: String,
        notes: MutableList<String>
    ): String? {
        val host = config.serverHost
        val port = config.serverPort.toString()
        val sni = config.sni.ifBlank { host }
        val ip = when {
            config.customIp.isNotBlank() -> config.customIp.trim()
                .removePrefix("[").removeSuffix("]")
            isIpLiteral(host) -> host
            else -> ""
        }
        fun unavailable(token: String, why: String): String {
            notes.add("Token [$token] $why — kosong")
            return ""
        }
        val protocolHosts = mapOf(
            "ssh" to host,
            "vpn" to host,
            "openvpn" to host,
            "v2ray" to host,
            "psiphon" to host,
            "udp_custom" to host,
            "udpcustom" to host,
            "slowdns" to config.dnsttServerName,
            "slow" to config.dnsttServerName
        )
        for ((key, protoHost) in protocolHosts) {
            val protoPort = if (key == "slowdns" || key == "slow") {
                slowDnsResolverPort(config).toString()
            } else {
                port
            }
            when (name) {
                key -> return if (protoHost.isBlank()) {
                    unavailable(name, "host protokol kosong di konfig")
                } else {
                    "$protoHost:$protoPort"
                }
                "${key}_host" -> return protoHost.ifBlank {
                    unavailable(name, "host protokol kosong di konfig")
                }
                "${key}_port" -> return protoPort
            }
        }
        return when (name) {
            "host", "server" -> host
            "port" -> port
            "host_port" -> "$host:$port"
            "ip" -> ip.ifBlank {
                unavailable(
                    name, "belum ada IP hasil resolve/Custom IP"
                )
            }
            "ip_port" -> if (ip.isBlank()) {
                unavailable(
                    name, "belum ada IP hasil resolve/Custom IP"
                )
            } else {
                "$ip:$port"
            }
            "proxy_host" -> config.proxyHost.ifBlank {
                unavailable(name, "proxy kosong di konfig")
            }
            "proxy_port" -> if (config.proxyHost.isBlank()) {
                unavailable(name, "proxy kosong di konfig")
            } else {
                config.effectiveProxyPort.toString()
            }
            "proxy" -> if (config.proxyHost.isBlank()) {
                unavailable(name, "proxy kosong di konfig")
            } else {
                "${config.proxyHost}:${config.effectiveProxyPort}"
            }
            "sni", "sni_host" -> sni
            "sni_port" -> port
            "method" -> "GET"
            "protocol" -> "HTTP/1.1"
            "ua" -> USER_AGENT
            "auth" -> if (
                config.proxyUsername.isNotBlank() ||
                config.proxyPassword.isNotEmpty()
            ) {
                "Basic " + Base64.encodeToString(
                    "${config.proxyUsername}:${config.proxyPassword}"
                        .toByteArray(Charsets.UTF_8),
                    Base64.NO_WRAP
                )
            } else {
                unavailable(name, "tidak ada auth proxy di konfig")
            }
            "ws_key", "ws-key", "wskey" -> wsKey.ifBlank {
                unavailable(name, "kunci WebSocket tidak tersedia")
            }
            "crlf" -> "\r\n"
            "lfcr" -> "\n\r"
            "cr" -> "\r"
            "lf" -> "\n"
            "raw", "real_raw", "realdata", "netdata" ->
                unavailable(
                    name,
                    "semantiknya belum terverifikasi di Luwaklieuk"
                )
            else -> null
        }
    }

    private fun slowDnsResolverPort(config: LuwakConfig): Int {
        val resolver = config.effectiveSlowDnsResolver
        val (_, parsedPort) = RemoteProxy.splitHostPort(
            resolver.substringAfter("://", resolver)
        )
        return if (parsedPort in 1..65535) {
            parsedPort
        } else {
            when (config.effectiveSlowDnsType.name) {
                "DOH" -> 443
                "DOT" -> 853
                else -> 53
            }
        }
    }

    private fun isIpLiteral(value: String): Boolean {
        val text = value.trim().removePrefix("[").removeSuffix("]")
        if (':' in text) {
            return text.all {
                it.isDigit() || it in 'a'..'f' || it in 'A'..'F' ||
                    it == ':' || it == '.'
            }
        }
        val octets = text.split('.')
        return octets.size == 4 && octets.all { octet ->
            octet.isNotEmpty() && octet.length <= 3 &&
                octet.all { it.isDigit() } &&
                (octet.toIntOrNull() ?: -1) in 0..255
        }
    }

    private val SPLIT_TOKENS = setOf(
        "split", "splitnodelay", "instant_split", "instant-split"
    )
    private val DELAY_TOKENS = setOf(
        "delay", "delay_split", "split_delay",
        "delay-split", "split-delay"
    )

    fun defaultRequest(config: LuwakConfig, wsKey: String): String {
        val host = config.sni.ifBlank { config.serverHost }
        return "GET / HTTP/1.1\r\n" +
            "Host: $host\r\n" +
            "Upgrade: websocket\r\n" +
            "Connection: Upgrade\r\n" +
            "User-Agent: $USER_AGENT\r\n" +
            "Sec-WebSocket-Key: $wsKey\r\n" +
            "Sec-WebSocket-Version: 13\r\n" +
            "\r\n"
    }
}
