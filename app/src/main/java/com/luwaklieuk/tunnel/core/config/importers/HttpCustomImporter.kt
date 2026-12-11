package com.luwaklieuk.tunnel.core.config.importers

import com.luwaklieuk.tunnel.core.TunnelMode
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
 * Mode .hc dipetakan: ssh+ws -> SSH_WEBSOCKET, v2ray -> V2RAY,
 * udp -> UDP_CUSTOM, slowdns -> SLOW_DNS, openvpn -> OPEN_VPN.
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
                "v2ray" in modeRaw -> TunnelMode.V2RAY
                "udp" in modeRaw -> TunnelMode.UDP_CUSTOM
                "slowdns" in modeRaw || "slow" in modeRaw -> TunnelMode.SLOW_DNS
                "openvpn" in modeRaw -> TunnelMode.OPEN_VPN
                "psiphon" in modeRaw -> TunnelMode.PSIPHON
                else -> TunnelMode.SSH_WEBSOCKET
            }
            val config = LuwakConfig(
                name = json.optString("name", json.optString("config_name", fileName.substringBeforeLast('.'))),
                mode = mode,
                serverHost = json.optString("ssh_server", json.optString("server", json.optString("host"))),
                serverPort = json.optInt("ssh_port", json.optInt("port", 443)),
                sshUsername = json.optString("username", json.optString("user")),
                sshPassword = json.optString("password", json.optString("pass")),
                payload = json.optString("payload", json.optString("custom_payload")),
                sni = json.optString("sni", json.optString("server_name", json.optString("host_header"))),
                proxyHost = json.optString("proxy_host", json.optString("proxy")),
                proxyPort = json.optInt("proxy_port", 0),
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
