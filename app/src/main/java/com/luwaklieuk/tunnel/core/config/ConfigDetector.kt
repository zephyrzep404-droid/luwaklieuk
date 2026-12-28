package com.luwaklieuk.tunnel.core.config

import com.luwaklieuk.tunnel.core.TunnelMode
import com.luwaklieuk.tunnel.core.config.importers.DarkTunnelImporter
import com.luwaklieuk.tunnel.core.config.importers.HttpCustomImporter
import com.luwaklieuk.tunnel.core.config.importers.HttpInjectorImporter
import com.luwaklieuk.tunnel.core.config.importers.JsonLenient
import com.luwaklieuk.tunnel.core.config.importers.LuwakImporter
import com.luwaklieuk.tunnel.core.config.importers.OpenJsonImporter
import com.luwaklieuk.tunnel.core.config.importers.OpenVpnImporter
import com.luwaklieuk.tunnel.core.config.importers.SingBoxJsonImporter
import com.luwaklieuk.tunnel.core.config.importers.UriImporter
import com.luwaklieuk.tunnel.core.config.importers.WireGuardConfImporter
import com.luwaklieuk.tunnel.core.v2ray.RawV2rayJson
import org.json.JSONObject

/**
 * Pilih importer: isi yang jelas dulu, lalu ekstensi, lalu
 * sniffing isi. Jalur yang sama untuk file picker, intent
 * buka-file, dan tempel teks di app (ConfigViewModel).
 *
 * Urutan:
 * 1. Teks non-JSON berisi baris kandidat link/akun
 *    (vmess/vless/trojan/ss/ssh/hysteria2/hy2/darktunnel://
 *    / akun UDP Custom lama yang ditolak jelas, boleh
 *    campur + banyak baris) ->
 *    UriImporter multi: semua masuk Daftar Server, pertama
 *    aktif, dedup, jumlah gagal dihitung. Ini sebelum
 *    ekstensi supaya file .txt/.hc berisi link tetap
 *    terbaca; importer .hc/.ehi juga menangani sendiri
 *    kalau dipanggil langsung. JSON dikecualikan (string
 *    URI di dalam JSON urusan importer JSON-nya).
 * 2. Subscription Base64: satu blob Base64 yang ter-decode
 *    jadi teks multi-link (bukan JSON) -> UriImporter multi.
 * 3. Profil OpenVPN di teks (remote + penanda
 *    client/dev/proto/CA) — sebelum ekstensi supaya
 *    .txt/tanpa ekstensi tetap terbaca.
 * 4. Ekstensi dikenal -> importer-nya (.lwk, .hc/.oc,
 *    .ehi/.enc/.bin/.ehil, .dark/.dtunnel/.dt, .ovpn).
 * 5. Sniffing isi JSON / Base64-JSON: export JSON terbuka
 *    (OpenJsonImporter) -> JSON langganan gaya sing-box
 *    ber-"outbounds[].type" (SingBoxJsonImporter, 0.3.10)
 *    -> JSON Xray mentah ber-"outbounds[].protocol"
 *    (rawV2rayJson, engine membaca sejak 0.1.17) ->
 *    semi-terbaca lenient -> app lain lenient. Pesan
 *    "terkunci" spesifik diteruskan apa adanya.
 * 6. Selain itu -> gagal spesifik: format apa saja yang
 *    diterima + jalan keluar.
 */
object ConfigDetector {

    /**
     * Batas ukuran impor (antrean 5): sama untuk file dan
     * tempel teks, 2 MiB. Konfig sah jauh di bawah ini;
     * lebih besar ditolak sebelum parsing supaya teks/file
     * raksasa tidak menghabiskan RAM/CPU di jalur impor.
     */
    const val MAX_IMPORT_BYTES = 2 * 1024 * 1024

    private val importers: List<ConfigImporter> = listOf(
        LuwakImporter(),
        HttpCustomImporter(),
        HttpInjectorImporter(),
        DarkTunnelImporter(),
        OpenVpnImporter(),
        UriImporter()
    )

    fun import(fileName: String, bytes: ByteArray): ImportResult {
        if (bytes.size > MAX_IMPORT_BYTES) {
            return ImportResult.Failure(
                fileName,
                "Konfig terlalu besar (${bytes.size} byte, " +
                    "maksimum $MAX_IMPORT_BYTES byte / 2 MB) — " +
                    "impor ditolak sebelum dibaca. Kecilkan " +
                    "teks/file-nya atau impor per bagian."
            )
        }
        val text = bytes.decodeToString()
        val trimmed = text.trimStart()

        // 0. Satu darktunnel:// yang Base64-nya terpotong
        //    beberapa baris (file .dark asli): importer
        //    semi-terbaca membaca teks utuh, jalur multi
        //    per-baris akan memotongnya. Hanya kalau tidak
        //    ada kandidat lain di baris berikutnya.
        if (trimmed.startsWith("darktunnel://", ignoreCase = true) &&
            UriImporter.candidateLines(text).size == 1 &&
            text.lineSequence().count { it.isNotBlank() } > 1
        ) {
            return importerFor(ConfigFormat.DARK_TUNNEL).import(fileName, bytes)
        }
        // 0b. File WireGuard standar [Interface]/[Peer]
        //     (0.3.15): diawali '[' sehingga dulu salah
        //     masuk sniffing JSON array dan gagal "field
        //     server tidak ditemukan" di HP. Dicek sebelum
        //     JSON; parser lama tidak dikurangi.
        WireGuardConfImporter.parse(fileName, text)
            ?.let { return it }
        // 1. Baris kandidat link/akun di teks non-JSON
        //    (satu atau banyak, boleh campur jenis).
        if (!trimmed.startsWith("{") && !trimmed.startsWith("[") &&
            UriImporter.hasKnownCandidates(text)
        ) {
            return importerFor(ConfigFormat.URI_LINK).import(fileName, bytes)
        }
        // 2. Subscription Base64 -> teks multi-link. Hanya
        //    kalau hasil decode BUKAN JSON (Base64-JSON .dark/
        //    .hc tetap jalur sniffing di bawah) dan benar
        //    berisi kandidat link/akun.
        if (!trimmed.startsWith("{") && !trimmed.startsWith("[")) {
            val decoded = JsonLenient.decodeBase64Text(trimmed)
            // Base64 yang ter-decode jadi .conf WireGuard
            // (subscription sebagian penyedia): parser sama.
            if (decoded != null) {
                WireGuardConfImporter.parse(fileName, decoded)
                    ?.let { return it }
            }
            if (decoded != null &&
                !decoded.trimStart().startsWith("{") &&
                !decoded.trimStart().startsWith("[") &&
                UriImporter.hasKnownCandidates(decoded)
            ) {
                val result = importerFor(ConfigFormat.URI_LINK)
                    .import(fileName, decoded.encodeToByteArray())
                if (result is ImportResult.Success) {
                    val note = listOf(
                        "Teks Base64 (subscription) ter-decode jadi " +
                            "daftar link.",
                        result.note
                    ).filter { it.isNotBlank() }.joinToString(" ")
                    return result.copy(
                        config = result.config.copy(
                            importNote = listOf(
                                result.config.importNote, note
                            ).filter { it.isNotBlank() }
                                .distinct().joinToString(" ")
                        ),
                        note = note
                    )
                }
                return result
            }
        }
        // 3. Profil OpenVPN di teks.
        if (OpenVpn.looksLikeOvpn(text)) {
            return importerFor(ConfigFormat.OPEN_VPN).import(fileName, bytes)
        }
        // 4. Ekstensi dikenal -> importer-nya langsung.
        ConfigFormat.fromFileName(fileName)?.let { format ->
            return importerFor(format).import(fileName, bytes)
        }
        // 5. Sniffing isi JSON / Base64-JSON.
        val jsonText = when {
            trimmed.startsWith("{") || trimmed.startsWith("[") ->
                trimmed
            else -> JsonLenient.decodeBase64Text(trimmed)
                ?.trimStart()
                ?.takeIf {
                    it.startsWith("{") || it.startsWith("[")
                }
        }
        if (jsonText != null && isJsonObjectOrArray(jsonText)) {
            // 0.1.74: file ekspor .lwk sendiri dikenali dari
            // ISI walau dialog simpan sistem mengubah nama
            // jadi .lwk.json/.json/.txt — impor ekspor sendiri
            // tidak boleh ditolak gara-gara ekstensi.
            val ownJson = try {
                JSONObject(jsonText)
            } catch (e: Exception) {
                null
            }
            if (ownJson != null &&
                ownJson.has("mode") &&
                ownJson.has("server_host") &&
                (ownJson.has("ssh_username") ||
                    ownJson.has("v2ray_uuid") ||
                    ownJson.has("raw_ovpn_config") ||
                    ownJson.has("dnstt_server_name"))
            ) {
                return importerFor(ConfigFormat.LUWAK)
                    .import(fileName, jsonBytesForOwn(jsonText))
            }
            // Export JSON terbuka (app lain/Injector/
            // Encrypted*) dikenali dari isi, apa pun
            // ekstensinya (.json/.txt/tanpa ekstensi).
            try {
                OpenJsonImporter.parse(
                    fileName, JSONObject(jsonText), ConfigFormat.OPEN_JSON
                )?.let { return it }
            } catch (e: Exception) {
                // Lanjut sniffing di bawah.
            }
            // JSON langganan gaya sing-box (outbounds[]
            // ber-"type", tanpa "protocol"): petakan per
            // entri ke mode kita (0.3.10). Dicek sebelum
            // Xray mentah supaya tidak salah gagal
            // "tidak punya field protocol"; campuran
            // ber-"protocol" tidak diambil jalur ini.
            SingBoxJsonImporter.parse(fileName, jsonText)
                ?.let { return it }
            // JSON Xray mentah utuh (ber-"outbounds"): simpan
            // sebagai rawV2rayJson mode V2Ray; engine
            // memvalidasi + mengumpannya ke core dengan
            // inbound SOCKS lokal kita (RawV2rayJson).
            // Dicek SEBELUM lenient Dark/HTTP supaya field
            // "address" outbound tidak salah dibaca sebagai
            // server SSH.
            if (RawV2rayJson.looksLikeRawXray(jsonText)) {
                return rawXrayResult(fileName, jsonText)
            }
            val jsonBytes = jsonText.encodeToByteArray()
            // semi-terbaca hanya didahulukan bila marker-nya
            // ada; JSON flat generik tidak boleh dibajak
            // legacy mode SSH semi-terbaca (0.1.19).
            val jsonObject = try {
                JSONObject(jsonText)
            } catch (e: Exception) {
                null
            }
            if (jsonObject != null && hasDarkMarker(jsonObject)) {
                val darkResult = importerFor(ConfigFormat.DARK_TUNNEL)
                    .import(fileName, jsonBytes)
                if (darkResult is ImportResult.Success) return darkResult
                if (darkResult is ImportResult.Failure &&
                    ("terkunci" in darkResult.reason ||
                        TunnelMode.isRemovedMessage(darkResult.reason))
                ) return darkResult
            }
            val httpResult = importerFor(ConfigFormat.HTTP_CUSTOM)
                .import(fileName, jsonBytes)
            if (httpResult is ImportResult.Success) return httpResult
            // Penolakan mode terhapus diteruskan jelas, bukan
            // ditelan pesan generik "field server tidak
            // ditemukan" di bawah.
            if (httpResult is ImportResult.Failure &&
                TunnelMode.isRemovedMessage(httpResult.reason)
            ) return httpResult
            if (jsonObject != null && !hasDarkMarker(jsonObject)) {
                val darkResult = importerFor(ConfigFormat.DARK_TUNNEL)
                    .import(fileName, jsonBytes)
                if (darkResult is ImportResult.Success) return darkResult
                if (darkResult is ImportResult.Failure &&
                    TunnelMode.isRemovedMessage(darkResult.reason)
                ) return darkResult
            }
            return ImportResult.Failure(
                fileName,
                "File terbaca sebagai JSON, tapi field server tidak ditemukan " +
                    "di dalamnya. Periksa isi file konfig-nya, minta versi " +
                    "unlock ke pembuatnya, atau isi manual di Konfig."
            )
        }
        // 6. Tidak dikenal sama sekali.
        return ImportResult.Failure(
            fileName,
            "Format tidak dikenali. Format resmi Luwaklieuk: " +
                ".lwk, ekspor terbuka " +
                "JSON (termasuk JSON Xray mentah), link " +
                "vmess://, vless://, trojan://, ss://, ssh://, " +
                "hysteria2:// (boleh banyak " +
                "sekaligus dalam teks bebas / subscription " +
                "Base64), profil OpenVPN .ovpn, dan file " +
                "WireGuard .conf. Akun/mode " +
                "UDP Custom dan Psiphon sudah dihapus dan " +
                "ditolak. File native tersegel " +
                "tidak terbaca isinya — minta ekspor terbuka " +
                "JSON/URI atau isi manual. Periksa file/teks-nya " +
                "atau isi manual di Konfig."
        )
    }

    private fun jsonBytesForOwn(jsonText: String): ByteArray =
        jsonText.encodeToByteArray()

    private fun hasDarkMarker(json: JSONObject): Boolean {
        if (json.has("encryptedLockedConfig") ||
            json.has("sshTunnelConfig") ||
            json.has("sshDnsttTunnelConfig") ||
            json.has("configMessage") ||
            json.has("configHardwareIdListString")
        ) {
            return true
        }
        val type = json.optString("type").trim().uppercase()
        if (type in setOf(
                "SSH", "SSH_DNSTT", "OPENVPN", "VMESS", "VLESS",
                "TROJAN", "SHADOWSOCKS", "V2RAY_CUSTOM"
            )
        ) {
            return true
        }
        val keys = json.keys()
        while (keys.hasNext()) {
            val key = keys.next()
            if (key.endsWith("Config") &&
                json.opt(key) is JSONObject &&
                key != "V2RayConfig" && key != "SshConfig"
            ) {
                return true
            }
        }
        return false
    }

    /**
     * JSON Xray mentah -> config V2Ray rawV2rayJson.
     * Validasi penuh di sini juga (prepare dengan port
     * dummy) supaya JSON yang pasti ditolak engine gagal
     * presisi saat impor, bukan tersimpan lalu gagal tanpa
     * konteks. Host/port tampilan dari outbound utama.
     */
    private fun rawXrayResult(fileName: String, jsonText: String): ImportResult {
        return when (val prepared = RawV2rayJson.prepare(jsonText, 1080, "1.1.1.1")) {
            is RawV2rayJson.Result.Invalid ->
                ImportResult.Failure(fileName, prepared.reason)
            is RawV2rayJson.Result.Ready -> {
                val summary = prepared.summary
                val note = "JSON Xray mentah (${summary.protocol}) — " +
                    "engine mengumpannya utuh ke core Xray dengan " +
                    "inbound SOCKS lokal Luwaklieuk; inbound asli " +
                    "JSON tidak dijalankan."
                val config = LuwakConfig(
                    name = fileName.substringBeforeLast('.')
                        .ifBlank { summary.host },
                    mode = TunnelMode.V2RAY,
                    serverHost = summary.host,
                    serverPort = summary.port,
                    sourceFormat = ConfigFormat.URI_LINK,
                    sourceFileName = fileName,
                    rawV2rayJson = jsonText.trim(),
                    importNote = note
                )
                ImportResult.Success(config, note)
            }
        }
    }

    private fun importerFor(format: ConfigFormat): ConfigImporter =
        importers.first { it.format == format }

    private fun isJsonObjectOrArray(text: String): Boolean = try {
        if (text.trimStart().startsWith("[")) {
            org.json.JSONArray(text)
        } else {
            JSONObject(text)
        }
        true
    } catch (e: Exception) {
        false
    }
}
