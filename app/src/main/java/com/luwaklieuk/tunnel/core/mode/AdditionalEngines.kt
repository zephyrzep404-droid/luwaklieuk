package com.luwaklieuk.tunnel.core.mode

import android.content.Context
import android.os.Build
import com.luwaklieuk.tunnel.core.LogKind
import com.luwaklieuk.tunnel.core.LogLine
import com.luwaklieuk.tunnel.core.SessionSecretFiles
import com.luwaklieuk.tunnel.core.config.LuwakConfig
import com.luwaklieuk.tunnel.core.net.ConnectivityTest
import java.io.File
import java.net.InetSocketAddress
import java.net.Socket

/**
 * Engine Hysteria2 — BENERAN, memakai biner client resmi
 * Hysteria v2.14.0 (MIT, HyNetworks/hysteria) sebagai subprocess.
 *
 * Kenapa subprocess, bukan library: Xray-core tidak punya
 * outbound Hysteria2, dan tidak ada AAR client Hysteria resmi
 * yang bisa di-link seperti libv2ray. Biner resmi per ABI
 * (arm64-v8a + armeabi-v7a) diunduh Gradle saat build dengan
 * pin ukuran + SHA256 (lihat downloadHysteria di
 * app/build.gradle.kts), dipaketkan sebagai jniLibs
 * libhysteria.so, dan diekstrak installer ke nativeLibraryDir
 * (useLegacyPackaging) — satu-satunya lokasi yang boleh
 * dieksekusi di targetSdk 34 (W^X melarang exec dari filesDir,
 * dan exec langsung dari APK tidak bisa).
 *
 * Alur start():
 *  1. Validasi host/port/auth/obfs — gagal jujur, jangan
 *     pura-pura connect.
 *  2. Tulis config YAML client ke filesDir internal (berisi
 *     auth — tidak pernah di-log, dihapus saat stop/gagal).
 *     lazy: false, jadi client melakukan handshake QUIC +
 *     auth saat start, bukan menunggu trafik pertama.
 *  3. Jalankan `libhysteria.so client -c <config>
 *     --disable-update-check`, stdout/stderr diteruskan ke
 *     log (auth/obfs password di-redact bila muncul).
 *  4. Started HANYA bila proses hidup, SOCKS
 *     127.0.0.1:{socksPort} menerima koneksi TCP, DAN probe
 *     trafik lewat SOCKS lokal itu lolos (HTTP, cadangan
 *     DNS UDP — pola probe Xray; antrean 1 audit v0.2.2).
 *     SOCKS menerima + baris "connected to server" saja
 *     tidak cukup: akun salah/server mati harus Failed
 *     jujur, bukan CONNECTED. Proses mati atau timeout
 *     ~15 detik menunggu SOCKS -> Failed dengan baris
 *     error terakhir dari proses.
 *
 * Loop TUN: socket QUIC proses anak TIDAK bisa di-protect()
 * dari Kotlin (protect hanya untuk socket milik proses ini).
 * Karena itu LuwakVpnService mengecualikan IP server dari
 * route TUN (prefix splitting) untuk mode ini, dan meresolusi
 * host domain menjadi IP SEBELUM TUN naik (SNI tetap nama
 * domain aslinya). Lihat establishTun di LuwakVpnService.
 */
class Hysteria2Engine : BaseTunnelEngine() {

    override val modeName = "Hysteria2"

    @Volatile
    private var appContext: Context? = null

    /**
     * Keadaan satu proses client. isAlive()/destroyForcibly()/
     * waitFor(timeout) baru ada API 26, sedangkan minSdk 24 —
     * jadi status hidup/mati dilacak watcher thread yang
     * memblokir di waitFor() klasik.
     */
    private class ProcState(val proc: Process) {
        @Volatile var exited: Boolean = false
        @Volatile var exitCode: Int? = null
    }

    @Volatile
    private var state: ProcState? = null

    @Volatile
    private var configFile: File? = null

    /** Baris output terakhir proses (untuk pesan Failed). */
    private val lastLines = ArrayDeque<String>()

    /** True bila client menulis baris "connected to server". */
    @Volatile
    private var serverConnectedSeen = false

    override fun init(context: Context) {
        appContext = context.applicationContext
    }

    override fun start(config: LuwakConfig, onLog: (LogLine) -> Unit): EngineResult {
        // Restart bersih: proses lama tidak boleh memegang
        // SOCKS port saat yang baru mulai.
        stop()

        val auth = config.hysteriaAuth.ifBlank { config.v2rayPassword }
        val problem = validate(config, auth)
        if (problem != null) {
            onLog(LogLine("Connection failed: $problem", LogKind.PINK))
            return EngineResult.Failed(problem)
        }

        logInit(config, onLog)
        // Diagnostik jujur (0.3.13, kata diperbaiki
        // 0.3.14) sebelum start: panjang auth +
        // ada/tidaknya obfs/SNI/insecure/ALPN, TANPA nilai
        // apa pun. Buat membedakan auth terpotong/kosong
        // dari penolakan server (mis. 404) tanpa
        // membocorkan kredensial ke log. Bentuk kata lama
        // ditelan LogSanitizer ("obfs tersamar"), jadi
        // teksnya dibangun HysteriaLogCollapser.
        // diagnosticText yang tahan sanitasi.
        onLog(
            LogLine(
                HysteriaLogCollapser.diagnosticText(
                    authLength = auth.length,
                    authTwoPart = ':' in auth,
                    hasObfs =
                        config.hysteriaObfsType.isNotBlank(),
                    hasSni = config.sni.isNotBlank(),
                    insecure = config.hysteriaInsecure,
                    hasAlpn = config.v2rayAlpn.isNotBlank()
                ),
                LogKind.NORMAL
            )
        )
        val obfsType = config.hysteriaObfsType.trim().lowercase()
        onLog(
            LogLine(
                "Hysteria2: QUIC/UDP ke ${config.serverHost}:" +
                    (config.hysteriaPortRange.trim().ifBlank { config.serverPort.toString() }) +
                    (if (obfsType.isNotEmpty()) " • obfs $obfsType" else "") +
                    (if (config.hysteriaInsecure) " • TLS insecure (verifikasi sertifikat DIMATIKAN konfig)" else ""),
                LogKind.CYAN
            )
        )

        val context = appContext ?: run {
            val reason = "Hysteria2 engine belum menerima Context (init tidak dipanggil)"
            onLog(LogLine("Connection failed: $reason", LogKind.PINK))
            return EngineResult.Failed(reason)
        }
        val binary = File(context.applicationInfo.nativeLibraryDir, "libhysteria.so")
        if (!binary.exists()) {
            val reason = "Biner client Hysteria tidak ada di nativeLibraryDir " +
                "(${binary.absolutePath}) — packaging jniLibs/ABI bermasalah"
            onLog(LogLine("Connection failed: $reason", LogKind.PINK))
            return EngineResult.Failed(reason)
        }
        if (!binary.canExecute()) {
            // Installer seharusnya memberi izin exec pada .so yang
            // diekstrak; coba perbaiki sekali, lalu gagal jujur.
            binary.setExecutable(true, true)
            if (!binary.canExecute()) {
                val reason = "Biner client Hysteria tidak bisa dieksekusi " +
                    "(${binary.absolutePath}) — extractNativeLibs/useLegacyPackaging bermasalah"
                onLog(LogLine("Connection failed: $reason", LogKind.PINK))
                return EngineResult.Failed(reason)
            }
        }

        val yamlFile = File(context.filesDir, SessionSecretFiles.HYSTERIA_YAML)
        val secrets = listOf(auth, config.hysteriaObfsPassword).filter { it.isNotEmpty() }
        val proc: Process = try {
            SessionSecretFiles.writeOwnerOnly(yamlFile, buildClientYaml(config, auth))
            configFile = yamlFile
            onLog(
                LogLine(
                    "Hysteria2 client v2.14.0 (subprocess) — handshake QUIC + auth...",
                    LogKind.NORMAL
                )
            )
            ProcessBuilder(
                binary.absolutePath,
                "client",
                "-c", yamlFile.absolutePath,
                "--disable-update-check"
            )
                .directory(context.filesDir)
                .redirectErrorStream(true)
                .apply { environment()["HOME"] = context.filesDir.absolutePath }
                .start()
        } catch (e: Exception) {
            cleanupFiles()
            val reason = "Hysteria2 client gagal dijalankan: ${e.message ?: e.javaClass.simpleName}"
            onLog(LogLine("Connection failed: $reason", LogKind.PINK))
            return EngineResult.Failed(reason)
        }
        val procState = ProcState(proc)
        state = procState
        Thread {
            try {
                procState.exitCode = proc.waitFor()
            } catch (_: Exception) {
            }
            procState.exited = true
        }.apply {
            isDaemon = true
            name = "luwak-hysteria-watch"
        }.start()
        synchronized(lastLines) { lastLines.clear() }
        serverConnectedSeen = false
        startOutputReader(proc, secrets, onLog)

        val t0 = System.currentTimeMillis()
        val deadline = t0 + START_TIMEOUT_MS
        while (System.currentTimeMillis() < deadline) {
            if (procState.exited) {
                // Beri reader sebentar untuk menguras baris terakhir.
                Thread.sleep(200)
                val detail = lastErrorLine()
                cleanupAfterFailure(procState)
                val reason = "Hysteria2 client berhenti (exit ${procState.exitCode ?: "?"})" +
                    (if (detail != null) ": $detail" else " tanpa pesan error")
                onLog(LogLine("Connection failed: $reason", LogKind.PINK))
                return EngineResult.Failed(reason)
            }
            if (socksAccepting(config.socksPort)) {
                // SOCKS siap. Beri jeda singkat lalu pastikan proses
                // masih hidup (auth gagal bisa membunuh client tepat
                // setelah SOCKS terbuka pada sebagian versi).
                Thread.sleep(500)
                if (!procState.exited) {
                    val ms = System.currentTimeMillis() - t0
                    val handshakeNote = if (serverConnectedSeen) {
                        "baris \"connected to server\" terlihat"
                    } else {
                        "baris \"connected to server\" belum terlihat"
                    }
                    onLog(
                        LogLine(
                            "Hysteria2 SOCKS siap • 127.0.0.1:${config.socksPort} " +
                                "• start ${ms}ms • $handshakeNote — status " +
                                "tetap CONNECTING, memprobe trafik lewat " +
                                "SOCKS lokal sebelum CONNECTED penuh",
                            LogKind.CYAN
                        )
                    )
                    val probeFailure = probeHysteria(
                        config, procState, onLog
                    )
                    // Dibatalkan user saat probe berjalan:
                    // stop() sudah men-null-kan state (atau
                    // sesi baru menggantikannya) — jangan klaim
                    // Started, jangan bersihkan file sesi lain.
                    if (state !== procState || procState.exited) {
                        val reason = if (procState.exited &&
                            state === procState
                        ) {
                            val detail = lastErrorLine()
                            "Hysteria2 client berhenti saat probe " +
                                "(exit ${procState.exitCode ?: "?"})" +
                                (if (detail != null) ": $detail" else "")
                        } else {
                            "Hysteria2 dibatalkan saat probe " +
                                "berjalan — client dihentikan"
                        }
                        if (state === procState) {
                            cleanupAfterFailure(procState)
                        }
                        onLog(
                            LogLine(
                                "Connection failed: $reason",
                                LogKind.PINK
                            )
                        )
                        return EngineResult.Failed(reason)
                    }
                    if (probeFailure != null) {
                        val detail = lastErrorLine()
                        val reason = probeFailure +
                            (if (detail != null) {
                                " — terakhir dari client: $detail"
                            } else {
                                ""
                            })
                        cleanupAfterFailure(procState)
                        onLog(
                            LogLine(
                                "Connection failed: $reason",
                                LogKind.PINK
                            )
                        )
                        return EngineResult.Failed(reason)
                    }
                    onLog(
                        LogLine(
                            "Hysteria2 siap • probe trafik lolos — " +
                                "CONNECTED penuh",
                            LogKind.CYAN
                        )
                    )
                    return EngineResult.Started
                }
                // Proses mati di jeda itu — loop berikutnya
                // menangani sebagai kegagalan dengan baris terakhir.
                continue
            }
            Thread.sleep(POLL_INTERVAL_MS)
        }

        val detail = lastErrorLine()
        cleanupAfterFailure(procState)
        val reason = "Hysteria2 client tidak siap dalam ${START_TIMEOUT_MS / 1000} detik " +
            "(SOCKS 127.0.0.1:${config.socksPort} belum menerima koneksi; " +
            "server/UDP/auth mungkin bermasalah)" +
            (if (detail != null) " — terakhir: $detail" else "")
        onLog(LogLine("Connection failed: $reason", LogKind.PINK))
        return EngineResult.Failed(reason)
    }

    /**
     * Probe trafik nyata lewat SOCKS lokal sesi (antrean 1
     * audit v0.2.2, pola probe Xray): HTTP GET dua host cek
     * konektivitas membuktikan handshake QUIC + auth +
     * egress TCP; gagal -> DNS UDP cadangan (konfig yang
     * memblokir port 80 tapi UDP-nya jalan tidak langsung
     * divonis mati; YAML disableUDP=false). Return null =
     * lolos; selain itu alasan gagal jujur.
     *
     * Anti false-negative khas Hysteria2: SOCKS bisa
     * menerima sebelum handshake QUIC selesai, CONNECT
     * pertama bisa gagal cepat padahal akun benar. Jadi
     * bila attempt HTTP pertama gagal CEPAT (<10 detik)
     * dan proses masih hidup milik sesi ini, tunggu 2
     * detik lalu retry HTTP sekali sebelum DNS. Bila
     * attempt pertama sudah makan >=10 detik (timeout),
     * langsung DNS — tidak menambah ronde HTTP lambat.
     * Timeout per socket 8 detik di ConnectivityTest.
     */
    private fun probeHysteria(
        config: LuwakConfig,
        procState: ProcState,
        onLog: (LogLine) -> Unit
    ): String? {
        fun httpAttempt(): Pair<Boolean, String> = try {
            ConnectivityTest.httpViaSocks(
                config.socksPort,
                config.localSocksUser,
                config.localSocksPass
            )
        } catch (e: Exception) {
            false to "HTTP gagal: " +
                (e.message ?: e.javaClass.simpleName)
        }
        val t0 = System.currentTimeMillis()
        var http = httpAttempt()
        if (http.first) {
            onLog(
                LogLine(
                    "Hysteria2 probe OK • trafik lolos lewat " +
                        "tunnel (${http.second})",
                    LogKind.CYAN
                )
            )
            return null
        }
        val elapsedMs = System.currentTimeMillis() - t0
        if (elapsedMs < 10_000 && !procState.exited &&
            state === procState
        ) {
            onLog(
                LogLine(
                    "Hysteria2 probe HTTP belum lolos " +
                        "(${http.second}) — handshake mungkin " +
                        "belum selesai, coba lagi sekali sesudah " +
                        "2 detik, status tetap CONNECTING",
                    LogKind.NORMAL
                )
            )
            try {
                Thread.sleep(2_000)
            } catch (_: InterruptedException) {
            }
            if (!procState.exited && state === procState) {
                http = httpAttempt()
                if (http.first) {
                    onLog(
                        LogLine(
                            "Hysteria2 probe OK • trafik lolos " +
                                "lewat tunnel (${http.second})",
                            LogKind.CYAN
                        )
                    )
                    return null
                }
            }
        }
        onLog(
            LogLine(
                "Hysteria2 probe HTTP belum lolos (${http.second}) " +
                    "— mencoba probe DNS UDP, status tetap " +
                    "CONNECTING",
                LogKind.NORMAL
            )
        )
        val dnsServer = config.dnsServer.trim()
            .takeIf { isIpv4Literal(it) } ?: "1.1.1.1"
        val dns = try {
            ConnectivityTest.dnsViaSocksUdp(
                config.socksPort,
                dnsServer,
                config.localSocksUser,
                config.localSocksPass
            )
        } catch (e: Exception) {
            false to "DNS gagal: " +
                (e.message ?: e.javaClass.simpleName)
        }
        if (dns.first) {
            onLog(
                LogLine(
                    "Hysteria2 probe OK lewat DNS UDP " +
                        "(${dns.second}); probe HTTP tadi gagal — " +
                        "TCP/port 80 mungkin diblokir " +
                        "konfig/server, CONNECTED penuh dengan " +
                        "catatan itu",
                    LogKind.CYAN
                )
            )
            return null
        }
        return "Hysteria2 probe gagal — server belum " +
            "terbukti menerima auth/trafik (${http.second}; " +
            "${dns.second}). Periksa auth, obfs, host, port, " +
            "SNI/TLS konfig dan UDP jaringan; atau " +
            "konfig/server memang memblokir host probe " +
            "port 80 dan DNS UDP."
    }

    private fun isIpv4Literal(value: String): Boolean {
        val parts = value.split('.')
        return parts.size == 4 &&
            parts.all { part ->
                part.toIntOrNull()?.let { it in 0..255 } == true
            }
    }

    /**
     * Proses client mati sesudah CONNECTED. state null =
     * sudah stop()/dibersihkan; service menyaringnya
     * dengan guard generasi + status CONNECTED.
     */
    override fun deathReason(): String? {
        val procState = state
            ?: return "proses Hysteria2 client tidak ada lagi"
        if (!procState.exited) return null
        val detail = lastErrorLine()
        return "Hysteria2 client berhenti " +
            "(exit ${procState.exitCode ?: "?"})" +
            (if (detail != null) ": $detail" else "")
    }

    override fun stop() {
        val procState = state
        state = null
        if (procState != null && !procState.exited) {
            procState.proc.destroy()
            // Jangan blokir thread pemanggil (bisa main thread):
            // paksa mati di thread latar bila destroy diabaikan.
            Thread {
                try {
                    val deadline = System.currentTimeMillis() + 2_000
                    while (!procState.exited && System.currentTimeMillis() < deadline) {
                        Thread.sleep(100)
                    }
                    if (!procState.exited) destroyForciblyCompat(procState.proc)
                } catch (_: Exception) {
                }
            }.apply {
                isDaemon = true
                name = "luwak-hysteria-stop"
            }.start()
        }
        cleanupFiles()
    }

    private fun cleanupAfterFailure(procState: ProcState) {
        if (!procState.exited) {
            destroyForciblyCompat(procState.proc)
        }
        // Hanya bersihkan YAML bila sesi ini masih pemilik
        // state: kegagalan sesi lama yang selesai belakangan
        // tidak boleh menghapus config sesi baru.
        if (state === procState) {
            state = null
            cleanupFiles()
        }
    }

    /** destroyForcibly() baru API 26; di API 24/25 destroy() lagi. */
    private fun destroyForciblyCompat(proc: Process) {
        try {
            if (Build.VERSION.SDK_INT >= 26) {
                proc.destroyForcibly()
            } else {
                proc.destroy()
            }
        } catch (_: Exception) {
        }
    }

    /** Config YAML berisi auth — hapus begitu tidak dipakai. */
    private fun cleanupFiles() {
        try {
            configFile?.delete()
        } catch (_: Exception) {
        }
        configFile = null
    }

    private fun lastErrorLine(): String? {
        synchronized(lastLines) {
            // Fatal/auth asli menang atas WARN SOCKS5
            // berulang (v0.3.14): sesi sehat bisa punya
            // puluhan "SOCKS5 TCP error" sesudah baris
            // penting, dan pesan Failed harus menyebut
            // sebab fatalnya, bukan WARN terakhir.
            return lastLines.lastOrNull {
                it.contains("fatal", ignoreCase = true) ||
                    it.contains(
                        "authentication error",
                        ignoreCase = true
                    ) ||
                    it.contains(
                        "failed to initialize",
                        ignoreCase = true
                    )
            } ?: lastLines.lastOrNull {
                it.contains("error", ignoreCase = true) ||
                    it.contains("failed", ignoreCase = true)
            } ?: lastLines.lastOrNull()
        }
    }

    private fun startOutputReader(
        proc: Process,
        secrets: List<String>,
        onLog: (LogLine) -> Unit
    ) {
        Thread {
            // Perapian WARN berulang (v0.3.14): baris
            // pertama tiap jenis tampil, ulangan diringkas
            // hitungan. lastLines tetap menyimpan baris
            // mentah terakhir apa adanya untuk
            // lastErrorLine/deathReason.
            val collapser = HysteriaLogCollapser()
            try {
                proc.inputStream.bufferedReader().useLines { lines ->
                    for (raw in lines) {
                        var line = raw.trim()
                        if (line.isEmpty()) continue
                        // Client seharusnya tidak mencetak kredensial,
                        // tapi jangan pernah meneruskan auth/obfs
                        // password ke log UI apa pun yang terjadi.
                        for (secret in secrets) {
                            line = line.replace(secret, "***")
                        }
                        if (line.contains("connected to server", ignoreCase = true)) {
                            serverConnectedSeen = true
                        }
                        synchronized(lastLines) {
                            lastLines.addLast(line)
                            while (lastLines.size > MAX_KEPT_LINES) lastLines.removeFirst()
                        }
                        for (emitted in collapser.offer(
                            line,
                            System.currentTimeMillis()
                        )) {
                            onLog(emitted)
                        }
                    }
                }
            } catch (_: Exception) {
                // Stream tertutup saat proses berhenti — normal.
            } finally {
                // Hitungan WARN tertahan tetap keluar saat
                // proses berhenti/sesi berakhir, supaya
                // ringkasannya jujur dan tidak hilang.
                try {
                    for (emitted in collapser.flush()) {
                        onLog(emitted)
                    }
                } catch (_: Exception) {
                }
            }
        }.apply {
            isDaemon = true
            name = "luwak-hysteria-log"
        }.start()
    }

    private fun socksAccepting(port: Int): Boolean {
        return try {
            Socket().use { socket ->
                socket.connect(InetSocketAddress("127.0.0.1", port), 300)
                true
            }
        } catch (_: Exception) {
            false
        }
    }

    private fun validate(config: LuwakConfig, auth: String): String? {
        if (config.serverHost.isBlank()) {
            return "Hysteria2: server host kosong — isi host server dulu"
        }
        val portRange = config.hysteriaPortRange.trim()
        if (portRange.isEmpty()) {
            if (config.serverPort !in 1..65535) {
                return "Hysteria2: port server tidak valid (${config.serverPort})"
            }
        } else if (!isValidPortRange(portRange)) {
            return "Hysteria2: port range tidak valid (\"$portRange\") — " +
                "format mis. 20000-50000"
        }
        if (auth.isBlank()) {
            return "Hysteria2: auth/password kosong — isi auth Hysteria2 dulu"
        }
        val obfsType = config.hysteriaObfsType.trim().lowercase()
        if (obfsType.isNotEmpty() && obfsType != "salamander" && obfsType != "gecko") {
            return "Hysteria2: obfs type \"$obfsType\" tidak dikenal " +
                "(yang didukung: salamander, gecko)"
        }
        if (obfsType.isNotEmpty() && config.hysteriaObfsPassword.isBlank()) {
            return "Hysteria2: obfs $obfsType aktif tapi obfs password kosong"
        }
        if (config.socksPort !in 1..65535) {
            return "Hysteria2: SOCKS port lokal tidak valid (${config.socksPort})"
        }
        if (config.hysteriaUpMbps < 0 || config.hysteriaDownMbps < 0) {
            return "Hysteria2: bandwidth up/down tidak boleh negatif"
        }
        return null
    }

    /** "20000-50000", "443", atau gabungan koma "443,20000-50000". */
    private fun isValidPortRange(range: String): Boolean {
        return range.split(",").all { token ->
            val parts = token.trim().split("-")
            when (parts.size) {
                1 -> {
                    val port = parts[0].trim().toIntOrNull()
                    port != null && port in 1..65535
                }
                2 -> {
                    val start = parts[0].trim().toIntOrNull()
                    val end = parts[1].trim().toIntOrNull()
                    start != null && end != null &&
                        start in 1..65535 && end in start..65535
                }
                else -> false
            }
        }
    }

    /**
     * Config YAML client Hysteria2. Semua string di-quote
     * double-quote dengan escaping YAML yang benar — auth,
     * SNI, password obfs bisa berisi karakter apa pun.
     * Skema mengikuti Full Client Config resmi Hysteria.
     */
    private fun buildClientYaml(config: LuwakConfig, auth: String): String {
        val host = config.serverHost.trim()
        // Host IPv6 literal harus di-bracket di alamat server.
        val hostPart = if (host.contains(":") && !host.startsWith("[")) "[$host]" else host
        val portPart = config.hysteriaPortRange.trim()
            .ifBlank { config.serverPort.toString() }
        val sb = StringBuilder()
        sb.append("server: ").append(yamlQuote("$hostPart:$portPart")).append('\n')
        sb.append("auth: ").append(yamlQuote(auth)).append('\n')
        if (config.hysteriaUpMbps > 0 || config.hysteriaDownMbps > 0) {
            sb.append("bandwidth:\n")
            if (config.hysteriaUpMbps > 0) {
                sb.append("  up: ").append(yamlQuote("${config.hysteriaUpMbps} mbps")).append('\n')
            }
            if (config.hysteriaDownMbps > 0) {
                sb.append("  down: ").append(yamlQuote("${config.hysteriaDownMbps} mbps")).append('\n')
            }
        }
        val sni = config.sni.trim()
        val pin = config.hysteriaPinSha256.trim()
        if (sni.isNotEmpty() || config.hysteriaInsecure || pin.isNotEmpty()) {
            sb.append("tls:\n")
            if (sni.isNotEmpty()) {
                sb.append("  sni: ").append(yamlQuote(sni)).append('\n')
            }
            sb.append("  insecure: ").append(config.hysteriaInsecure).append('\n')
            if (pin.isNotEmpty()) {
                sb.append("  pinSHA256: ").append(yamlQuote(pin)).append('\n')
            }
        }
        val obfsType = config.hysteriaObfsType.trim().lowercase()
        if (obfsType.isNotEmpty()) {
            sb.append("obfs:\n")
            sb.append("  type: ").append(yamlQuote(obfsType)).append('\n')
            sb.append("  ").append(obfsType).append(":\n")
            sb.append("    password: ")
                .append(yamlQuote(config.hysteriaObfsPassword)).append('\n')
        }
        sb.append("socks5:\n")
        sb.append("  listen: ").append(yamlQuote("127.0.0.1:${config.socksPort}")).append('\n')
        sb.append("  disableUDP: false\n")
        if (config.localSocksUser.isNotEmpty()) {
            sb.append("  username: ")
                .append(yamlQuote(config.localSocksUser)).append('\n')
            sb.append("  password: ")
                .append(yamlQuote(config.localSocksPass)).append('\n')
        }
        // lazy: false = handshake + auth terjadi saat start,
        // kegagalan (server mati, auth salah, UDP diblokir)
        // terlihat sekarang, bukan saat trafik pertama.
        sb.append("lazy: false\n")
        return sb.toString()
    }

    /** Double-quoted YAML scalar dengan escaping lengkap. */
    private fun yamlQuote(value: String): String {
        val sb = StringBuilder(value.length + 2)
        sb.append('"')
        for (c in value) {
            when (c) {
                '"' -> sb.append("\\\"")
                '\\' -> sb.append("\\\\")
                '\n' -> sb.append("\\n")
                '\r' -> sb.append("\\r")
                '\t' -> sb.append("\\t")
                else -> {
                    if (c.code < 0x20 || c.code == 0x7f) {
                        sb.append("\\x").append("%02X".format(c.code))
                    } else {
                        sb.append(c)
                    }
                }
            }
        }
        sb.append('"')
        return sb.toString()
    }

    private companion object {
        const val START_TIMEOUT_MS = 15_000L
        const val POLL_INTERVAL_MS = 250L
        const val MAX_KEPT_LINES = 20
    }
}
