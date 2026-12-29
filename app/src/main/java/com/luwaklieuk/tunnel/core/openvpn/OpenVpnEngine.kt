package com.luwaklieuk.tunnel.core.openvpn

import android.content.Context
import com.luwaklieuk.tunnel.BuildConfig
import com.luwaklieuk.tunnel.core.LogKind
import com.luwaklieuk.tunnel.core.LogLine
import com.luwaklieuk.tunnel.core.config.LuwakConfig
import com.luwaklieuk.tunnel.core.config.OpenVpn
import com.luwaklieuk.tunnel.core.mode.BaseTunnelEngine
import com.luwaklieuk.tunnel.core.mode.EngineResult
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Engine OpenVPN native (0.1.20) — OpenVPN3 release/3.11.8
 * (MPL-2.0 dipilih) lewat JNI sendiri, TANPA hev/SOCKS:
 * core OpenVPN3 sendiri yang memegang TUN (fd dari
 * VpnService.Builder lewat callback tun_builder_*), socket
 * ke server di-protect() VpnService, statistik dari core.
 *
 * Alur start() (thread background service):
 *  1. logInit + preflight jujur (raw kosong, dev tap, file
 *     eksternal, comp-lzo, cipher BF-CBC/CAST5/RC2) —
 *     ditolak presisi sebelum core disentuh.
 *  2. Sanitize direktif berbahaya (OpenVpn.sanitize) —
 *     yang dibuang dicatat di log.
 *  3. Host TUN dari LuwakVpnService (OpenVpnHostProvider,
 *     diterima lewat init(Context)); tanpa service engine
 *     gagal jujur karena Builder/protect hanya ada di sana.
 *  4. eval_config core: profil tidak valid, External PKI,
 *     static challenge, private key password, auth kosong
 *     -> Failed presisi.
 *  5. provide_creds + connect() blocking di thread native.
 *  6. Started HANYA sesudah event CONNECTED core (latch,
 *     timeout [CONNECT_TIMEOUT_MS], stop flag untuk batal).
 *     Event fatal / connect() return sebelum CONNECTED =
 *     Failed dengan nama event + info core apa adanya.
 *  7. Sesudah CONNECTED: RECONNECTING/CONNECTED lagi/
 *     sesi berakhir diteruskan ke service supaya status UI
 *     tetap jujur; statistik native dibaca service lewat
 *     [stats].
 *
 * stop(): minta core berhenti; destroy sesi native di thread
 * latar terpisah (destroy menunggu thread connect selesai —
 * tidak boleh di main thread, dan tidak boleh dari callback
 * onConnectFinished yang berjalan di thread connect itu
 * sendiri).
 *
 * JUJUR: jalur ini tersambung penuh di kode dan native-nya
 * ter-compile kedua ABI, tapi BELUM terverifikasi connect
 * ke server OpenVPN asli di perangkat user.
 */
class OpenVpnEngine : BaseTunnelEngine() {

    override val modeName: String = "OpenVPN"

    @Volatile
    private var provider: OpenVpnHostProvider? = null

    @Volatile
    private var attempt: Attempt? = null

    override fun init(context: Context) {
        // Context service adalah LuwakVpnService yang
        // mengimplementasikan OpenVpnHostProvider (Builder +
        // protect + allowedApps). Context lain (mis. Activity)
        // tidak bisa menyediakan TUN — provider tetap yang
        // terakhir dari service, atau null = start gagal jujur.
        (context as? OpenVpnHostProvider)?.let { provider = it }
    }

    override fun start(
        config: LuwakConfig,
        onLog: (LogLine) -> Unit
    ): EngineResult {
        logInit(config, onLog)

        // --- Preflight profil (sebelum core disentuh) ---
        val raw = config.rawOvpnConfig
        if (raw.isBlank()) {
            return fail(
                onLog,
                "OpenVPN: profil .ovpn belum ada — impor file " +
                    ".ovpn atau paste profil di editor OpenVPN " +
                    "(server ${config.serverHost.ifBlank { "—" }}:" +
                    "${config.serverPort} saja tidak cukup, CA " +
                    "inline wajib ada di profil)"
            )
        }
        val parsed = OpenVpn.parse(raw)
        preflightFailure(parsed)?.let { reason ->
            return fail(onLog, reason)
        }
        if (!parsed.hasRemote) {
            return fail(
                onLog,
                "OpenVPN: baris remote tidak terbaca di profil " +
                    "— profil harus punya remote host [port] [proto]"
            )
        }
        if (parsed.remotePortInvalid) {
            return fail(
                onLog,
                "OpenVPN: port remote profil tidak valid " +
                    "(harus 1-65535)"
            )
        }
        if (parsed.invalidProto.isNotEmpty()) {
            return fail(
                onLog,
                "OpenVPN: proto '${parsed.invalidProto}' tidak " +
                    "dikenal — OpenVPN hanya udp atau tcp"
            )
        }

        val hostProvider = provider ?: return fail(
            onLog,
            "OpenVPN: engine butuh LuwakVpnService untuk TUN " +
                "dan protect() — CONNECT lewat tombol Home"
        )
        OpenVpnNative.ensureLoaded()?.let { loadError ->
            return fail(onLog, "OpenVPN: $loadError")
        }

        // --- Sanitasi + persiapan runtime wajib sebelum
        // teks ke core (profil tersimpan tidak diubah) ---
        val sanitized = OpenVpn.prepareForEngine(
            raw,
            hasEditorCredentials =
                config.sshUsername.isNotBlank() &&
                    config.sshPassword.isNotBlank()
        )
        if (sanitized.removedDirectives.isNotEmpty()) {
            onLog(
                LogLine(
                    "OpenVPN: direktif berbahaya dibuang sebelum " +
                        "profil dipakai: " +
                        sanitized.removedDirectives.joinToString(", "),
                    LogKind.PINK
                )
            )
        }
        if (sanitized.authFileRemoved) {
            onLog(
                LogLine(
                    "OpenVPN: auth-user-pass menunjuk file " +
                        "kredensial eksternal — file tidak ikut, " +
                        "username/password diambil dari editor",
                    LogKind.PINK
                )
            )
        }
        if (sanitized.addedAuthUserPass) {
            onLog(
                LogLine(
                    "OpenVPN: profil tanpa auth-user-pass aktif " +
                        "— ditambahkan saat connect supaya " +
                        "username/password editor diteruskan ke core",
                    LogKind.CYAN
                )
            )
        }
        if (sanitized.cappedVerbosity) {
            onLog(
                LogLine(
                    "OpenVPN: verb runtime diset 4 saat " +
                        "connect supaya error data channel " +
                        "dan ping push terbaca di log",
                    LogKind.CYAN
                )
            )
        }
        if (config.proxyHost.isNotBlank()) {
            onLog(
                LogLine(
                    "OpenVPN: proxy ${config.proxyHost}:" +
                        "${config.proxyPort} di konfig tidak " +
                        "diterapkan — proxy OpenVPN hanya dari " +
                        "direktif http-proxy di profil; username/" +
                        "password proxy diteruskan bila profil " +
                        "memintanya",
                    LogKind.PINK
                )
            )
        }

        val current = Attempt(onLog, hostProvider)
        attempt = current
        val tunHost = hostProvider.createOpenVpnTunHost(
            customDnsEnabled = config.customDnsEnabled,
            fallbackDns = listOf(config.dnsServer, config.dnsServer2),
            onLog = onLog
        )
        val session = OpenVpnNative.createSession(
            HostAdapter(current, tunHost)
        ) ?: return fail(
            onLog,
            "OpenVPN: sesi native gagal dibuat (method host " +
                "tidak lengkap di libopenvpn3.so?)"
        )
        current.session = session

        // --- Eval oleh core ---
        val eval = try {
            session.eval(
                profileContent = sanitized.text,
                guiVersion = "Luwaklieuk ${BuildConfig.VERSION_NAME}",
                connTimeoutSec = 0,
                // Bawaan referensi resmi (level legacy) asym
                // untuk semua profil; kontrol sesi sama
                // 2026-12-29 profil tanpa kompresi stabil di
                // resmi dengan asym, TUN masuk 0 di kita
                // dengan "no". Samakan.
                compressionMode = "asym"
            )
        } catch (e: Throwable) {
            current.cleanupAsync()
            return fail(
                onLog,
                "OpenVPN: eval profil gagal " +
                    "(${e.message ?: e.javaClass.simpleName})"
            )
        }
        if (eval.error) {
            current.cleanupAsync()
            return fail(
                onLog,
                "OpenVPN: profil ditolak OpenVPN3: " +
                    eval.message.ifBlank { "error tanpa pesan" }
            )
        }
        onLog(
            LogLine(
                "OpenVPN profil diterima core: remote " +
                    "${eval.remoteHost.ifBlank { parsed.remoteHost }}:" +
                    "${eval.remotePort.ifBlank { parsed.remotePort.toString() }}" +
                    " • proto " +
                    eval.remoteProto.ifBlank { parsed.effectiveProto } +
                    if (parsed.remoteCount > 1) {
                        " • ${parsed.remoteCount} remote di profil"
                    } else {
                        ""
                    } +
                    " • akun " +
                    config.sshUsername.ifBlank { "—" },
                LogKind.CYAN
            )
        )
        if (eval.externalPki) {
            current.cleanupAsync()
            return fail(
                onLog,
                "OpenVPN: profil External PKI (cert/key di " +
                    "Android Keystore) belum didukung — pakai " +
                    "profil dengan cert/key inline"
            )
        }
        if (eval.staticChallenge.isNotBlank()) {
            current.cleanupAsync()
            return fail(
                onLog,
                "OpenVPN: profil meminta static challenge " +
                    "(\"${eval.staticChallenge.take(80)}\") — " +
                    "UI challenge belum ada, connect dibatalkan " +
                    "jujur"
            )
        }
        if (eval.privateKeyPasswordRequired) {
            current.cleanupAsync()
            return fail(
                onLog,
                "OpenVPN: private key profil berpassword — " +
                    "field password private key belum ada " +
                    "(password auth-user-pass bukan penggantinya)"
            )
        }
        val username = eval.userlockedUsername
            .ifBlank { config.sshUsername }
        if (eval.userlockedUsername.isNotBlank() &&
            eval.userlockedUsername != config.sshUsername
        ) {
            onLog(
                LogLine(
                    "OpenVPN: username dikunci profil " +
                        "(${eval.userlockedUsername}) — username " +
                        "editor diabaikan",
                    LogKind.PINK
                )
            )
        }
        if (!eval.autologin) {
            if (username.isBlank()) {
                current.cleanupAsync()
                return fail(
                    onLog,
                    "OpenVPN: profil butuh auth-user-pass tapi " +
                        "username kosong — isi di editor OpenVPN"
                )
            }
            if (config.sshPassword.isBlank()) {
                current.cleanupAsync()
                return fail(
                    onLog,
                    "OpenVPN: profil butuh auth-user-pass tapi " +
                        "password kosong — isi di editor OpenVPN"
                )
            }
        }

        // --- Kredensial + connect di thread native ---
        val credsStatus = try {
            session.provideCreds(
                username = username,
                password = config.sshPassword,
                proxyUsername = config.proxyUsername,
                proxyPassword = config.proxyPassword
            )
        } catch (e: Throwable) {
            current.cleanupAsync()
            return fail(
                onLog,
                "OpenVPN: provide_creds gagal " +
                    "(${e.message ?: e.javaClass.simpleName})"
            )
        }
        if (credsStatus.error) {
            current.cleanupAsync()
            return fail(
                onLog,
                "OpenVPN: kredensial ditolak core: " +
                    listOf(credsStatus.status, credsStatus.message)
                        .filter { it.isNotBlank() }
                        .joinToString(" — ")
                        .ifBlank { "error tanpa pesan" }
            )
        }
        if (current.stopRequested.get()) {
            current.cleanupAsync()
            return fail(onLog, "OpenVPN: dibatalkan sebelum connect")
        }
        onLog(
            LogLine(
                "OpenVPN: menghubungkan " +
                    "${eval.remoteHost.ifBlank { parsed.remoteHost }} " +
                    "(menunggu event CONNECTED core, batas " +
                    "${CONNECT_TIMEOUT_MS / 1000} detik)…",
                LogKind.CYAN
            )
        )
        if (!session.connect()) {
            current.cleanupAsync()
            return fail(
                onLog,
                "OpenVPN: connect native gagal dimulai"
            )
        }

        // --- Tunggu CONNECTED / fatal / selesai / timeout /
        // batal. Started hanya dari event CONNECTED. ---
        val deadline = System.currentTimeMillis() + CONNECT_TIMEOUT_MS
        while (true) {
            val remaining = deadline - System.currentTimeMillis()
            if (remaining <= 0) break
            val done = current.latch.await(
                minOf(remaining, WAIT_SLICE_MS),
                TimeUnit.MILLISECONDS
            )
            if (done || current.stopRequested.get()) break
        }
        if (current.stopRequested.get() && !current.connected.get()) {
            session.stop()
            current.cleanupAsync()
            return fail(onLog, "OpenVPN: koneksi dibatalkan")
        }
        val failure = current.failureReason
        if (current.connected.get() && failure == null) {
            // Sesi hidup; event pasca-connect + statistik
            // diteruskan adapter/service. Started = core
            // benar-benar CONNECTED, bukan sekadar thread jalan.
            return EngineResult.Started
        }
        session.stop()
        current.cleanupAsync()
        return fail(
            onLog,
            failure ?: (
                "OpenVPN: timeout ${CONNECT_TIMEOUT_MS / 1000} " +
                    "detik menunggu CONNECTED" +
                    (current.lastEvent?.let { " (event terakhir: $it)" }
                        ?: "") +
                    " — periksa remote/proto/kredensial/jaringan"
                )
        )
    }

    override fun stop() {
        val current = attempt ?: return
        current.stopRequested.set(true)
        // Bangunkan start() yang sedang menunggu latch supaya
        // batal terasa segera, bukan menunggu slice berikutnya.
        current.latch.countDown()
        current.session?.stop()
        // Destroy di thread latar: menunggu thread connect
        // core selesai. onConnectFinished juga memanggil
        // cleanupAsync — AtomicBoolean memastikan sekali saja.
        current.cleanupAsync()
    }

    /**
     * Statistik sesi aktif format service
     * [txPackets, txBytes, rxPackets, rxBytes]
     * (tx = upload dibaca dari TUN, rx = download ditulis
     * ke TUN), atau null bila tidak ada sesi terhubung.
     */
    fun stats(): LongArray? {
        val current = attempt ?: return null
        if (!current.connected.get() || current.stopRequested.get()) {
            return null
        }
        val stats = current.session?.stats() ?: return null
        return longArrayOf(
            stats.tunPacketsOut,
            stats.tunBytesOut,
            stats.tunPacketsIn,
            stats.tunBytesIn
        )
    }

    private fun fail(
        onLog: (LogLine) -> Unit,
        reason: String
    ): EngineResult {
        onLog(LogLine(reason, LogKind.PINK))
        return EngineResult.Failed(reason)
    }

    /** Penolakan preflight presisi, atau null bila lolos. */
    private fun preflightFailure(parsed: OpenVpn.Parsed): String? {
        if (parsed.isTap) {
            return "OpenVPN: profil memakai dev tap (layer 2) " +
                "— Android VpnService hanya TUN (layer 3), " +
                "profil ini tidak bisa connect apa adanya"
        }
        val externalRefs = buildList {
            if (parsed.hasExternalCa) add("ca")
            addAll(parsed.externalFileRefs)
        }
        if (externalRefs.isNotEmpty()) {
            return "OpenVPN: profil menunjuk file eksternal (" +
                externalRefs.joinToString(", ") +
                ") yang tidak ikut di konfig — pakai profil " +
                "inline (<ca>/<cert>/<key>/<tls-auth>) dari " +
                "penyedia server"
        }
        if (parsed.usesCompLzo) {
            return "OpenVPN: profil memakai kompresi LZO " +
                "(comp-lzo/compress lzo) — engine tidak " +
                "membangun LZO (lisensi GPL, konflik jalur " +
                "MPL-2.0); minta profil tanpa kompresi atau " +
                "compress lz4 ke penyedia server"
        }
        if (parsed.unsupportedCiphers.isNotEmpty()) {
            return "OpenVPN: cipher profil " +
                parsed.unsupportedCiphers.joinToString(", ") +
                " tidak ada di engine OpenSSL tanpa legacy — minta profil " +
                "AES-GCM/ChaCha20-Poly1305/AES-CBC ke penyedia " +
                "server"
        }
        return null
    }

    /** State satu percobaan connect (anti campur sesi lama). */
    private class Attempt(
        val onLog: (LogLine) -> Unit,
        val provider: OpenVpnHostProvider
    ) {
        val latch = CountDownLatch(1)
        val connected = AtomicBoolean(false)
        val stopRequested = AtomicBoolean(false)
        val sessionEndedNotified = AtomicBoolean(false)
        private val cleanupStarted = AtomicBoolean(false)

        @Volatile
        var session: OpenVpnNative.Session? = null

        @Volatile
        var failureReason: String? = null

        @Volatile
        var lastEvent: String? = null

        /** DECRYPT_ERROR beruntun sesi ini (fail-fast). */
        val decryptErrors = java.util.concurrent.atomic.AtomicInteger(0)

        /** KEEPALIVE_TIMEOUT beruntun sesi ini (fail-fast). */
        val keepaliveTimeouts =
            java.util.concurrent.atomic.AtomicInteger(0)

        fun failBeforeConnected(reason: String) {
            if (failureReason == null) failureReason = reason
            latch.countDown()
        }

        private val diagnosticsStarted = AtomicBoolean(false)

        /**
         * v0.3.17: statistik TUN vs transport tiap 5 detik
         * sesudah CONNECTED, berhenti saat stop/sesi akhir.
         * Menjawab download 0: transport masuk diam atau
         * TUN masuk yang diam.
         */
        fun startStatsDiagnostics() {
            if (!diagnosticsStarted.compareAndSet(false, true)) {
                return
            }
            Thread {
                while (!stopRequested.get() &&
                    !sessionEndedNotified.get()
                ) {
                    try {
                        Thread.sleep(5_000)
                    } catch (_: InterruptedException) {
                        break
                    }
                    if (stopRequested.get() ||
                        sessionEndedNotified.get()
                    ) {
                        break
                    }
                    val stats = try {
                        session?.stats()
                    } catch (_: Throwable) {
                        null
                    } ?: continue
                    onLog(
                        LogLine(
                            OpenVpnDiagnostics.statsLine(
                                tunBytesIn = stats.tunBytesIn,
                                tunBytesOut = stats.tunBytesOut,
                                transportBytesIn =
                                    stats.transportBytesIn,
                                transportBytesOut =
                                    stats.transportBytesOut,
                                lastPacketReceivedMs =
                                    stats.lastPacketReceivedMs,
                                nowMs = System.currentTimeMillis(),
                                tunErrorsIn = stats.tunErrorsIn,
                                tunErrorsOut = stats.tunErrorsOut
                            ),
                            LogKind.NORMAL
                        )
                    )
                }
            }.apply {
                isDaemon = true
                name = "luwak-openvpn-diagnostik"
            }.start()
        }

        fun notifySessionEnded(reason: String) {
            if (stopRequested.get()) return
            if (sessionEndedNotified.compareAndSet(false, true)) {
                provider.onOpenVpnSessionEnded(reason)
            }
        }

        /** Destroy sesi native sekali saja, di thread latar. */
        fun cleanupAsync() {
            if (!cleanupStarted.compareAndSet(false, true)) return
            val currentSession = session ?: return
            Thread {
                try {
                    currentSession.destroy()
                } catch (_: Throwable) {
                    // Destroy gagal tidak boleh menjatuhkan app;
                    // sesi native yatim dibersihkan proses.
                }
            }.apply {
                isDaemon = true
                name = "luwak-openvpn-destroy"
            }.start()
        }
    }

    /**
     * Adapter OpenVpnHost (ByteArray JNI) -> Attempt +
     * OpenVpnTunHost service. Semua callback dari thread
     * connect native.
     */
    private class HostAdapter(
        private val attempt: Attempt,
        private val tunHost: OpenVpnTunHost
    ) : OpenVpnHost {

        private fun text(bytes: ByteArray): String =
            String(bytes, Charsets.UTF_8)

        override fun onEvent(
            error: Boolean,
            fatal: Boolean,
            name: ByteArray,
            info: ByteArray
        ) {
            val eventName = text(name).trim()
            val eventInfo = text(info).trim()
            attempt.lastEvent = eventName
            val detail = if (eventInfo.isNotBlank()) {
                ": ${eventInfo.take(300)}"
            } else {
                ""
            }
            attempt.onLog(
                LogLine(
                    "OpenVPN event: $eventName$detail",
                    if (error || fatal) LogKind.PINK else LogKind.CYAN
                )
            )
            when {
                eventName == "CONNECTED" -> {
                    if (attempt.connected.compareAndSet(false, true)) {
                        logConnectionInfo()
                        attempt.startStatsDiagnostics()
                        attempt.latch.countDown()
                    } else {
                        attempt.onLog(
                            LogLine(
                                "OpenVPN: terhubung lagi sesudah reconnect",
                                LogKind.CYAN
                            )
                        )
                        if (!attempt.stopRequested.get()) {
                            attempt.provider.onOpenVpnReconnected()
                        }
                    }
                }
                eventName == "RECONNECTING" ||
                    eventName == "CLIENT_RESTART" -> {
                    if (attempt.connected.get() &&
                        !attempt.stopRequested.get()
                    ) {
                        attempt.provider.onOpenVpnReconnecting()
                    }
                }
                eventName == "DYNAMIC_CHALLENGE" -> {
                    // Core menunggu jawaban challenge yang UI-nya
                    // belum ada: berhenti jujur, jangan menggantung.
                    val reason = "OpenVPN: server meminta dynamic " +
                        "challenge — UI challenge belum ada$detail"
                    if (attempt.connected.get()) {
                        attempt.session?.stop()
                        attempt.notifySessionEnded(reason)
                    } else {
                        attempt.failBeforeConnected(reason)
                        attempt.session?.stop()
                    }
                }
                fatal -> {
                    val reason = "OpenVPN: $eventName$detail"
                    if (attempt.connected.get()) {
                        attempt.notifySessionEnded(reason)
                    } else {
                        attempt.failBeforeConnected(reason)
                    }
                }
                eventName == "DISCONNECTED" -> {
                    if (attempt.connected.get()) {
                        attempt.notifySessionEnded(
                            "OpenVPN: DISCONNECTED$detail"
                        )
                    } else if (!attempt.stopRequested.get()) {
                        attempt.failBeforeConnected(
                            "OpenVPN: DISCONNECTED sebelum CONNECTED$detail"
                        )
                    }
                }
            }
        }

        private fun logConnectionInfo() {
            val info = attempt.session?.connectionInfo() ?: return
            if (!info.defined) return
            attempt.onLog(
                LogLine(
                    "OpenVPN terhubung: server " +
                        "${info.serverHost}:${info.serverPort} " +
                        "${info.serverProto}" +
                        (if (info.serverIp.isNotBlank()) {
                            " (${info.serverIp})"
                        } else {
                            ""
                        }) +
                        " • IP VPN " +
                        listOf(info.vpnIp4, info.vpnIp6)
                            .filter { it.isNotBlank() }
                            .joinToString(" / ")
                            .ifBlank { "—" } +
                        (if (info.vpnMtu.isNotBlank()) {
                            " • MTU ${info.vpnMtu}"
                        } else {
                            ""
                        }),
                    LogKind.CYAN
                )
            )
        }

        override fun onLog(text: ByteArray) {
            try {
                onLogGuarded(text)
            } catch (e: Throwable) {
                // Callback native tidak boleh menjatuhkan app
                // (bukti HP 2026-12-29 aplikasi keluar sendiri
                // sesudah putus; sebab belum terbukti).
                runCatching {
                    attempt.onLog(
                        LogLine(
                            "OpenVPN diagnostik: callback log " +
                                "gagal (${e.javaClass.simpleName}) " +
                                "— sesi diteruskan",
                            LogKind.PINK
                        )
                    )
                }
            }
        }

        private fun onLogGuarded(text: ByteArray) {
            // Log core bisa multi-baris; pecah supaya tab LOG
            // tetap satu baris per entri. Tanpa isi profil/
            // kredensial — core tidak me-log itu.
            for (line in text(text).lineSequence()) {
                val trimmed = line.trim()
                if (trimmed.isNotEmpty()) {
                    attempt.onLog(
                        LogLine("OpenVPN: ${trimmed.take(400)}", LogKind.NORMAL)
                    )
                    // Nilai ping push tertutup sanitizer di
                    // baris OPTIONS; sebut ulang bentuk yang
                    // lolos sanitizer (v0.3.17 diagnostik).
                    OpenVpnDiagnostics.pingPushSec(trimmed)?.let {
                        attempt.onLog(
                            LogLine(
                                "OpenVPN diagnostik: ping push " +
                                    "$it detik",
                                LogKind.CYAN
                            )
                        )
                    }
                    OpenVpnDiagnostics
                        .pingRestartPushSec(trimmed)?.let {
                            attempt.onLog(
                                LogLine(
                                    "OpenVPN diagnostik: " +
                                        "ping-restart push " +
                                        "$it detik",
                                    LogKind.CYAN
                                )
                            )
                        }
                    failFastOnBrokenDataChannel(trimmed)
                }
            }
        }

        /**
         * Bukti HP 2026-12-28: DECRYPT_ERROR seketika
         * sesudah CONNECTED (TCP) dan KEEPALIVE_TIMEOUT
         * berulang download 0 (UDP) membuat core reconnect
         * tanpa henti ke server yang sama. Berhenti jujur
         * sesudah batas kecil supaya user bisa ganti
         * server, bukan banjir reconnect/log.
         */
        private fun failFastOnBrokenDataChannel(line: String) {
            if (attempt.stopRequested.get()) return
            val reason = when {
                line.contains("DECRYPT_ERROR") &&
                    attempt.decryptErrors.incrementAndGet() >= 2 ->
                    "OpenVPN: DECRYPT_ERROR berulang — data " +
                        "channel server tidak bisa didekripsi, " +
                        "berhenti mencoba server ini; coba " +
                        "server/profil lain"
                line.contains("KEEPALIVE_TIMEOUT") &&
                    attempt.keepaliveTimeouts.incrementAndGet() >= 3 ->
                    "OpenVPN: KEEPALIVE_TIMEOUT berulang — " +
                        "server tidak mengembalikan trafik, " +
                        "berhenti mencoba server ini; coba " +
                        "server/profil lain"
                else -> return
            }
            attempt.onLog(LogLine(reason, LogKind.PINK))
            attempt.session?.stop()
            if (attempt.connected.get()) {
                attempt.notifySessionEnded(reason)
            } else {
                attempt.failBeforeConnected(reason)
            }
        }

        override fun onAccEvent(protocol: ByteArray, payload: ByteArray) {
            attempt.onLog(
                LogLine(
                    "OpenVPN pesan server (${text(protocol).trim()}): " +
                        text(payload).trim().take(200),
                    LogKind.NORMAL
                )
            )
        }

        override fun onExternalPkiCertRequest(alias: ByteArray): ByteArray? {
            attempt.onLog(
                LogLine(
                    "OpenVPN: External PKI diminta core — belum " +
                        "didukung (cert/key Keystore), gagal jujur",
                    LogKind.PINK
                )
            )
            return null
        }

        override fun onExternalPkiSignRequest(
            alias: ByteArray,
            algorithm: ByteArray,
            hashAlg: ByteArray,
            saltLen: ByteArray
        ): ByteArray? {
            attempt.onLog(
                LogLine(
                    "OpenVPN: tanda tangan External PKI diminta " +
                        "core — belum didukung, gagal jujur",
                    LogKind.PINK
                )
            )
            return null
        }

        override fun onConnectFinished(
            error: Boolean,
            status: ByteArray,
            message: ByteArray
        ) {
            val statusText = text(status).trim()
            val messageText = text(message).trim()
            val detail = listOf(statusText, messageText)
                .filter { it.isNotBlank() }
                .joinToString(" — ")
            if (!attempt.connected.get()) {
                if (!attempt.stopRequested.get()) {
                    attempt.failBeforeConnected(
                        "OpenVPN: connect berakhir sebelum " +
                            "CONNECTED" +
                            if (detail.isNotBlank()) ": $detail" else ""
                    )
                } else {
                    attempt.latch.countDown()
                }
            } else if (!attempt.stopRequested.get()) {
                attempt.notifySessionEnded(
                    "OpenVPN: sesi berakhir" +
                        if (detail.isNotBlank()) ": $detail" else ""
                )
            }
            // Sesi selesai: destroy di thread latar (callback
            // ini berjalan di thread connect native itu sendiri,
            // join dari sini akan deadlock).
            attempt.cleanupAsync()
        }

        override fun socketProtect(
            fd: Int,
            remote: ByteArray,
            ipv6: Boolean
        ): Boolean = tunHost.socketProtect(fd, text(remote), ipv6)

        override fun tunNew(): Boolean = tunHost.tunNew()
        override fun tunSetLayer(layer: Int): Boolean =
            tunHost.tunSetLayer(layer)

        override fun tunSetRemoteAddress(
            address: ByteArray,
            ipv6: Boolean
        ): Boolean = tunHost.tunSetRemoteAddress(text(address), ipv6)

        override fun tunAddAddress(
            address: ByteArray,
            prefixLength: Int,
            gateway: ByteArray,
            ipv6: Boolean,
            net30: Boolean
        ): Boolean = tunHost.tunAddAddress(
            text(address), prefixLength, text(gateway), ipv6, net30
        )

        override fun tunSetRouteMetricDefault(metric: Int): Boolean =
            tunHost.tunSetRouteMetricDefault(metric)

        override fun tunRerouteGw(
            ipv4: Boolean,
            ipv6: Boolean,
            flags: Int
        ): Boolean = tunHost.tunRerouteGw(ipv4, ipv6, flags)

        override fun tunAddRoute(
            address: ByteArray,
            prefixLength: Int,
            metric: Int,
            ipv6: Boolean
        ): Boolean = tunHost.tunAddRoute(
            text(address), prefixLength, metric, ipv6
        )

        override fun tunExcludeRoute(
            address: ByteArray,
            prefixLength: Int,
            metric: Int,
            ipv6: Boolean
        ): Boolean = tunHost.tunExcludeRoute(
            text(address), prefixLength, metric, ipv6
        )

        override fun tunSetDnsOptions(
            servers: Array<ByteArray>,
            ports: IntArray,
            searchDomains: Array<ByteArray>
        ): Boolean = tunHost.tunSetDnsOptions(
            servers.map { text(it) },
            ports.toList(),
            searchDomains.map { text(it) }
        )

        override fun tunSetMtu(mtu: Int): Boolean = tunHost.tunSetMtu(mtu)

        override fun tunSetSessionName(name: ByteArray): Boolean =
            tunHost.tunSetSessionName(text(name))

        override fun tunAddProxyBypass(host: ByteArray): Boolean =
            tunHost.tunAddProxyBypass(text(host))

        override fun tunSetProxyAutoConfigUrl(url: ByteArray): Boolean =
            tunHost.tunSetProxyAutoConfigUrl(text(url))

        override fun tunSetProxyHttp(host: ByteArray, port: Int): Boolean =
            tunHost.tunSetProxyHttp(text(host), port)

        override fun tunSetProxyHttps(host: ByteArray, port: Int): Boolean =
            tunHost.tunSetProxyHttps(text(host), port)

        override fun tunAddWinsServer(address: ByteArray): Boolean =
            tunHost.tunAddWinsServer(text(address))

        override fun tunSetAllowFamily(af: Int, allow: Boolean): Boolean =
            tunHost.tunSetAllowFamily(af, allow)

        override fun tunSetAllowLocalDns(allow: Boolean): Boolean =
            tunHost.tunSetAllowLocalDns(allow)

        override fun tunPersist(): Boolean = tunHost.tunPersist()

        override fun tunGetLocalNetworks(ipv6: Boolean): Array<ByteArray> =
            tunHost.tunGetLocalNetworks(ipv6)
                .map { it.toByteArray(Charsets.UTF_8) }
                .toTypedArray()

        override fun tunEstablishLite() = tunHost.tunEstablishLite()
        override fun tunEstablish(): Int = tunHost.tunEstablish()

        override fun tunTeardown(disconnect: Boolean) =
            tunHost.tunTeardown(disconnect)
    }

    private companion object {
        /** Batas menunggu event CONNECTED pertama. */
        const val CONNECT_TIMEOUT_MS = 90_000L

        /** Irisan tunggu latch supaya stop flag cepat terasa. */
        const val WAIT_SLICE_MS = 250L
    }
}
