package com.luwaklieuk.tunnel.core.config.importers

import com.luwaklieuk.tunnel.core.TunnelMode
import com.luwaklieuk.tunnel.core.V2RayProtocol
import com.luwaklieuk.tunnel.core.V2RayTransport
import com.luwaklieuk.tunnel.core.config.ConfigFormat
import com.luwaklieuk.tunnel.core.config.ConfigImporter
import com.luwaklieuk.tunnel.core.config.ImportResult
import com.luwaklieuk.tunnel.core.config.LuwakConfig
import org.json.JSONObject
import android.util.Base64

/**
 * HTTP Custom (.hc) — cara kerja HTTP Custom yang dipakai sebagai acuan.
 *
 * File .hc yang beredar ada yang berupa JSON terbuka, ada yang
 * berupa JSON yang di-Base64. Importer ini menangani keduanya:
 * 1. Coba baca sebagai JSON langsung.
 * 2. Kalau gagal, coba decode Base64 lalu baca sebagai JSON.
 * 3. Kalau masih gagal, kembalikan Failure yang jelas — jangan
 *    menebak-nebak isi config.
 *
 * Kunci yang dibaca (lenient, semua opsional kecuali server):
 * ssh_server / server, ssh_port / port, username, password,
 * payload / custom_payload, sni / server_name, proxy, mode.
 * Mode .hc dipetakan: ssh+ws -> SSH_WEBSOCKET, v2ray / vmess /
 * vless / trojan -> V2RAY, udp -> UDP_CUSTOM,
 * slowdns -> SLOW_DNS, openvpn -> OPEN_VPN.
 * Field V2Ray dibaca lewat V2RayImportKeys (uuid, transport,
 * tls, reality, path, host, pbk, dst — lihat file itu).
 * JUJUR: skema .hc V2Ray HTTP Custom belum pernah diverifikasi
 * dari file .hc V2Ray asli — pemetaan di sini lenient/alias.
 * Kalau key file tidak terpeta, config tetap terimpor tapi
 * engine gagal jujur (mis. "UUID kosong") dan user bisa
 * melengkapi lewat isi manual.
 */
class HttpCustomImporter : ConfigImporter {
    override val format = ConfigFormat.HTTP_CUSTOM

    override fun import(fileName: String, bytes: ByteArray): ImportResult {
        val text = bytes.decodeToString().trim()
        val jsonText = tryParseJsonText(text)
            ?: return ImportResult.Failure(
                fileName,
                "File .hc tidak bisa dibaca sebagai JSON / Base64-JSON. " +
                    "Ekspor ulang dari HTTP Custom dalam format terbuka, atau isi manual di Luwaklieuk."
            )
        return try {
            val json = JSONObject(jsonText)
            val modeRaw = json.optString("mode", json.optString("type", "ssh")).lowercase()
            val mode = when {
                "v2ray" in modeRaw || "vmess" in modeRaw || "vless" in modeRaw || "trojan" in modeRaw -> TunnelMode.V2RAY
                "udp" in modeRaw -> TunnelMode.UDP_CUSTOM
                "slowdns" in modeRaw || "slow" in modeRaw -> TunnelMode.SLOW_DNS
                "openvpn" in modeRaw -> TunnelMode.OPEN_VPN
                "psiphon" in modeRaw -> TunnelMode.PSIPHON
                else -> TunnelMode.SSH_WEBSOCKET
            }
            // Protokol dari string mode — dipakai hanya kalau file
            // tidak punya key protokol sendiri.
            val protocolHint = when {
                "vless" in modeRaw -> V2RayProtocol.VLESS
                "trojan" in modeRaw -> V2RayProtocol.TROJAN
                "vmess" in modeRaw -> V2RayProtocol.VMESS
                else -> null
            }
            val v2 = V2RayImportKeys.parse(json, isV2RayMode = mode == TunnelMode.V2RAY, protocolHint = protocolHint)
            val config = LuwakConfig(
                name = json.optString("name", json.optString("config_name", fileName.substringBeforeLast('.'))),
                mode = mode,
                serverHost = json.optString("ssh_server", json.optString("server", json.optString("host", json.optString("address")))),
                serverPort = json.optInt("ssh_port", json.optInt("port", 443)),
                sshUsername = json.optString("username", json.optString("user")),
                sshPassword = json.optString("password", json.optString("pass")),
                payload = json.optString("payload", json.optString("custom_payload")),
                sni = json.optString("sni", json.optString("server_name", json.optString("host_header"))),
                proxyHost = json.optString("proxy_host", json.optString("proxy")),
                proxyPort = json.optInt("proxy_port", 0),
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
                sourceFormat = ConfigFormat.HTTP_CUSTOM,
                sourceFileName = fileName
            )
            if (!config.isValid) {
                ImportResult.Failure(fileName, "File .hc tidak valid: server / port kosong setelah dipetakan")
            } else {
                ImportResult.Success(config)
            }
        } catch (e: Exception) {
            ImportResult.Failure(fileName, "File .hc gagal dipetakan: ${e.message}")
        }
    }

    private fun tryParseJsonText(text: String): String? {
        if (text.startsWith("{")) return text
        return try {
            val decoded = Base64.decode(text, Base64.DEFAULT).decodeToString()
            decoded.takeIf { it.trimStart().startsWith("{") }
        } catch (e: Exception) {
            null
        }
    }
}
