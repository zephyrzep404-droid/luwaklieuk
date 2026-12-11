package com.luwaklieuk.tunnel.core.config.importers

import com.luwaklieuk.tunnel.core.TunnelMode
import com.luwaklieuk.tunnel.core.config.ConfigFormat
import com.luwaklieuk.tunnel.core.config.ConfigImporter
import com.luwaklieuk.tunnel.core.config.ImportResult
import com.luwaklieuk.tunnel.core.config.LuwakConfig
import org.json.JSONObject

/**
 * DarkTunnel (.dtunnel / .dt) — JSON terbuka, mirip HTTP Custom.
 *
 * Kunci yang dibaca (lenient): server / ssh_server, port,
 * username, password, payload, sni, mode / type, name.
 * Mode DarkTunnel dipetakan ke TunnelMode yang sama seperti
 * HTTP Custom, supaya satu engine bisa menangani semuanya.
 * Kalau file bukan JSON, kembalikan Failure yang jelas.
 */
class DarkTunnelImporter : ConfigImporter {
    override val format = ConfigFormat.DARK_TUNNEL

    override fun import(fileName: String, bytes: ByteArray): ImportResult {
        return try {
            val json = JSONObject(bytes.decodeToString())
            val modeRaw = json.optString("mode", json.optString("type", "ssh")).lowercase()
            val mode = when {
                "v2ray" in modeRaw -> TunnelMode.V2RAY
                "udp" in modeRaw -> TunnelMode.UDP_CUSTOM
                "slowdns" in modeRaw || "slow" in modeRaw -> TunnelMode.SLOW_DNS
                "openvpn" in modeRaw -> TunnelMode.OPEN_VPN
                "trojan" in modeRaw -> TunnelMode.SSH_WEBSOCKET
                else -> TunnelMode.SSH_WEBSOCKET
            }
            val config = LuwakConfig(
                name = json.optString("name", fileName.substringBeforeLast('.')),
                mode = mode,
                serverHost = json.optString("server", json.optString("ssh_server", json.optString("host"))),
                serverPort = json.optInt("port", json.optInt("ssh_port", 443)),
                sshUsername = json.optString("username", json.optString("user")),
                sshPassword = json.optString("password", json.optString("pass")),
                payload = json.optString("payload"),
                sni = json.optString("sni", json.optString("server_name")),
                sourceFormat = ConfigFormat.DARK_TUNNEL,
                sourceFileName = fileName
            )
            if (!config.isValid) {
                ImportResult.Failure(fileName, "File DarkTunnel tidak valid: server / port kosong")
            } else {
                ImportResult.Success(config)
            }
        } catch (e: Exception) {
            ImportResult.Failure(fileName, "File DarkTunnel bukan JSON yang valid: ${e.message}")
        }
    }
}
