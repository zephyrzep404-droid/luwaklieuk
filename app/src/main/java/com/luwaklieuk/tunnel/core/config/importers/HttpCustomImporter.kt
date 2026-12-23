package com.luwaklieuk.tunnel.core.config.importers

import com.luwaklieuk.tunnel.core.RemovedModeException
import com.luwaklieuk.tunnel.core.TunnelMode
import com.luwaklieuk.tunnel.core.config.ConfigFormat
import com.luwaklieuk.tunnel.core.config.ConfigImporter
import com.luwaklieuk.tunnel.core.config.ImportResult
import org.json.JSONObject

/**
 * app lain (.hc / .oc) — lenient, jujur soal batasnya.
 *
 * Skema byte .hc/.oc TIDAK diketahui (bedah app lain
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
        val text = bytes.decodeToString().trim()

        // Link URI / darktunnel:// / akun UDP Custom lama
        // (ditolak jelas) di file .hc/.oc teks — SEMUA baris kandidat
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
            "File ini tidak terbaca sebagai JSON, Base64-JSON, atau YAML " +
                "sederhana — kemungkinan file native tersegel yang " +
                "isinya tidak terbuka. Minta ekspor terbuka JSON/URI " +
                "ke pembuatnya, atau isi manual di Konfig."
        )
        return mapJson(fileName, json)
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

    private fun mapJson(fileName: String, json: JSONObject): ImportResult {
        // Export JSON terbuka (app lain array config /
        // app lain flat / skema Encrypted* / flat
        // generik) diparse persis skemanya dulu.
        OpenJsonImporter.parse(fileName, json, ConfigFormat.HTTP_CUSTOM)
            ?.let { return it }
        // Sisa bentuk lenient (mis. YAML datar): pemetaan
        // flat bersama 0.1.19. Default SSH Websocket hanya
        // untuk jalur .hc/YAML lama tanpa sinyal mode.
        val config = try {
            FlatJsonMapper.map(
                fileName = fileName,
                json = json,
                sourceFormat = ConfigFormat.HTTP_CUSTOM,
                defaultSshWebsocket = true
            )
        } catch (e: RemovedModeException) {
            return ImportResult.Failure(
                fileName,
                e.message ?: TunnelMode.removedMessage(e.label)
            )
        }
        return when {
            config == null || config.serverHost.isBlank() ->
                ImportResult.Failure(
                    fileName,
                    "File terbaca, tapi tidak ada field server " +
                        "di dalamnya — kemungkinan file native " +
                        "tersegel. Minta ekspor terbuka JSON/URI " +
                        "ke pembuatnya, atau isi manual di Konfig."
                )
            config.serverPort !in 1..65535 -> ImportResult.Failure(
                fileName,
                "File konfig tidak valid: port ${config.serverPort} " +
                    "di luar 1-65535. Perbaiki port-nya atau isi " +
                    "manual di Konfig."
            )
            else -> ImportResult.Success(config, config.importNote)
        }
    }
}
