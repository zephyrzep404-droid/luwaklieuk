package com.luwaklieuk.tunnel.core.config.importers

import com.luwaklieuk.tunnel.core.TunnelMode
import com.luwaklieuk.tunnel.core.V2RayProtocol
import com.luwaklieuk.tunnel.core.V2RayTransport
import com.luwaklieuk.tunnel.core.config.ConfigFormat
import com.luwaklieuk.tunnel.core.config.ConfigImporter
import com.luwaklieuk.tunnel.core.config.ImportResult
import com.luwaklieuk.tunnel.core.config.LuwakConfig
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
 * Kunci umum yang dibaca: mode/type, host/server/address,
 * port, username/user, password/pass, payload, sni/
 * servername, proxy/proxy_host/proxy_port, uuid, dan field
 * V2Ray lewat V2RayImportKeys. Mode vmess/vless/trojan/
 * shadowsocks/wireguard/socks5/http -> V2Ray + protokol;
 * hysteria2 -> mode Hysteria2; ssh direct/ssl/tls/sni/
 * payload/websocket -> mode SSH yang sesuai.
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

        // Link URI di dalam file .hc/.oc teks.
        UriImporter.findUri(text)?.let { uri ->
            return when (val result = UriImporter.parseUri(fileName, uri)) {
                is ImportResult.Success -> ImportResult.Success(
                    result.config.copy(sourceFormat = ConfigFormat.HTTP_CUSTOM),
                    result.note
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
        val modeRaw = JsonLenient.firstString(objects, "mode", "type", "tunnel_mode", "tunnelMode")
            .lowercase()

        var protocolHint: V2RayProtocol? = null
        val notes = mutableListOf<String>()
        val mode: TunnelMode = when {
            "hysteria" in modeRaw -> TunnelMode.HYSTERIA2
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
        if (mode == TunnelMode.OPEN_VPN || mode == TunnelMode.SLOW_DNS ||
            mode == TunnelMode.HYSTERIA2 || mode == TunnelMode.PSIPHON ||
            mode == TunnelMode.UDP_CUSTOM
        ) {
            notes.add(
                "Mode ${mode.label} tersimpan, tapi engine-nya di " +
                    "Luwaklieuk belum jalan — CONNECT akan gagal jujur."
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
        JsonLenient.findCombinedAccount(objects)?.let { combined ->
            if (serverHost.isBlank()) {
                serverHost = combined.host
                if (serverPort == 0) serverPort = combined.port
            }
            if (sshUsername.isBlank()) sshUsername = combined.username
            if (sshPassword.isBlank()) sshPassword = combined.password
        }
        if (serverPort == 0) serverPort = mode.defaultPort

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
                    "proxy belum ada — CONNECT jalan langsung."
            )
        }

        val v2 = V2RayImportKeys.parse(
            merged,
            isV2RayMode = mode == TunnelMode.V2RAY || mode == TunnelMode.SHADOWSOCKS || mode == TunnelMode.WIREGUARD,
            protocolHint = protocolHint
        )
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
            importNote = notes.joinToString(" ")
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
