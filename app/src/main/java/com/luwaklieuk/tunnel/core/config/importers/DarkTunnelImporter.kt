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
 * DarkTunnel (.dark / .dtunnel / .dt) — JSON terbuka, mirip
 * HTTP Custom. Ekstensi .dark adalah yang benar-benar dipakai
 * file DarkTunnel di HP user (tes 2026-12-12).
 *
 * Pencarian kunci LENIENT: tiap field dicari lewat daftar
 * alias (server/ssh_server/host/sshHost/hostName/serverHost/
 * dst.), di object JSON utama dulu lalu di object bersarang
 * satu tingkat (beberapa varian membungkus config di dalam
 * object seperti "config"/"ssh"/"data"). Port diterima
 * sebagai angka maupun string angka.
 *
 * Akun SSH GABUNGAN satu string ("server:port@username:
 * password" dalam satu field) juga dicari di semua nilai
 * string JSON (utama + bersarang) dan dipakai mengisi field
 * yang masih kosong.
 *
 * JUJUR: skema .dark asli belum pernah diverifikasi dari file
 * user — pemetaan ini lenient/alias dan mungkin masih ada
 * varian kunci yang terlewat. Kalau JSON terbaca tapi field
 * server tetap tidak ditemukan, Failure menyebut itu dengan
 * jelas (bukan "format tidak dikenali").
 *
 * Mode mapping TIDAK diubah: "trojan" tetap -> SSH_WEBSOCKET
 * (kebiasaan lama — jangan diubah di sini supaya perilaku
 * config DarkTunnel yang sudah ada tidak berubah).
 * Field V2Ray dibaca lewat V2RayImportKeys (sama seperti .hc),
 * dicoba di object utama lalu object bersarang.
 */
class DarkTunnelImporter : ConfigImporter {
    override val format = ConfigFormat.DARK_TUNNEL

    override fun import(fileName: String, bytes: ByteArray): ImportResult {
        val json = try {
            JSONObject(bytes.decodeToString())
        } catch (e: Exception) {
            return ImportResult.Failure(
                fileName,
                "File DarkTunnel bukan JSON yang valid: ${e.message}"
            )
        }
        // Kandidat object: utama dulu, lalu bersarang satu tingkat.
        val objects = listOf(json) + nestedObjects(json)

        val modeRaw = firstString(objects, "mode", "type", "tunnel_mode", "tunnelMode")
            .ifBlank { "ssh" }.lowercase()
        val mode = when {
            "v2ray" in modeRaw -> TunnelMode.V2RAY
            "udp" in modeRaw -> TunnelMode.UDP_CUSTOM
            "slowdns" in modeRaw || "slow" in modeRaw -> TunnelMode.SLOW_DNS
            "openvpn" in modeRaw -> TunnelMode.OPEN_VPN
            "trojan" in modeRaw -> TunnelMode.SSH_WEBSOCKET
            else -> TunnelMode.SSH_WEBSOCKET
        }
        val v2 = objects.firstNotNullOfOrNull { obj ->
            V2RayImportKeys.parse(obj, isV2RayMode = mode == TunnelMode.V2RAY)
        }
        // "server_name" SENGAJA paling akhir: di banyak file
        // itu SNI, bukan host. Hanya dipakai sebagai host
        // kalau tidak ada kunci host lain sama sekali.
        var serverHost = firstString(
            objects,
            "server", "ssh_server", "host", "sshHost", "ssh_host",
            "hostName", "hostname", "host_name", "serverHost",
            "server_host", "address", "server_name"
        )
        var serverPort = firstInt(
            objects, 443,
            "port", "ssh_port", "sshPort", "serverPort", "server_port"
        )
        var sshUsername = firstString(
            objects,
            "username", "user", "sshUsername", "ssh_username", "userName", "login"
        )
        var sshPassword = firstString(
            objects,
            "password", "pass", "sshPassword", "ssh_password"
        )
        // Akun gabungan "server:port@username:password" dalam
        // satu string: isi field yang masih kosong. Host+port
        // diambil sepasang dari string itu (keduanya satu akun).
        findCombinedAccount(objects)?.let { combined ->
            if (serverHost.isBlank()) {
                serverHost = combined.host
                serverPort = combined.port
            }
            if (sshUsername.isBlank()) sshUsername = combined.username
            if (sshPassword.isBlank()) sshPassword = combined.password
        }
        val config = LuwakConfig(
            name = firstString(objects, "name", "config_name", "configName")
                .ifBlank { fileName.substringBeforeLast('.') },
            mode = mode,
            serverHost = serverHost,
            serverPort = serverPort,
            sshUsername = sshUsername,
            sshPassword = sshPassword,
            payload = firstString(objects, "payload", "custom_payload", "customPayload"),
            sni = firstString(objects, "sni", "server_name", "serverName", "host_header", "hostHeader"),
            proxyHost = firstString(objects, "proxy_host", "proxyHost", "proxy"),
            proxyPort = firstInt(objects, 0, "proxy_port", "proxyPort"),
            dnsServer = firstString(objects, "dns", "dnsServer", "dns_server")
                .ifBlank { "1.1.1.1" },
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
        return when {
            config.serverHost.isBlank() -> ImportResult.Failure(
                fileName,
                "File terbaca sebagai JSON, tapi field server tidak ditemukan " +
                    "di dalamnya. Periksa isi file DarkTunnel-nya, atau isi manual di Config."
            )
            !config.isValid -> ImportResult.Failure(
                fileName,
                "File DarkTunnel tidak valid: port ${config.serverPort} di luar 1-65535"
            )
            else -> ImportResult.Success(config)
        }
    }

    /** Object JSON bersarang satu tingkat di dalam [json]. */
    private fun nestedObjects(json: JSONObject): List<JSONObject> {
        val result = mutableListOf<JSONObject>()
        val keys = json.keys()
        while (keys.hasNext()) {
            val value = json.opt(keys.next())
            if (value is JSONObject) result.add(value)
        }
        return result
    }

    /**
     * String pertama yang tidak kosong untuk salah satu [keys],
     * dicari berurutan: tiap alias (yang paling spesifik dulu),
     * lalu tiap object kandidat.
     * Nilai bukan-string (angka/boolean) diubah jadi string;
     * object/array dilewati.
     */
    private fun firstString(objects: List<JSONObject>, vararg keys: String): String {
        for (key in keys) {
            for (obj in objects) {
                val value = obj.opt(key) ?: continue
                if (value is JSONObject || value is org.json.JSONArray) continue
                val text = value.toString().trim()
                if (text.isNotEmpty() && text != "null") return text
            }
        }
        return ""
    }

    private data class CombinedAccount(
        val host: String,
        val port: Int,
        val username: String,
        val password: String
    )

    /**
     * Cari akun SSH gabungan "server:port@username:password"
     * di nilai string mana pun (object utama + bersarang).
     * Host yang mengandung spasi ditolak — itu payload/teks
     * bebas, bukan akun gabungan.
     */
    private fun findCombinedAccount(objects: List<JSONObject>): CombinedAccount? {
        val pattern = Regex("""^(.+):(\d{1,5})@([^:@\s]+):(.+)$""")
        for (obj in objects) {
            val keys = obj.keys()
            while (keys.hasNext()) {
                val value = obj.opt(keys.next())
                if (value !is String) continue
                val match = pattern.matchEntire(value.trim()) ?: continue
                val (host, portText, username, password) = match.destructured
                val port = portText.toIntOrNull() ?: continue
                if (host.isBlank() || host.any { it.isWhitespace() }) continue
                if (port !in 1..65535) continue
                return CombinedAccount(
                    host = host.trim(),
                    port = port,
                    username = username.trim(),
                    password = password.trim()
                )
            }
        }
        return null
    }

    /** Seperti [firstString] tapi untuk port: angka atau string angka. */
    private fun firstInt(objects: List<JSONObject>, default: Int, vararg keys: String): Int {
        for (key in keys) {
            for (obj in objects) {
                val value = obj.opt(key) ?: continue
                val parsed = when (value) {
                    is Number -> value.toInt()
                    is String -> value.trim().toIntOrNull()
                    else -> null
                }
                if (parsed != null) return parsed
            }
        }
        return default
    }
}
