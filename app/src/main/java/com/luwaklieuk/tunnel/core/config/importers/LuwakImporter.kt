package com.luwaklieuk.tunnel.core.config.importers

import com.luwaklieuk.tunnel.core.TunnelMode
import com.luwaklieuk.tunnel.core.config.ConfigFormat
import com.luwaklieuk.tunnel.core.config.ConfigImporter
import com.luwaklieuk.tunnel.core.config.ImportResult
import com.luwaklieuk.tunnel.core.config.LuwakConfig
import org.json.JSONObject

/**
 * Format asli Luwaklieuk (.lwk) — JSON terbuka, ini acuannya.
 * Contoh:
 * {
 *   "name": "SG-VIP-LUWAK", "mode": "SSH_WEBSOCKET",
 *   "server_host": "sg-01.luwaklieuk.id", "server_port": 443,
 *   "ssh_username": "user", "ssh_password": "***",
 *   "payload": "GET / HTTP/1.1[crlf]Host: m.tiktok.com[crlf][crlf]",
 *   "sni": "m.tiktok.com", "expired_in_days": 12
 * }
 */
class LuwakImporter : ConfigImporter {
    override val format = ConfigFormat.LUWAK

    override fun import(fileName: String, bytes: ByteArray): ImportResult {
        return try {
            val json = JSONObject(bytes.decodeToString())
            val mode = runCatching {
                TunnelMode.valueOf(json.optString("mode", "SSH_WEBSOCKET"))
            }.getOrDefault(TunnelMode.SSH_WEBSOCKET)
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
                expiredInDays = json.optInt("expired_in_days", -1).takeIf { it >= 0 },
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
