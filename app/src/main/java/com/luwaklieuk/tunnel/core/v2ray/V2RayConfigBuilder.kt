package com.luwaklieuk.tunnel.core.v2ray


import com.luwaklieuk.tunnel.core.V2RayProtocol
import com.luwaklieuk.tunnel.core.TunnelMode
import com.luwaklieuk.tunnel.core.V2RayTransport
import com.luwaklieuk.tunnel.core.ss.LegacyShadowsocks
import com.luwaklieuk.tunnel.core.config.LuwakConfig
import com.luwaklieuk.tunnel.core.config.ShadowsocksMethod
import org.json.JSONArray
import org.json.JSONObject

/**
 * Membangun config JSON Xray-core (format yang sama dengan yang
 * dipakai v2rayNG) dari LuwakConfig + pilihan UI Home
 * (protokol, transport, TLS, REALITY — semuanya sudah disalin ke
 * LuwakConfig oleh HomeViewModel sebelum CONNECT).
 *
 * Arsitektur (sama seperti SSH + Websocket):
 *  - Inbound SOCKS di 127.0.0.1:{socksPort} (UDP on) — hev
 *    meneruskan trafik TUN ke sini.
 *  - Outbound utama sesuai protokol + transport yang dipilih.
 *  - Outbound "direct" (freedom) untuk IP privat, "blocked"
 *    (blackhole) sebagai penampung.
 *  - DNS core memakai dnsServer dari config (default 1.1.1.1).
 *
 * Routing memakai CIDR IP privat literal (10/8, 172.16/12,
 * 192.168/16, 127/8, 169.254/16, CGNAT 100.64/10, IPv6
 * privat fc00::/7 + link-local fe80::/10 + ::1/128) —
 * BUKAN geoip:private — supaya
 * core tetap jalan walau geoip.dat tidak terbaca. File
 * geoip.dat/geosite.dat dari AAR tetap bisa dibaca core lewat
 * fallback APK assets (libv2ray_assets.go) kalau ada rule
 * geoip di masa depan.
 *
 * Validasi JUJUR: validate() mengembalikan pesan alasan kalau
 * config tidak lengkap untuk protokol yang dipilih — engine
 * mengembalikan Failed dengan pesan itu, jangan pura-pura connect.
 *
 * Yang TIDAK didukung core Xray (jadi Failed yang jelas):
 *  - Hysteria2: Xray-core tidak punya outbound hysteria2.
 *  - REALITY tanpa public key — HANYA protokol stream
 *    (VMess/VLESS/Trojan); SS/WG/SOCKS5/HTTP tidak
 *    membangun streamSettings, flag REALITY/flow mereka
 *    tersimpan saja dan TIDAK memblokir connect (0.1.68).
 *  - Flow (mis. xtls-rprx-vision) tanpa TLS/REALITY —
 *    hanya VLESS yang memakai flow.
 *
 * Mux (config.v2rayMux): hanya VMess/VLESS tanpa flow — lihat
 * muxApplies(). Protokol lain/flow mengabaikannya dan engine
 * me-log pengabaian itu (ModeEngines), bukan diam-diam.
 */
object V2RayConfigBuilder {

    /**
     * Kembalikan null kalau config cukup lengkap untuk dijalankan,
     * atau pesan alasan yang jelas kalau tidak.
     */
    fun validate(config: LuwakConfig): String? {
        when (config.v2rayProtocol) {
            V2RayProtocol.VMESS, V2RayProtocol.VLESS -> {
                if (config.v2rayUuid.isBlank()) {
                    return "UUID V2Ray kosong — impor konfig V2Ray yang berisi UUID " +
                        "(vmess:// / vless:// atau ekspor terbuka/.lwk dengan field v2ray_uuid)"
                }
            }
            V2RayProtocol.TROJAN -> {
                if (config.v2rayPassword.isBlank()) {
                    return "Password Trojan kosong — impor konfig Trojan yang berisi password"
                }
            }
            V2RayProtocol.SHADOWSOCKS -> {
                if (config.v2rayPassword.isBlank()) {
                    return "Password Shadowsocks kosong — impor konfig yang berisi password"
                }
                if (config.v2rayMethod.isBlank()) {
                    return "Metode Shadowsocks kosong — impor konfig yang berisi metode enkripsi"
                }
                // Standalone legacy (0.3.1, routing diperbaiki
                // 0.3.2): cipher stream lama + plugin obfs
                // ditangani LegacyShadowsocks, BUKAN Xray.
                // Validator ini jalan sebelum engine, jadi
                // jangan tolak plugin di sini untuk mode
                // standalone — itu yang membatalkan CONNECT
                // aes-256-cfb + obfs di HP walau engine siap.
                if (config.mode == TunnelMode.SHADOWSOCKS &&
                    LegacyShadowsocks.usesLegacyPath(config)
                ) {
                    if (!LegacyShadowsocks.isLegacy(
                            config.v2rayMethod
                        )
                    ) {
                        return "Shadowsocks plugin obfs hanya " +
                            "jalan di jalur legacy cipher stream " +
                            "(aes-128/192/256-cfb/ctr); method " +
                            "'${config.v2rayMethod}' + plugin belum " +
                            "didukung — hapus plugin untuk jalur " +
                            "Xray atau pakai method cipher lama."
                    }
                    LegacyShadowsocks.parsePlugin(
                        config.ssPlugin
                    ).second?.let { return it }
                } else if (config.ssPlugin.isNotBlank()) {
                    return "Konfig Shadowsocks memakai plugin SIP003 " +
                        "(${config.ssPlugin.substringBefore(';')}) — jalur " +
                        "Xray tidak menjalankan plugin; plugin obfs " +
                        "jalan di mode Shadowsocks standalone jalur " +
                        "legacy cipher stream."
                } else if (ShadowsocksMethod.normalize(config.v2rayMethod) !in
                    SUPPORTED_SS_METHODS
                ) {
                    return "Metode Shadowsocks '${config.v2rayMethod}' tidak " +
                        "didukung core Xray — pakai salah satu: " +
                        SUPPORTED_SS_METHODS.joinToString(", ")
                }
            }
            // SOCKS5/HTTP: proxy TANPA auth itu valid (noauth) —
            // jadi tidak ada validasi kredensial di sini. Kalau
            // server ternyata butuh auth dan tidak ada, koneksi
            // gagal di runtime (core tetap jalan, trafik tidak
            // mengalir) — lihat batasan di docs/V2RAY_CORE.md.
            V2RayProtocol.SOCKS5, V2RayProtocol.HTTP -> {
            }
            V2RayProtocol.WIREGUARD -> {
                if (config.v2rayWireguardPrivateKey.isBlank() ||
                    config.v2rayWireguardPublicKey.isBlank()
                ) {
                    return "WireGuard butuh private key + public key — " +
                        "impor konfig yang berisi keduanya"
                }
                if (!isWireGuardKey(config.v2rayWireguardPrivateKey)) {
                    return "Private key WireGuard tidak valid — harus " +
                        "Base64 32 byte (44 karakter, diakhiri '=')"
                }
                if (!isWireGuardKey(config.v2rayWireguardPublicKey)) {
                    return "Public key WireGuard tidak valid — harus " +
                        "Base64 32 byte (44 karakter, diakhiri '=')"
                }
                if (config.v2rayWireguardPresharedKey.isNotBlank() &&
                    !isWireGuardKey(config.v2rayWireguardPresharedKey)
                ) {
                    return "Preshared key WireGuard tidak valid — harus " +
                        "Base64 32 byte (44 karakter, diakhiri '=')"
                }
                val address = config.wireguardAddress.ifBlank { "10.0.0.2/32" }
                if (!isCidr(address)) {
                    return "Address WireGuard '$address' tidak valid — " +
                        "pakai format CIDR, mis. 10.0.0.2/32"
                }
                val allowed = parseAllowedIps(config.wireguardAllowedIps)
                    .ifEmpty { listOf("0.0.0.0/0") }
                val badAllowed = allowed.firstOrNull { !isCidr(it) }
                if (badAllowed != null) {
                    return "Allowed IPs WireGuard '$badAllowed' tidak " +
                        "valid — pakai CIDR dipisah koma/baris, mis. 0.0.0.0/0"
                }
                if (config.wireguardMtu != 0 && config.wireguardMtu !in 576..9000) {
                    return "MTU WireGuard ${config.wireguardMtu} di luar " +
                        "576-9000 — kosongkan untuk default 1420"
                }
            }
            V2RayProtocol.HYSTERIA2 -> {
                return "Hysteria2 tidak didukung core Xray — pilih protokol lain " +
                    "(VMess/VLESS/Trojan/Shadowsocks), atau pakai mode " +
                    "Hysteria2 standalone"
            }
        }
        // REALITY hanya dibangun untuk protokol stream;
        // untuk SS/WG/SOCKS5/HTTP flag-nya tersimpan saja
        // (log engine mengatakannya) dan tidak boleh
        // memblokir connect hanya karena public key kosong.
        val streamProtocol = config.v2rayProtocol in setOf(
            V2RayProtocol.VMESS,
            V2RayProtocol.VLESS,
            V2RayProtocol.TROJAN
        )
        if (streamProtocol && config.v2rayReality &&
            config.v2rayRealityPublicKey.isBlank()
        ) {
            return "REALITY butuh public key — impor konfig yang berisi " +
                "reality_public_key (pbk) + short_id"
        }
        // Xray menolak VLESS tanpa TLS/enkripsi untuk
        // host publik (terbukti di HP 0.2.79: Non-TLS
        // WebSocket/Upgrade gagal config error). Tolak
        // jujur sebelum CONNECT, kecuali host privat/
        // lokal yang memang diizinkan Xray.
        if (config.v2rayProtocol == V2RayProtocol.VLESS &&
            !config.v2rayTls && !config.useTls &&
            !config.v2rayReality &&
            !isPrivateOrLocalHost(config.serverHost)
        ) {
            return "VLESS Non-TLS tidak bisa jalan di core " +
                "Xray untuk host publik — pakai varian " +
                "TLS/gRPC/Upgrade TLS dari provider, atau " +
                "nyalakan TLS bila server mendukungnya"
        }
        // Flow hanya dipakai outbound VLESS; flow tersimpan
        // di protokol lain diabaikan, bukan pemblokir.
        if (config.v2rayProtocol == V2RayProtocol.VLESS &&
            config.v2rayFlow.isNotBlank() &&
            !config.v2rayTls && !config.useTls &&
            !config.v2rayReality
        ) {
            return "Flow ${config.v2rayFlow} butuh TLS/REALITY — " +
                "nyalakan TLS atau REALITY di Home"
        }
        return null
    }

    /**
     * Mux benar-benar diterapkan ke outbound? Hanya VMess/VLESS
     * (mux.cool memang hanya untuk dua protokol itu — Trojan/
     * Shadowsocks/WireGuard/SOCKS/HTTP tidak mendukungnya) dan
     * hanya tanpa flow (xtls-rprx-vision butuh koneksi langsung,
     * tidak kompatibel mux — v2rayNG juga mematikan mux saat
     * flow terisi). Dipakai builder + log engine supaya keduanya
     * tidak pernah beda cerita.
     */
    /** Host privat/lokal: pengecualian aturan VLESS Xray. */
    fun isPrivateOrLocalHost(host: String): Boolean {
        val h = host.trim().lowercase().removeSurrounding("[", "]")
        if (h == "localhost" || h == "::1" ||
            h.endsWith(".local")
        ) {
            return true
        }
        val parts = h.split('.').mapNotNull { it.toIntOrNull() }
        if (parts.size != 4 || parts.any { it !in 0..255 }) {
            return false
        }
        return parts[0] == 10 || parts[0] == 127 ||
            (parts[0] == 172 && parts[1] in 16..31) ||
            (parts[0] == 192 && parts[1] == 168) ||
            (parts[0] == 169 && parts[1] == 254)
    }

    fun muxApplies(config: LuwakConfig): Boolean =
        config.v2rayMux &&
            (config.v2rayProtocol == V2RayProtocol.VMESS ||
                config.v2rayProtocol == V2RayProtocol.VLESS) &&
            config.v2rayFlow.isBlank()

    /** Bangun config JSON Xray-core. Panggil hanya setelah validate() == null. */
    fun build(config: LuwakConfig): String {
        val root = JSONObject()

        root.put("log", JSONObject().put("loglevel", "warning"))

        root.put(
            "dns",
            JSONObject().put(
                "servers",
                JSONArray().put(config.dnsServer.ifBlank { "1.1.1.1" })
                    .apply {
                        val dns2 = config.dnsServer2.trim()
                        if (dns2.isNotBlank() &&
                            dns2 != config.dnsServer.trim()
                        ) {
                            put(dns2)
                        }
                    }
            )
        )

        // Inbound SOCKS — satu-satunya pintu masuk trafik dari hev.
        val socksInbound = JSONObject()
        socksInbound.put("port", config.socksPort)
        socksInbound.put("listen", "127.0.0.1")
        socksInbound.put("protocol", "socks")
        socksInbound.put(
            "settings",
            JSONObject()
                .put(
                    "auth",
                    if (config.localSocksUser.isNotEmpty()) {
                        "password"
                    } else {
                        "noauth"
                    }
                )
                .put("udp", true)
                .apply {
                    if (config.localSocksUser.isNotEmpty()) {
                        put(
                            "accounts",
                            JSONArray().put(
                                JSONObject()
                                    .put("user", config.localSocksUser)
                                    .put("pass", config.localSocksPass)
                            )
                        )
                    }
                }
        )
        root.put("inbounds", JSONArray().put(socksInbound))

        val outbounds = JSONArray()
        outbounds.put(buildMainOutbound(config))
        outbounds.put(JSONObject().put("protocol", "freedom").put("tag", "direct"))
        outbounds.put(JSONObject().put("protocol", "blackhole").put("tag", "blocked"))
        root.put("outbounds", outbounds)

        // IP privat langsung (direct), sisanya lewat tunnel.
        // Point 7 audit v0.2.44: perlakuan disamakan untuk
        // CGNAT dan IPv6 privat/link-local/loopback, dan
        // engine me-log bypass LAN ini per sesi (ModeEngines)
        // supaya tidak diam-diam.
        val privateRule = JSONObject()
        privateRule.put("type", "field")
        privateRule.put(
            "ip",
            JSONArray()
                .put("10.0.0.0/8")
                .put("172.16.0.0/12")
                .put("192.168.0.0/16")
                .put("127.0.0.0/8")
                .put("169.254.0.0/16")
                .put("100.64.0.0/10")
                .put("::1/128")
                .put("fc00::/7")
                .put("fe80::/10")
        )
        privateRule.put("outboundTag", "direct")
        root.put(
            "routing",
            JSONObject()
                .put("domainStrategy", "IPIfNonMatch")
                .put("rules", JSONArray().put(privateRule))
        )

        return root.toString()
    }

    private fun buildMainOutbound(config: LuwakConfig): JSONObject {
        val outbound = JSONObject()
        when (config.v2rayProtocol) {
            V2RayProtocol.VMESS -> {
                outbound.put("protocol", "vmess")
                val user = JSONObject()
                user.put("id", config.v2rayUuid)
                user.put("alterId", config.v2rayAlterId)
                user.put("security", config.v2raySecurity.ifBlank { "auto" })
                val vnext = JSONObject()
                vnext.put("address", config.serverHost)
                vnext.put("port", config.serverPort)
                vnext.put("users", JSONArray().put(user))
                outbound.put("settings", JSONObject().put("vnext", JSONArray().put(vnext)))
                outbound.put("streamSettings", buildStreamSettings(config))
            }
            V2RayProtocol.VLESS -> {
                outbound.put("protocol", "vless")
                val user = JSONObject()
                user.put("id", config.v2rayUuid)
                if (config.v2rayFlow.isNotBlank()) {
                    user.put("flow", config.v2rayFlow)
                }
                user.put("encryption", "none")
                val vnext = JSONObject()
                vnext.put("address", config.serverHost)
                vnext.put("port", config.serverPort)
                vnext.put("users", JSONArray().put(user))
                outbound.put("settings", JSONObject().put("vnext", JSONArray().put(vnext)))
                outbound.put("streamSettings", buildStreamSettings(config))
            }
            V2RayProtocol.TROJAN -> {
                outbound.put("protocol", "trojan")
                val server = JSONObject()
                server.put("address", config.serverHost)
                server.put("port", config.serverPort)
                server.put("password", config.v2rayPassword)
                outbound.put("settings", JSONObject().put("servers", JSONArray().put(server)))
                outbound.put("streamSettings", buildStreamSettings(config))
            }
            V2RayProtocol.SHADOWSOCKS -> {
                outbound.put("protocol", "shadowsocks")
                val server = JSONObject()
                server.put("address", config.serverHost)
                server.put("port", config.serverPort)
                server.put(
                    "method",
                    ShadowsocksMethod.normalize(config.v2rayMethod)
                )
                server.put("password", config.v2rayPassword)
                // UoT: UDP lewat TCP — perlu karena trafik UDP dari
                // hev masuk lewat SOCKS, dan SS tanpa UoT tidak bisa
                // membawa UDP di atas satu koneksi TCP.
                server.put("uot", true)
                outbound.put("settings", JSONObject().put("servers", JSONArray().put(server)))
            }
            V2RayProtocol.SOCKS5 -> {
                outbound.put("protocol", "socks")
                outbound.put("settings", JSONObject().put("servers", JSONArray().put(buildProxyServer(config))))
            }
            V2RayProtocol.HTTP -> {
                outbound.put("protocol", "http")
                outbound.put("settings", JSONObject().put("servers", JSONArray().put(buildProxyServer(config))))
            }
            V2RayProtocol.WIREGUARD -> {
                outbound.put("protocol", "wireguard")
                val settings = JSONObject()
                settings.put("secretKey", config.v2rayWireguardPrivateKey)
                settings.put("address", JSONArray().put(config.wireguardAddress.ifBlank { "10.0.0.2/32" }))
                val peer = JSONObject()
                peer.put("publicKey", config.v2rayWireguardPublicKey)
                if (config.v2rayWireguardPresharedKey.isNotBlank()) {
                    peer.put("preSharedKey", config.v2rayWireguardPresharedKey)
                }
                peer.put("endpoint", wireGuardEndpoint(config.serverHost, config.serverPort))
                val allowedIps = JSONArray()
                parseAllowedIps(config.wireguardAllowedIps)
                    .ifEmpty { listOf("0.0.0.0/0") }
                    .forEach { allowedIps.put(it) }
                peer.put("allowedIPs", allowedIps)
                peer.put("keepAlive", 25)
                settings.put("peers", JSONArray().put(peer))
                settings.put("mtu", if (config.wireguardMtu in 576..9000) config.wireguardMtu else 1420)
                outbound.put("settings", settings)
            }
            V2RayProtocol.HYSTERIA2 -> {
                // validate() sudah menolak protokol ini — tidak boleh
                // sampai ke sini. Kalau sampai, lempar supaya engine
                // gagal dengan jelas, bukan config JSON setengah jadi.
                throw IllegalStateException("Hysteria2 tidak didukung core Xray")
            }
        }
        if (muxApplies(config)) {
            // Dua skema ditulis SEKALIGUS, sengaja:
            // - Core yang ter-bundle di libv2ray.aar v26.12.11
            //   adalah snapshot Xray-core 2026-11-09 (go.mod di
            //   docs/V2RAY_CORE.md) — skema mux-nya top-level
            //   "mux" {enabled, concurrency} ala v2rayNG.
            // - Xray-core sesudah PR #7364 (merged 2026-11-25)
            //   memindah mux ke settings.multiplex
            //   {concurrency, xudpConcurrency, xudpProxyUDP443}
            //   dan MENGABAIKAN top-level "mux" (hanya warning).
            // Field tak dikenal diabaikan parser JSON Xray, jadi
            // core lama membaca "mux", core baru membaca
            // "settings.multiplex" — concurrency 8 = default
            // mux.cool/v2rayNG. xudpConcurrency 0 = UDP ikut
            // pool bersama; xudpProxyUDP443 reject = default
            // upstream (QUIC/UDP-443 tidak dimux).
            outbound.put(
                "mux",
                JSONObject()
                    .put("enabled", true)
                    .put("concurrency", 8)
                    .put("xudpConcurrency", 0)
            )
            outbound.optJSONObject("settings")?.put(
                "multiplex",
                JSONObject()
                    .put("concurrency", 8)
                    .put("xudpConcurrency", 0)
                    .put("xudpProxyUDP443", "reject")
            )
        }
        return outbound
    }

    /** Server untuk outbound SOCKS5/HTTP (proxy biasa). */
    private fun buildProxyServer(config: LuwakConfig): JSONObject {
        val server = JSONObject()
        server.put("address", config.serverHost)
        server.put("port", config.serverPort)
        // Username/password: untuk SOCKS5/HTTP, akun disimpan di
        // sshUsername/sshPassword (dipakai juga importer .hc/.dtunnel
        // untuk field user/pass) — fallback ke v2rayPassword kalau
        // username kosong tapi password ada.
        val user = config.sshUsername.ifBlank { "" }
        val pass = config.sshPassword.ifBlank { config.v2rayPassword }
        if (user.isNotBlank() || pass.isNotBlank()) {
            val account = JSONObject()
            account.put("user", user)
            account.put("pass", pass)
            server.put("users", JSONArray().put(account))
        }
        return server
    }

    /** streamSettings untuk protokol berbasis stream (VMess/VLESS/Trojan). */
    private fun buildStreamSettings(config: LuwakConfig): JSONObject {
        val ss = JSONObject()
        ss.put("network", networkName(config.v2rayTransport))
        // Metode TLS gabungan (useTls) = security tls yang
        // sama; allowInsecure diteruskan apa adanya.
        val security = when {
            config.v2rayReality -> "reality"
            config.v2rayTls || config.useTls -> "tls"
            else -> "none"
        }
        ss.put("security", security)
        if (config.v2rayReality) {
            val reality = JSONObject()
            reality.put("serverName", config.sni.ifBlank { config.serverHost })
            reality.put("publicKey", config.v2rayRealityPublicKey)
            reality.put("shortId", config.v2rayRealityShortId)
            reality.put("fingerprint", config.v2rayRealityFingerprint.ifBlank { "chrome" })
            ss.put("realitySettings", reality)
        } else if (config.v2rayTls || config.useTls) {
            val tls = JSONObject()
            tls.put("serverName", config.sni.ifBlank { config.serverHost })
            tls.put("allowInsecure", config.allowInsecure)
            tls.put(
                "fingerprint",
                config.v2rayRealityFingerprint.ifBlank { "chrome" }
            )
            val alpn = config.v2rayAlpn.split(',')
                .map { it.trim() }.filter { it.isNotEmpty() }
            if (alpn.isNotEmpty()) {
                tls.put("alpn", JSONArray(alpn))
            }
            ss.put("tlsSettings", tls)
        }
        when (config.v2rayTransport) {
            V2RayTransport.WEBSOCKET -> {
                val ws = JSONObject()
                ws.put("path", config.v2rayPath.ifBlank { "/" })
                val headers = JSONObject()
                headers.put("Host", config.v2rayHost.ifBlank { config.serverHost })
                ws.put("headers", headers)
                ss.put("wsSettings", ws)
            }
            V2RayTransport.GRPC -> {
                val grpc = JSONObject()
                if (config.v2rayServiceName.isNotBlank()) {
                    grpc.put("serviceName", config.v2rayServiceName)
                }
                ss.put("grpcSettings", grpc)
            }
            V2RayTransport.HTTP_UPGRADE -> {
                val http = JSONObject()
                http.put("path", config.v2rayPath.ifBlank { "/" })
                http.put("host", config.v2rayHost.ifBlank { config.serverHost })
                ss.put("httpupgradeSettings", http)
            }
            V2RayTransport.XHTTP -> {
                val xhttp = JSONObject()
                xhttp.put("path", config.v2rayPath.ifBlank { "/" })
                xhttp.put("host", config.v2rayHost.ifBlank { config.serverHost })
                xhttp.put("mode", "auto")
                ss.put("xhttpSettings", xhttp)
            }
            V2RayTransport.MKCP -> {
                val kcp = JSONObject()
                kcp.put("mtu", 1350)
                kcp.put("tti", 20)
                kcp.put("uplinkCapacity", 5)
                kcp.put("downlinkCapacity", 20)
                kcp.put("congestion", false)
                kcp.put("readBufferSize", 2)
                kcp.put("writeBufferSize", 2)
                kcp.put("header", JSONObject().put("type", "none"))
                ss.put("kcpSettings", kcp)
            }
            V2RayTransport.RAW -> {
                ss.put("tcpSettings", JSONObject().put("header", JSONObject().put("type", "none")))
            }
        }
        return ss
    }

    /** Cipher Shadowsocks yang dikenal outbound Xray. */
    val SUPPORTED_SS_METHODS: List<String> = listOf(
        "aes-128-gcm", "aes-256-gcm", "chacha20-poly1305",
        "xchacha20-poly1305", "aes-128-ctr", "aes-192-ctr",
        "aes-256-ctr", "aes-128-cfb", "aes-192-cfb", "aes-256-cfb",
        "2022-blake3-aes-128-gcm", "2022-blake3-aes-256-gcm",
        "2022-blake3-chacha20-poly1305", "plain", "none"
    )

    /**
     * AllowedIPs WireGuard (point 12 audit v0.2.44):
     * terima pemisah koma, titik koma, baris baru, dan
     * spasi — config .conf asli sering menulis beberapa
     * baris AllowedIPs / daftar panjang yang terpotong
     * baris. Dulu hanya koma, sisanya false-negative.
     */
    fun parseAllowedIps(raw: String): List<String> =
        raw.split(',', ';', '\n', '\r', ' ', '\t')
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .distinct()

    /**
     * Endpoint WireGuard: host IPv6 literal wajib bracket
     * [alamat]:port, host lain apa adanya. Bracket yang
     * sudah ada tidak digandakan.
     */
    fun wireGuardEndpoint(host: String, port: Int): String {
        val h = host.trim()
        return if (':' in h && !h.startsWith("[")) {
            "[$h]:$port"
        } else {
            "$h:$port"
        }
    }

    /** Kunci WireGuard: Base64 standar 32 byte = 44 char, padding "=". */
    fun isWireGuardKey(key: String): Boolean {
        val k = key.trim()
        if (k.length != 44 || !k.endsWith("=")) return false
        return try {
            android.util.Base64.decode(k, android.util.Base64.DEFAULT).size == 32
        } catch (_: Exception) {
            false
        }
    }

    /** CIDR IPv4/IPv6 sederhana: alamat/prefix numerik dalam rentang.
     *  Publik sejak 0.1.81 supaya editor memvalidasi Address/
     *  Allowed IPs WireGuard dengan aturan yang sama persis. */
    fun isCidr(value: String): Boolean {
        val parts = value.trim().split('/')
        if (parts.size != 2 || parts[0].isBlank()) return false
        val prefix = parts[1].toIntOrNull() ?: return false
        val maxPrefix = if (':' in parts[0]) 128 else 32
        if (prefix !in 0..maxPrefix) return false
        return if (':' in parts[0]) {
            parts[0].all { it.isDigit() || it in 'a'..'f' || it in 'A'..'F' || it == ':' || it == '.' }
        } else {
            val octets = parts[0].split('.')
            octets.size == 4 && octets.all { (it.toIntOrNull() ?: -1) in 0..255 }
        }
    }

    private fun networkName(transport: V2RayTransport): String {
        return when (transport) {
            V2RayTransport.RAW -> "tcp"
            V2RayTransport.WEBSOCKET -> "ws"
            V2RayTransport.GRPC -> "grpc"
            V2RayTransport.HTTP_UPGRADE -> "httpupgrade"
            V2RayTransport.XHTTP -> "xhttp"
            V2RayTransport.MKCP -> "kcp"
        }
    }
}
