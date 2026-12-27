package com.luwaklieuk.tunnel.core.ssh

import android.util.Base64
import com.jcraft.jsch.SocketFactory
import com.luwaklieuk.tunnel.core.LogKind
import com.luwaklieuk.tunnel.core.LogLine
import com.luwaklieuk.tunnel.core.SshMode
import com.luwaklieuk.tunnel.core.TunnelMode
import com.luwaklieuk.tunnel.core.config.InsecureGate
import com.luwaklieuk.tunnel.core.config.LuwakConfig
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.net.Socket
import java.security.SecureRandom
import java.security.cert.X509Certificate
import javax.net.ssl.SNIHostName
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLHandshakeException
import javax.net.ssl.SSLSocket
import javax.net.ssl.TrustManager
import javax.net.ssl.X509TrustManager

/**
 * Lapisan socket SSH gabungan (0.1.23) — urutan NYATA:
 *
 *  1. Jalur dasar: SlowDNS (stream DNSTT dari listener lokal,
 *     bila useSlowDns/mode SlowDNS) ATAU TCP ke server
 *     (SshSocketConnector: Custom IP + proxy HTTP CONNECT
 *     Standard) ATAU TCP polos untuk HCR.
 *  2. HCR: HTTP CONNECT ke host:port akun di atas jalur dasar.
 *  3. TLS (useTls): SSLSocket SNI = sni config / host,
 *     allowInsecure melewati verifikasi sertifikat (log
 *     peringatan), sniVersion memaksa TLSv1.2/TLSv1.3.
 *  4. Payload (usePayload): inject payload HTTP, respons
 *     harus 101/200. Mode Websocket: handshake + framing WS
 *     (payload adalah handshake-nya).
 *  5. Enhanced (useEnhanced, 0.1.32): banner SSH server
 *     dibaca & dilepas sebelum handshake JSch, lalu
 *     disajikan kembali di depan stream JSch
 *     (EnhancedBanner.kt) — untuk server yang macet di
 *     banner setelah payload. Framing WS aktif = banner
 *     di dalam frame, tidak dilepas terpisah (di-log).
 *  6. SSH (JSch) di atas hasil akhir.
 */
internal class CombinedSshSocketFactory(
    private val config: LuwakConfig,
    private val onLog: (LogLine) -> Unit,
    private val openSocket: (host: String, port: Int) -> Socket,
    private val openDirectTcp: (host: String, port: Int) -> Socket,
    /** Dial stream SlowDNS (listener dnstt lokal); null = TCP. */
    private val openSlowDnsStream: (() -> Socket)? = null,
    /**
     * Batas baca lapisan HCR/TLS/payload. Jalur SlowDNS
     * mengisinya dengan batas percobaan SlowDNS (40/120
     * detik) supaya HCR tidak mati diam di 15 detik;
     * null = perilaku TCP lama per lapisan (HCR 15
     * detik, TLS 30 detik, payload mewarisi socket).
     */
    private val layerTimeoutMs: Int? = null,
    /** Timeout socket sesudah lapisan selesai; null = 30 detik. */
    private val establishedTimeoutMs: Int? = null,
    /** Batal user: hentikan kirim payload/handshake. */
    private val isCancelled: () -> Boolean = { false }
) : SocketFactory {

    private var wsFactory: WebSocketSocketFactory? = null

    // Banner hasil drain Enhanced untuk socket ini; di-
    // prepend ke stream yang dibaca JSch (getInputStream).
    private var enhancedSocket: Socket? = null
    private var enhancedPrefix: ByteArray? = null

    override fun createSocket(host: String, port: Int): Socket {
        onLog(
            LogLine(
                "Metode gabungan: SSH ${config.sshMode.label} • " +
                    config.methodText +
                    if (openSlowDnsStream != null) {
                        " • jalur dasar SlowDNS (DNSTT)"
                    } else {
                        ""
                    },
                LogKind.CYAN
            )
        )
        var socket: Socket = when {
            openSlowDnsStream != null -> openSlowDnsStream.invoke()
            config.sshMode == SshMode.HCR -> {
                onLog(
                    LogLine(
                        "HCR: TCP ke $host:$port lalu HTTP CONNECT " +
                            "ke akun itu sendiri",
                        LogKind.CYAN
                    )
                )
                openDirectTcp(host, port)
            }
            else -> openSocket(host, port)
        }
        try {
            if (config.sshMode == SshMode.HCR) {
                socket = sendHttpConnect(
                    socket, config, host, port, onLog,
                    layerTimeoutMs ?: 15_000,
                    establishedTimeoutMs ?: 30_000
                )
            }
            if (config.useTls) {
                socket = wrapTls(
                    socket, config, host, port, onLog,
                    layerTimeoutMs ?: 30_000,
                    establishedTimeoutMs ?: 30_000
                )
            }
            // Payload/WebSocket membaca respons di atas socket
            // ini: batasnya mengikuti lapisan gabungan.
            layerTimeoutMs?.let { socket.soTimeout = it }
            socket = when {
                config.mode == TunnelMode.SSH_WEBSOCKET -> {
                    val layered = socket
                    val factory = WebSocketSocketFactory(
                        config, onLog, isCancelled
                    ) { _, _ -> layered }
                    wsFactory = factory
                    factory.createSocket(host, port)
                }
                config.usePayload -> {
                    val (layered, prefix) =
                        injectPayload(socket, config, onLog, isCancelled)
                    if (prefix.isNotEmpty()) {
                        // Awal banner SSH yang sudah terbaca
                        // saat memeriksa blok HTTP kedua
                        // disajikan kembali ke JSch.
                        enhancedPrefix = prefix
                        enhancedSocket = layered
                    }
                    layered
                }
                else -> socket
            }
            socket.soTimeout = establishedTimeoutMs ?: 30_000
            if (config.useEnhanced || config.payloadEnhanced) {
                if (config.mode == TunnelMode.SSH_WEBSOCKET &&
                    (wsFactory?.lastTransportFramed
                        ?: config.wsUseFraming)
                ) {
                    onLog(
                        LogLine(
                            "Enhanced ON tapi framing WebSocket " +
                                "aktif — banner SSH ada di dalam " +
                                "frame WS, tidak dilepas terpisah; " +
                                "JSch membacanya dari stream WS",
                            LogKind.PINK
                        )
                    )
                } else if (config.mode ==
                    TunnelMode.SSH_WEBSOCKET
                ) {
                    // Transport mentah sesudah upgrade:
                    // blok HTTP kedua sudah dikonsumsi
                    // deteksi transport dan awal banner
                    // ada di prefix stream factory —
                    // drain dari socket langsung akan
                    // memotong banner itu. JSch membaca
                    // banner utuh dari stream upgrade.
                    onLog(
                        LogLine(
                            "Enhanced ON • transport WebSocket " +
                                "mentah — banner SSH dibaca " +
                                "JSch dari stream upgrade",
                            LogKind.CYAN
                        )
                    )
                } else {
                    enhancedPrefix = drainSshBanner(socket, onLog)
                    enhancedSocket = socket
                }
            }
            return socket
        } catch (e: Exception) {
            try { socket.close() } catch (_: Exception) { }
            throw e
        }
    }

    override fun getInputStream(socket: Socket): InputStream {
        val real = wsFactory?.getInputStream(socket)
            ?: socket.getInputStream()
        return if (socket === enhancedSocket) {
            prependStream(enhancedPrefix, real)
        } else {
            real
        }
    }

    override fun getOutputStream(socket: Socket): OutputStream =
        wsFactory?.getOutputStream(socket) ?: socket.getOutputStream()
}

/** HTTP CONNECT (HCR) di atas socket yang sudah terbuka. */
internal fun sendHttpConnect(
    socket: Socket,
    config: LuwakConfig,
    host: String,
    port: Int,
    onLog: (LogLine) -> Unit,
    layerTimeoutMs: Int = 15_000,
    establishedTimeoutMs: Int = 30_000
): Socket {
    val authority = if (':' in host && !host.startsWith("[")) {
        "[$host]:$port"
    } else {
        "$host:$port"
    }
    val authHeader = if (
        config.proxyUsername.isNotBlank() ||
        config.proxyPassword.isNotEmpty()
    ) {
        val token = Base64.encodeToString(
            "${config.proxyUsername}:${config.proxyPassword}"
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
        "User-Agent: ${PayloadExpander.USER_AGENT}\r\n" +
        "Proxy-Connection: keep-alive\r\n" +
        "\r\n"
    socket.soTimeout = layerTimeoutMs
    socket.getOutputStream().write(request.toByteArray(Charsets.UTF_8))
    socket.getOutputStream().flush()
    val header = readHttpHeaderBlock(socket.getInputStream())
    val statusLine = header.lineSequence().firstOrNull()?.trim() ?: ""
    val statusCode = Regex("""^HTTP/\S+\s+(\d{3})""")
        .find(statusLine)?.groupValues?.get(1)?.toIntOrNull()
    if (statusCode == null || statusCode !in 200..299) {
        throw IOException(
            "HCR HTTP CONNECT ke $authority ditolak: " +
                statusLine.ifBlank { "tidak ada respons HTTP" }.take(120)
        )
    }
    onLog(LogLine("HCR CONNECT OK: $statusLine", LogKind.CYAN))
    socket.soTimeout = establishedTimeoutMs
    return socket
}

/**
 * Bungkus socket jadi TLS. SNI = config.sni / host.
 * allowInsecure = trust manager terima-semua (verifikasi
 * sertifikat dilewati, log peringatan keras). Tanpa itu
 * trust manager sistem.
 *
 * Verifikasi hostname (antrean keamanan A): ON hanya
 * bila SNI efektif == host domain yang sama (pola
 * stunnel polos) — endpoint identification HTTPS
 * memeriksa sertifikat memang untuk host itu. SNI beda
 * host (bug-host) / host IP: hostname TIDAK diverifikasi
 * (sertifikat valid nama apa pun diterima) dan kondisi
 * itu digerbang dialog InsecureGate sebelum CONNECT —
 * cermin persis sshTlsHostnameUnverified di sana, ubah
 * satu ubah dua-duanya.
 * sniVersion "TLSv1.2"/"TLSv1.3" memaksa protokol itu.
 */
internal fun wrapTls(
    plain: Socket,
    config: LuwakConfig,
    host: String,
    port: Int,
    onLog: (LogLine) -> Unit,
    layerTimeoutMs: Int = 30_000,
    establishedTimeoutMs: Int = 30_000
): Socket {
    val sni = config.sni.trim().ifBlank { host.trim() }
    val sniSource = if (config.sni.isBlank()) {
        "SNI kosong di konfig, pakai host"
    } else {
        "SNI dari konfig"
    }
    onLog(
        LogLine(
            "Menghubungkan TLS ke $host:$port • SNI: $sni ($sniSource)" +
                if (config.sniVersion.isNotBlank()) {
                    " • versi ${config.sniVersion}"
                } else {
                    ""
                },
            LogKind.CYAN
        )
    )
    val context = if (config.allowInsecure) {
        onLog(
            LogLine(
                "PERINGATAN allowInsecure ON: verifikasi sertifikat " +
                    "TLS DILEWATI — koneksi bisa di-MITM",
                LogKind.PINK
            )
        )
        SSLContext.getInstance("TLS").apply {
            init(null, arrayOf<TrustManager>(TrustAllManager), SecureRandom())
        }
    } else {
        SSLContext.getDefault()
    }
    val ssl = try {
        context.socketFactory
            .createSocket(plain, host, port, true) as SSLSocket
    } catch (e: Exception) {
        throw IOException("TLS gagal dibuat ke $host:$port: ${e.message}", e)
    }
    ssl.soTimeout = layerTimeoutMs
    if (config.sniVersion.isNotBlank()) {
        try {
            ssl.enabledProtocols = arrayOf(config.sniVersion)
        } catch (e: IllegalArgumentException) {
            throw IOException(
                "Versi SNI/TLS '${config.sniVersion}' tidak didukung " +
                    "perangkat ini — kosongkan (otomatis) atau pilih " +
                    "TLSv1.2: ${e.message}",
                e
            )
        }
    }
    // 0.2.39 point 5: aturan validitas SNI yang sama
    // dengan InsecureGate/JalurTerpilih. SNI tidak
    // valid = hostname tidak terverifikasi dan sudah
    // digerbang dialog sebelum CONNECT.
    val sniValid = InsecureGate.isValidSniHostname(sni)
    val verifyHostname = !config.allowInsecure && sniValid &&
        sni.equals(host, ignoreCase = true) &&
        !host.contains(':') &&
        !host.matches(Regex("\\d{1,3}(\\.\\d{1,3}){3}"))
    // Endpoint identification dipasang TERPISAH dan
    // lebih dulu: kegagalan memasang SNI tidak boleh
    // lagi menghilangkan verifikasi hostname diam-diam
    // (dulu satu try untuk keduanya).
    if (verifyHostname) {
        val params = ssl.sslParameters
        params.endpointIdentificationAlgorithm = "HTTPS"
        ssl.sslParameters = params
    }
    if (sniValid) {
        try {
            val params = ssl.sslParameters
            params.serverNames = listOf(SNIHostName(sni))
            ssl.sslParameters = params
        } catch (e: IllegalArgumentException) {
            onLog(
                LogLine(
                    "SNI bukan hostname valid — handshake " +
                        "TLS tanpa SNI; verifikasi hostname " +
                        "tetap sesuai gerbang keamanan",
                    LogKind.PINK
                )
            )
        }
    } else {
        onLog(
            LogLine(
                "SNI bukan hostname valid — handshake TLS " +
                    "tanpa SNI dan tanpa verifikasi " +
                    "hostname (sudah diperingatkan gerbang " +
                    "keamanan sebelum CONNECT)",
                LogKind.PINK
            )
        )
    }
    onLog(
        LogLine(
            when {
                config.allowInsecure ->
                    "Trust manager: allowInsecure (tanpa " +
                        "verifikasi) • verifikasi hostname: OFF"
                verifyHostname ->
                    "Trust manager sistem • verifikasi " +
                        "hostname terhadap host: ON (HTTPS)"
                else ->
                    "Trust manager sistem • verifikasi " +
                        "hostname: OFF (SNI beda host / host " +
                        "IP — sudah diperingatkan gerbang " +
                        "keamanan sebelum CONNECT)"
            },
            LogKind.NORMAL
        )
    )
    try {
        ssl.startHandshake()
    } catch (e: SSLHandshakeException) {
        try { ssl.close() } catch (_: Exception) { }
        throw IOException(
            "TLS handshake gagal ke $host:$port (SNI: $sni) — " +
                "sertifikat server tidak dipercaya sistem atau " +
                "server bukan TLS: ${e.message}",
            e
        )
    } catch (e: IOException) {
        try { ssl.close() } catch (_: Exception) { }
        throw IOException(
            "TLS handshake gagal ke $host:$port (SNI: $sni): ${e.message}",
            e
        )
    }
    ssl.soTimeout = establishedTimeoutMs
    val session = ssl.session
    onLog(
        LogLine(
            // Log ringkas: cipher tidak di-log berulang.
            "TLS handshake OK • ${session.protocol}",
            LogKind.CYAN
        )
    )
    return ssl
}

private object TrustAllManager : X509TrustManager {
    override fun checkClientTrusted(
        chain: Array<out X509Certificate>?,
        authType: String?
    ) = Unit

    override fun checkServerTrusted(
        chain: Array<out X509Certificate>?,
        authType: String?
    ) = Unit

    override fun getAcceptedIssuers(): Array<X509Certificate> =
        emptyArray()
}

/**
 * Inject payload HTTP di atas socket terbuka; respons harus
 * 101/200 (perilaku SshPayloadEngine lama). Payload kosong =
 * default WebSocket GET.
 *
 * Mengembalikan socket + prefix byte yang sudah terbaca
 * sesudah respons pertama (awal banner SSH) untuk
 * di-prepend ke stream JSch. Blok HTTP kedua (mis.
 * "HTTP/1.0 200 Connection established" sesudah 101, pola
 * server SSH Websocket di HP conk 2026-12-27) dikonsumsi
 * di sini — dulu blok itu diserahkan mentah ke JSch
 * sebagai baris pra-banner dan koneksi ditutup server
 * sebelum SSH masuk.
 */
internal fun injectPayload(
    socket: Socket,
    config: LuwakConfig,
    onLog: (LogLine) -> Unit,
    isCancelled: () -> Boolean = { false }
): Pair<Socket, ByteArray> {
    fun throwIfCancelled() {
        if (isCancelled()) {
            throw IOException(
                "Dibatalkan user saat mengirim payload"
            )
        }
    }
    throwIfCancelled()
    val wsKey = Base64.encodeToString(
        ByteArray(16).also { SecureRandom().nextBytes(it) },
        Base64.NO_WRAP
    )
    val expanded = PayloadExpander.expandParts(
        config.payload, config, wsKey
    )
    if (expanded.isBlank) {
        val request = PayloadExpander.defaultRequest(config, wsKey)
        socket.getOutputStream().write(request.toByteArray(Charsets.UTF_8))
        socket.getOutputStream().flush()
    } else {
        // Tambah penutup header bila payload belum berakhir
        // baris kosong (perilaku lama).
        val parts = if (expanded.text.endsWith("\r\n\r\n")) {
            expanded
        } else {
            expanded.copy(
                parts = expanded.parts + PayloadExpander.Part("\r\n\r\n")
            )
        }
        PayloadExpander.writeParts(socket, parts, onLog, isCancelled)
    }
    throwIfCancelled()
    if (config.useEnhanced || config.payloadEnhanced) {
        // 0.1.74: server payload+TLS sering menjawab pesan
        // server/banner SSH langsung, bukan header HTTP
        // 101/200. Jangan telan byte-nya sebagai header:
        // drainSshBanner sesudah ini membuang baris pra-
        // banner (termasuk header HTTP bila ada) dan
        // menyajikan banner SSH utuh ke JSch.
        onLog(
            LogLine(
                "Sending payload • terkirim, menunggu banner SSH server",
                LogKind.CYAN
            )
        )
        return socket to ByteArray(0)
    }
    val header = readHttpHeaderBlock(socket.getInputStream())
    throwIfCancelled()
    val statusLine = header.lineSequence().firstOrNull()?.trim() ?: ""
    val statusCode = Regex("""^HTTP/\S+\s+(\d{3})""")
        .find(statusLine)?.groupValues?.get(1)?.toIntOrNull()
    onLog(
        LogLine(
            "Sending payload • terkirim, respons server: " +
                statusLine.ifBlank { "(kosong)" },
            if (statusCode == 101 || statusCode == 200) {
                LogKind.CYAN
            } else {
                LogKind.PINK
            }
        )
    )
    if (statusCode != 101 && statusCode != 200) {
        throw IOException(
            "Payload ditolak server: " +
                statusLine.ifBlank { "tidak ada respons HTTP" }
        )
    }
    // Periksa byte sesudah respons pertama: blok HTTP
    // kedua dikonsumsi, awal banner SSH dikembalikan
    // sebagai prefix. Batas 1,5 dtk; server yang menunggu
    // banner klien dulu lanjut tanpa prefix (JSch yang
    // bicara), bukan digagalkan.
    val previousTimeout = socket.soTimeout
    val peek = try {
        socket.soTimeout = 1_500
        peekWsTransport(socket.getInputStream(), false)
    } finally {
        socket.soTimeout = previousTimeout
    }
    if (peek.secondStatusLine != null) {
        onLog(
            LogLine(
                "Payload: respons kedua ${peek.secondStatusLine} " +
                    "• SSH mentah sesudahnya",
                LogKind.CYAN
            )
        )
    } else if (peek.prefix.isNotEmpty()) {
        val head = String(peek.prefix, Charsets.US_ASCII)
        onLog(
            LogLine(
                if (head.startsWith("SSH-")) {
                    "Payload: banner SSH terbaca sesudah respons"
                } else {
                    "Payload: byte awal sesudah respons: " +
                        head.map {
                            if (it.code in 32..126) it else '.'
                        }.joinToString("")
                },
                LogKind.CYAN
            )
        )
    }
    return socket to peek.prefix
}
