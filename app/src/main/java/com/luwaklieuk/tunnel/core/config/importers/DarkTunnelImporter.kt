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
 * DarkTunnel (.dtunnel / .dt) — JSON terbuka, mirip HTTP Custom.
 *
 * Kunci yang dibaca (lenient): server / ssh_server, port,
 * username, password, payload, sni, mode / type, name.
 * Mode DarkTunnel dipetakan ke TunnelMode yang sama seperti
 * HTTP Custom, supaya satu engine bisa menangani semuanya.
 * Kalau file bukan JSON, kembalikan Failure yang jelas.
 * Field V2Ray dibaca lewat V2RayImportKeys (sama seperti .hc).
 * Mode mapping TIDAK diubah: "trojan" tetap -> SSH_WEBSOCKET
 * (kebiasaan lama — jangan diubah di sini supaya perilaku
 * config DarkTunnel yang sudah ada tidak berubah).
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
            val v2 = V2RayImportKeys.parse(json, isV2RayMode = mode == TunnelMode.V2RAY)
            val config = LuwakConfig(
                name = json.optString("name", fileName.substringBeforeLast('.')),
                mode = mode,
                serverHost = json.optString("server", json.optString("ssh_server", json.optString("host"))),
                serverPort = json.optInt("port", json.optInt("ssh_port", 443)),
                sshUsername = json.optString("username", json.optString("user")),
                sshPassword = json.optString("password", json.optString("pass")),
                payload = json.optString("payload"),
                sni = json.optString("sni", json.optString("server_name")),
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
