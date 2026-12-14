package com.luwaklieuk.tunnel.core.config.importers

import com.luwaklieuk.tunnel.core.TunnelMode
import com.luwaklieuk.tunnel.core.V2RayProtocol
import com.luwaklieuk.tunnel.core.V2RayTransport
import com.luwaklieuk.tunnel.core.config.ConfigFormat
import com.luwaklieuk.tunnel.core.config.ConfigImporter
import com.luwaklieuk.tunnel.core.config.ImportResult
import com.luwaklieuk.tunnel.core.config.LuwakConfig
import com.luwaklieuk.tunnel.core.config.UdpCustom
import org.json.JSONObject

/**
 * HTTP Custom (.hc / .oc) — lenient, jujur soal batasnya.
 *
 * Skema byte .hc/.oc TIDAK diketahui (bedah HTTP Custom
 * 8.1.15 §9: format config utama, skema internal tidak
 * disimpulkan; ada lapisan codec/proteksi native). Yang
 * ditangani importer ini hanya bentuk TERBUKA yang beredar:
 * 1. JSON polos (field dicari lewat alias, termasuk object
 *    bersarang).
 * 2. Base64(JSON) — padding boleh hilang, URL-safe boleh.
 * 3. YAML sederhana datar (key: value).
 * 4. Link URI (vmess:// dst) di dalam file teks.
 * Di luar itu (biner/terkunci/format baru) -> gagal dengan
 * pesan spesifik + jalan keluar, jangan menebak isi.
 *
 * Kunci umum yang dibaca: mode/type/protocol,
 * host/server/address, port, username/user, password/pass,
 * payload, sni/servername, proxy/proxy_host/proxy_port,
 * uuid, dan field V2Ray lewat V2RayImportKeys. Mode
 * vmess/vless/trojan/shadowsocks/wireguard/socks5/http ->
 * V2Ray + protokol; protocol hysteria2/hysteria -> mode
 * HYSTERIA2 standalone (field auth/obfs/insecure/up/down
 * mbps/ports/pinSHA256 lewat V2RayImportKeys, bukan
 * sub-protokol V2Ray); ssh direct/ssl/tls/sni/payload/
 * websocket -> mode SSH yang sesuai.
 *
 * JUJUR: skema .hc asli belum pernah diverifikasi dari file
 * .hc asli user — pemetaan ini alias/lenient. Field yang
 * tidak terpeta membuat engine gagal jujur (mis. "UUID
 * kosong"), bukan pura-pura connect.
 */
class HttpCustomImporter : ConfigImporter {
    override val format = ConfigFormat.HTTP_CUSTOM

    override fun import(fileName: String, bytes: ByteArray): ImportResult {
        val ext = fileName.substringAfterLast('.', "hc").lowercase()
            .ifBlank { "hc" }
        val text = bytes.decodeToString().trim()

        // Link URI / darktunnel:// / akun UDP Custom polos
        // di file .hc/.oc teks — SEMUA baris kandidat
        // (multi-URI 0.1.17), bukan cuma yang pertama.
        // JSON dikecualikan: string URI di dalam JSON
        // urusan pemetaan JSON di bawah.
        if (!text.startsWith("{") && UriImporter.hasKnownCandidates(text)) {
            return when (val result = UriImporter().import(fileName, bytes)) {
                is ImportResult.Success -> result.copy(
                    config = result.config.copy(
                        sourceFormat = if (
                            result.config.sourceFormat == ConfigFormat.URI_LINK
                        ) {
                            ConfigFormat.HTTP_CUSTOM
                        } else {
                            result.config.sourceFormat
                        }
                    ),
                    extraConfigs = result.extraConfigs.map { extra ->
                        if (extra.sourceFormat == ConfigFormat.URI_LINK) {
                            extra.copy(sourceFormat = ConfigFormat.HTTP_CUSTOM)
                        } else {
                            extra
                        }
                    }
                )
                is ImportResult.Failure -> result
            }
        }

        val json = parseOpenConfig(text) ?: return ImportResult.Failure(
            fileName,
            "File .$ext tidak terbaca sebagai JSON, Base64-JSON, atau YAML " +
                "sederhana — kemungkinan config terkunci atau format baru " +
                "HTTP Custom yang tidak terbuka. Minta versi unlock/ekspor " +
                "terbuka ke pembuatnya, atau isi manual di Config."
        )
        return mapJson(fileName, ext, json)
    }

    /**
     * JSON dari bentuk terbuka: JSON polos, Base64(JSON),
     * atau YAML sederhana. Null kalau ketiganya gagal.
     */
    private fun parseOpenConfig(text: String): JSONObject? {
        if (text.startsWith("{")) {
            try {
                return JSONObject(text)
            } catch (e: Exception) {
                // Lanjut coba bentuk lain di bawah.
            }
        }
        JsonLenient.decodeBase64Text(text)?.let { decoded ->
            val trimmed = decoded.trim()
            if (trimmed.startsWith("{")) {
                try {
                    return JSONObject(trimmed)
                } catch (e: Exception) {
                    // Bukan JSON — coba YAML.
                }
            }
        }
        // YAML hanya kalau terlihat seperti YAML config
        // (ada baris key: value), bukan teks bebas.
        if (text.lineSequence().any { it.contains(':') }) {
            JsonLenient.parseSimpleYaml(text)?.let { return it }
        }
        return null
    }

    private fun mapJson(fileName: String, ext: String, json: JSONObject): ImportResult {
        // Export JSON terbuka (HTTP Custom array config /
        // HTTP Injector flat / skema Encrypted*) diparse
        // persis skemanya dulu; lenient alias di bawah untuk
        // bentuk lain yang belum dikenal.
        OpenJsonImporter.parse(fileName, json, ConfigFormat.HTTP_CUSTOM)
            ?.let { return it }
        val objects = JsonLenient.flatten(json)
        val merged = JsonLenient.merge(objects)
        val modeRaw = JsonLenient.firstString(
            objects, "mode", "type", "protocol", "tunnel_mode", "tunnelMode"
        ).lowercase()

        var protocolHint: V2RayProtocol? = null
        val notes = mutableListOf<String>()
        // Akun gabungan dicari sebelum mode: bentuk range
        // host:1-65535@username:password adalah akun UDP
        // Custom yang khas, apa pun string mode-nya.
        val combinedAccount = JsonLenient.findCombinedAccount(objects)
        val mode: TunnelMode = when {
            combinedAccount?.portRange?.isNotBlank() == true ->
                TunnelMode.UDP_CUSTOM
            "hysteria" in modeRaw -> {
                protocolHint = V2RayProtocol.HYSTERIA2
                TunnelMode.HYSTERIA2
            }
            "vmess" in modeRaw -> {
                protocolHint = V2RayProtocol.VMESS
                TunnelMode.V2RAY
            }
            "vless" in modeRaw -> {
                protocolHint = V2RayProtocol.VLESS
                TunnelMode.V2RAY
            }
            "trojan" in modeRaw -> {
                protocolHint = V2RayProtocol.TROJAN
                TunnelMode.V2RAY
            }
            "shadowsocks" in modeRaw || modeRaw == "ss" -> {
                protocolHint = V2RayProtocol.SHADOWSOCKS
                TunnelMode.SHADOWSOCKS
            }
            "wireguard" in modeRaw -> {
                protocolHint = V2RayProtocol.WIREGUARD
                TunnelMode.WIREGUARD
            }
            "socks" in modeRaw -> {
                protocolHint = V2RayProtocol.SOCKS5
                TunnelMode.V2RAY
            }
            "v2ray" in modeRaw || "xray" in modeRaw -> TunnelMode.V2RAY
            "slowdns" in modeRaw || "dnstt" in modeRaw || "slow" in modeRaw ->
                TunnelMode.SLOW_DNS
            "openvpn" in modeRaw -> TunnelMode.OPEN_VPN
            "psiphon" in modeRaw -> TunnelMode.PSIPHON
            "udp" in modeRaw -> TunnelMode.UDP_CUSTOM
            "websocket" in modeRaw || modeRaw == "ws" || "ssh+ws" in modeRaw ||
                "ssh ws" in modeRaw -> TunnelMode.SSH_WEBSOCKET
            "ssl" in modeRaw || "tls" in modeRaw || "sni" in modeRaw ->
                TunnelMode.SSH_SSL_TLS
            "payload" in modeRaw -> TunnelMode.SSH_PAYLOAD
            "direct" in modeRaw -> TunnelMode.SSH_DIRECT
            // Tanpa mode terbaca: perilaku lama SSH+Websocket.
            else -> TunnelMode.SSH_WEBSOCKET
        }
        if (mode == TunnelMode.UDP_CUSTOM) {
            notes.add(UdpCustom.ENGINE_NOTE)
        } else if (mode == TunnelMode.OPEN_VPN ||
            mode == TunnelMode.PSIPHON
        ) {
            notes.add(
                "Mode ${mode.label} tersimpan, tapi engine-nya di " +
                    "Luwaklieuk belum jalan — CONNECT akan gagal jujur."
            )
        }
        if (mode == TunnelMode.SLOW_DNS) {
            notes.add(
                "SlowDNS: engine nyata (SSH over DNSTT, resolver UDP " +
                    "saja) — butuh nameserver, public key, dan akun SSH; " +
                    "resolver kosong memakai default 8.8.8.8:53."
            )
        }

        var serverHost = JsonLenient.firstString(
            objects,
            "ssh_server", "server", "host", "server_host", "serverHost",
            "sshHost", "ssh_host", "address", "add", "hostname", "host_name"
        )
        var serverPort = JsonLenient.firstInt(
            objects, 0,
            "ssh_port", "port", "server_port", "serverPort", "sshPort"
        )
        var sshUsername = JsonLenient.firstString(
            objects, "username", "user", "ssh_username", "sshUsername", "login"
        )
        var sshPassword = JsonLenient.firstString(
            objects, "password", "pass", "ssh_password", "sshPassword"
        )
        combinedAccount?.let { combined ->
            if (serverHost.isBlank()) {
                serverHost = combined.host
                if (serverPort == 0) serverPort = combined.port
            }
            if (sshUsername.isBlank()) sshUsername = combined.username
            if (sshPassword.isBlank()) sshPassword = combined.password
        }
        // Port 0 diisi setelah parse V2Ray/Hysteria2 di bawah:
        // range hopping Hysteria2 menyumbang awal range-nya.

        var proxyHost = JsonLenient.firstString(objects, "proxy_host", "proxyHost")
        var proxyPort = JsonLenient.firstInt(objects, 0, "proxy_port", "proxyPort")
        if (proxyHost.isBlank()) {
            val proxyText = JsonLenient.firstString(objects, "proxy", "remote_proxy")
            if (proxyText.isNotBlank()) {
                val split = JsonLenient.splitHostPort(proxyText)
                proxyHost = split.first
                if (proxyPort == 0) proxyPort = split.second
            }
        }
        if (proxyHost.isNotBlank() && mode == TunnelMode.SSH_SSL_TLS) {
            notes.add(
                "Proxy tersimpan di config, tapi engine SSH lewat " +
                    "CONNECT mode SSH akan lewat HTTP CONNECT proxy ini (mode lain tidak memakai proxy)."
            )
        }

        val v2 = V2RayImportKeys.parse(
            merged,
            isV2RayMode = mode == TunnelMode.V2RAY || mode == TunnelMode.SHADOWSOCKS ||
                mode == TunnelMode.WIREGUARD || mode == TunnelMode.HYSTERIA2,
            protocolHint = protocolHint
        )
        if (serverPort == 0) {
            val rangeStart = v2?.hysteriaPortRange
                ?.substringBefore('-')?.toIntOrNull()
            serverPort = rangeStart?.takeIf { it in 1..65535 }
                ?: mode.defaultPort
        }
        if (mode == TunnelMode.HYSTERIA2) {
            if ((v2?.hysteriaAuth ?: "").isBlank()) {
                notes.add(
                    "Config Hysteria2 terbaca tapi auth/password kosong — " +
                        "lengkapi manual sebelum CONNECT."
                )
            }
            if ((v2?.hysteriaObfsType ?: "").isNotBlank() &&
                (v2?.hysteriaObfsPassword ?: "").isBlank()
            ) {
                notes.add(
                    "Config Hysteria2 memakai obfs ${v2?.hysteriaObfsType} " +
                        "tapi obfs-password kosong — lengkapi manual sebelum CONNECT."
                )
            }
        }
        val config = LuwakConfig(
            name = JsonLenient.firstString(objects, "name", "config_name", "configName", "remark", "ps")
                .ifBlank { fileName.substringBeforeLast('.') },
            mode = mode,
            serverHost = serverHost,
            serverPort = serverPort,
            sshUsername = sshUsername,
            sshPassword = sshPassword,
            payload = JsonLenient.firstString(objects, "payload", "custom_payload", "customPayload"),
            sni = JsonLenient.firstString(
                objects, "sni", "servername", "server_name", "serverName",
                "host_header", "hostHeader", "bug"
            ),
            proxyHost = proxyHost,
            proxyPort = proxyPort,
            dnsServer = JsonLenient.firstString(objects, "dns", "dns_server", "dnsServer")
                .ifBlank { "1.1.1.1" },
            v2rayProtocol = v2?.protocol ?: protocolHint ?: V2RayProtocol.VMESS,
            v2rayTransport = v2?.transport ?: V2RayTransport.WEBSOCKET,
            v2rayTls = v2?.tls ?: true,
            v2rayReality = v2?.reality ?: false,
            v2rayUuid = v2?.uuid ?: "",
            v2rayAlterId = v2?.alterId ?: 0,
            v2raySecurity = v2?.security ?: "auto",
            v2rayFlow = v2?.flow ?: "",
            // Hysteria2: auth juga ke v2rayPassword (fallback
            // engine + editor lama membaca field itu).
            v2rayPassword = (v2?.password ?: "")
                .ifBlank { v2?.hysteriaAuth ?: "" },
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
            hysteriaAuth = v2?.hysteriaAuth ?: "",
            hysteriaObfsType = v2?.hysteriaObfsType ?: "",
            hysteriaObfsPassword = v2?.hysteriaObfsPassword ?: "",
            hysteriaInsecure = v2?.hysteriaInsecure ?: false,
            hysteriaUpMbps = v2?.hysteriaUpMbps ?: 0,
            hysteriaDownMbps = v2?.hysteriaDownMbps ?: 0,
            hysteriaPortRange = v2?.hysteriaPortRange ?: "",
            hysteriaPinSha256 = v2?.hysteriaPinSha256 ?: "",
            sourceFormat = ConfigFormat.HTTP_CUSTOM,
            sourceFileName = fileName,
            dnsttServerName = JsonLenient.firstString(
                objects, "dnsttServerName", "dnstt_server_name", "nameserver"
            ).takeIf { mode == TunnelMode.SLOW_DNS } ?: "",
            dnsttPublicKey = JsonLenient.firstString(
                objects, "dnsttPublicKey", "dnstt_public_key", "public_key"
            ).takeIf { mode == TunnelMode.SLOW_DNS } ?: "",
            dnsttUdpDnsHost = JsonLenient.firstString(
                objects, "dnsttUdpDnsHost", "udpDnsHost", "udp_dns_host"
            ),
            dnsttUdpDnsPort = JsonLenient.firstInt(
                objects, 0, "dnsttUdpDnsPort", "udpDnsPort", "udp_dns_port"
            ),
            configMessage = JsonLenient.firstString(objects, "configMessage", "message", "note"),
            udpGwPort = JsonLenient.firstInt(objects, 0, "udpgwPort", "udpgw_port", "udpGwPort"),
            localHttpPort = JsonLenient.firstInt(objects, 0, "httpPort", "http_port"),
            v2rayMux = v2?.mux ?: false,
            importNote = notes.joinToString(" "),
            // Range UDP dari key JSON (portRange hanya untuk
            // mode UDP — di Hysteria2 key itu port hopping)
            // atau dari akun gabungan ber-range.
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
            config.serverHost.isBlank() -> ImportResult.Failure(
                fileName,
                "File .$ext terbaca, tapi tidak ada field server di dalamnya — " +
                    "kemungkinan config terkunci atau format baru HTTP Custom. " +
                    "Minta versi unlock/ekspor terbuka ke pembuatnya, atau isi manual di Config."
            )
            config.serverPort !in 1..65535 -> ImportResult.Failure(
                fileName,
                "File .$ext tidak valid: port ${config.serverPort} di luar 1-65535. " +
                    "Perbaiki port-nya atau isi manual di Config."
            )
            else -> ImportResult.Success(config, config.importNote)
        }
    }
}
