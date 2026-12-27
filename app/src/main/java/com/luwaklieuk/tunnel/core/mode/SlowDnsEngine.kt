package com.luwaklieuk.tunnel.core.mode

import android.content.Context
import android.os.Build
import com.jcraft.jsch.SocketFactory
import com.luwaklieuk.tunnel.core.LogKind
import com.luwaklieuk.tunnel.core.LogLine
import com.luwaklieuk.tunnel.core.SlowDnsRecord
import com.luwaklieuk.tunnel.core.SlowDnsType
import com.luwaklieuk.tunnel.core.SshMode
import com.luwaklieuk.tunnel.core.config.LuwakConfig
import com.luwaklieuk.tunnel.core.config.SlowDnsV2Ray
import com.luwaklieuk.tunnel.core.ssh.SshTunnelEngine
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.lang.ref.WeakReference
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.Inet4Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.URL
import java.net.HttpURLConnection
import android.util.Base64
import java.util.concurrent.atomic.AtomicInteger

/**
 * Engine SlowDNS — BENERAN, SSH over DNSTT.
 *
 * Client VayDNS (fork dnstt, COPYING CC0 1.0 Universal;
 * 0.2.63 menggantikan dnstt upstream TXT-only supaya
 * record NULL/TXT + fallback Otomatis bisa jalan) tidak
 * punya biner Android resmi, jadi Gradle
 * membangunnya dari source terpin commit saat build
 * (task buildDnstt di app/build.gradle.kts: toolchain Go
 * terpin ukuran + SHA256, cross-compile clang NDK API 24
 * untuk arm64-v8a + armeabi-v7a) dan memaketkannya sebagai
 * jniLibs libdnstt.so. Installer mengekstraknya ke
 * nativeLibraryDir (useLegacyPackaging) — satu-satunya
 * lokasi yang boleh dieksekusi di targetSdk 34.
 *
 * Semantik SlowDNS = SSH over DNSTT, BUKAN SOCKS langsung:
 * dnstt-client membuka listener TCP lokal; sesi Noise/KCP
 * lewat query DNS (UDP ke resolver) baru terbentuk saat ada
 * koneksi TCP masuk, dan server DNSTT meneruskannya ke
 * sshd upstream yang ditentukan SERVER. Karena itu:
 *  - field SSH host/port config hanya info akun/
 *    kompatibilitas impor — engine tidak men-dial alamat
 *    itu, dan log mengatakannya apa adanya;
 *  - username/password SSH tetap wajib (auth ke sshd
 *    upstream lewat tunnel DNS);
 *  - Started HANYA setelah auth SSH berhasil dan SOCKS5
 *    lokal jalan. Listener dnstt yang terbuka BUKAN bukti
 *    tunnel tersambung.
 *
 * Resolver UDP/DoH/DoT: client terpin mendukung
 * -udp ADDR / -dot ADDR / -doh URL, ketiganya
 * disambungkan apa adanya. Record (0.2.63):
 * -record-type txt/null; -dnstt-compat = framing
 * upstream dan memaksa TXT. Otomatis mencoba berurutan
 * TXT-compat -> NULL -> TXT framing VayDNS, tiap
 * percobaan batas waktu sendiri, berhenti di yang auth;
 * log menyebut tiap percobaan. NULL/TXT eksplisit satu
 * percobaan apa adanya (TXT = compat).
 * Hostname resolver diresolusi LuwakVpnService sebelum TUN
 * naik untuk pengecualian route; nilai yang diumpan ke
 * dnstt tetap hostname/URL asli (verifikasi TLS DoH/DoT).
 * Kecepatan lambat itu wajar untuk tunnel DNS.
 *
 * Loop TUN: socket UDP proses anak tidak bisa di-protect()
 * dari Kotlin, jadi LuwakVpnService mengecualikan IP
 * resolver dari route TUN (prefix splitting, pola yang
 * sama seperti Hysteria2). Socket SSH internal menuju
 * 127.0.0.1 listener lokal, tidak masuk TUN.
 *
 * Password SSH tidak pernah masuk argv/log subprocess:
 * argv hanya -udp, -pubkey (public key bukan rahasia),
 * nameserver, dan alamat listener lokal.
 */
class SlowDnsEngine : BaseTunnelEngine() {

    override val modeName = "SlowDNS"

    @Volatile
    private var appContext: Context? = null

    /**
     * Context service (untuk protect() runner SSH internal).
     * WeakReference: engine singleton tidak menahan service
     * yang sudah mati (pola SshTunnelEngine).
     */
    @Volatile
    private var serviceContextRef: WeakReference<Context>? = null

    /** Runner SSH internal (JSch + SOCKS5) di atas listener dnstt. */
    private val sshEngine = SlowDnsSshEngine()

    /**
     * Keadaan satu proses dnstt-client. isAlive()/
     * destroyForcibly() baru ada API 26, minSdk 24 — status
     * hidup/mati dilacak watcher thread di waitFor() klasik
     * (pola Hysteria2Engine).
     */
    private class ProcState(val proc: Process) {
        @Volatile var exited: Boolean = false
        @Volatile var exitCode: Int? = null
    }

    @Volatile
    private var state: ProcState? = null

    /** Baris output terakhir proses (untuk pesan Failed). */
    private val lastLines = ArrayDeque<String>()

    /**
     * Generasi start/stop: stop() dari thread lain (batal
     * saat CONNECTING) menaikkan generasi, start() yang
     * sedang berjalan melihat generasinya basi dan
     * membersihkan miliknya sendiri alih-alih Started.
     */
    private val generation = AtomicInteger(0)

    /** User membatalkan (stop dari luar): fallback berhenti. */
    @Volatile
    private var stopRequested: Boolean = false

    /**
     * Satu percobaan record/framing SlowDNS.
     * recordArg = nilai -record-type; compat = flag
     * -dnstt-compat (framing upstream, memaksa TXT).
     */
    class RecordAttempt(
        val label: String,
        val recordArg: String,
        val compat: Boolean,
        /** Batas MTU profil hemat; null = ikut konfig. */
        val mtuCap: Int? = null,
        /** Batas query/detik (-rps); null = tanpa batas. */
        val rps: Int? = null,
        /** -queue-size; null = default client terpin. */
        val queueSize: Int? = null,
        /** -kcp-window-size; null = default client terpin. */
        val kcpWindowSize: Int? = null,
        /** Override transport percobaan ini (rotasi
         * Otomatis resolver default); null = ikut konfig. */
        val resolverTypeOverride: SlowDnsType? = null,
        val resolverOverride: String? = null,
        /** Query UDP langsung ke IP nameserver
         * (authoritative), melewati resolver rekursif. */
        val directNameserver: Boolean = false,
        /** -max-qname-len eksplisit; null = dari MTU. */
        val maxQnameLenOverride: Int? = null,
        /** -edns-limit; null = default client 4096,
         * 0 = tanpa record OPT EDNS sama sekali. */
        val ednsLimit: Int? = null,
        /** DNS lewat TCP polos (-tcp client terpin
         * hasil patch lokal) ke IP authoritative. */
        val dnsTcp: Boolean = false
    ) {
        fun direct(tcp: Boolean = false): RecordAttempt =
            RecordAttempt(
                label + " langsung NS" +
                    if (tcp) " TCP" else "",
                recordArg, compat,
                mtuCap = mtuCap, rps = rps,
                queueSize = queueSize,
                kcpWindowSize = kcpWindowSize,
                directNameserver = true,
                maxQnameLenOverride = maxQnameLenOverride,
                ednsLimit = ednsLimit,
                dnsTcp = tcp
            )
    }

    object Attempts {
        // 0.2.87 audit diff VayDNS compat vs client klasik
        // (dnstt v1.20240513, commit 82fb0a6 di histori
        // fork): encoding qname, Noise NK + prologue,
        // smux v2, dan parameter KCP compat IDENTIK.
        // Beda terbukti ada di transport UDP: klasik satu
        // socket bersama tanpa deadline respons, VayDNS
        // default socket baru per query + deadline 500ms
        // (DefaultUDPResponseTimeout) — respons server
        // lewat resolver rekursif (qname unik, tidak bisa
        // cache) gampang lewat 500ms lalu dibuang diam-
        // diam, handshake tidak pernah selesai. Karena
        // itu resolver UDP selalu memakai
        // -udp-shared-socket (transport klasik persis),
        // dan percobaan pertama profil klasik persis:
        // MTU penuh qname 253, tanpa batas rate.
        // 0.2.88 koreksi audit 0.2.87: QueueSize klasik
        // turbotunnel = 512 dan window KCP klasik =
        // QueueSize/2 = 256 (bukan 128/64 seperti yang
        // terpasang di 0.2.87 — angka itu kebalik).
        // Tes HP 0.2.87 socket bersama tetap timeout +
        // forged SERVFAIL, jadi profil klasik persis
        // belum pernah benar-benar terpasang.
        // 0.2.91 profil referensi dari config contoh
        // struktur saja (tanpa kredensial/host/kunci):
        // handling direct, resolver publik 1.1.1.1,
        // kcpWindow 512, qnameLimit 255 (wire DNS
        // maksimum; client terpin memotong ke 253),
        // ednsLimit 0 (tanpa OPT), sessions 1 (satu
        // proses/sesi client), autoCalibrate mati
        // (parameter tetap, bukan kalibrasi otomatis).
        // Beda nyata dari profil klasik kita: resolver
        // 1.1.1.1 belum dicoba dengan profil klasik,
        // KCP 512 vs 256, dan EDNS 4096 hardcoded
        // client terpin vs 0. Hanya untuk resolver
        // default supaya pilihan eksplisit user tidak
        // ditimpa; fallback lama tetap sesudahnya.
        val TXT_REFERENSI = RecordAttempt(
            "TXT referensi (compat)", "txt", true,
            queueSize = 512, kcpWindowSize = 512,
            resolverTypeOverride = SlowDnsType.UDP,
            resolverOverride = "1.1.1.1:53",
            maxQnameLenOverride = 253,
            ednsLimit = 0
        )
        val TXT_KLASIK = RecordAttempt(
            "TXT klasik (compat)", "txt", true,
            queueSize = 512, kcpWindowSize = 256
        )
        // 0.2.88 rotasi transport: resolver default UDP
        // bisa dicegat/dialihkan jaringan (forged
        // SERVFAIL di log HP), fallback record lewat
        // UDP yang sama tidak menolong. Percobaan kedua
        // Otomatis khusus resolver default: profil
        // klasik yang sama lewat DoH publik. Resolver
        // eksplisit pilihan user tidak dirotasi.
        val TXT_KLASIK_DOH = RecordAttempt(
            "TXT klasik DoH (compat)", "txt", true,
            queueSize = 512, kcpWindowSize = 256,
            resolverTypeOverride = SlowDnsType.DOH,
            resolverOverride =
                "https://dns.google/dns-query"
        )
        // 0.2.80 profil compat hemat: TXT compat qname
        // pendek (MTU maks 64) + rate query dibatasi,
        // supaya resolver/operator tidak membuang query
        // handshake. Tetap sebagai percobaan kedua.
        // 0.2.90: tes HP 0.2.89 — UDP rekursif klasik
        // timeout dan DoH klasik juga timeout dengan
        // forged SERVFAIL. Artinya query lewat resolver
        // rekursif tidak sampai/dijawab authoritative.
        // Percobaan yang belum pernah dicoba: query UDP
        // langsung ke IP nameserver itu sendiri
        // (authoritative dnstt-server dengar di UDP 53),
        // melewati rekursi sepenuhnya. Ditaruh kedua
        // sesudah klasik rekursif karena untuk kuota
        // nol operator, resolver publik lebih mungkin
        // diizinkan daripada IP server acak.
        val TXT_LANGSUNG_NS = RecordAttempt(
            "TXT langsung NS (compat)", "txt", true,
            queueSize = 512, kcpWindowSize = 256,
            directNameserver = true
        )
        val TXT_HEMAT = RecordAttempt(
            "TXT hemat (compat)", "txt", true,
            mtuCap = 64, rps = 25,
            queueSize = 128, kcpWindowSize = 64
        )
        val NULL_VAYDNS = RecordAttempt("NULL", "null", false)
        // 0.2.99 audit wire: client terpin mendukung
        // record downstream cname/a/aaaa/mx/ns/srv/caa
        // selain txt/null — belum pernah dicoba, padahal
        // TXT/NULL timeout di semua resolver/transport
        // sedangkan referensi Otomatis CONNECTED.
        // Record server menentukan yang dijawab; kemas
        // semua yang belum tereliminasi dalam satu build.
        val CNAME_VAYDNS = RecordAttempt("CNAME", "cname", false)
        val A_VAYDNS = RecordAttempt("A", "a", false)
        val AAAA_VAYDNS = RecordAttempt("AAAA", "aaaa", false)
        val MX_VAYDNS = RecordAttempt("MX", "mx", false)
        val NS_VAYDNS = RecordAttempt("NS", "ns", false)
        val SRV_VAYDNS = RecordAttempt("SRV", "srv", false)
        val CAA_VAYDNS = RecordAttempt("CAA", "caa", false)
        val RECORD_BARU = listOf(
            CNAME_VAYDNS, A_VAYDNS, AAAA_VAYDNS, MX_VAYDNS,
            NS_VAYDNS, SRV_VAYDNS, CAA_VAYDNS
        )
        // 0.3.1: direct authoritative record selain TXT
        // + DNS TCP. Bukti 2026-12-27: direct TXT tidak
        // kena NXDOMAIN tapi timeout; record lain via
        // resolver NXDOMAIN. Urutan: direct UDP record
        // paling mungkin, lalu direct TCP, lalu sisa
        // direct, baru fallback rekursif lama.
        val DIRECT_BARU = listOf(
            TXT_LANGSUNG_NS,
            NULL_VAYDNS.direct(),
            CNAME_VAYDNS.direct(),
            A_VAYDNS.direct(),
            TXT_LANGSUNG_NS.direct(tcp = true),
            NULL_VAYDNS.direct(tcp = true),
            CNAME_VAYDNS.direct(tcp = true),
            AAAA_VAYDNS.direct(),
            MX_VAYDNS.direct(),
            NS_VAYDNS.direct(),
            SRV_VAYDNS.direct(),
            CAA_VAYDNS.direct()
        )
        val TXT_VAYDNS = RecordAttempt("TXT (alternatif)", "txt", false)
        // 0.2.97: kontrol sesi sama 2026-12-27 — referensi
        // Otomatis+8.8.8.8 CONNECTED 3 detik, semua TXT
        // compat kita timeout (termasuk 8.8.8.8, DoH,
        // hemat, langsung NS). Record yang dipakai
        // Otomatis referensi tidak terlihat; NULL belum
        // pernah benar-benar teruji (selalu terakhir,
        // 40 dtk x6 habis duluan). NULL naik pertama,
        // lalu TXT compat qname pendek (query kecil,
        // EDNS 0) — dua hipotesis yang belum tereliminasi.
        val TXT_QNAME_PENDEK = RecordAttempt(
            "TXT qname pendek (compat)", "txt", true,
            queueSize = 512, kcpWindowSize = 512,
            maxQnameLenOverride = 160,
            ednsLimit = 0
        )

        /**
         * Urutan percobaan per pilihan record konfig.
         * [defaultResolver] = resolver UDP default
         * (kosong/8.8.8.8:53): Otomatis menyisipkan
         * rotasi DoH sesudah klasik UDP.
         */
        fun forRecord(
            record: SlowDnsRecord,
            defaultResolver: Boolean = false,
            encryptedResolver: Boolean = false
        ): List<RecordAttempt> =
            when (record) {
                // Klasik dulu, (DoH bila resolver
                // default), hemat, alternatif, NULL
                // terakhir (NULL hanya server VayDNS;
                // server klasik tidak menjawabnya).
                SlowDnsRecord.AUTO -> if (defaultResolver) {
                    DIRECT_BARU + listOf(
                        TXT_QNAME_PENDEK,
                        TXT_REFERENSI,
                        TXT_KLASIK,
                        TXT_KLASIK_DOH, TXT_HEMAT,
                        TXT_VAYDNS
                    )
                } else if (encryptedResolver) {
                    // 0.2.98 audit DoT: argumen -dot
                    // host:853 benar dan client terpin
                    // memang TLS; label "forged" client
                    // hanya RCODE non-NOERROR dari
                    // resolver. NULL via Google DoT
                    // dijawab NXDOMAIN (tes HP), jadi
                    // TXT compat dulu. Langsung NS
                    // DIBUANG di sini: ia menimpa DoT/
                    // DoH eksplisit jadi UDP polos.
                    RECORD_BARU + listOf(
                        TXT_KLASIK, TXT_QNAME_PENDEK,
                        TXT_HEMAT, NULL_VAYDNS,
                        TXT_VAYDNS
                    )
                } else {
                    DIRECT_BARU + listOf(
                        TXT_QNAME_PENDEK,
                        TXT_KLASIK,
                        TXT_HEMAT, TXT_VAYDNS
                    )
                }
                SlowDnsRecord.NULL -> listOf(NULL_VAYDNS)
                // TXT eksplisit = klasik lalu hemat,
                // keduanya record TXT compat. Resolver
                // default: profil referensi dulu.
                SlowDnsRecord.TXT -> if (defaultResolver) {
                    listOf(TXT_REFERENSI, TXT_KLASIK, TXT_HEMAT)
                } else {
                    listOf(TXT_KLASIK, TXT_HEMAT)
                }
            }
    }

    override fun init(context: Context) {
        appContext = context.applicationContext
        serviceContextRef = WeakReference(context)
        // Teruskan Context service ke runner SSH internal
        // (untuk protect() socket; socket-nya loopback).
        sshEngine.init(context)
    }

    /** Sesi DNSTT yang listener lokalnya siap. */
    class DnsttSession(val localPort: Int, val generation: Int)

    /**
     * Jalankan dnstt-client saja sampai listener lokal
     * siap (0.2.25: dipakai jalur SSH di start() dan
     * tempelan V2Ray di V2RayEngine). Return session to
     * null bila siap, atau null to alasan gagal jujur.
     * Listener siap BUKAN bukti tunnel tersambung — sesi
     * DNS baru terbentuk saat stream pertama masuk.
     */
    fun startDnsttOnly(
        config: LuwakConfig,
        onLog: (LogLine) -> Unit,
        requireSshAccount: Boolean,
        logInitFirst: Boolean,
        attempt: RecordAttempt =
            Attempts.forRecord(config.slowDnsRecord).first()
    ): Pair<DnsttSession?, String?> {
        // Restart bersih: proses + sesi lama tidak boleh
        // memegang listener/SOCKS port saat yang baru mulai.
        // stop() internal ini bukan pembatalan user.
        val wasStopRequested = stopRequested
        stop()
        stopRequested = wasStopRequested
        // stop() membersihkan referensi service runner SSH;
        // pasang lagi supaya protect() tetap tersedia.
        serviceContextRef?.get()?.let { sshEngine.init(it) }
        val myGeneration = generation.get()

        val nameserver = config.dnsttServerName.trim().removeSuffix(".")
        val publicKey = config.dnsttPublicKey.trim().lowercase()
        var resolverType = attempt.resolverTypeOverride
            ?: config.effectiveSlowDnsType
        var resolverRaw = attempt.resolverOverride
            ?: config.effectiveSlowDnsResolver
        if (attempt.directNameserver) {
            // 0.2.92 audit: nameserver DNSTT adalah domain
            // DELEGASI — isinya record NS, bukan A, jadi
            // InetAddress.getAllByName(nameserver) memang
            // gagal IPv4 (terbukti log HP 0.2.90/0.2.91 dua
            // provider berbeda). Yang benar: query record
            // NS domain itu ke resolver publik, ambil host
            // target authoritative-nya, resolusi A target,
            // lalu query tunnel langsung ke IP target:53
            // melewati rekursi (yang terbukti SERVFAIL/
            // timeout). App dikecualikan dari TUN, jadi
            // socket UDP ini lewat jaringan asli.
            val nsIp = resolveAuthoritativeIpv4(nameserver, config.serverHost, onLog)
            if (nsIp == null) {
                val reason = "SlowDNS langsung NS: target " +
                    "authoritative dari record NS tidak " +
                    "teresolusi ke IPv4 — percobaan " +
                    "langsung dilewati"
                onLog(LogLine(reason, LogKind.PINK))
                return null to reason
            }
            resolverType = SlowDnsType.UDP
            resolverRaw = "$nsIp:$DEFAULT_RESOLVER_PORT"
            onLog(
                LogLine(
                    "SlowDNS: query langsung ke IP nameserver " +
                        "$nsIp:$DEFAULT_RESOLVER_PORT " +
                        "(melewati resolver rekursif)",
                    LogKind.CYAN
                )
            )
        }
        // Bentuk resolver per jenis: DoH = URL https, DoT/UDP =
        // host[:port] (port default 853/53). Field lama
        // dnsttUdpDnsHost/Port sudah dilipat ke
        // effectiveSlowDnsResolver oleh model.
        val resolverHost: String
        val resolverPort: Int
        if (resolverType == SlowDnsType.DOH) {
            resolverHost = resolverRaw
            resolverPort = 443
        } else {
            val (h, p) = splitResolverHostPort(resolverRaw)
            resolverHost = h.ifBlank {
                if (resolverType == SlowDnsType.UDP) {
                    DEFAULT_RESOLVER_HOST
                } else {
                    ""
                }
            }
            resolverPort = if (p != 0) {
                p
            } else if (resolverType == SlowDnsType.DOT) {
                DEFAULT_DOT_PORT
            } else {
                DEFAULT_RESOLVER_PORT
            }
        }
        val problem = validate(
            config, nameserver, publicKey, resolverType,
            resolverHost, resolverPort, requireSshAccount
        ) ?: SlowDnsV2Ray.pinnedClientProblem(config)
        if (problem != null) {
            onLog(LogLine("Connection failed: $problem", LogKind.PINK))
            return null to problem
        }

        if (logInitFirst) logInit(config, onLog)
        if (resolverRaw.isBlank() && resolverType == SlowDnsType.UDP) {
            onLog(
                LogLine(
                    "SlowDNS: resolver UDP kosong di konfig — memakai " +
                        "default $DEFAULT_RESOLVER_HOST:$DEFAULT_RESOLVER_PORT",
                    LogKind.PINK
                )
            )
        }
        if (resolverType == SlowDnsType.UDP && !isIpLiteral(resolverHost)) {
            // Service seharusnya sudah meresolusi hostname
            // menjadi IP sebelum TUN naik; kalau sampai sini
            // masih hostname, dnstt-client yang meresolusinya
            // dan itu bisa gagal/loop — katakan apa adanya.
            onLog(
                LogLine(
                    "SlowDNS: resolver '$resolverHost' bukan IP — " +
                        "resolusi diserahkan ke dnstt-client sesudah TUN naik, " +
                        "bisa gagal; isi IP resolver di konfig lebih aman",
                    LogKind.PINK
                )
            )
        }
        onLog(
            LogLine(
                "SlowDNS: " +
                    (if (requireSshAccount) {
                        "SSH over DNSTT"
                    } else {
                        "stream V2Ray over DNSTT"
                    }) +
                    " • nameserver $nameserver • " +
                    "resolver ${resolverType.label} " +
                    (if (resolverType == SlowDnsType.DOH) {
                        resolverHost
                    } else {
                        "$resolverHost:$resolverPort"
                    }) + " • " +
                    "host/port konfig (${config.serverHost}:" +
                    "${config.serverPort}) hanya info akun — tujuan " +
                    "stream ditentukan server DNSTT, bukan di-dial langsung",
                LogKind.CYAN
            )
        )

        val context = appContext ?: run {
            val reason = "SlowDNS engine belum menerima Context (init tidak dipanggil)"
            onLog(LogLine("Connection failed: $reason", LogKind.PINK))
            return null to (reason)
        }
        val binary = File(context.applicationInfo.nativeLibraryDir, "libdnstt.so")
        if (!binary.exists()) {
            val reason = "Biner dnstt-client tidak ada di nativeLibraryDir " +
                "(${binary.absolutePath}) — packaging jniLibs/ABI bermasalah"
            onLog(LogLine("Connection failed: $reason", LogKind.PINK))
            return null to (reason)
        }
        if (!binary.canExecute()) {
            binary.setExecutable(true, true)
            if (!binary.canExecute()) {
                val reason = "Biner dnstt-client tidak bisa dieksekusi " +
                    "(${binary.absolutePath}) — extractNativeLibs/useLegacyPackaging bermasalah"
                onLog(LogLine("Connection failed: $reason", LogKind.PINK))
                return null to (reason)
            }
        }

        val localPort = try {
            ServerSocket().use { probe ->
                probe.bind(InetSocketAddress("127.0.0.1", 0))
                probe.localPort
            }
        } catch (e: Exception) {
            val reason = "SlowDNS: port lokal bebas tidak didapat: " +
                (e.message ?: e.javaClass.simpleName)
            onLog(LogLine("Connection failed: $reason", LogKind.PINK))
            return null to (reason)
        }

        // Flag client VayDNS terpin: -udp ADDR / -dot ADDR /
        // -doh URL, -pubkey, -record-type, -dnstt-compat,
        // -domain, -listen. Satu flag resolver saja.
        val resolverFlag = when {
            attempt.dnsTcp -> "-tcp"
            resolverType == SlowDnsType.DOH -> "-doh"
            resolverType == SlowDnsType.DOT -> "-dot"
            else -> "-udp"
        }
        val resolverArg = when {
            resolverType == SlowDnsType.DOH -> resolverHost
            resolverHost.contains(":") ->
                "[$resolverHost]:$resolverPort"
            else -> "$resolverHost:$resolverPort"
        }
        val proc: Process = try {
            onLog(
                LogLine(
                    "SlowDNS: menjalankan dnstt-client (subprocess) — " +
                        "transport $resolverFlag port $resolverPort, " +
                        "listener lokal 127.0.0.1:$localPort...",
                    LogKind.NORMAL
                )
            )
            val argv = mutableListOf(
                binary.absolutePath,
                resolverFlag, resolverArg,
                "-pubkey", publicKey,
                "-record-type", attempt.recordArg
            )
            val effectiveMtuRequest = when {
                attempt.mtuCap == null -> config.slowDnsMtu
                config.slowDnsMtu > 0 ->
                    minOf(config.slowDnsMtu, attempt.mtuCap)
                else -> attempt.mtuCap
            }
            val maxQnameLen = attempt.maxQnameLenOverride
                ?: maxQnameLenForMtu(
                    nameserver, effectiveMtuRequest, attempt.compat
                )
            if (maxQnameLen != null) {
                argv.add("-max-qname-len")
                argv.add(maxQnameLen.toString())
            }
            if (attempt.rps != null) {
                argv.add("-rps")
                argv.add(attempt.rps.toString())
            }
            if (attempt.queueSize != null) {
                argv.add("-queue-size")
                argv.add(attempt.queueSize.toString())
            }
            if (attempt.kcpWindowSize != null) {
                argv.add("-kcp-window-size")
                argv.add(attempt.kcpWindowSize.toString())
            }
            if (attempt.ednsLimit != null) {
                argv.add("-edns-limit")
                argv.add(attempt.ednsLimit.toString())
            }
            // 0.2.87: transport UDP klasik — satu socket
            // bersama tanpa deadline 500ms per query
            // (lihat audit di Attempts). DoH/DoT tidak
            // punya flag ini.
            if (resolverType == SlowDnsType.UDP &&
                !attempt.dnsTcp
            ) {
                argv.add("-udp-shared-socket")
            }
            // 0.2.89: DoH/DoT jangan pakai fingerprint
            // uTLS "random" bawaan client — spec acaknya
            // bisa mengiklankan X25519MLKEM768 tanpa
            // keyshare dan handshake mati di
            // HelloRetryRequest (lihat UTLS_DISTRIBUTION).
            if (resolverType != SlowDnsType.UDP &&
                !attempt.dnsTcp
            ) {
                argv.add("-utls")
                argv.add(UTLS_DISTRIBUTION)
            }
            if (attempt.compat) argv.add("-dnstt-compat")
            argv.add("-domain")
            argv.add(nameserver)
            argv.add("-listen")
            argv.add("127.0.0.1:$localPort")
            onLog(
                LogLine(
                    "SlowDNS: record ${attempt.label} • resolver " +
                        "${resolverType.label}" +
                        if (effectiveMtuRequest > 0) {
                            " • MTU diminta $effectiveMtuRequest" +
                                " • max-qname-len $maxQnameLen" +
                                " (MTU efektif di log client)"
                        } else {
                            " • MTU otomatis"
                        } +
                        if (attempt.rps != null) {
                            " • profil hemat rps ${attempt.rps}"
                        } else {
                            ""
                        } +
                        if (resolverType == SlowDnsType.UDP) {
                            " • socket UDP bersama (klasik)"
                        } else {
                            ""
                        } +
                        if (attempt.ednsLimit != null) {
                            " • EDNS ${attempt.ednsLimit}" +
                                " • KCP ${attempt.kcpWindowSize}" +
                                " • qname $maxQnameLen" +
                                " • satu sesi"
                        } else {
                            ""
                        },
                    LogKind.NORMAL
                )
            )
            ProcessBuilder(argv)
                .directory(context.filesDir)
                .redirectErrorStream(true)
                .apply { environment()["HOME"] = context.filesDir.absolutePath }
                .start()
        } catch (e: Exception) {
            val reason = "dnstt-client gagal dijalankan: " +
                (e.message ?: e.javaClass.simpleName)
            onLog(LogLine("Connection failed: $reason", LogKind.PINK))
            return null to (reason)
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
            name = "luwak-dnstt-watch"
        }.start()
        synchronized(lastLines) { lastLines.clear() }
        startOutputReader(proc, config.sshPassword, onLog)

        // Tunggu listener lokal menerima TCP. Ini HANYA
        // membuktikan proses hidup dan listener terbuka —
        // sesi DNS-nya sendiri baru terbentuk saat SSH
        // connect, dan auth SSH di bawah yang membuktikan
        // tunnel benar-benar tersambung.
        val listenerProblem = waitForListener(procState, localPort)
        if (listenerProblem != null) {
            cleanupAfterFailure(procState)
            val reason = listenerProblem + dotPortHint(resolverType)
            onLog(LogLine("Connection failed: $reason", LogKind.PINK))
            return null to reason
        }
        if (generation.get() != myGeneration) {
            cleanupAfterFailure(procState)
            val reason = "SlowDNS dibatalkan sebelum SSH connect"
            onLog(LogLine("Connection failed: $reason", LogKind.PINK))
            return null to (reason)
        }
        return DnsttSession(localPort, myGeneration) to null
    }

    /** Hentikan proses DNSTT tempelan (V2Ray). */
    fun stopDnsttOnly() = stop()

    /** Kematian proses DNSTT saja, atau null bila hidup. */
    fun dnsttDeathReason(): String? {
        val procState = state
            ?: return "proses dnstt-client tidak ada lagi"
        if (!procState.exited) return null
        val detail = lastErrorLine()
        return "dnstt-client berhenti " +
            "(exit ${procState.exitCode ?: "?"})" +
            (if (detail != null) ": $detail" else "")
    }

    override fun start(config: LuwakConfig, onLog: (LogLine) -> Unit): EngineResult {
        stopRequested = false
        if (config.sshMode == SshMode.HCR) {
            onLog(
                LogLine(
                    "⚠ HCR di atas SlowDNS biasanya gagal: ujung " +
                        "stream DNSTT adalah SSH, bukan HTTP proxy. " +
                        "Pakai SSH Mode Standard untuk SlowDNS.",
                    LogKind.PINK
                )
            )
        }
        val defaultResolver =
            config.effectiveSlowDnsType == SlowDnsType.UDP &&
                config.effectiveSlowDnsResolver.let {
                    it.isBlank() ||
                        it == "$DEFAULT_RESOLVER_HOST:" +
                            DEFAULT_RESOLVER_PORT ||
                        it == DEFAULT_RESOLVER_HOST
                }
        val attempts = Attempts.forRecord(
            config.slowDnsRecord, defaultResolver,
            encryptedResolver =
                config.effectiveSlowDnsType ==
                    SlowDnsType.DOT ||
                    config.effectiveSlowDnsType ==
                    SlowDnsType.DOH
        )
        val triedLabels = mutableListOf<String>()
        var lastFailure: EngineResult.Failed? = null
        for ((index, attempt) in attempts.withIndex()) {
            if (stopRequested) break
            if (attempts.size > 1) {
                onLog(
                    LogLine(
                        "SlowDNS percobaan ${index + 1}/${attempts.size}: " +
                            "record ${attempt.label}",
                        LogKind.CYAN
                    )
                )
            }
            val (session, dnsttProblem) = startDnsttOnly(
                config, onLog,
                requireSshAccount = true,
                logInitFirst = index == 0,
                attempt = attempt
            )
            if (session == null) {
                // Resolusi IP nameserver gagal hanya
                // membatalkan percobaan langsung NS;
                // percobaan berikutnya tetap jalan.
                if (attempt.directNameserver &&
                    index < attempts.lastIndex
                ) {
                    triedLabels.add(attempt.label)
                    continue
                }
                // Listener/proses/validasi gagal: record lain
                // tidak mengubah sebabnya, jangan berputar.
                return EngineResult.Failed(
                    dnsttProblem ?: "SlowDNS gagal dimulai"
                )
            }
            val localPort = session.localPort
            val myGeneration = session.generation
            val procState = state ?: run {
                val reason = "proses client SlowDNS hilang sesudah listener siap"
                onLog(LogLine("Connection failed: $reason", LogKind.PINK))
                return EngineResult.Failed(reason)
            }
            // Otomatis: tiap percobaan dibatasi sendiri
            // supaya fallback tidak menunggu 120 detik x3.
            // Eksplisit: satu percobaan, timeout penuh.
            sshEngine.attemptTimeoutMs = if (attempts.size > 1) {
                AUTO_ATTEMPT_TIMEOUT_MS
            } else {
                SSH_CONNECT_TIMEOUT_MS
            }
            onLog(
                LogLine(
                    "SlowDNS: listener lokal siap — menghubungkan SSH " +
                        "lewat tunnel DNS (record ${attempt.label}, " +
                        "timeout ${sshEngine.attemptTimeoutMs / 1000} detik)...",
                    LogKind.NORMAL
                )
            )
            if (index == 0 && config.customIp.isNotBlank()) {
                onLog(
                    LogLine(
                        "Custom IP ${config.customIp} tersimpan tapi " +
                            "jalur SlowDNS tidak men-dial TCP ke server " +
                            "— diabaikan",
                        LogKind.PINK
                    )
                )
            }
            val sshConfig = config.copy(
                proxyHost = "",
                proxyPort = 0,
                customIp = "",
                useSlowDns = true
            )
            sshEngine.setSlowDnsListenerPort(localPort)
            triedLabels.add(attempt.label)
            val sshResult = sshEngine.start(sshConfig, onLog)
            if (sshResult is EngineResult.Failed) {
                cleanupAfterFailure(procState)
                lastFailure = sshResult
                val reasonLower = sshResult.reason.lowercase()
                val permanent = stopRequested ||
                    "auth gagal" in reasonLower ||
                    "host key" in reasonLower ||
                    "hostkey" in reasonLower
                val next = attempts.getOrNull(index + 1)
                if (permanent || next == null) {
                    if (stopRequested) {
                        // Batal user menang: tidak ada vonis
                        // server custom untuk batal sendiri.
                        return sshResult
                    }
                    if ("auth gagal" in reasonLower ||
                        "host key" in reasonLower ||
                        "hostkey" in reasonLower
                    ) {
                        // Server menjawab sampai auth/host-key:
                        // sebabnya spesifik, bukan server
                        // tidak menjawab.
                        onLog(
                            LogLine(
                                "SlowDNS gagal: server menjawab " +
                                    "sampai tahap auth/host-key " +
                                    "(record ${attempt.label}) — " +
                                    "periksa akun SSH dan host key, " +
                                    "bukan record/resolver",
                                LogKind.PINK
                            )
                        )
                        return sshResult
                    }
                    // 0.2.65 Batch C: pesan gagal akhir
                    // jujur — 2 baris Panel Log Mini persis
                    // mock + detail hanya Log Lengkap.
                    failureLines(
                        triedLabels,
                        config.effectiveSlowDnsType
                    ).forEach { line ->
                        onLog(LogLine(line, LogKind.PINK))
                    }
                    return sshResult
                }
                onLog(
                    LogLine(
                        "SlowDNS record ${attempt.label} tidak menjawab, " +
                            "mencoba ${next.label}...",
                        LogKind.PINK
                    )
                )
                continue
            }
            if (procState.exited || generation.get() != myGeneration) {
                try { sshEngine.stop() } catch (_: Exception) { }
                cleanupAfterFailure(procState)
                val reason = if (procState.exited) {
                    "client SlowDNS berhenti (exit " +
                        "${procState.exitCode ?: "?"}) saat SSH connect"
                } else {
                    "SlowDNS dibatalkan saat SSH connect"
                }
                onLog(LogLine("Connection failed: $reason", LogKind.PINK))
                return EngineResult.Failed(reason)
            }
            onLog(
                LogLine(
                    "Auth OK • SlowDNS siap, SSH masuk lewat tunnel DNS " +
                        "(record terpilih ${attempt.label}) • " +
                        "SOCKS5 127.0.0.1:${config.socksPort} • " +
                        "kecepatan tunnel DNS memang lambat",
                    LogKind.CYAN
                )
            )
            return EngineResult.Started
        }
        return lastFailure
            ?: EngineResult.Failed("SlowDNS dibatalkan sebelum SSH connect")
    }

    /**
     * Kematian SlowDNS sesudah CONNECTED, dua sumber:
     * proses dnstt-client berhenti, atau sesi SSH internal
     * di atasnya terputus (delegasi deathReason runner).
     */
    override fun deathReason(): String? {
        val procState = state
            ?: return "proses dnstt-client tidak ada lagi"
        if (procState.exited) {
            val detail = lastErrorLine()
            return "dnstt-client berhenti " +
                "(exit ${procState.exitCode ?: "?"})" +
                (if (detail != null) ": $detail" else "")
        }
        return sshEngine.deathReason()
    }

    override fun stop() {
        stopRequested = true
        generation.incrementAndGet()
        try { sshEngine.stop() } catch (_: Exception) { }
        val procState = state
        state = null
        if (procState != null && !procState.exited) {
            procState.proc.destroy()
            // Jangan blokir thread pemanggil (bisa main
            // thread): paksa mati di thread latar bila
            // destroy diabaikan (pola Hysteria2Engine).
            Thread {
                try {
                    val deadline = System.currentTimeMillis() + 2_000
                    while (!procState.exited &&
                        System.currentTimeMillis() < deadline
                    ) {
                        Thread.sleep(100)
                    }
                    if (!procState.exited) destroyForciblyCompat(procState.proc)
                } catch (_: Exception) {
                }
            }.apply {
                isDaemon = true
                name = "luwak-dnstt-stop"
            }.start()
        }
    }

    private fun cleanupAfterFailure(procState: ProcState) {
        if (!procState.exited) {
            destroyForciblyCompat(procState.proc)
        }
        if (state === procState) state = null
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

    /**
     * Poll listener lokal sampai menerima TCP, proses mati,
     * atau timeout. Mengembalikan pesan masalah, atau null
     * bila listener siap. Probe TCP ini memicu dnstt-client
     * membuka stream/sesi DNS untuk koneksi probe itu lalu
     * menutupnya — tidak berbahaya, sesi dipakai ulang SSH.
     */
    private fun waitForListener(procState: ProcState, localPort: Int): String? {
        val deadline = System.currentTimeMillis() + LISTENER_TIMEOUT_MS
        while (System.currentTimeMillis() < deadline) {
            if (procState.exited) {
                // Beri reader sebentar menguras baris terakhir.
                Thread.sleep(200)
                val detail = lastErrorLine()
                return "dnstt-client berhenti (exit " +
                    "${procState.exitCode ?: "?"})" +
                    (if (detail != null) ": $detail" else " tanpa pesan error")
            }
            val accepting = try {
                Socket().use { socket ->
                    socket.connect(InetSocketAddress("127.0.0.1", localPort), 300)
                    true
                }
            } catch (_: Exception) {
                false
            }
            if (accepting) return null
            Thread.sleep(POLL_INTERVAL_MS)
        }
        val detail = lastErrorLine()
        return "listener dnstt lokal 127.0.0.1:$localPort tidak siap " +
            "dalam ${LISTENER_TIMEOUT_MS / 1000} detik" +
            (if (detail != null) " — terakhir: $detail" else "")
    }

    private fun lastErrorLine(): String? {
        synchronized(lastLines) {
            return lastLines.lastOrNull {
                it.contains("error", ignoreCase = true) ||
                    it.contains("fatal", ignoreCase = true) ||
                    it.contains("failed", ignoreCase = true)
            } ?: lastLines.lastOrNull()
        }
    }

    private fun startOutputReader(
        proc: Process,
        sshPassword: String,
        onLog: (LogLine) -> Unit
    ) {
        Thread {
            try {
                proc.inputStream.bufferedReader().useLines { lines ->
                    for (raw in lines) {
                        var line = raw.trim()
                        if (line.isEmpty()) continue
                        // dnstt-client tidak tahu password SSH,
                        // tapi jangan pernah meneruskannya ke
                        // log UI apa pun yang terjadi.
                        if (sshPassword.isNotEmpty()) {
                            line = line.replace(sshPassword, "***")
                        }
                        synchronized(lastLines) {
                            lastLines.addLast(line)
                            while (lastLines.size > MAX_KEPT_LINES) {
                                lastLines.removeFirst()
                            }
                        }
                        val kind = if (
                            line.contains("error", ignoreCase = true) ||
                            line.contains("fatal", ignoreCase = true)
                        ) LogKind.PINK else LogKind.NORMAL
                        onLog(LogLine("DNSTT: $line", kind))
                    }
                }
            } catch (_: Exception) {
                // Stream tertutup saat proses berhenti — normal.
            }
        }.apply {
            isDaemon = true
            name = "luwak-dnstt-log"
        }.start()
    }

    private fun validate(
        config: LuwakConfig,
        nameserver: String,
        publicKey: String,
        resolverType: SlowDnsType,
        resolverHost: String,
        resolverPort: Int,
        requireSshAccount: Boolean = true
    ): String? {
        if (config.proxyHost.isNotBlank()) {
            return "SlowDNS + Proxy Host tidak bisa digabung: " +
                "stream DNSTT sudah menuju server SSH upstream, " +
                "tidak ada jalur dial ke proxy. Kosongkan Proxy " +
                "Host atau matikan metode SlowDNS."
        }
        if (resolverType == SlowDnsType.DOH &&
            !resolverHost.startsWith("https://", ignoreCase = true)
        ) {
            return "SlowDNS DoH: resolver harus URL https " +
                "(mis. https://dns.example/dns-query), bukan " +
                "\"$resolverHost\" — perbaiki resolver atau " +
                "ganti jenis ke UDP/DoT"
        }
        if (resolverType == SlowDnsType.DOT && resolverHost.isBlank()) {
            return "SlowDNS DoT: resolver kosong — isi host:853 " +
                "resolver DoT, atau ganti jenis ke Otomatis/UDP " +
                "untuk default UDP"
        }
        if (!isValidNameserver(nameserver)) {
            return "SlowDNS: nameserver DNSTT tidak valid " +
                "(\"${config.dnsttServerName.trim()}\") — isi domain " +
                "nameserver, mis. t.example.com"
        }
        if (!isValidPublicKey(publicKey)) {
            return "SlowDNS: public key DNSTT harus 64 karakter hex " +
                "(32 byte) — periksa field public key konfig"
        }
        if (resolverHost.any { it.isWhitespace() }) {
            return "SlowDNS: resolver ${resolverType.label} tidak " +
                "valid (\"$resolverHost\") — periksa field resolver"
        }
        if (resolverPort !in 1..65535) {
            return "SlowDNS: port resolver tidak valid " +
                "($resolverPort) — harus 1-65535"
        }
        if (requireSshAccount &&
            (config.sshUsername.isBlank() || config.sshPassword.isBlank())
        ) {
            return "SlowDNS: username/password SSH kosong — SlowDNS " +
                "adalah SSH over DNSTT, akun SSH tetap wajib"
        }
        if (config.slowDnsMtu != 0 &&
            config.slowDnsMtu !in MIN_SLOWDNS_MTU..MAX_SLOWDNS_MTU
        ) {
            return "SlowDNS: MTU ${config.slowDnsMtu} di luar " +
                "$MIN_SLOWDNS_MTU-$MAX_SLOWDNS_MTU — isi 0 " +
                "(otomatis) atau MTU dalam rentang itu"
        }
        if (config.socksPort !in 1..65535) {
            return "SlowDNS: SOCKS port lokal tidak valid (${config.socksPort})"
        }
        return null
    }

    /** Pisah resolver host[:port]; IPv6 boleh [::1]:53 / ::1. */
    private fun splitResolverHostPort(raw: String): Pair<String, Int> {
        val text = raw.trim()
        if (text.startsWith("[")) {
            val close = text.indexOf(']')
            if (close > 0) {
                val host = text.substring(1, close)
                val port = text.substring(close + 1)
                    .removePrefix(":").toIntOrNull() ?: 0
                return host to port
            }
        }
        val colon = text.lastIndexOf(':')
        if (colon > 0 && text.count { it == ':' } == 1) {
            val port = text.substring(colon + 1).toIntOrNull()
            if (port != null) return text.substring(0, colon) to port
        }
        return text.removePrefix("[").removeSuffix("]") to 0
    }

    /** IP literal IPv4/IPv6 (bukan hostname)? */
    private fun isIpLiteral(value: String): Boolean {
        val host = value.removePrefix("[").removeSuffix("]")
        if (host.contains(":")) {
            return host.all {
                it.isDigit() || it in 'a'..'f' || it in 'A'..'F' ||
                    it == ':' || it == '.'
            }
        }
        val octets = host.split('.')
        return octets.size == 4 && octets.all { octet ->
            octet.isNotEmpty() && octet.length <= 3 &&
                octet.all { it.isDigit() } &&
                (octet.toIntOrNull() ?: -1) in 0..255
        }
    }

    companion object {
        /** Resolver default bila config kosong (di-log eksplisit). */
        const val DEFAULT_RESOLVER_HOST = "8.8.8.8"
        const val DEFAULT_RESOLVER_PORT = 53
        const val DEFAULT_DOT_PORT = 853

        /**
         * 0.2.89: distribusi fingerprint uTLS untuk
         * DoH/DoT = default client terpin TANPA
         * "4*random". Tes HP 0.2.88: percobaan DoH
         * kena fingerprint Randomized-ALPN lalu error
         * "tls: CurvePreferences includes unsupported
         * curve" sebelum query terkirim. Sebabnya di
         * source uTLS v1.8.2 terpin: spec acak kadang
         * mengiklankan grup X25519MLKEM768 di
         * supported_groups (peluang 0.71) tanpa
         * keyshare-nya (peluang 0.50); server DoH
         * memilih grup itu lewat HelloRetryRequest,
         * lalu jalur HRR uTLS menolaknya karena
         * curveForCurveID tidak mengenal MLKEM768.
         * Seed acak tetap per proses, jadi semua retry
         * dalam satu percobaan gagal sama. Fingerprint
         * bernama (Firefox/Chrome/iOS) tidak
         * mengiklankan MLKEM768, jadi aman dari jalur
         * itu; bobotnya persis default upstream.
         */
        const val UTLS_DISTRIBUTION =
            "3*Firefox_120,1*Firefox_105,3*Chrome_120," +
                "1*Chrome_102,1*iOS_14,1*iOS_13"

        private const val LISTENER_TIMEOUT_MS = 20_000L

        /** Batas satu percobaan fallback Otomatis. */
        // 0.2.97: 40 dtk x 7 percobaan = varian terakhir
        // tidak pernah teruji dalam jendela trial.
        // Referensi CONNECTED 3 detik; 18 dtk cukup
        // untuk handshake yang benar-benar dijawab.
        private const val AUTO_ATTEMPT_TIMEOUT_MS = 12_000
        private const val POLL_INTERVAL_MS = 250L
        private const val MAX_KEPT_LINES = 20
        const val SSH_CONNECT_TIMEOUT_MS = 120_000

        private val PUBLIC_KEY_REGEX = Regex("^[0-9a-fA-F]{64}$")
        private val NAMESERVER_REGEX = Regex(
            "^[A-Za-z0-9]([A-Za-z0-9-]*[A-Za-z0-9])?" +
                "(\\.[A-Za-z0-9]([A-Za-z0-9-]*[A-Za-z0-9])?)+$"
        )

        const val MIN_SLOWDNS_MTU = 25
        const val MAX_SLOWDNS_MTU = 255

        /**
         * MTU efektif client terpin untuk [nameserver] dan
         * [maxQnameLen]: kapasitas raw QNAME base32 dikurangi
         * overhead framing (compat 13 byte, VayDNS 3 byte).
         * Rumus cermin perilaku client terpin supaya field
         * MTU benar-benar menggerakkan -max-qname-len.
         */
        fun effectiveMtu(
            nameserver: String,
            maxQnameLen: Int,
            compat: Boolean
        ): Int {
            val qnameLen = if (maxQnameLen <= 0 || maxQnameLen > 253) {
                253
            } else {
                maxQnameLen
            }
            val domainWireLen = nameserver.trim().removeSuffix(".")
                .split('.').sumOf { it.length + 1 }
            val available = qnameLen - domainWireLen
            if (available <= 0) return -if (compat) 13 else 3
            val encodedCapacity = available * 63 / 64
            val rawCapacity = encodedCapacity * 5 / 8
            return rawCapacity - if (compat) 13 else 3
        }

        /**
         * QNAME terpendek yang mencapai [requestedMtu], atau
         * 253 bila nameserver terlalu panjang untuk MTU itu
         * (client lalu me-log MTU efektif yang lebih kecil).
         * Null = MTU otomatis, flag tidak dikirim.
         */
        fun maxQnameLenForMtu(
            nameserver: String,
            requestedMtu: Int,
            compat: Boolean
        ): Int? {
            if (requestedMtu <= 0) return null
            return (1..253).firstOrNull { qnameLen ->
                effectiveMtu(nameserver, qnameLen, compat) >= requestedMtu
            } ?: 253
        }

        /**
         * Pesan gagal akhir SlowDNS (0.2.65 Batch C):
         * dua baris pertama tampil di Panel Log Mini
         * (LogCompactor), baris "SlowDNS detail:" hanya
         * Log Lengkap. Nameserver/public key tidak
         * divonis salah — SSH belum sampai auth. Tidak
         * ada nameserver/key/password/host akun di sini.
         */
        fun failureLines(
            triedLabels: List<String>,
            resolverType: SlowDnsType
        ): List<String> {
            val short = triedLabels.map { label ->
                when (label) {
                    "TXT (compat)", "TXT hemat (compat)",
                    "TXT klasik (compat)" -> "TXT"
                    "TXT langsung NS (compat)" -> "TXT langsung NS"
                    "TXT klasik DoH (compat)" -> "TXT DoH"
                    "TXT referensi (compat)" -> "TXT referensi"
                    "TXT (alternatif)" -> "TXT alternatif"
                    else -> label
                }
            }
            val lines = mutableListOf(
                "SlowDNS gagal: server tidak menjawab " +
                    "sesudah ${triedLabels.size} percobaan " +
                    "(${short.joinToString(", ")}).",
                "Handshake SlowDNS tidak dijawab — ini " +
                    "belum membuktikan server custom atau " +
                    "akun salah. Periksa: resolver, " +
                    "nameserver + public key pasangan " +
                    "provider, dan akun SSH masih aktif."
            )
            triedLabels.forEach { label ->
                lines.add(
                    "SlowDNS detail: percobaan record " +
                        "$label tidak menjawab."
                )
            }
            lines.add(
                "SlowDNS detail: nameserver/public key " +
                    "belum bisa divonis salah karena SSH " +
                    "belum sampai auth."
            )
            lines.add(
                "SlowDNS detail: kemungkinan parameter " +
                    "client belum cocok, resolver diblokir/" +
                    "dialihkan jaringan, pasangan nameserver " +
                    "+ public key beda provider, atau server " +
                    "memang hanya cocok app pembuatnya — " +
                    "belum bisa dibedakan dari log ini."
            )
            lines.add(
                "SlowDNS detail: yang bisa diperiksa — " +
                    "resolver UDP lain, pasangan " +
                    "nameserver + public key, akun SSH " +
                    "masih aktif, SSH Mode Standard " +
                    "bukan HCR" + dotPortHint(resolverType) +
                    "."
            )
            return lines
        }

        /** Petunjuk port 853 khusus kegagalan resolver DoT. */
        fun dotPortHint(type: SlowDnsType): String =
            if (type == SlowDnsType.DOT) {
                " — DoT memakai port 853; jaringan/resolver " +
                    "bisa memblokir atau mengalihkan 853, coba " +
                    "resolver UDP/DoH atau DoT lain"
            } else {
                ""
            }

        /** Public key DNSTT: tepat 64 karakter hex (32 byte). */
        fun isValidPublicKey(value: String): Boolean =
            PUBLIC_KEY_REGEX.matches(value.trim())

        /** Induk domain: buang label kiri, sisa >=2. */
        fun parentDomains(nameserver: String): List<String> {
            val labels = nameserver.trim().removeSuffix(".")
                .split(".").filter { it.isNotBlank() }
            return (1 until labels.size - 1).map {
                labels.drop(it).joinToString(".")
            }
        }

        /** Nameserver DNSTT: domain valid berlabel >= 2. */
        fun isValidNameserver(value: String): Boolean {
            val domain = value.trim().removeSuffix(".")
            return domain.length in 4..253 &&
                NAMESERVER_REGEX.matches(domain)
        }
    }

    /**
     * IP authoritative untuk domain delegasi [nameserver]:
     * A nameserver sendiri dulu (jarang ada), lalu record
     * NS -> host target -> A target. Query mentah UDP ke
     * resolver publik karena InetAddress tidak bisa NS.
     */
    private fun resolveAuthoritativeIpv4(
        nameserver: String,
        sshHost: String,
        onLog: (LogLine) -> Unit
    ): String? {
        // 0.2.93: tes HP 0.2.92 percobaan langsung NS
        // masih dilewati. Kelemahan 0.2.92: (1) glue A di
        // additional section jawaban NS dibuang, (2) hanya
        // query UDP mentah ke resolver publik — jalur yang
        // sama yang terbukti dicegat/dialihkan jaringan
        // (forged SERVFAIL), (3) target CNAME tidak
        // diikuti, (4) tidak ada diagnostik tahap mana
        // yang kosong. Sekarang: glue dipakai, NS/A juga
        // ditanya lewat DoH wire (HTTPS, melewati
        // pencegatan UDP), CNAME diikuti maks 3 lompatan,
        // dan tiap tahap dicatat jumlahnya saja (tanpa
        // nama host) supaya log HP berikutnya membedakan
        // sebabnya. Terakhir, IP host SSH konfig dicoba
        // sebagai authoritative: dnstt-server lazim satu
        // VPS dengan sshd akunnya.
        fun systemA(name: String): String? = try {
            InetAddress.getAllByName(name)
                .filterIsInstance<Inet4Address>()
                .firstOrNull()?.hostAddress
        } catch (_: Exception) { null }
        systemA(nameserver)?.let { return it }
        val transports: List<(String, Int) -> DnsWire.Result> =
            listOf(
                { n, t -> DnsWire.query("1.1.1.1", n, t) },
                { n, t -> DnsWire.queryDoh(
                    "https://cloudflare-dns.com/dns-query", n, t) },
                { n, t -> DnsWire.query("8.8.8.8", n, t) },
                { n, t -> DnsWire.queryDoh(
                    "https://dns.google/dns-query", n, t) }
            )
        var nsSeen = 0
        var glueSeen = 0
        for (transport in transports) {
            val nsResult = transport(nameserver, DnsWire.TYPE_NS)
            nsSeen += nsResult.nsTargets.size
            glueSeen += nsResult.aRecords.size
            // Glue A additional = IP authoritative itu
            // sendiri; pakai sebelum query A terpisah.
            nsResult.aRecords.firstOrNull()?.let {
                onLog(LogLine(
                    "SlowDNS langsung NS: glue A ditemukan " +
                        "di jawaban NS", LogKind.CYAN))
                return it
            }
            for (target in nsResult.nsTargets) {
                var current = target
                repeat(4) {
                    val aResult = transport(current, DnsWire.TYPE_A)
                    aResult.aRecords.firstOrNull()?.let { return it }
                    systemA(current)?.let { return it }
                    val next = aResult.cnameTargets.firstOrNull()
                        ?: transport(current, DnsWire.TYPE_CNAME)
                            .cnameTargets.firstOrNull()
                    if (next == null || next == current) {
                        return@repeat
                    }
                    current = next
                }
            }
        }
        // 0.3.0: NS subdomain terbaca 0 berulang dan
        // semua query rekursif NXDOMAIN — delegasi
        // subdomain mungkin tidak terbit di DNS publik,
        // servernya di domain induk. Coba A + NS tiap
        // induk (>=2 label) sebagai authoritative.
        for (parent in parentDomains(nameserver)) {
            systemA(parent)?.let {
                onLog(LogLine(
                    "SlowDNS langsung NS: IP dari A domain " +
                        "induk ditemukan", LogKind.CYAN))
                return it
            }
            for (transport in transports) {
                transport(parent, DnsWire.TYPE_A)
                    .aRecords.firstOrNull()?.let {
                        onLog(LogLine(
                            "SlowDNS langsung NS: IP dari A " +
                                "domain induk ditemukan",
                            LogKind.CYAN))
                        return it
                    }
                val pns = transport(parent, DnsWire.TYPE_NS)
                nsSeen += pns.nsTargets.size
                glueSeen += pns.aRecords.size
                pns.aRecords.firstOrNull()?.let { return it }
                for (target in pns.nsTargets) {
                    systemA(target)?.let { return it }
                    transport(target, DnsWire.TYPE_A)
                        .aRecords.firstOrNull()?.let { return it }
                }
            }
        }
        onLog(LogLine(
            "SlowDNS langsung NS: record NS terbaca " +
                "$nsSeen, glue A $glueSeen — target belum " +
                "teresolusi, mencoba IP host SSH konfig",
            LogKind.PINK))
        val host = sshHost.trim().removeSuffix(".")
        if (host.isNotBlank() && host != nameserver) {
            systemA(host)?.let { return it }
            for (transport in transports) {
                transport(host, DnsWire.TYPE_A)
                    .aRecords.firstOrNull()?.let { return it }
            }
        }
        return null
    }

    /** Query/parse DNS mentah minimal (NS + A saja). */
    object DnsWire {
        const val TYPE_A = 1
        const val TYPE_NS = 2
        const val TYPE_CNAME = 5

        class Result(
            val nsTargets: List<String>,
            val aRecords: List<String>,
            val cnameTargets: List<String> = emptyList()
        )

        /** Query DNS wire lewat DoH (HTTPS GET). */
        fun queryDoh(url: String, name: String, type: Int): Result {
            return try {
                val id = (System.nanoTime() and 0xFFFF).toInt()
                val packet = buildQuery(id, name, type)
                val encoded = Base64.encodeToString(
                    packet,
                    Base64.URL_SAFE or Base64.NO_WRAP or
                        Base64.NO_PADDING
                )
                val conn = URL("$url?dns=$encoded")
                    .openConnection() as HttpURLConnection
                conn.connectTimeout = 4000
                conn.readTimeout = 4000
                conn.setRequestProperty(
                    "Accept", "application/dns-message")
                conn.inputStream.use { input ->
                    parse(input.readBytes(), id)
                }
            } catch (_: Exception) {
                Result(emptyList(), emptyList())
            }
        }

        fun query(
            resolverIp: String, name: String, type: Int
        ): Result {
            return try {
                val id = (System.nanoTime() and 0xFFFF).toInt()
                val packet = buildQuery(id, name, type)
                DatagramSocket().use { socket ->
                    socket.soTimeout = 3000
                    val address = InetSocketAddress(
                        InetAddress.getByName(resolverIp), 53
                    )
                    socket.send(
                        DatagramPacket(packet, packet.size, address)
                    )
                    val buffer = ByteArray(2048)
                    val response = DatagramPacket(buffer, buffer.size)
                    socket.receive(response)
                    parse(
                        buffer.copyOf(response.length), id
                    )
                }
            } catch (_: Exception) {
                Result(emptyList(), emptyList())
            }
        }

        fun buildQuery(id: Int, name: String, type: Int): ByteArray {
            val out = mutableListOf<Byte>()
            fun u16(v: Int) {
                out.add((v shr 8).toByte()); out.add(v.toByte())
            }
            u16(id); u16(0x0100); u16(1); u16(0); u16(0); u16(0)
            for (label in name.trim().removeSuffix(".").split(".")) {
                val bytes = label.toByteArray(Charsets.US_ASCII)
                out.add(bytes.size.toByte())
                bytes.forEach { out.add(it) }
            }
            out.add(0); u16(type); u16(1)
            return out.toByteArray()
        }

        fun parse(data: ByteArray, expectedId: Int): Result {
            if (data.size < 12) return Result(emptyList(), emptyList())
            fun u16(off: Int): Int =
                ((data[off].toInt() and 0xFF) shl 8) or
                    (data[off + 1].toInt() and 0xFF)
            if (u16(0) != expectedId) {
                return Result(emptyList(), emptyList())
            }
            val qd = u16(4)
            val total = u16(6) + u16(8) + u16(10)
            var off = 12
            repeat(qd) {
                off = skipName(data, off) + 4
                if (off > data.size) {
                    return Result(emptyList(), emptyList())
                }
            }
            val ns = mutableListOf<String>()
            val a = mutableListOf<String>()
            val cname = mutableListOf<String>()
            repeat(total) {
                if (off >= data.size) return@repeat
                off = skipName(data, off)
                if (off + 10 > data.size) return@repeat
                val type = u16(off)
                val rdLen = u16(off + 8)
                val rdata = off + 10
                if (rdata + rdLen > data.size) return@repeat
                when (type) {
                    TYPE_NS -> decodeName(data, rdata)
                        ?.let { ns.add(it) }
                    TYPE_CNAME -> decodeName(data, rdata)
                        ?.let { cname.add(it) }
                    TYPE_A -> if (rdLen == 4) {
                        a.add(
                            (0..3).joinToString(".") {
                                (data[rdata + it].toInt() and 0xFF)
                                    .toString()
                            }
                        )
                    }
                }
                off = rdata + rdLen
            }
            return Result(ns, a, cname)
        }

        private fun skipName(data: ByteArray, start: Int): Int {
            var off = start
            while (off < data.size) {
                val len = data[off].toInt() and 0xFF
                if (len == 0) return off + 1
                if (len and 0xC0 == 0xC0) return off + 2
                off += 1 + len
            }
            return data.size
        }

        private fun decodeName(data: ByteArray, start: Int): String? {
            val labels = mutableListOf<String>()
            var off = start
            var jumps = 0
            while (off < data.size && jumps < 10) {
                val len = data[off].toInt() and 0xFF
                when {
                    len == 0 -> return labels.joinToString(".")
                    len and 0xC0 == 0xC0 -> {
                        if (off + 1 >= data.size) return null
                        off = ((len and 0x3F) shl 8) or
                            (data[off + 1].toInt() and 0xFF)
                        jumps++
                    }
                    else -> {
                        if (off + 1 + len > data.size) return null
                        labels.add(
                            String(
                                data, off + 1, len,
                                Charsets.US_ASCII
                            )
                        )
                        off += 1 + len
                    }
                }
            }
            return null
        }
    }

    /**
     * Runner SSH internal SlowDNS: TCP polos ke listener
     * lokal dnstt-client (127.0.0.1:port bebas), JSch +
     * SOCKS5 di atasnya. logInit dimatikan (engine komposit
     * sudah memanggilnya dengan config asli) dan timeout
     * connect/auth dilonggarkan untuk tunnel DNS.
     */
    private class SlowDnsSshEngine : SshTunnelEngine() {
        override val modeName = "SlowDNS"

        /** Diatur per percobaan record oleh engine komposit. */
        var attemptTimeoutMs: Int = SSH_CONNECT_TIMEOUT_MS
        override val connectTimeoutMs: Int
            get() = attemptTimeoutMs
        override val logInitOnStart = false
        override val genericFailure: String
            get() = "SSH lewat DNSTT gagal"

        override fun socketFactory(
            config: LuwakConfig,
            onLog: (LogLine) -> Unit,
            isCancelled: () -> Boolean,
            openSocket: (host: String, port: Int) -> Socket
        ): SocketFactory = object : SocketFactory {
            override fun createSocket(host: String, port: Int): Socket {
                onLog(
                    LogLine(
                        "Menghubungkan SSH ke listener dnstt lokal $host:$port",
                        LogKind.CYAN
                    )
                )
                return openSocket(host, port)
            }

            override fun getInputStream(socket: Socket): InputStream =
                socket.getInputStream()

            override fun getOutputStream(socket: Socket): OutputStream =
                socket.getOutputStream()
        }

        override fun afterConnect(
            config: LuwakConfig,
            onLog: (LogLine) -> Unit,
            latencyMs: Long
        ) {
            onLog(
                LogLine(
                    "Auth OK • SSH masuk lewat DNSTT, SOCKS5 127.0.0.1:${config.socksPort}",
                    LogKind.CYAN
                )
            )
            onLog(
                LogLine(
                    "Route established • latency: ${latencyMs}ms " +
                        "(termasuk handshake tunnel DNS)",
                    LogKind.CYAN
                )
            )
        }
    }
}
