package com.luwaklieuk.tunnel.core.config

import com.luwaklieuk.tunnel.core.TunnelMode
import com.luwaklieuk.tunnel.core.V2RayProtocol
import org.json.JSONArray
import org.json.JSONObject
import javax.net.ssl.SNIHostName

/**
 * Gerbang insecure TUNGGAL (0.1.100). Satu predikat untuk
 * semua jalur CONNECT — Home (dialog), widget (fail-closed:
 * buka app), dan service (lapis terakhir menolak tanpa
 * konfirmasi). Sebelumnya dialog hanya mengecek field
 * allowInsecure dari Home: Hysteria2 insecure, raw Xray
 * JSON allowInsecure/routing direct, dan widget semuanya
 * bisa connect tanpa peringatan.
 *
 * Hanya flag yang EFEKTIF yang digerbang: allowInsecure
 * tersimpan-saja (TLS mati / REALITY / protokol non-stream)
 * tidak memicu dialog, supaya peringatan tetap bermakna.
 * Raw JSON diparse beneran (bukan regex): allowInsecure
 * efektif di outbound mana pun, outbound default freedom,
 * dan rule/balancer direct yang luas. Split-tunnel sempit
 * (geoip:private, domain/port spesifik) tidak digerbang.
 *
 * Batch 42 point 4: konfig terstruktur tanpa enkripsi
 * (Trojan tanpa TLS, VLESS security none, Shadowsocks
 * plain/legacy, SOCKS5/HTTP polos) ikut digerbang dialog
 * yang sama — lihat [plaintextReason]. Raw JSON mentah
 * TIDAK dinilai di point ini (tetap hanya allowInsecure/
 * direct luas di [rawRisks]).
 *
 * Antrean keamanan A: (1) hostname TLS SSH — wrapTls
 * memverifikasi hostname HANYA bila SNI efektif == host
 * domain (endpoint identification HTTPS); SNI beda host
 * (bug-host) atau host IP berarti sertifikat valid untuk
 * nama APA PUN diterima, jadi digerbang di sini kecuali
 * allowInsecure sudah digerbang lebih keras. (2) Raw JSON:
 * rule direct yang matcher-nya hanya network/protocol/
 * inboundTag/user dianggap luas (inboundTag bahkan
 * dibuang RawV2rayJson.prepare, jadi rule-nya jadi tanpa
 * matcher), security "TLS" huruf besar tetap terbaca,
 * dan chaining dialerProxy/proxySettings ke freedom
 * digerbang sebagai direct.
 */
object InsecureGate {

    /** Alasan gerbang; kosong = aman connect tanpa dialog. */
    fun assess(config: LuwakConfig): List<String> {
        val reasons = mutableListOf<String>()
        val rawV2ray = config.mode == TunnelMode.V2RAY &&
            config.rawV2rayJson.isNotBlank()
        if (rawV2ray) {
            reasons += rawRisks(config.rawV2rayJson)
        } else if (config.allowInsecure && allowInsecureEffective(config)) {
            // 0.2.6 teks panjang jelas tampil-sekali
            // (keputusan conk): risiko jujur, pilihan
            // pengguna, tidak menakut-nakuti berulang.
            reasons += "Konfig ini menyuruh aplikasi menerima " +
                "sertifikat TLS apa pun (allowInsecure ON). " +
                "Itu pilihan yang ada di konfig-nya, bukan " +
                "berarti konfig-nya rusak.\n\n" +
                "Akibatnya saja yang perlu diketahui: " +
                "aplikasi tidak mencocokkan sertifikat TLS " +
                "ke server tujuan. Sertifikat nama apa pun " +
                "akan diterima, sehingga bungkus TLS koneksi " +
                "ini bisa disadap atau dialihkan di tengah " +
                "jalan oleh pihak lain.\n\n" +
                "Memilih server dan konfig yang asal-usulnya " +
                "tidak jelas tetap ada risikonya, dan itu " +
                "keputusan pengguna konfig ini.\n\n" +
                "Lanjutkan hanya kalau konfig ini dari sumber " +
                "yang lo percaya. Dialog ini cukup tampil " +
                "sekali untuk konfig ini."
        } else if (sshTlsHostnameUnverified(config)) {
            // 0.2.6 teks panjang jelas persis mock yang
            // disetujui conk: SNI adalah pilihan pengguna
            // (nama host sendiri atau nama bug provider),
            // bukan soal benar/salah; akibat keamanannya
            // yang dijelaskan sekali.
            reasons += "SNI pada konfig ini memakai nama " +
                "lain dari host server tujuan. Itu pilihan " +
                "yang umum: SNI bisa diisi nama host server " +
                "itu sendiri, bisa juga nama bug dari " +
                "provider, tergantung mana yang bisa konek " +
                "ke servernya. Jadi ini bukan berarti " +
                "konfig-nya rusak atau pilihan SNI-nya " +
                "salah.\n\n" +
                "Akibatnya saja yang perlu diketahui: karena " +
                "nama SNI beda dari host, aplikasi tidak bisa " +
                "mencocokkan sertifikat TLS ke server tujuan. " +
                "Sertifikat nama apa pun akan diterima, " +
                "sehingga bungkus TLS koneksi ini bisa disadap " +
                "atau dialihkan di tengah jalan oleh pihak " +
                "lain. Kalau SNI memakai nama host itu sendiri " +
                "dan sertifikatnya valid, dialog ini tidak " +
                "muncul.\n\n" +
                "Di dalamnya, SSH tetap terenkripsi dan kunci " +
                "host server tetap dicek aplikasi. Tapi memilih " +
                "server dan SNI yang asal-usulnya tidak jelas " +
                "tetap ada risikonya, dan itu keputusan " +
                "pengguna konfig ini.\n\n" +
                "Lanjutkan hanya kalau konfig ini dari sumber " +
                "yang lo percaya. Dialog ini cukup tampil " +
                "sekali untuk konfig ini."
        }
        if (v2rayTlsSniMismatch(config)) {
            reasons += "SNI pada konfig V2Ray ini memakai " +
                "nama lain dari host server tujuan. Itu " +
                "pilihan yang umum: SNI bisa diisi nama " +
                "host server itu sendiri, bisa juga nama " +
                "bug dari provider, tergantung mana yang " +
                "bisa konek ke servernya. Jadi ini bukan " +
                "berarti konfig-nya rusak atau pilihan " +
                "SNI-nya salah.\n\n" +
                "Akibatnya saja yang perlu diketahui: " +
                "sertifikat TLS dicocokkan ke nama SNI itu, " +
                "bukan ke host server tujuan, sehingga " +
                "pihak lain yang punya sertifikat untuk " +
                "nama SNI tersebut bisa menyadap atau " +
                "mengalihkan koneksi ini di tengah jalan. " +
                "Kalau SNI memakai nama host itu sendiri " +
                "dan sertifikatnya valid, dialog ini tidak " +
                "muncul.\n\n" +
                "Memilih server dan SNI yang asal-usulnya " +
                "tidak jelas tetap ada risikonya, dan itu " +
                "keputusan pengguna konfig ini.\n\n" +
                "Lanjutkan hanya kalau konfig ini dari " +
                "sumber yang lo percaya. Dialog ini cukup " +
                "tampil sekali untuk konfig ini."
        }
        if (config.mode == TunnelMode.HYSTERIA2 &&
            config.hysteriaInsecure
        ) {
            reasons += if (config.hysteriaPinSha256.isNotBlank()) {
                "Konfig Hysteria2 ini melewati verifikasi " +
                    "sertifikat TLS (insecure ON), tapi pin " +
                    "SHA256-nya terisi. Itu pilihan yang ada " +
                    "di konfig-nya, bukan berarti konfig-nya " +
                    "rusak.\n\n" +
                    "Akibatnya saja yang perlu diketahui: yang " +
                    "menjaga koneksi ini pin hash sertifikatnya, " +
                    "bukan nama servernya. Kalau pin itu bukan " +
                    "dari server yang benar, koneksi bisa " +
                    "dialihkan ke server lain.\n\n" +
                    "Memilih server yang asal-usulnya tidak " +
                    "jelas tetap ada risikonya, dan itu " +
                    "keputusan pengguna konfig ini.\n\n" +
                    "Lanjutkan hanya kalau konfig ini dari " +
                    "sumber yang lo percaya. Dialog ini cukup " +
                    "tampil sekali untuk konfig ini."
            } else {
                "Konfig Hysteria2 ini menyuruh aplikasi " +
                    "menerima sertifikat TLS apa pun " +
                    "(insecure ON). Itu pilihan yang ada di " +
                    "konfig-nya, bukan berarti konfig-nya " +
                    "rusak.\n\n" +
                    "Akibatnya saja yang perlu diketahui: " +
                    "aplikasi tidak mencocokkan sertifikat TLS " +
                    "ke server tujuan. Sertifikat nama apa pun " +
                    "akan diterima, sehingga koneksi ini bisa " +
                    "disadap atau dialihkan di tengah jalan " +
                    "oleh pihak lain.\n\n" +
                    "Memilih server yang asal-usulnya tidak " +
                    "jelas tetap ada risikonya, dan itu " +
                    "keputusan pengguna konfig ini.\n\n" +
                    "Lanjutkan hanya kalau konfig ini dari " +
                    "sumber yang lo percaya. Dialog ini cukup " +
                    "tampil sekali untuk konfig ini."
            }
        }
        // Batch 42 point 4: tanpa enkripsi. Raw JSON
        // dilewati — field terstruktur tidak dipakai
        // engine bila raw terisi (V2RayEngine.useRawJson).
        if (!rawV2ray) {
            plaintextReason(config)?.let { reasons += it }
        }
        return reasons
    }

    /**
     * Batch 42 point 4: alasan dialog untuk konfig
     * terstruktur yang trafiknya jalan tanpa enkripsi
     * (atau enkripsi legacy tanpa autentikasi), atau
     * null bila terenkripsi / di luar cakupan point ini.
     *
     * Cermin persis V2RayConfigBuilder: streamSettings
     * (security tls/reality/none) hanya dibangun untuk
     * VMess/VLESS/Trojan; Shadowsocks/SOCKS5/HTTP tidak
     * membawa TLS/REALITY — flag TLS mereka tersimpan
     * saja, jadi SOCKS5/HTTP selalu polos dan method
     * Shadowsocks yang menentukan. Trojan/VLESS sendiri
     * tidak mengenkripsi: tanpa TLS/REALITY = polos,
     * kecuali SlowDNS tempelan yang sah — di situ
     * WebSocket polosnya jalan di dalam DNSTT
     * terenkripsi, jadi menyebutnya polos itu salah.
     * VMess security none dan outbound raw JSON sengaja
     * TIDAK dicakup point ini.
     */
    private fun plaintextReason(config: LuwakConfig): String? {
        val tlsEfektif = config.v2rayTls || config.useTls
        return when {
            config.mode == TunnelMode.V2RAY &&
                config.v2rayProtocol == V2RayProtocol.TROJAN &&
                !tlsEfektif && !config.v2rayReality &&
                !slowDnsTempelanSah(config) ->
                plaintextText(
                    "Konfig Trojan ini tanpa TLS " +
                        "(security none).",
                    "Trojan sendiri tidak mengenkripsi " +
                        "trafik — enkripsinya datang dari " +
                        "TLS. Tanpa TLS, kredensial Trojan " +
                        "terkirim tanpa bungkus enkripsi."
                )
            config.mode == TunnelMode.V2RAY &&
                config.v2rayProtocol == V2RayProtocol.VLESS &&
                !tlsEfektif && !config.v2rayReality &&
                !slowDnsTempelanSah(config) ->
                plaintextText(
                    "Konfig VLESS ini security none " +
                        "(tanpa TLS/REALITY).",
                    "VLESS sendiri tidak mengenkripsi " +
                        "trafik (encryption none) — " +
                        "enkripsinya datang dari TLS/" +
                        "REALITY. Tanpa keduanya, UUID " +
                        "terkirim tanpa bungkus enkripsi."
                )
            isShadowsocks(config) &&
                config.v2rayMethod.trim().lowercase() in
                SS_PLAIN_METHODS ->
                plaintextText(
                    "Konfig Shadowsocks ini method " +
                        "\"${config.v2rayMethod.trim()}\" " +
                        "(tanpa enkripsi).",
                    "Method plain/none berarti Shadowsocks " +
                        "meneruskan trafik apa adanya, " +
                        "tanpa enkripsi sama sekali."
                )
            isShadowsocks(config) &&
                config.v2rayMethod.trim().lowercase() in
                SS_LEGACY_METHODS ->
                "Konfig Shadowsocks ini method " +
                    "\"${config.v2rayMethod.trim()}\" " +
                    "(enkripsi legacy). Itu pilihan yang " +
                    "ada di konfig-nya, bukan berarti " +
                    "konfig-nya rusak.\n\n" +
                    "Akibatnya saja yang perlu diketahui: " +
                    "method CTR/CFB adalah stream cipher " +
                    "lama tanpa autentikasi (bukan AEAD). " +
                    "Isi trafik terenkripsi, tapi tidak " +
                    "ada jaminan trafik itu utuh dan asli " +
                    "— bisa diubah di tengah jalan tanpa " +
                    "terdeteksi. Method AEAD (mis. " +
                    "aes-128-gcm, chacha20-poly1305) " +
                    "tidak memunculkan dialog ini.\n\n" +
                    plaintextSuffix()
            config.mode == TunnelMode.V2RAY &&
                config.v2rayProtocol == V2RayProtocol.SOCKS5 ->
                plaintextText(
                    "Konfig SOCKS5 ini polos (tanpa " +
                        "enkripsi).",
                    "SOCKS5 sendiri tidak mengenkripsi " +
                        "trafik, dan flag TLS/REALITY tidak " +
                        "dipakai untuk protokol ini. " +
                        "Username/password SOCKS5 (kalau " +
                        "ada) terkirim apa adanya."
                )
            config.mode == TunnelMode.V2RAY &&
                config.v2rayProtocol == V2RayProtocol.HTTP ->
                plaintextText(
                    "Konfig HTTP proxy ini polos (tanpa " +
                        "enkripsi).",
                    "HTTP proxy sendiri tidak mengenkripsi " +
                        "trafik, dan flag TLS/REALITY tidak " +
                        "dipakai untuk protokol ini. " +
                        "Kredensial proxy (kalau ada) " +
                        "terkirim apa adanya."
                )
            else -> null
        }
    }

    /** Shadowsocks standalone ATAU sub-protokol V2Ray. */
    private fun isShadowsocks(config: LuwakConfig): Boolean =
        config.mode == TunnelMode.SHADOWSOCKS ||
            (config.mode == TunnelMode.V2RAY &&
                config.v2rayProtocol ==
                V2RayProtocol.SHADOWSOCKS)

    /**
     * SlowDNS tempelan V2Ray yang sah (SlowDnsV2Ray):
     * WebSocket tanpa TLS jalan ke listener DNSTT lokal
     * dan trafiknya terenkripsi DNSTT sampai server
     * DNSTT, jadi bukan konfig polos. Kombinasi tidak
     * sah ditolak ConfigValidator sebelum gerbang ini.
     */
    private fun slowDnsTempelanSah(
        config: LuwakConfig
    ): Boolean = config.useSlowDns &&
        SlowDnsV2Ray.problem(config) == null

    /** Teks dialog polos: pembuka + akibat + penutup sama. */
    private fun plaintextText(
        pembuka: String,
        akibat: String
    ): String =
        "$pembuka Itu pilihan yang ada di konfig-nya, " +
            "bukan berarti konfig-nya rusak.\n\n" +
            "Akibatnya saja yang perlu diketahui: " +
            "$akibat Tujuan koneksi terlihat jaringan " +
            "di tengah jalan, dan trafik yang tidak " +
            "terenkripsi ujung-ke-ujung (mis. situs " +
            "HTTP) bisa dibaca atau diubah di tengah " +
            "jalan. Trafik ke situs HTTPS tetap " +
            "terenkripsi oleh TLS situs itu sendiri.\n\n" +
            plaintextSuffix()

    private fun plaintextSuffix(): String =
        "Memilih server dan konfig yang asal-usulnya " +
            "tidak jelas tetap ada risikonya, dan itu " +
            "keputusan pengguna konfig ini.\n\n" +
            "Lanjutkan hanya kalau konfig ini dari " +
            "sumber yang lo percaya. Dialog ini cukup " +
            "tampil sekali untuk konfig ini."

    /** Method Shadowsocks tanpa enkripsi sama sekali. */
    private val SS_PLAIN_METHODS = setOf("plain", "none")

    /**
     * Method Shadowsocks legacy yang didukung builder
     * (V2RayConfigBuilder.SUPPORTED_SS_METHODS):
     * stream cipher CTR/CFB tanpa autentikasi AEAD.
     * Method legacy lain (rc4-md5, salsa20, dst) tidak
     * didukung core dan CONNECT-nya gagal jujur di
     * validate(), jadi tidak perlu dialog.
     */
    private val SS_LEGACY_METHODS = setOf(
        "aes-128-ctr", "aes-192-ctr", "aes-256-ctr",
        "aes-128-cfb", "aes-192-cfb", "aes-256-cfb"
    )

    private fun allowInsecureEffective(config: LuwakConfig): Boolean =
        when (config.mode) {
            // Antrean 2 A: engine SSH SSL/TLS memaksa
            // TLS walau chip OFF, jadi allowInsecure
            // selalu efektif di mode itu.
            TunnelMode.SSH_SSL_TLS -> true
            TunnelMode.SSH_DIRECT, TunnelMode.SSH_WEBSOCKET,
            TunnelMode.SSH_PAYLOAD,
            TunnelMode.SLOW_DNS -> config.useTls
            TunnelMode.V2RAY ->
                config.v2rayProtocol in setOf(
                    V2RayProtocol.VMESS,
                    V2RayProtocol.VLESS,
                    V2RayProtocol.TROJAN
                ) && (config.v2rayTls || config.useTls) &&
                    !config.v2rayReality
            else -> false
        }

    /**
     * True bila jalur TLS SSH (wrapTls) jalan TANPA
     * verifikasi hostname: TLS efektif, allowInsecure OFF
     * (kalau ON alasannya sudah lebih keras di atas), dan
     * SNI efektif bukan host domain yang sama. Cermin
     * persis kondisi endpoint identification di wrapTls —
     * ubah satu, ubah dua-duanya.
     */
    private fun sshTlsHostnameUnverified(
        config: LuwakConfig
    ): Boolean {
        // Antrean 2 A: nilai TLS yang benar-benar
        // dipakai engine — SSH SSL/TLS selalu TLS.
        val tlsEfektif = config.useTls ||
            config.mode == TunnelMode.SSH_SSL_TLS
        if (config.allowInsecure || !tlsEfektif) return false
        if (config.mode !in setOf(
                TunnelMode.SSH_DIRECT,
                TunnelMode.SSH_WEBSOCKET,
                TunnelMode.SSH_SSL_TLS,
                TunnelMode.SSH_PAYLOAD,
                TunnelMode.SLOW_DNS
            )
        ) {
            return false
        }
        val host = config.serverHost.trim()
        val sni = config.sni.trim().ifBlank { host }
        // 0.2.39 point 5: SNI tidak valid sebagai
        // hostname TIDAK terverifikasi walau sama dengan
        // host — wrapTls tidak bisa memasang SNI itu,
        // jadi dialog wajib tampil, bukan diam-diam
        // tanpa verifikasi hostname.
        val verified = sni.equals(host, ignoreCase = true) &&
            !isIpLiteral(host) && isValidSniHostname(sni)
        return !verified
    }

    /**
     * Antrean 3: V2Ray TLS (bukan REALITY, allowInsecure
     * OFF) dengan SNI beda host — sertifikat diverifikasi
     * terhadap nama SNI, bukan host tujuan. Cermin
     * V2RayConfigBuilder: TLS efektif v2rayTls ATAU
     * useTls (jalur bypass lama), serverName = sni/host.
     */
    private fun v2rayTlsSniMismatch(
        config: LuwakConfig
    ): Boolean {
        if (config.mode != TunnelMode.V2RAY ||
            config.rawV2rayJson.isNotBlank() ||
            config.allowInsecure || config.v2rayReality ||
            !(config.v2rayTls || config.useTls) ||
            config.v2rayProtocol !in setOf(
                V2RayProtocol.VMESS,
                V2RayProtocol.VLESS,
                V2RayProtocol.TROJAN
            )
        ) {
            return false
        }
        val host = config.serverHost.trim()
        val sni = config.sni.trim().ifBlank { host }
        return !(sni.equals(host, ignoreCase = true) &&
            !isIpLiteral(host) && isValidSniHostname(sni))
    }

    /**
     * Satu aturan validitas hostname SNI bersama
     * (0.2.39 point 5) untuk gerbang ini, teks
     * sertifikat Jalur Terpilih, dan wrapTls: persis
     * yang diterima [SNIHostName] — hostname LDH valid,
     * bukan literal IP, bukan kosong. SNI di luar itu
     * diperlakukan seperti SNI beda nama.
     */
    fun isValidSniHostname(sni: String): Boolean {
        val value = sni.trim()
        if (value.isEmpty() || isIpLiteral(value)) return false
        return runCatching { SNIHostName(value) }.isSuccess
    }

    /** Host literal IP (v4 titik / v6 titik-dua), bukan domain. */
    private fun isIpLiteral(host: String): Boolean =
        host.contains(':') ||
            host.matches(Regex("\\d{1,3}(\\.\\d{1,3}){3}"))

    /** Risiko raw Xray JSON: allowInsecure efektif + direct luas. */
    fun rawRisks(raw: String): List<String> {
        val root = runCatching { JSONObject(raw) }.getOrNull()
            ?: return emptyList()
        val reasons = mutableListOf<String>()
        val outbounds = root.optJSONArray("outbounds")
            ?: return emptyList()
        val freedomTags = mutableSetOf<String>()
        var insecureOutbound = false
        for (i in 0 until outbounds.length()) {
            val outbound = outbounds.optJSONObject(i) ?: continue
            val protocol = outbound.optString("protocol")
            val tag = outbound.optString("tag")
            if (protocol == "freedom" && tag.isNotBlank()) {
                freedomTags += tag
            }
            if (i == 0 && protocol == "freedom") {
                reasons += "Konfig JSON mentah ini outbound " +
                    "pertamanya freedom (direct). Itu pilihan " +
                    "yang ada di konfig-nya, bukan berarti " +
                    "konfig-nya rusak.\n\n" +
                    "Akibatnya saja yang perlu diketahui: " +
                    "trafik yang tidak kena rule keluar langsung " +
                    "TANPA tunnel, jadi sebagian koneksi tidak " +
                    "lewat VPN sama sekali.\n\n" +
                    "Memakai konfig yang asal-usulnya tidak " +
                    "jelas tetap ada risikonya, dan itu " +
                    "keputusan pengguna konfig ini.\n\n" +
                    "Lanjutkan hanya kalau konfig ini dari " +
                    "sumber yang lo percaya. Dialog ini cukup " +
                    "tampil sekali untuk konfig ini."
            }
            val stream = outbound.optJSONObject("streamSettings")
            if (stream?.optString("security")
                    ?.equals("tls", ignoreCase = true) == true
            ) {
                val tls = stream.optJSONObject("tlsSettings")
                if (tls?.optBoolean("allowInsecure", false) == true) {
                    insecureOutbound = true
                }
            }
        }
        if (insecureOutbound) {
            reasons += "Konfig JSON mentah ini menyuruh " +
                "aplikasi menerima sertifikat TLS apa pun " +
                "(allowInsecure ON). Itu pilihan yang ada di " +
                "konfig-nya, bukan berarti konfig-nya rusak.\n\n" +
                "Akibatnya saja yang perlu diketahui: aplikasi " +
                "tidak mencocokkan sertifikat TLS ke server " +
                "tujuan. Sertifikat nama apa pun akan " +
                "diterima, sehingga bungkus TLS koneksi ini " +
                "bisa disadap atau dialihkan di tengah jalan " +
                "oleh pihak lain.\n\n" +
                "Memilih server dan konfig yang asal-usulnya " +
                "tidak jelas tetap ada risikonya, dan itu " +
                "keputusan pengguna konfig ini.\n\n" +
                "Lanjutkan hanya kalau konfig ini dari sumber " +
                "yang lo percaya. Dialog ini cukup tampil " +
                "sekali untuk konfig ini."
        }
        if (freedomTags.isEmpty()) return reasons
        // Chaining ke freedom: outbound tunnel yang dial-nya
        // lewat freedom (dialerProxy / proxySettings.tag)
        // sebenarnya keluar direct TANPA tunnel, walau
        // routing-nya terlihat masuk tunnel.
        for (i in 0 until outbounds.length()) {
            val outbound = outbounds.optJSONObject(i) ?: continue
            val dialerProxy = outbound
                .optJSONObject("streamSettings")
                ?.optJSONObject("sockopt")
                ?.optString("dialerProxy")?.trim().orEmpty()
            val proxyTag = outbound
                .optJSONObject("proxySettings")
                ?.optString("tag")?.trim().orEmpty()
            if (dialerProxy in freedomTags ||
                proxyTag in freedomTags
            ) {
                reasons += "Konfig JSON mentah ini outbound " +
                    "tunnel-nya chaining (dialerProxy/" +
                    "proxySettings) ke freedom (direct). Itu " +
                    "pilihan yang ada di konfig-nya, bukan " +
                    "berarti konfig-nya rusak.\n\n" +
                    "Akibatnya saja yang perlu diketahui: " +
                    "trafiknya keluar langsung TANPA tunnel, " +
                    "jadi koneksi itu tidak lewat VPN sama " +
                    "sekali walau tampilannya masuk tunnel.\n\n" +
                    "Memakai konfig yang asal-usulnya tidak " +
                    "jelas tetap ada risikonya, dan itu " +
                    "keputusan pengguna konfig ini.\n\n" +
                    "Lanjutkan hanya kalau konfig ini dari " +
                    "sumber yang lo percaya. Dialog ini cukup " +
                    "tampil sekali untuk konfig ini."
                break
            }
        }
        val routing = root.optJSONObject("routing") ?: return reasons
        // Balancer yang selector-nya mencakup tag freedom.
        val freedomBalancers = mutableSetOf<String>()
        val balancers = routing.optJSONArray("balancers")
        if (balancers != null) {
            for (i in 0 until balancers.length()) {
                val balancer = balancers.optJSONObject(i) ?: continue
                val selector = balancer.optJSONArray("selector")
                    ?: continue
                var covers = false
                for (j in 0 until selector.length()) {
                    val prefix = selector.optString(j)
                    if (freedomTags.any { it.startsWith(prefix) }) {
                        covers = true
                    }
                }
                if (covers) {
                    freedomBalancers += balancer.optString("tag")
                }
            }
        }
        val rules = routing.optJSONArray("rules") ?: return reasons
        for (i in 0 until rules.length()) {
            val rule = rules.optJSONObject(i) ?: continue
            val toFreedom =
                rule.optString("outboundTag") in freedomTags ||
                    rule.optString("balancerTag") in freedomBalancers
            if (toFreedom && ruleIsBroad(rule)) {
                reasons += "Konfig JSON mentah ini punya rule " +
                    "routing direct yang luas. Itu pilihan yang " +
                    "ada di konfig-nya, bukan berarti " +
                    "konfig-nya rusak.\n\n" +
                    "Akibatnya saja yang perlu diketahui: " +
                    "sebagian atau semua trafik bisa keluar " +
                    "langsung TANPA tunnel, jadi koneksi itu " +
                    "tidak lewat VPN sama sekali.\n\n" +
                    "Memakai konfig yang asal-usulnya tidak " +
                    "jelas tetap ada risikonya, dan itu " +
                    "keputusan pengguna konfig ini.\n\n" +
                    "Lanjutkan hanya kalau konfig ini dari " +
                    "sumber yang lo percaya. Dialog ini cukup " +
                    "tampil sekali untuk konfig ini."
                break
            }
        }
        return reasons
    }

    /**
     * Rule direct luas = tanpa matcher pembatas sungguhan,
     * atau matcher yang mencakup semuanya. Matcher sempit
     * (geoip:private, CIDR privat, domain/port spesifik) =
     * split-tunnel sah.
     */
    private fun ruleIsBroad(rule: JSONObject): Boolean {
        val ips = rule.optJSONArray("ip")
        val domains = rule.optJSONArray("domain")
        val port = rule.optString("port")
        val sourcePort = rule.optString("sourcePort")
        val sources = rule.optJSONArray("source")
        // Matcher yang BENAR-BENAR membatasi: ip/domain/
        // port/sourcePort/source/process/attrs spesifik.
        // network (tcp,udp = semua), protocol, inboundTag
        // (dibuang RawV2rayJson.prepare — rule jadi tanpa
        // matcher saat jalan), dan user TIDAK membatasi
        // cukup: rule direct bermodal itu saja = luas.
        val hasMatcher = (ips != null && ips.length() > 0) ||
            (domains != null && domains.length() > 0) ||
            port.isNotBlank() || sourcePort.isNotBlank() ||
            (sources != null && sources.length() > 0) ||
            rule.has("process") || rule.has("attrs")
        if (!hasMatcher) return true
        if (ips != null && anyBroad(ips) {
                it == "0.0.0.0/0" || it == "::/0" ||
                    it.equals("geoip:all", ignoreCase = true)
            }
        ) {
            return true
        }
        if (sources != null && anyBroad(sources) {
                it == "0.0.0.0/0" || it == "::/0"
            }
        ) {
            return true
        }
        if (domains != null &&
            anyBroad(domains) {
                val d = it.trim().lowercase()
                d == "regexp:.*" || d == "regexp:.+" ||
                    d == "keyword:" || d == "domain:" ||
                    d == "full:" || d == "geosite:all" ||
                    d.isBlank()
            }
        ) {
            return true
        }
        if (port.replace(" ", "").split(",").any {
                it in setOf("0-65535", "1-65535")
            } ||
            sourcePort.replace(" ", "").split(",").any {
                it in setOf("0-65535", "1-65535")
            }
        ) {
            return true
        }
        return false
    }

    // Antrean 3: campuran sempit+lebar tetap luas —
    // satu entri lebar (0.0.0.0/0, geosite:all, dst)
    // di antara entri sempit membuat rule direct
    // mencakup semuanya. Dulu allBroad meloloskan
    // campuran seperti [geoip:private, 0.0.0.0/0].
    private fun anyBroad(
        array: JSONArray,
        isBroad: (String) -> Boolean
    ): Boolean {
        for (i in 0 until array.length()) {
            if (isBroad(array.optString(i))) return true
        }
        return false
    }
}
