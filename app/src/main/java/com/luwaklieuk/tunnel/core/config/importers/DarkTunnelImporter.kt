package com.luwaklieuk.tunnel.core.config.importers

import com.luwaklieuk.tunnel.core.TunnelMode
import com.luwaklieuk.tunnel.core.V2RayProtocol
import com.luwaklieuk.tunnel.core.V2RayTransport
import com.luwaklieuk.tunnel.core.config.ConfigFormat
import com.luwaklieuk.tunnel.core.config.ConfigImporter
import com.luwaklieuk.tunnel.core.config.ImportResult
import com.luwaklieuk.tunnel.core.config.LuwakConfig
import com.luwaklieuk.tunnel.core.config.OpenVpn
import com.luwaklieuk.tunnel.core.config.UdpCustom
import org.json.JSONObject

/**
 * DarkTunnel (.dark / .dtunnel / .dt).
 *
 * Format .dark ASLI (terverifikasi dari file user
 * 2026-12-13, struktur saja): teks "darktunnel://" +
 * Base64(JSON), padding Base64 bisa hilang. JSON lapisan
 * luar: { "type": ..., "name": ..., "<sub>Config": {...},
 * "encryptedLockedConfig": "..." }.
 *
 * 8 tipe (bedah DarkTunnel 1.0.26 §6): SSH, SSH_DNSTT,
 * OPENVPN, VMESS, VLESS, TROJAN, SHADOWSOCKS, dan V2Ray
 * Custom Config (JSON Xray mentah). Pemetaan:
 * - SSH + inject DIRECT_SNI -> SSH + SSL/TLS (terverifikasi
 *   dari config semi-locked user, port 443).
 * - SSH + inject PROXY_SNI -> SSH + SSL/TLS, proxyHost/
 *   proxyPort tersimpan di field proxy + catatan jujur
 *   (CONNECT mode SSH lewat HTTP CONNECT proxy).
 * - SSH tanpa inject: payload websocket -> SSH+Websocket,
 *   payload lain -> SSH+Payload, tanpa payload -> SSH Direct.
 * - SSH_DNSTT -> SlowDNS + field dnstt* tersimpan
 *   (engine SlowDNS nyata 0.1.13, SSH over DNSTT UDP).
 * - OPENVPN -> OpenVPN + teks .ovpn UTUH ke rawOvpnConfig
 *   (fondasi 0.1.15; engine OpenVPN3 MPL-2.0 menyusul).
 *   Teks tidak dibuang lagi; direktif berbahaya di dalamnya
 *   ditandai di catatan (sanitasi wajib di engine nanti).
 * - VMESS/VLESS/TROJAN/SHADOWSOCKS -> V2Ray + protokolnya.
 * - V2Ray Custom -> V2Ray + rawV2rayJson tersimpan
 *   (engine belum membaca JSON mentah — catatan jujur).
 *
 * Field terbaca (bedah §6.3): host/port/username/password,
 * payload/payloadEnhanced/encodedPayload, proxyHost/
 * proxyPort, sni, udpgwPort, socks5Port (-> socksPort),
 * httpPort (-> localHttpPort), dnsttServerName/
 * dnsttPublicKey/dnsttUdpDnsHost/dnsttUdpDnsPort (+ alias
 * udpDnsHost/udpDnsPort), uuid/alterId/security/
 * transportNetwork/wsPath/wsHeaderHost/grpcServiceName/
 * tls/sni/fingerprint/mux/method, configMessage/
 * configConnectedMessage/configLockedMessage.
 * Nama sub-config persis selain sshTunnelConfig{sshConfig,
 * injectConfig} (terverifikasi) berasal dari bedah model;
 * karena itu pencarian field LENIENT: semua object
 * bersarang diratakan + alias, jadi variasi penempatan
 * field tetap terbaca.
 *
 * TERKUNCI: encryptedLockedConfig = bagian config yang
 * dienkripsi pembuatnya. Terkunci penuh (tidak ada field
 * server terbaca) -> gagal jujur + nama config, JANGAN
 * dibobol. Semi-locked (sshConfig terbaca, payload/SNI
 * terkunci — kasus iflix-Jabar user) -> impor bagian
 * terbaca + catatan.
 */
class DarkTunnelImporter : ConfigImporter {
    override val format = ConfigFormat.DARK_TUNNEL

    override fun import(fileName: String, bytes: ByteArray): ImportResult {
        val json = decodeOuterJson(bytes) ?: return ImportResult.Failure(
            fileName,
            "File DarkTunnel tidak terbaca: bukan format darktunnel:// " +
                "(Base64 JSON) dan bukan JSON yang valid. Ekspor ulang dari " +
                "DarkTunnel, atau isi manual di Config."
        )
        val objects = JsonLenient.flatten(json)
        val merged = JsonLenient.merge(objects)
        val locked = json.optString("encryptedLockedConfig", "").isNotBlank()
        val name = JsonLenient.firstString(objects, "name", "config_name", "configName")
            .ifBlank { fileName.substringBeforeLast('.') }
        val typeRaw = json.optString("type", "").trim().uppercase()
        val injectMode = json.optJSONObject("sshTunnelConfig")
            ?.optJSONObject("injectConfig")?.optString("mode", "")
            ?.trim()?.uppercase()
            ?: JsonLenient.firstString(objects, "injectMode").uppercase()
        // enabled HANYA dari injectConfig (object lain bisa
        // punya "enabled" dengan arti berbeda).
        val injectEnabled = json.optJSONObject("sshTunnelConfig")
            ?.optJSONObject("injectConfig")
            ?.let { cfg ->
                when (val value = cfg.opt("enabled")) {
                    is Boolean -> value
                    is String -> value.trim().lowercase() in setOf("true", "1", "yes", "on")
                    else -> null
                }
            } ?: true

        // --- field umum terbaca ---
        var serverHost = JsonLenient.firstString(
            objects,
            "host", "server", "ssh_server", "sshHost", "ssh_host",
            "hostName", "hostname", "host_name", "serverHost",
            "server_host", "address", "add"
            // "server_name" SENGAJA tidak di sini: itu SNI di
            // banyak file, bukan host.
        )
        var serverPort = JsonLenient.firstInt(
            objects, 0,
            "port", "ssh_port", "sshPort", "serverPort", "server_port"
        )
        var sshUsername = JsonLenient.firstString(
            objects,
            "username", "user", "sshUsername", "ssh_username", "userName", "login"
        )
        var sshPassword = JsonLenient.firstString(
            objects,
            "password", "pass", "sshPassword", "ssh_password"
        )
        val combinedAccount = JsonLenient.findCombinedAccount(objects)
        combinedAccount?.let { combined ->
            if (serverHost.isBlank()) {
                serverHost = combined.host
                if (serverPort == 0) serverPort = combined.port
            }
            if (sshUsername.isBlank()) sshUsername = combined.username
            if (sshPassword.isBlank()) sshPassword = combined.password
        }
        // OpenVPN: teks .ovpn utuh dicari di string terbaca
        // (kunci openvpn/ovpn didahulukan); host/port bisa
        // hanya ada di baris remote teks itu.
        val rawOvpnText = extractRawOvpn(objects)
        val ovpnParsed = if (rawOvpnText.isNotBlank()) {
            OpenVpn.parse(rawOvpnText)
        } else {
            null
        }
        if (serverHost.isBlank() && ovpnParsed?.hasRemote == true) {
            serverHost = ovpnParsed.remoteHost
            if (serverPort == 0 && !ovpnParsed.remotePortInvalid) {
                serverPort = ovpnParsed.remotePort
            }
        }

        var payload = JsonLenient.firstString(
            objects, "payload", "custom_payload", "customPayload"
        )
        // payloadEnhanced: toggle boolean menurut bedah; kalau
        // ternyata string payload dan payload utama kosong,
        // pakai sebagai payload (lenient, tidak membuang data).
        val payloadEnhancedRaw = JsonLenient.firstString(objects, "payloadEnhanced")
        val payloadEnhanced = JsonLenient.firstBoolean(objects, "payloadEnhanced") ?: false
        if (payload.isBlank() && payloadEnhancedRaw.isNotBlank() &&
            payloadEnhancedRaw.lowercase() !in setOf("true", "false")
        ) {
            payload = payloadEnhancedRaw
        }
        if (payload.isBlank()) {
            val encoded = JsonLenient.firstString(objects, "encodedPayload")
            if (encoded.isNotBlank()) {
                JsonLenient.decodeBase64Text(encoded)?.let { payload = it }
            }
        }

        val sni = JsonLenient.firstString(
            objects, "sni", "serverName", "server_name", "host_header", "hostHeader"
        )
        var proxyHost = JsonLenient.firstString(objects, "proxyHost", "proxy_host")
        var proxyPort = JsonLenient.firstInt(objects, 0, "proxyPort", "proxy_port")
        if (proxyHost.isBlank()) {
            val proxyText = JsonLenient.firstString(objects, "proxy")
            if (proxyText.isNotBlank()) {
                val split = JsonLenient.splitHostPort(proxyText)
                proxyHost = split.first
                if (proxyPort == 0) proxyPort = split.second
            }
        }
        val socks5Port = JsonLenient.firstInt(objects, 0, "socks5Port", "socksPort")
        val configMessage = JsonLenient.firstString(objects, "configMessage")
        val configConnectedMessage =
            JsonLenient.firstString(objects, "configConnectedMessage")
        val configLockedMessage =
            JsonLenient.firstString(objects, "configLockedMessage")

        // --- tipe -> mode + protokol + catatan jujur ---
        val notes = mutableListOf<String>()
        var protocolHint: V2RayProtocol? = null
        var rawV2rayJson = ""
        val mode: TunnelMode = when {
            // Akun ber-range host:1-65535@username:password
            // adalah akun UDP Custom yang khas.
            combinedAccount?.portRange?.isNotBlank() == true -> {
                notes.add(UdpCustom.ENGINE_NOTE)
                TunnelMode.UDP_CUSTOM
            }
            typeRaw == "SSH_DNSTT" || typeRaw == "DNSTT" -> {
                notes.add(
                    "Config SSH lewat DNSTT: engine SlowDNS nyata " +
                        "(SSH over DNSTT, resolver UDP saja) — butuh " +
                        "nameserver, public key, dan akun SSH; resolver " +
                        "kosong memakai default 8.8.8.8:53."
                )
                TunnelMode.SLOW_DNS
            }
            typeRaw == "OPENVPN" -> {
                notes.add(OpenVpn.ENGINE_NOTE)
                TunnelMode.OPEN_VPN
            }
            typeRaw == "VMESS" -> {
                protocolHint = V2RayProtocol.VMESS
                TunnelMode.V2RAY
            }
            typeRaw == "VLESS" -> {
                protocolHint = V2RayProtocol.VLESS
                TunnelMode.V2RAY
            }
            typeRaw == "TROJAN" -> {
                protocolHint = V2RayProtocol.TROJAN
                TunnelMode.V2RAY
            }
            typeRaw == "SHADOWSOCKS" -> {
                protocolHint = V2RayProtocol.SHADOWSOCKS
                TunnelMode.SHADOWSOCKS
            }
            // V2Ray Custom Config: nama enum persis tidak
            // terbaca dari bedah; cocokkan kata custom/v2ray.
            "CUSTOM" in typeRaw || "V2RAY" in typeRaw -> {
                rawV2rayJson = extractRawV2rayJson(json, objects)
                notes.add(
                    "JSON Xray mentah tersimpan, tapi engine V2Ray " +
                        "Luwaklieuk belum membaca JSON mentah — CONNECT " +
                        "akan gagal jujur sampai dukungan itu ada."
                )
                TunnelMode.V2RAY
            }
            typeRaw == "SSH" -> sshMode(injectMode, injectEnabled, payload, proxyHost, notes)
            else -> legacyKeywordMode(typeRaw, injectMode, payload)
        }
        if (mode == TunnelMode.UDP_CUSTOM &&
            UdpCustom.ENGINE_NOTE !in notes
        ) {
            notes.add(UdpCustom.ENGINE_NOTE)
        }
        // OpenVPN (termasuk jalur kata kunci lama): raw .ovpn
        // utuh disimpan; keadaan profilnya dicatat jujur —
        // impor tidak ditolak hanya karena profil belum
        // sempurna, config tidak boleh hilang.
        val rawOvpnConfig = if (mode == TunnelMode.OPEN_VPN) {
            rawOvpnText
        } else {
            ""
        }
        if (mode == TunnelMode.OPEN_VPN) {
            if (OpenVpn.ENGINE_NOTE !in notes) {
                notes.add(OpenVpn.ENGINE_NOTE)
            }
            when {
                rawOvpnConfig.isBlank() -> notes.add(
                    "Teks profil .ovpn tidak terbaca di file " +
                        "DarkTunnel ini (mungkin terkunci) — hanya " +
                        "host/port/akun yang tersimpan; paste profil " +
                        ".ovpn di editor OpenVPN untuk melengkapinya."
                )
                ovpnParsed != null -> {
                    if (ovpnParsed.dangerousDirectives.isNotEmpty()) {
                        notes.add(
                            "Profil .ovpn mengandung direktif " +
                                "berbahaya (" +
                                ovpnParsed.dangerousDirectives
                                    .joinToString(", ") +
                                ") — tersimpan utuh apa adanya, " +
                                "tidak dieksekusi, dan wajib " +
                                "dibuang engine sebelum dipakai."
                        )
                    }
                    if (ovpnParsed.isTap) {
                        notes.add(
                            "Profil memakai dev tap (layer 2) — " +
                                "Android hanya mendukung TUN, profil " +
                                "ini tidak akan bisa connect apa adanya."
                        )
                    }
                    if (!ovpnParsed.hasInlineCa) {
                        notes.add(
                            "Profil tidak punya CA inline <ca> — " +
                                "engine nanti butuh profil versi " +
                                "inline/embedded."
                        )
                    }
                    if (ovpnParsed.hasAuthUserPass &&
                        sshUsername.isBlank()
                    ) {
                        notes.add(
                            "Profil memakai auth-user-pass — isi " +
                                "username/password di editor OpenVPN."
                        )
                    }
                }
            }
        }
        // Raw JSON juga dicari untuk tipe V2Ray lain kalau
        // field server tidak terbaca (config custom yang
        // type-nya tidak dikenal persis).
        if (mode == TunnelMode.V2RAY && rawV2rayJson.isBlank() && serverHost.isBlank()) {
            rawV2rayJson = extractRawV2rayJson(json, objects)
        }
        // Host/port tampilan dari raw JSON (outbound pertama)
        // supaya daftar server + dedup tetap masuk akal.
        if (serverHost.isBlank() && rawV2rayJson.isNotBlank()) {
            parseRawOutbound(rawV2rayJson)?.let { (host, port) ->
                serverHost = host
                if (serverPort == 0) serverPort = port
            }
        }
        if (serverPort == 0) serverPort = mode.defaultPort

        val v2 = V2RayImportKeys.parse(
            merged,
            isV2RayMode = mode == TunnelMode.V2RAY || mode == TunnelMode.SHADOWSOCKS || mode == TunnelMode.WIREGUARD,
            protocolHint = protocolHint
        )
        if (locked && (serverHost.isNotBlank() || rawV2rayJson.isNotBlank())) {
            notes.add(
                "Sebagian config terkunci oleh pembuatnya — bagian " +
                    "terbaca diimpor, payload/SNI mungkin tidak ikut."
            )
        }
        if (configMessage.isNotBlank()) {
            notes.add("Pesan dari pembuat config: ${configMessage.take(300)}")
        }

        val config = LuwakConfig(
            name = name,
            mode = mode,
            serverHost = serverHost,
            serverPort = serverPort,
            sshUsername = sshUsername,
            sshPassword = sshPassword,
            payload = payload,
            // SNI V2Ray dan SNI inject berbagi field sni;
            // untuk V2Ray, serverName juga alias SNI di atas.
            sni = sni,
            proxyHost = proxyHost,
            proxyPort = proxyPort,
            dnsServer = JsonLenient.firstString(objects, "dns", "dnsServer", "dns_server")
                .ifBlank { "1.1.1.1" },
            socksPort = if (socks5Port in 1..65535) socks5Port else 1080,
            v2rayProtocol = v2?.protocol ?: protocolHint ?: V2RayProtocol.VMESS,
            v2rayTransport = v2?.transport ?: V2RayTransport.WEBSOCKET,
            v2rayTls = v2?.tls ?: true,
            v2rayReality = v2?.reality ?: false,
            v2rayUuid = v2?.uuid ?: "",
            v2rayAlterId = v2?.alterId ?: 0,
            v2raySecurity = v2?.security ?: "auto",
            v2rayFlow = v2?.flow ?: "",
            v2rayPassword = v2?.password ?: "",
            v2rayMethod = v2?.method ?: "aes-128-gcm",
            v2rayPath = v2?.path ?: "",
            v2rayHost = v2?.host ?: "",
            v2rayServiceName = v2?.serviceName ?: "",
            v2rayRealityPublicKey = v2?.realityPublicKey ?: "",
            v2rayRealityShortId = v2?.realityShortId ?: "",
            v2rayRealityFingerprint = v2?.realityFingerprint ?: "chrome",
            v2rayWireguardPrivateKey = v2?.wireguardPrivateKey ?: "",
            v2rayWireguardPublicKey = v2?.wireguardPublicKey ?: "",
            v2rayWireguardPresharedKey = v2?.wireguardPresharedKey ?: "",
            ssPlugin = v2?.ssPlugin ?: "",
            wireguardAddress = v2?.wireguardAddress ?: "",
            wireguardAllowedIps = v2?.wireguardAllowedIps ?: "",
            wireguardMtu = v2?.wireguardMtu ?: 0,
            sourceFormat = ConfigFormat.DARK_TUNNEL,
            sourceFileName = fileName,
            dnsttServerName = JsonLenient.firstString(
                objects, "dnsttServerName", "serverName", "nameserver", "ns"
            ).takeIf { mode == TunnelMode.SLOW_DNS } ?: "",
            dnsttPublicKey = JsonLenient.firstString(
                objects, "dnsttPublicKey", "publicKey", "pubkey", "key"
            ).takeIf { mode == TunnelMode.SLOW_DNS } ?: "",
            dnsttUdpDnsHost = JsonLenient.firstString(
                objects, "dnsttUdpDnsHost", "udpDnsHost", "udpDns", "dnsHost"
            ),
            dnsttUdpDnsPort = JsonLenient.firstInt(
                objects, 0, "dnsttUdpDnsPort", "udpDnsPort", "dnsPort"
            ),
            configMessage = configMessage,
            configConnectedMessage = configConnectedMessage,
            rawV2rayJson = rawV2rayJson,
            udpGwPort = JsonLenient.firstInt(objects, 0, "udpgwPort", "udpGwPort"),
            localHttpPort = JsonLenient.firstInt(objects, 0, "httpPort"),
            payloadEnhanced = payloadEnhanced,
            v2rayMux = v2?.mux ?: false,
            importNote = notes.joinToString(" "),
            rawOvpnConfig = rawOvpnConfig,
            udpPortRange = if (mode == TunnelMode.UDP_CUSTOM) {
                UdpCustom.normalizePortRange(
                    JsonLenient.firstString(
                        objects, "udpPortRange", "udp_port_range",
                        "portRange"
                    )
                ).ifBlank { combinedAccount?.portRange ?: "" }
            } else {
                ""
            }
        )
        return when {
            config.serverHost.isBlank() && config.rawV2rayJson.isBlank() &&
                config.rawOvpnConfig.isBlank() && locked ->
                ImportResult.Failure(
                    fileName,
                    "Config DarkTunnel '${config.name}' terkunci oleh pembuatnya — " +
                        "server/akun di dalamnya tidak bisa dibaca di luar DarkTunnel." +
                        (if (configLockedMessage.isNotBlank()) {
                            " Pesan pembuat: ${configLockedMessage.take(300)}"
                        } else {
                            ""
                        }) +
                        " Minta versi unlock ke pembuatnya, atau isi manual di Config."
                )
            config.serverHost.isBlank() && config.rawV2rayJson.isBlank() &&
                config.rawOvpnConfig.isBlank() ->
                ImportResult.Failure(
                    fileName,
                    "File DarkTunnel terbaca sebagai JSON, tapi field server " +
                        "tidak ditemukan di dalamnya (tipe: ${typeRaw.ifBlank { "tidak ada" }}). " +
                        "Periksa isi file-nya, minta versi unlock ke pembuatnya, " +
                        "atau isi manual di Config."
                )
            config.serverPort !in 1..65535 -> ImportResult.Failure(
                fileName,
                "File DarkTunnel tidak valid: port ${config.serverPort} di luar 1-65535. " +
                    "Perbaiki port-nya atau isi manual di Config."
            )
            else -> ImportResult.Success(config, config.importNote)
        }
    }

    /**
     * Mode SSH dari inject config. Hanya DIRECT_SNI dan
     * PROXY_SNI yang ada di DarkTunnel (bedah §6.4);
     * websocket dicapai lewat template payload.
     */
    private fun sshMode(
        injectMode: String,
        injectEnabled: Boolean,
        payload: String,
        proxyHost: String,
        notes: MutableList<String>
    ): TunnelMode {
        if (injectEnabled && injectMode == "PROXY_SNI") {
            notes.add(
                if (proxyHost.isNotBlank()) {
                    "Config memakai proxy (PROXY_SNI): proxy tersimpan " +
                        "di config; CONNECT mode SSH akan lewat HTTP CONNECT proxy ini, " +
                        "mode-nya SSH+SSL/TLS."
                } else {
                    "Config PROXY_SNI tapi proxy tidak terbaca (mungkin " +
                        "terkunci) — CONNECT jalan sebagai SSH+SSL/TLS langsung."
                }
            )
            return TunnelMode.SSH_SSL_TLS
        }
        if (injectEnabled && injectMode == "DIRECT_SNI") {
            return TunnelMode.SSH_SSL_TLS
        }
        val payloadLower = payload.lowercase()
        return when {
            "websocket" in payloadLower || "upgrade" in payloadLower ->
                TunnelMode.SSH_WEBSOCKET
            payload.isNotBlank() -> TunnelMode.SSH_PAYLOAD
            injectEnabled && injectMode.isNotBlank() -> TunnelMode.SSH_SSL_TLS
            else -> TunnelMode.SSH_DIRECT
        }
    }

    /**
     * Pemetaan kata kunci lama untuk file tanpa type yang
     * dikenal (varian .dtunnel/.dt lenient). Perilaku lama
     * dipertahankan, termasuk default SSH_WEBSOCKET.
     */
    private fun legacyKeywordMode(
        typeRaw: String,
        injectMode: String,
        payload: String
    ): TunnelMode {
        val modeRaw = (typeRaw + " " + injectMode).lowercase()
        return when {
            "v2ray" in modeRaw || "vmess" in modeRaw ||
                "vless" in modeRaw || "shadowsocks" in modeRaw -> TunnelMode.V2RAY
            "dnstt" in modeRaw || "slowdns" in modeRaw || "slow" in modeRaw ->
                TunnelMode.SLOW_DNS
            "openvpn" in modeRaw -> TunnelMode.OPEN_VPN
            "udp" in modeRaw -> TunnelMode.UDP_CUSTOM
            // DIRECT_SNI/PROXY_SNI adalah SSH+SSL/TLS, BUKAN
            // SSH Direct — sni dicek sebelum direct.
            "sni" in modeRaw || "ssl" in modeRaw || "tls" in modeRaw ->
                TunnelMode.SSH_SSL_TLS
            "websocket" in modeRaw -> TunnelMode.SSH_WEBSOCKET
            "payload" in modeRaw || payload.isNotBlank() -> TunnelMode.SSH_PAYLOAD
            "direct" in modeRaw -> TunnelMode.SSH_DIRECT
            else -> TunnelMode.SSH_WEBSOCKET
        }
    }

    /**
     * JSON Xray mentah dari sub-config custom: bisa object
     * JSON langsung, atau string berisi JSON. Dicari di
     * kunci yang masuk akal + string apa pun yang terlihat
     * seperti config Xray (mengandung "outbounds").
     * encryptedLockedConfig tidak pernah disentuh.
     */
    private fun extractRawV2rayJson(json: JSONObject, objects: List<JSONObject>): String {
        val candidateKeys = listOf(
            "v2rayCustomConfig", "customConfig", "rawConfig",
            "configJson", "json", "config", "v2rayConfig"
        )
        for (obj in objects) {
            for (key in candidateKeys) {
                when (val value = obj.opt(key)) {
                    is JSONObject -> if (value.has("outbounds")) return value.toString()
                    is String -> {
                        val trimmed = value.trim()
                        if (trimmed.startsWith("{") && "\"outbounds\"" in trimmed) {
                            return trimmed
                        }
                    }
                }
            }
        }
        // String JSON Xray di kunci mana pun (selain terkunci).
        for (obj in objects) {
            val keys = obj.keys()
            while (keys.hasNext()) {
                val key = keys.next()
                if (key == "encryptedLockedConfig") continue
                val value = obj.opt(key)
                if (value is String) {
                    val trimmed = value.trim()
                    if (trimmed.startsWith("{") && "\"outbounds\"" in trimmed) {
                        return trimmed
                    }
                }
            }
        }
        return ""
    }

    /** Host/port outbound pertama JSON Xray (vnext/servers). */
    private fun parseRawOutbound(rawJson: String): Pair<String, Int>? {
        return try {
            val outbounds = JSONObject(rawJson).optJSONArray("outbounds") ?: return null
            for (i in 0 until outbounds.length()) {
                val settings = outbounds.optJSONObject(i)?.optJSONObject("settings")
                    ?: continue
                val vnext = settings.optJSONArray("vnext")?.optJSONObject(0)
                val server = settings.optJSONArray("servers")?.optJSONObject(0)
                val node = vnext ?: server ?: continue
                val host = node.optString("address").trim()
                val port = node.optInt("port", 0)
                if (host.isNotBlank()) return host to port
            }
            null
        } catch (e: Exception) {
            null
        }
    }

    /**
     * Teks profil .ovpn utuh dari string terbaca mana pun
     * (selain encryptedLockedConfig yang tidak pernah
     * disentuh). Kunci yang menyebut openvpn/ovpn/profile
     * didahulukan; syarat isi: terlihat seperti profil
     * (OpenVpn.looksLikeOvpn) supaya payload/teks lain yang
     * kebetulan mengandung kata remote tidak salah ambil.
     * Kosong bila tidak ada — pemanggil mencatatnya jujur.
     */
    private fun extractRawOvpn(objects: List<JSONObject>): String {
        var fallback = ""
        for (obj in objects) {
            val keys = obj.keys()
            while (keys.hasNext()) {
                val key = keys.next()
                if (key == "encryptedLockedConfig") continue
                val value = obj.opt(key)
                if (value !is String || !OpenVpn.looksLikeOvpn(value)) {
                    continue
                }
                val keyLower = key.lowercase()
                if ("openvpn" in keyLower || "ovpn" in keyLower ||
                    "profile" in keyLower
                ) {
                    return value
                }
                if (fallback.isEmpty()) fallback = value
            }
        }
        return fallback
    }

    /**
     * JSON lapisan luar .dark:
     * - "darktunnel://" + Base64(JSON) — format asli.
     * - JSON polos (varian .dtunnel/.dt lama).
     * - Base64(JSON) tanpa awalan — diterima lenient.
     */
    private fun decodeOuterJson(bytes: ByteArray): JSONObject? {
        val text = bytes.decodeToString().trim()
        if (text.startsWith("{")) {
            return try { JSONObject(text) } catch (e: Exception) { null }
        }
        val base64 = if (text.startsWith("darktunnel://", ignoreCase = true)) {
            text.substring("darktunnel://".length).trim()
        } else {
            text
        }
        val decoded = JsonLenient.decodeBase64Text(base64) ?: return null
        return try {
            JSONObject(decoded)
        } catch (e: Exception) {
            null
        }
    }
}
