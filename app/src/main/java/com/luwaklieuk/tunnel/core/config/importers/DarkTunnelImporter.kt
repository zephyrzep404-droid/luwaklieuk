package com.luwaklieuk.tunnel.core.config.importers

import com.luwaklieuk.tunnel.core.RemovedModeException
import com.luwaklieuk.tunnel.core.TunnelMode
import com.luwaklieuk.tunnel.core.V2RayProtocol
import com.luwaklieuk.tunnel.core.V2RayTransport
import com.luwaklieuk.tunnel.core.config.ConfigFormat
import com.luwaklieuk.tunnel.core.config.ConfigImporter
import com.luwaklieuk.tunnel.core.config.ImportResult
import com.luwaklieuk.tunnel.core.config.LuwakConfig
import com.luwaklieuk.tunnel.core.config.OpenVpn
import com.luwaklieuk.tunnel.core.config.RemoteProxy
import com.luwaklieuk.tunnel.core.config.ShadowsocksMethod
import com.luwaklieuk.tunnel.core.v2ray.RawV2rayJson
import org.json.JSONObject

/**
 * semi-terbaca (.dark / .dtunnel / .dt).
 *
 * Format .dark ASLI (terverifikasi dari file user
 * 2026-12-13, struktur saja): teks "darktunnel://" +
 * Base64(JSON), padding Base64 bisa hilang. JSON lapisan
 * luar: { "type": ..., "name": ..., "<sub>Config": {...},
 * "encryptedLockedConfig": "..." }.
 *
 * 8 tipe (bedah semi-terbaca 1.0.26 §6): SSH, SSH_DNSTT,
 * OPENVPN, VMESS, VLESS, TROJAN, SHADOWSOCKS, dan V2Ray
 * Custom Config (JSON Xray mentah). Pemetaan:
 * - SSH + inject DIRECT_SNI -> SSH + SSL/TLS (terverifikasi
 *   dari config semi-locked user, port 443), SNI terpisah
 *   di field sni, metode Payload mati.
 * - SSH + inject PROXY_SNI -> SSH + SSL/TLS + metode
 *   Payload+TLS, proxyHost/proxyPort tersimpan di field
 *   proxy (CONNECT mode SSH lewat HTTP CONNECT proxy).
 * - SSH + inject PROXY -> SSH + Payload + proxy, tanpa TLS.
 * - SSH + inject DNSTT -> SlowDNS (nameserver/pubkey/
 *   resolver DNSTT terbaca).
 * - SSH tanpa inject: payload websocket -> SSH+Websocket,
 *   payload lain -> SSH+Payload, tanpa payload -> SSH Direct.
 * - SSH_DNSTT -> SlowDNS + field dnstt* tersimpan
 *   (engine SlowDNS nyata 0.1.13, SSH over DNSTT UDP).
 * - OPENVPN -> OpenVPN + teks .ovpn UTUH ke rawOvpnConfig
 *   (fondasi 0.1.15; engine OpenVPN3 MPL-2.0 sejak 0.1.20).
 *   Teks tidak dibuang lagi; direktif berbahaya di dalamnya
 *   ditandai di catatan (sanitasi wajib di engine nanti).
 * - VMESS/VLESS/TROJAN/SHADOWSOCKS -> V2Ray + protokolnya.
 * - V2Ray Custom -> V2Ray + rawV2rayJson tersimpan; engine
 *   membaca JSON mentah sejak 0.1.17 (diumpan utuh ke core
 *   Xray dengan inbound SOCKS lokal kita, RawV2rayJson).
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
 * Mode terhapus: type UDP_CUSTOM/PSIPHON/UDP, akun
 * gabungan ber-range port (akun UDP Custom lama), dan
 * kata kunci legacy psiphon/udp DITOLAK jelas — tidak
 * diubah jadi SSH/V2Ray (type "UDP_CUSTOM" mengandung
 * "CUSTOM", jadi dicek sebelum cabang V2Ray Custom).
 *
 * TERKUNCI: encryptedLockedConfig = bagian config yang
 * dienkripsi pembuatnya. Terkunci penuh (tidak ada field
 * server terbaca) -> gagal jujur + nama config, JANGAN
 * dibobol. Semi-locked (sshConfig terbaca, payload/SNI
 * terkunci — kasus iflix-Jabar user) -> impor bagian
 * terbaca + catatan. Bentuk semi-terbaca lain (0.1.24):
 * encryptedLockedConfig berupa OBJECT
 * {EncryptedLockedConfig:{InjectConfig:{Encrypted*
 * bernilai polos: mode/proxy/SNI/payload/dnstt host/port/
 * ns/pubkey; SNI/payload bisa [] kosong atau string},
 * SshConfig polos}} — nilai polosnya dibaca apa adanya
 * (bukan membobol), nilai mirip ciphertext ditolak.
 */
class DarkTunnelImporter : ConfigImporter {
    override val format = ConfigFormat.DARK_TUNNEL

    override fun import(fileName: String, bytes: ByteArray): ImportResult {
        val json = decodeOuterJson(bytes) ?: return ImportResult.Failure(
            fileName,
            "File ini tidak terbaca: bukan Base64-JSON dan bukan JSON " +
                "yang valid — kemungkinan file native tersegel. Minta " +
                "ekspor terbuka JSON/URI ke pembuatnya, atau isi " +
                "manual di Konfig."
        )
        // flatten 2 tingkat + SELURUH object bersarang di
        // pohon encryptedLockedConfig (EncryptedLockedConfig
        // .InjectConfig bisa tingkat ke-3/4).
        val objects = JsonLenient.flatten(json) +
            deepObjects(json.opt("encryptedLockedConfig"))
        val merged = JsonLenient.merge(objects)
        val lockedRaw = json.opt("encryptedLockedConfig")
        val locked = when (lockedRaw) {
            is String -> lockedRaw.isNotBlank()
            is JSONObject -> lockedRaw.length() > 0
            else -> false
        }
        val name = JsonLenient.firstString(objects, "name", "config_name", "configName")
            .ifBlank { fileName.substringBeforeLast('.') }
        val typeRaw = json.optString("type", "").trim().uppercase()
        val injectMode = json.optJSONObject("sshTunnelConfig")
            ?.optJSONObject("injectConfig")?.optString("mode", "")
            ?.trim()?.uppercase()?.takeIf { it.isNotBlank() }
            ?: plainEncrypted(
                objects, "EncryptedInjectMode", "EncryptedMode",
                "injectMode"
            ).uppercase()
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
        if (serverHost.isBlank()) {
            serverHost = plainEncrypted(objects, "EncryptedHost")
        }
        if (serverPort == 0) {
            serverPort = JsonLenient.firstInt(
                objects, 0, "EncryptedPort"
            )
        }
        if (sshUsername.isBlank()) {
            sshUsername = plainEncrypted(
                objects, "EncryptedUsername"
            )
        }
        if (sshPassword.isBlank()) {
            sshPassword = plainEncrypted(
                objects, "EncryptedPassword"
            )
        }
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

        if (payload.isBlank()) {
            payload = plainEncryptedPayload(objects)
        }
        val sni = JsonLenient.firstString(
            objects, "sni", "serverName", "server_name"
            // hostHeader bukan SNI (0.1.24).
        ).ifBlank {
            plainEncrypted(
                objects, "EncryptedServerNameIndication",
                "EncryptedSni", "EncryptedSNI"
            )
        }
        var proxyHost = JsonLenient.firstString(objects, "proxyHost", "proxy_host")
            .ifBlank {
                plainEncrypted(objects, "EncryptedProxyHost")
            }
        var proxyPort = JsonLenient.firstInt(objects, 0, "proxyPort", "proxy_port")
        if (proxyPort == 0) {
            proxyPort = JsonLenient.firstInt(
                objects, 0, "EncryptedProxyPort"
            )
        }
        var proxyUsername = JsonLenient.firstString(
            objects, "proxyUsername", "proxyUser", "proxy_username"
        )
        var proxyPassword = JsonLenient.firstString(
            objects, "proxyPassword", "proxyPass", "proxy_password"
        )
        var proxyScheme = ""
        var proxyUnsupportedScheme = ""
        val proxyText = JsonLenient.firstString(
            objects, "proxy", "remoteProxy", "remote_proxy"
        )
        if (proxyText.isNotBlank()) {
            val endpoint = RemoteProxy.parse(proxyText)
            proxyScheme = endpoint.scheme
            if (!endpoint.isSupported) {
                proxyUnsupportedScheme = endpoint.scheme
            }
            if (proxyHost.isBlank()) proxyHost = endpoint.host
            if (proxyPort == 0) proxyPort = endpoint.port
            if (proxyUsername.isBlank()) {
                proxyUsername = endpoint.username
            }
            if (proxyPassword.isEmpty()) {
                proxyPassword = endpoint.password
            }
        }
        val socks5Port = JsonLenient.firstInt(objects, 0, "socks5Port", "socksPort")
        val configMessage = JsonLenient.firstString(objects, "configMessage")
        val configConnectedMessage =
            JsonLenient.firstString(objects, "configConnectedMessage")
        val configLockedMessage =
            JsonLenient.firstString(objects, "configLockedMessage")

        // Mode terhapus ditolak SEBELUM pemetaan tipe:
        // akun ber-range adalah akun UDP Custom lama
        // (dulu menang atas type), dan type UDP_CUSTOM
        // mengandung "CUSTOM" sehingga bisa salah jadi
        // V2Ray Custom; type PSIPHON dulu jatuh diam-diam
        // ke SSH_WEBSOCKET legacy.
        if (combinedAccount?.portRange?.isNotBlank() == true) {
            return ImportResult.Failure(
                fileName,
                TunnelMode.removedMessage("UDP Custom")
            )
        }
        TunnelMode.removedLabel(typeRaw)?.let { label ->
            return ImportResult.Failure(
                fileName,
                TunnelMode.removedMessage(label)
            )
        }

        // --- tipe -> mode + protokol + catatan jujur ---
        val notes = mutableListOf<String>()
        var protocolHint: V2RayProtocol? = null
        var rawV2rayJson = ""
        val mode: TunnelMode = try {
            when {
            typeRaw == "SSH_DNSTT" || typeRaw == "DNSTT" -> {
                notes.add(
                    "Konfig SSH lewat DNSTT: engine SlowDNS nyata " +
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
            typeRaw == "WIREGUARD" || typeRaw == "WG" -> {
                protocolHint = V2RayProtocol.WIREGUARD
                TunnelMode.WIREGUARD
            }
            typeRaw == "HYSTERIA2" || typeRaw == "HYSTERIA" ||
                typeRaw == "HY2" -> {
                protocolHint = V2RayProtocol.HYSTERIA2
                TunnelMode.HYSTERIA2
            }
            typeRaw == "SS" -> {
                protocolHint = V2RayProtocol.SHADOWSOCKS
                TunnelMode.SHADOWSOCKS
            }
            typeRaw == "SOCKS5" || typeRaw == "SOCKS" -> {
                protocolHint = V2RayProtocol.SOCKS5
                TunnelMode.V2RAY
            }
            typeRaw == "HTTP" -> {
                protocolHint = V2RayProtocol.HTTP
                TunnelMode.V2RAY
            }
            // V2Ray Custom Config: nama enum persis tidak
            // terbaca dari bedah; cocokkan kata custom/v2ray.
            "CUSTOM" in typeRaw || "V2RAY" in typeRaw -> {
                rawV2rayJson = extractRawV2rayJson(json, objects)
                notes.add(
                    if (rawV2rayJson.isNotBlank()) {
                        "JSON Xray mentah — engine " +
                            "mengumpannya utuh ke core Xray dengan " +
                            "inbound SOCKS lokal Luwaklieuk; inbound " +
                            "asli JSON tidak dijalankan."
                    } else {
                        "Konfig V2Ray tapi JSON Xray mentahnya " +
                            "tidak terbaca (mungkin terkunci) — hanya " +
                            "field terbaca yang diimpor; paste JSON " +
                            "Xray-nya di editor V2Ray untuk melengkapi."
                    }
                )
                TunnelMode.V2RAY
            }
            typeRaw == "SSH" -> sshMode(injectMode, injectEnabled, payload, proxyHost, sni, notes)
            else -> {
                val fallback = JsonLenient.firstString(
                    objects, "protocol", "mode", "tunnelMode"
                )
                val legacy = legacyKeywordMode(
                    typeRaw + " " + fallback, injectMode, payload
                )
                protocolHint = when {
                    "trojan" in fallback.lowercase() ->
                        V2RayProtocol.TROJAN
                    "vless" in fallback.lowercase() ->
                        V2RayProtocol.VLESS
                    "vmess" in fallback.lowercase() ->
                        V2RayProtocol.VMESS
                    "wireguard" in fallback.lowercase() ||
                        fallback.lowercase() == "wg" ->
                        V2RayProtocol.WIREGUARD
                    "hysteria" in fallback.lowercase() ||
                        fallback.lowercase() == "hy2" ->
                        V2RayProtocol.HYSTERIA2
                    "shadowsocks" in fallback.lowercase() ||
                        fallback.lowercase() == "ss" ->
                        V2RayProtocol.SHADOWSOCKS
                    else -> protocolHint
                }
                legacy
            }
            }
        } catch (e: RemovedModeException) {
            return ImportResult.Failure(
                fileName,
                e.message ?: TunnelMode.removedMessage(e.label)
            )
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
                        "ini (mungkin terkunci) — hanya " +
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
        // Host/port tampilan dari raw JSON (outbound tunnel
        // utama) supaya daftar server + dedup tetap masuk
        // akal. Ringkasan yang sama dipakai engine/editor.
        if (serverHost.isBlank() && rawV2rayJson.isNotBlank()) {
            RawV2rayJson.summarize(rawV2rayJson)?.let { summary ->
                serverHost = summary.host
                if (serverPort == 0 && summary.port in 1..65535) {
                    serverPort = summary.port
                }
            }
        }
        if (serverPort == 0) serverPort = mode.defaultPort

        val v2 = V2RayImportKeys.parse(
            merged,
            isV2RayMode = mode == TunnelMode.V2RAY || mode == TunnelMode.SHADOWSOCKS ||
                mode == TunnelMode.WIREGUARD || mode == TunnelMode.HYSTERIA2,
            protocolHint = protocolHint
        )
        if (locked && (serverHost.isNotBlank() || rawV2rayJson.isNotBlank())) {
            notes.add(
                "Sebagian konfig terkunci oleh pembuatnya — bagian " +
                    "terbaca diimpor, payload/SNI mungkin tidak ikut."
            )
        }
        if (proxyUnsupportedScheme.isNotBlank()) {
            notes.add(
                "Remote proxy skema $proxyUnsupportedScheme tidak " +
                    "didukung (http/https/socks4/socks4a/socks5 " +
                    "yang jalan) — CONNECT gagal presisi."
            )
        }
        // Field semi-terbaca terbaca yang tidak dipakai
        // Luwaklieuk: satu catatan gabungan, nilai HWID
        // tidak pernah diecho.
        val unused = mutableListOf<String>()
        val injectPort = JsonLenient.firstInt(objects, 0, "injectPort")
        if (injectPort != 0) unused.add("injectPort=$injectPort")
        val dnsttLocalPort = JsonLenient.firstInt(objects, 0, "dnsttPort")
        if (dnsttLocalPort != 0) {
            unused.add("dnsttPort=$dnsttLocalPort (port listener lokal)")
        }
        if (JsonLenient.firstInt(objects, 0, "injectBufferSizeSend") > 0) {
            unused.add("injectBufferSizeSend")
        }
        if (JsonLenient.firstInt(objects, 0, "injectBufferSizeRecv") > 0) {
            unused.add("injectBufferSizeRecv")
        }
        if (JsonLenient.firstBoolean(objects, "sshCompression") == true) {
            unused.add("sshCompression")
        }
        val perf = JsonLenient.firstString(objects, "sshPerformanceMode")
        if (perf.isNotBlank() && perf.lowercase() !in
            setOf("false", "0", "off", "none")
        ) {
            unused.add("sshPerformanceMode")
        }
        if (JsonLenient.firstBoolean(objects, "checkUdpConnection") == true) {
            unused.add("checkUdpConnection")
        }
        if (unused.isNotEmpty()) {
            notes.add(
                "Field konfig tidak dipakai Luwaklieuk: " +
                    unused.joinToString(", ") + "."
            )
        }
        if (JsonLenient.firstString(
                objects, "configHardwareIdListString"
            ).isNotBlank()
        ) {
            notes.add(
                "Konfig terikat Hardware ID pembuat — " +
                    "Luwaklieuk tidak memeriksa/menirunya, " +
                    "server mungkin menolak."
            )
        }
        val showConfigMessage = JsonLenient.firstBoolean(
            listOf(json), "showConfigMessage"
        ) ?: true
        if (configMessage.isNotBlank() && showConfigMessage) {
            notes.add("Pesan dari pembuat konfig: ${configMessage.take(300)}")
        }
        if (locked && configLockedMessage.isNotBlank() &&
            (serverHost.isNotBlank() || rawV2rayJson.isNotBlank())
        ) {
            notes.add(
                "Pesan terkunci pembuat: " +
                    configLockedMessage.take(300)
            )
        }
        // Expiry hanya dari object terluar (key generik di
        // sub-object bisa milik library lain), berpagar.
        val expiryRaw = JsonLenient.firstLong(
            listOf(json), "configExpiryTimestamp", "expiryTime",
            "expirationTime", "expiredAt", "expiryTimestamp",
            "configExpiredAt", "validUntil"
        )
        val expiredInDays = JsonLenient.expiryDaysFromEpoch(expiryRaw)
        if (expiredInDays == 0 && expiryRaw != 0L) {
            notes.add(
                "Konfig sudah kedaluwarsa menurut pembuatnya — " +
                    "tetap diimpor, server mungkin menolak."
            )
        }
        val dns1Raw = JsonLenient.firstString(
            objects, "customDns1", "dns1", "primaryDns",
            "dns", "dnsServer", "dns_server"
        )
        val dns2Raw = JsonLenient.firstString(
            objects, "customDns2", "dns2", "secondaryDns",
            "dnsServer2"
        )
        var dns1 = JsonLenient.validDns(dns1Raw)
        val dns2 = JsonLenient.validDns(dns2Raw)
        if (dns1.isBlank() && dns2.isNotBlank()) dns1 = dns2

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
            dnsServer = dns1.ifBlank { "1.1.1.1" },
            dnsServer2 = if (dns2.isNotBlank() && dns2 != dns1) {
                dns2
            } else {
                ""
            },
            proxyUsername = proxyUsername,
            proxyPassword = proxyPassword,
            expiredInDays = expiredInDays,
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
            v2rayMethod = ShadowsocksMethod.normalize(
                v2?.method ?: "aes-128-gcm"
            ),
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
            hysteriaAuth = v2?.hysteriaAuth ?: "",
            hysteriaObfsType = v2?.hysteriaObfsType ?: "",
            hysteriaObfsPassword = v2?.hysteriaObfsPassword ?: "",
            hysteriaInsecure = v2?.hysteriaInsecure ?: false,
            hysteriaUpMbps = v2?.hysteriaUpMbps ?: 0,
            hysteriaDownMbps = v2?.hysteriaDownMbps ?: 0,
            hysteriaPortRange = v2?.hysteriaPortRange ?: "",
            hysteriaPinSha256 = v2?.hysteriaPinSha256 ?: "",
            sourceFormat = ConfigFormat.DARK_TUNNEL,
            sourceFileName = fileName,
            dnsttServerName = plainEncrypted(
                objects, "EncryptedDnsttServerName",
                "EncryptedDnsttNameserver", "EncryptedNameserver"
            ).ifBlank {
                JsonLenient.firstString(
                    objects, "dnsttServerName", "nameserver", "ns"
                )
            }.takeIf { mode == TunnelMode.SLOW_DNS } ?: "",
            dnsttPublicKey = plainEncrypted(
                objects, "EncryptedDnsttPubkey",
                "EncryptedDnsttPublicKey", "EncryptedPubkey",
                allowHex64 = true
            ).ifBlank {
                JsonLenient.firstString(
                    objects, "dnsttPublicKey", "publicKey",
                    "pubkey", "key"
                )
            }.takeIf { mode == TunnelMode.SLOW_DNS } ?: "",
            dnsttUdpDnsHost = plainEncrypted(
                objects, "EncryptedDnsttDnsHost"
            ).ifBlank {
                JsonLenient.firstString(
                    objects, "dnsttUdpDnsHost", "udpDnsHost",
                    "udpDns", "dnsHost"
                )
            },
            dnsttUdpDnsPort = JsonLenient.firstInt(
                objects, 0, "dnsttUdpDnsPort", "udpDnsPort",
                "dnsPort", "EncryptedDnsttDnsPort"
            ),
            configMessage = configMessage,
            configConnectedMessage = configConnectedMessage,
            rawV2rayJson = rawV2rayJson,
            udpGwPort = JsonLenient.firstInt(objects, 0, "udpgwPort", "udpGwPort"),
            udpGwHost = JsonLenient.firstString(objects, "udpgwHost", "udpGwHost"),
            localHttpPort = JsonLenient.firstInt(objects, 0, "httpPort"),
            payloadEnhanced = payloadEnhanced,
            proxyScheme = proxyScheme,
            // Metode gabungan dari inject semi-terbaca:
            // PROXY_SNI=Payload+TLS, PROXY=Payload,
            // DIRECT_SNI=TLS, DNSTT=SlowDNS. Di luar itu
            // default turunan mode.
            usePayload = when {
                injectEnabled && injectMode in
                    setOf("PROXY", "PROXY_SNI") -> true
                injectEnabled && injectMode in
                    setOf("DIRECT_SNI", "DNSTT") -> false
                else -> mode == TunnelMode.SSH_PAYLOAD ||
                    mode == TunnelMode.SSH_WEBSOCKET
            },
            useEnhanced = payloadEnhanced,
            useTls = when {
                injectEnabled && injectMode in
                    setOf("PROXY_SNI", "DIRECT_SNI") -> true
                injectEnabled && injectMode in
                    setOf("PROXY", "DNSTT") -> false
                else -> mode == TunnelMode.SSH_SSL_TLS ||
                    (mode == TunnelMode.V2RAY && (v2?.tls ?: true))
            },
            useSlowDns = mode == TunnelMode.SLOW_DNS,
            allowInsecure = v2?.allowInsecure ?: false,
            v2rayAlpn = v2?.alpn ?: "",
            v2rayMux = v2?.mux ?: false,
            importNote = notes.joinToString(" "),
            rawOvpnConfig = rawOvpnConfig
        )
        return when {
            config.serverHost.isBlank() && config.rawV2rayJson.isBlank() &&
                config.rawOvpnConfig.isBlank() && locked ->
                ImportResult.Failure(
                    fileName,
                    "Konfig '${config.name}' terkunci oleh pembuatnya — " +
                        "file native tersegel ini tidak terbaca isinya " +
                        "(server/akun di dalamnya tidak bisa dibaca)." +
                        (if (configLockedMessage.isNotBlank()) {
                            " Pesan pembuat: ${configLockedMessage.take(300)}"
                        } else {
                            ""
                        }) +
                        " Minta versi unlock ke pembuatnya, atau isi manual di Konfig."
                )
            config.serverHost.isBlank() && config.rawV2rayJson.isBlank() &&
                config.rawOvpnConfig.isBlank() ->
                ImportResult.Failure(
                    fileName,
                    "File terbaca sebagai JSON (semi-terbaca), tapi field server " +
                        "tidak ditemukan di dalamnya (tipe: ${typeRaw.ifBlank { "tidak ada" }}). " +
                        "Periksa isi file-nya, minta versi unlock ke pembuatnya, " +
                        "atau isi manual di Konfig."
                )
            config.serverPort !in 1..65535 -> ImportResult.Failure(
                fileName,
                "File konfig tidak valid: port ${config.serverPort} di luar 1-65535. " +
                    "Perbaiki port-nya atau isi manual di Konfig."
            )
            else -> ImportResult.Success(config, config.importNote)
        }
    }

    /**
     * Mode SSH dari inject config semi-terbaca (0.1.24
     * lengkap 4 mode): DNSTT -> SlowDNS, PROXY -> Payload+
     * proxy tanpa TLS, PROXY_SNI -> Payload+proxy+TLS,
     * DIRECT_SNI -> SSL/TLS dengan SNI terpisah tanpa
     * Payload. Flag metode gabungan dipasang di konstruksi
     * LuwakConfig dari injectMode yang sama.
     */
    private fun sshMode(
        injectMode: String,
        injectEnabled: Boolean,
        payload: String,
        proxyHost: String,
        sni: String,
        notes: MutableList<String>
    ): TunnelMode {
        if (injectEnabled) {
            when (injectMode) {
                "DNSTT" -> {
                    notes.add(
                        "Konfig SSH inject DNSTT: engine " +
                            "SlowDNS nyata (SSH over DNSTT) — " +
                            "butuh nameserver, public key, " +
                            "dan akun SSH; resolver kosong " +
                            "memakai default 8.8.8.8:53."
                    )
                    return TunnelMode.SLOW_DNS
                }
                "PROXY" -> {
                    notes.add(
                        if (proxyHost.isNotBlank()) {
                            "Konfig memakai proxy (PROXY): " +
                                "metode Payload+proxy tanpa " +
                                "TLS, CONNECT lewat HTTP " +
                                "CONNECT proxy ini."
                        } else {
                            "Konfig PROXY tapi proxy tidak " +
                                "terbaca (mungkin terkunci) — " +
                                "CONNECT jalan sebagai SSH+" +
                                "Payload langsung."
                        }
                    )
                    if (sni.isNotBlank()) {
                        notes.add(
                            "SNI terbaca tapi mode PROXY " +
                                "tanpa TLS — SNI tersimpan, " +
                                "metode TLS tidak diaktifkan."
                        )
                    }
                    return TunnelMode.SSH_PAYLOAD
                }
                "PROXY_SNI" -> {
                    notes.add(
                        if (proxyHost.isNotBlank()) {
                            "Konfig memakai proxy (PROXY_SNI): " +
                                "metode Payload+proxy+TLS, " +
                                "CONNECT mode SSH lewat HTTP " +
                                "CONNECT proxy ini."
                        } else {
                            "Konfig PROXY_SNI tapi proxy " +
                                "tidak terbaca (mungkin " +
                                "terkunci) — CONNECT jalan " +
                                "sebagai SSH+SSL/TLS langsung."
                        }
                    )
                    return TunnelMode.SSH_SSL_TLS
                }
                "DIRECT_SNI" -> {
                    if (payload.isNotBlank()) {
                        notes.add(
                            "Payload terbaca tapi mode " +
                                "DIRECT_SNI tanpa Payload — " +
                                "payload tersimpan, metode " +
                                "Payload tidak diaktifkan."
                        )
                    }
                    return TunnelMode.SSH_SSL_TLS
                }
            }
        }
        val payloadLower = payload.lowercase()
        return when {
            "websocket" in payloadLower || "upgrade" in payloadLower ->
                TunnelMode.SSH_WEBSOCKET
            payload.isNotBlank() -> TunnelMode.SSH_PAYLOAD
            injectEnabled && injectMode.isNotBlank() -> {
                notes.add(
                    "Inject mode \"$injectMode\" tidak dikenal " +
                        "(yang dikenal DNSTT/PROXY/PROXY_SNI/" +
                        "DIRECT_SNI) — diperlakukan SSH+SSL/TLS."
                )
                TunnelMode.SSH_SSL_TLS
            }
            else -> TunnelMode.SSH_DIRECT
        }
    }

    /** Semua object bersarang rekursif di bawah [raw]. */
    private fun deepObjects(raw: Any?): List<JSONObject> {
        if (raw !is JSONObject) return emptyList()
        val result = mutableListOf(raw)
        val keys = raw.keys()
        while (keys.hasNext()) {
            result.addAll(deepObjects(raw.opt(keys.next())))
        }
        return result
    }

    /**
     * Nilai polos field Encrypted*: string masuk akal saja.
     * Array kosong -> "", blok Base64 panjang tanpa spasi/
     * titik/slash (mirip ciphertext) -> "" — tidak dibobol.
     * [allowHex64] khusus public key DNSTT.
     */
    private fun plainEncrypted(
        objects: List<JSONObject>,
        vararg keys: String,
        allowHex64: Boolean = false
    ): String {
        val value = JsonLenient.firstString(objects, *keys)
        if (value.isBlank()) return ""
        if (allowHex64 &&
            value.matches(Regex("^[0-9a-fA-F]{64}$"))
        ) {
            return value
        }
        val looksCipher = value.length >= 64 &&
            value.none {
                it.isWhitespace() || it == '.' || it == '/'
            } &&
            value.all {
                it.isLetterOrDigit() || it == '+' || it == '=' ||
                    it == '-' || it == '_'
            }
        return if (looksCipher) "" else value
    }

    /** EncryptedPayload string polos / array string / [] kosong. */
    private fun plainEncryptedPayload(
        objects: List<JSONObject>
    ): String {
        val plain = plainEncrypted(objects, "EncryptedPayload")
        if (plain.isNotBlank()) return plain
        for (obj in objects) {
            val raw = obj.opt("EncryptedPayload")
            if (raw is org.json.JSONArray && raw.length() > 0) {
                val parts = (0 until raw.length())
                    .map { raw.optString(it) }
                    .filter { it.isNotBlank() }
                if (parts.isNotEmpty()) {
                    return parts.joinToString("\r\n")
                }
            }
        }
        return ""
    }

    /**
     * Pemetaan kata kunci lama untuk file tanpa type yang
     * dikenal (varian .dtunnel/.dt lenient). Perilaku lama
     * dipertahankan, termasuk default SSH_WEBSOCKET —
     * kecuali kata kunci mode terhapus: psiphon (dulu jatuh
     * diam-diam ke SSH_WEBSOCKET) dan udp (dulu UDP_CUSTOM)
     * melempar [RemovedModeException] untuk ditolak jelas.
     * Urutan cabang lama dipertahankan (mis. slowdns+udp
     * tetap SlowDNS, openvpn tetap OpenVPN).
     */
    private fun legacyKeywordMode(
        typeRaw: String,
        injectMode: String,
        payload: String
    ): TunnelMode {
        val modeRaw = (typeRaw + " " + injectMode).lowercase()
        if ("psiphon" in modeRaw) {
            throw RemovedModeException("Psiphon")
        }
        return when {
            "hysteria" in modeRaw || " hy2" in modeRaw ->
                TunnelMode.HYSTERIA2
            "wireguard" in modeRaw || " wg" in modeRaw ->
                TunnelMode.WIREGUARD
            "shadowsocks" in modeRaw || " ss" in modeRaw ->
                TunnelMode.SHADOWSOCKS
            "v2ray" in modeRaw || "vmess" in modeRaw ||
                "vless" in modeRaw || "trojan" in modeRaw ||
                "socks" in modeRaw -> TunnelMode.V2RAY
            "dnstt" in modeRaw || "slowdns" in modeRaw || "slow" in modeRaw ->
                TunnelMode.SLOW_DNS
            "openvpn" in modeRaw -> TunnelMode.OPEN_VPN
            "udp" in modeRaw ->
                throw RemovedModeException("UDP Custom")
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
