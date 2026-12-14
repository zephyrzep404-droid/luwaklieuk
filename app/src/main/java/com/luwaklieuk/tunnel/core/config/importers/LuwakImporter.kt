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
 * Format asli Luwaklieuk (.lwk) — JSON terbuka, ini acuannya.
 * Contoh:
 * {
 *   "name": "Contoh Server", "mode": "SSH_WEBSOCKET",
 *   "server_host": "server.example.com", "server_port": 443,
 *   "ssh_username": "user", "ssh_password": "***",
 *   "payload": "GET / HTTP/1.1[crlf]Host: bug.example.com[crlf][crlf]",
 *   "sni": "bug.example.com", "expired_in_days": 12
 * }
 * Field V2Ray (semua opsional, lihat V2RayImportKeys):
 * "v2ray_protocol": "VMESS", "v2ray_transport": "WEBSOCKET",
 * "v2ray_tls": true, "v2ray_reality": false,
 * "v2ray_uuid": "...", "v2ray_path": "/", "v2ray_host": "...",
 * "v2ray_reality_public_key": "...", "v2ray_reality_short_id": "...",
 * "v2ray_wireguard_private_key": "...", "v2ray_wireguard_public_key": "..."
 * Field 0.1.5 (opsional): "dnstt_server_name", "dnstt_public_key",
 * "dnstt_udp_dns_host", "dnstt_udp_dns_port", "config_message",
 * "config_connected_message", "raw_v2ray_json", "udp_gw_port",
 * "local_http_port", "payload_enhanced", "v2ray_mux", "import_note".
 */
class LuwakImporter : ConfigImporter {
    override val format = ConfigFormat.LUWAK

    override fun import(fileName: String, bytes: ByteArray): ImportResult {
        return try {
            val json = JSONObject(bytes.decodeToString())
            val mode = runCatching {
                TunnelMode.valueOf(json.optString("mode", "SSH_WEBSOCKET"))
            }.getOrDefault(TunnelMode.SSH_WEBSOCKET)
            // Field V2Ray (.lwk membawa key v2ray_* langsung).
            val v2 = V2RayImportKeys.parse(json, isV2RayMode = mode == TunnelMode.V2RAY || mode == TunnelMode.SHADOWSOCKS || mode == TunnelMode.WIREGUARD)
            val config = LuwakConfig(
                name = json.optString("name", fileName.substringBeforeLast('.')),
                mode = mode,
                serverHost = json.optString("server_host"),
                serverPort = json.optInt("server_port", 443),
                sshUsername = json.optString("ssh_username"),
                sshPassword = json.optString("ssh_password"),
                payload = json.optString("payload"),
                sni = json.optString("sni"),
                proxyHost = json.optString("proxy_host"),
                proxyPort = json.optInt("proxy_port", 0),
                customIp = json.optString("custom_ip"),
                dnsServer = json.optString("dns_server", "1.1.1.1"),
                // Ditulis ConfigExporter supaya ekspor->impor utuh.
                wsUseFraming = json.optBoolean("ws_use_framing", true),
                socksPort = json.optInt("socks_port", 1080),
                expiredInDays = json.optInt("expired_in_days", -1).takeIf { it >= 0 },
                v2rayProtocol = v2?.protocol ?: V2RayProtocol.VMESS,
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
                sourceFormat = ConfigFormat.LUWAK,
                sourceFileName = fileName,
                // Field 0.1.5 — ditulis ConfigExporter supaya
                // ekspor->impor utuh.
                dnsttServerName = json.optString("dnstt_server_name"),
                dnsttPublicKey = json.optString("dnstt_public_key"),
                dnsttUdpDnsHost = json.optString("dnstt_udp_dns_host"),
                dnsttUdpDnsPort = json.optInt("dnstt_udp_dns_port", 0),
                configMessage = json.optString("config_message"),
                configConnectedMessage = json.optString("config_connected_message"),
                rawV2rayJson = json.optString("raw_v2ray_json"),
                udpGwPort = json.optInt("udp_gw_port", 0),
                localHttpPort = json.optInt("local_http_port", 0),
                payloadEnhanced = json.optBoolean("payload_enhanced", false),
                v2rayMux = json.optBoolean("v2ray_mux", v2?.mux ?: false),
                importNote = json.optString("import_note")
            )
            if (!config.isValid) {
                ImportResult.Failure(
                    fileName,
                    "File .lwk tidak valid: server_host kosong (dan tidak ada " +
                        "raw_v2ray_json) atau server_port di luar 1-65535"
                )
            } else {
                ImportResult.Success(config, config.importNote)
            }
        } catch (e: Exception) {
            ImportResult.Failure(fileName, "File .lwk bukan JSON yang valid: ${e.message}")
        }
    }
}
