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
            val v2 = V2RayImportKeys.parse(json, isV2RayMode = mode == TunnelMode.V2RAY)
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
                sourceFormat = ConfigFormat.LUWAK,
                sourceFileName = fileName
            )
            if (!config.isValid) {
                ImportResult.Failure(fileName, "File .lwk tidak valid: server_host / server_port kosong")
            } else {
                ImportResult.Success(config)
            }
        } catch (e: Exception) {
            ImportResult.Failure(fileName, "File .lwk bukan JSON yang valid: ${e.message}")
        }
    }
}
