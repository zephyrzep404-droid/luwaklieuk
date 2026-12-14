package com.luwaklieuk.tunnel.core.config.importers

import com.luwaklieuk.tunnel.core.TunnelMode
import com.luwaklieuk.tunnel.core.config.ConfigFormat
import com.luwaklieuk.tunnel.core.config.ImportResult
import com.luwaklieuk.tunnel.core.config.LuwakConfig
import com.luwaklieuk.tunnel.core.v2ray.RawV2rayJson
import org.json.JSONArray
import org.json.JSONObject

/**
 * Importer export JSON TERBUKA dari app tunneling lain.
 *
 * Tiga skema asli (contoh struktur diberikan user
 * 2026-12-14, nilai kredensial tidak disimpan di kode/tes):
 *
 * A. HTTP Custom export JSON:
 *    {"app_version": "...", "config": [ {label, name,
 *    protocol, host, port, username, password, payload,
 *    options: {serverAddress, sshTransport, methods[],
 *    customPayload, proxy, sni, dns, ns, pubKey,
 *    slowDnsSettings, ...}, mode} ],
 *    "protections": {expiryTime, ...}}
 *    "config" adalah ARRAY — semua entri yang valid
 *    diimpor (entri pertama jadi aktif, sisanya masuk
 *    daftar server lewat ImportResult.Success.extraConfigs).
 *
 * B. HTTP Injector export JSON (flat):
 *    {host, port, user, password, sniHostname, payload,
 *    remoteProxy, dnsttDnsResolverAddr, dnsttNameserver,
 *    dnsttPublicKey, customDns1/2, localPort, ...}
 *
 * C. Skema Encrypted* bernilai polos:
 *    {EncryptedProxyHost, EncryptedProxyPort,
 *    EncryptedServerNameIndication, EncryptedPayload,
 *    EncryptedDnsttDnsHost/Port, EncryptedDnsttServerName,
 *    EncryptedDnsttPubkey, SshConfig: {IsEncrypted,
 *    IsLocked, EncryptedHost, EncryptedPort,
 *    EncryptedUsername, EncryptedPassword},
 *    V2RayConfig: {EncryptedConfig}}
 *    Field bernama Encrypted* yang isinya teks polos masuk
 *    akal dibaca sebagai nilai asli; array kosong diabaikan.
 *    Ini BUKAN membobol enkripsi — nilainya memang terbuka.
 *
 * D. JSON flat generik lintas app (0.1.19): alias umum +
 *    routing protokol eksplisit/sinyal kuat via
 *    FlatJsonMapper; link URI di key link/url/uri juga
 *    diekstrak. JSON Xray ber-outbounds dan marker
 *    DarkTunnel tidak dibajak jalur ini.
 *
 * Deteksi dari ISI JSON, bukan ekstensi: file export bisa
 * .json/.txt/tanpa ekstensi. Config tersegel (biner/
 * encryptedLockedConfig) tidak ditangani di sini.
 */
object OpenJsonImporter {

    /** True kalau JSON cocok skema terbuka/generik. */
    fun looksLikeOpenJson(json: JSONObject): Boolean =
        schemaAEntries(json) != null || isSchemaB(json) ||
            isSchemaC(json) || looksGeneric(json)

    /**
     * Parse JSON terbuka. Null kalau bukan 3 skema ini
     * (pemanggil lanjut ke importer lenient / pesan gagal
     * spesifiknya sendiri).
     */
    fun parse(
        fileName: String,
        json: JSONObject,
        sourceFormat: ConfigFormat
    ): ImportResult? {
        if (json.has("outbounds")) return null
        schemaAEntries(json)?.let { entries ->
            return parseSchemaA(fileName, json, entries)
        }
        if (isSchemaC(json)) return parseSchemaC(fileName, json, sourceFormat)
        if (isSchemaB(json)) return parseSchemaB(fileName, json)
        if (hasDarkMarker(json)) return null
        // Link URI hanya dari key spesifik, bukan string
        // bebas (payload berisi URL tidak membajak impor).
        val link = JsonLenient.firstString(
            JsonLenient.flatten(json),
            "link", "url", "uri", "configLink", "v2rayLink",
            "shareLink"
        )
        if (link.isNotBlank() && UriImporter.hasKnownCandidates(link)) {
            return when (
                val result = UriImporter().import(
                    fileName, link.encodeToByteArray()
                )
            ) {
                is ImportResult.Success -> result.copy(
                    config = result.config.copy(
                        sourceFormat = sourceFormat
                    ),
                    extraConfigs = result.extraConfigs.map {
                        it.copy(sourceFormat = sourceFormat)
                    }
                )
                is ImportResult.Failure -> result
            }
        }
        val config = FlatJsonMapper.map(
            fileName = fileName,
            json = json,
            sourceFormat = sourceFormat
        ) ?: return null
        return ImportResult.Success(config, config.importNote)
    }

    private fun looksGeneric(json: JSONObject): Boolean {
        if (json.has("outbounds") || hasDarkMarker(json)) return false
        val objects = JsonLenient.flatten(json)
        return JsonLenient.hasNormalized(
            objects, "host", "server", "address", "endpoint",
            "serverAddress", "link", "url", "uri"
        )
    }

    private fun hasDarkMarker(json: JSONObject): Boolean {
        if (json.has("encryptedLockedConfig") ||
            json.has("sshTunnelConfig") ||
            json.has("sshDnsttTunnelConfig") ||
            json.has("configHardwareIdListString")
        ) {
            return true
        }
        val type = json.optString("type").trim().uppercase()
        return type in setOf(
            "SSH", "SSH_DNSTT", "OPENVPN", "VMESS", "VLESS",
            "TROJAN", "SHADOWSOCKS", "V2RAY_CUSTOM"
        )
    }

    // ---------- Skema A: HTTP Custom ----------

    private fun schemaAEntries(json: JSONObject): JSONArray? {
        val arr = json.optJSONArray("config") ?: return null
        if (arr.length() == 0) return null
        // Entri pertama rusak tidak membatalkan skema A bila
        // entri lain berbentuk config HTTP Custom.
        for (i in 0 until arr.length()) {
            val entry = arr.optJSONObject(i) ?: continue
            val hasShape = entry.has("protocol") ||
                entry.has("options") ||
                (entry.has("host") && entry.has("username"))
            if (hasShape) return arr
        }
        return null
    }

    private fun parseSchemaA(
        fileName: String,
        root: JSONObject,
        entries: JSONArray
    ): ImportResult {
        val protections = root.optJSONObject("protections")
        val expiryDays = expiryDays(
            protections?.optLong("expiryTime", 0L) ?: 0L
        )
        val configs = mutableListOf<LuwakConfig>()
        var skipped = 0
        for (i in 0 until entries.length()) {
            val entry = entries.optJSONObject(i)
            val config = entry?.let {
                mapSchemaAEntry(fileName, it, expiryDays)
            }
            if (config != null && config.isValid) configs.add(config) else skipped++
        }
        if (configs.isEmpty()) {
            return ImportResult.Failure(
                fileName,
                "File terbaca sebagai export JSON HTTP Custom, tapi tidak " +
                    "ada entri config dengan server yang valid di dalamnya. " +
                    "Periksa isi file-nya atau isi manual di Config."
            )
        }
        val notes = mutableListOf<String>()
        if (configs.size > 1) {
            notes.add(
                "${configs.size} config dari file ini diimpor ke daftar " +
                    "server; yang pertama jadi aktif."
            )
        }
        if (skipped > 0) {
            notes.add("$skipped entri dilewati karena server/port tidak valid.")
        }
        notes.addAll(configs.map { it.importNote }.filter { it.isNotBlank() })
        val note = notes.distinct().joinToString(" ")
        val first = configs.first().copy(importNote = note)
        return ImportResult.Success(first, note, configs.drop(1), skipped)
    }

    private fun mapSchemaAEntry(
        fileName: String,
        entry: JSONObject,
        expiryDays: Int?
    ): LuwakConfig? {
        val options = entry.optJSONObject("options") ?: JSONObject()
        val config = FlatJsonMapper.map(
            fileName = fileName,
            json = entry,
            sourceFormat = ConfigFormat.HTTP_CUSTOM,
            objects = listOf(entry, options),
            dnsAsDnsttResolver = true
        ) ?: return null
        return config.copy(
            expiredInDays = expiryDays ?: config.expiredInDays,
            configMessage = config.configMessage.ifBlank {
                JsonLenient.firstString(listOf(entry, options), "note")
            }
        )
    }

    // ---------- Skema B: HTTP Injector flat ----------

    private fun isSchemaB(json: JSONObject): Boolean =
        json.has("host") && (json.has("sniHostname") ||
            json.has("remoteProxy") || json.has("dnsttNameserver") ||
            json.has("configVersionCode") || json.has("isConfigLock"))

    private fun parseSchemaB(fileName: String, json: JSONObject): ImportResult {
        // Pemetaan flat bersama: protokol non-SSH, customDns2,
        // auth remote proxy, dan alias generik ikut terbaca.
        val config = FlatJsonMapper.map(
            fileName = fileName,
            json = json,
            sourceFormat = ConfigFormat.HTTP_INJECTOR,
            objects = listOf(json)
        ) ?: return ImportResult.Failure(
            fileName,
            "File terbaca sebagai export JSON HTTP Injector, tapi " +
                "field server kosong/tidak terbaca — kemungkinan " +
                "isinya tersegel. Minta versi terbuka ke " +
                "pembuatnya atau isi manual di Config."
        )
        return finish(fileName, config, "export JSON HTTP Injector")
    }

    // ---------- Skema C: Encrypted* bernilai polos ----------

    private fun isSchemaC(json: JSONObject): Boolean {
        if (json.has("SshConfig") || json.has("V2RayConfig")) return true
        val keys = json.keys()
        while (keys.hasNext()) {
            if (keys.next().startsWith("Encrypted")) return true
        }
        // Fragment bisa terbungkus satu tingkat object lain.
        return JsonLenient.nestedObjects(json).any { nested ->
            nested.has("SshConfig") || nested.has("V2RayConfig") ||
                nested.has("EncryptedProxyHost") ||
                nested.has("EncryptedServerNameIndication")
        }
    }

    private fun parseSchemaC(
        fileName: String,
        json: JSONObject,
        sourceFormat: ConfigFormat
    ): ImportResult {
        // Object yang memuat field Encrypted*/SshConfig/
        // V2RayConfig bisa root atau bersarang satu tingkat.
        val holders = listOf(json) + JsonLenient.nestedObjects(json)
        val holder = holders.firstOrNull {
            it.has("SshConfig") || it.has("V2RayConfig") ||
                it.has("EncryptedProxyHost") ||
                it.has("EncryptedServerNameIndication")
        } ?: json
        val ssh = holder.optJSONObject("SshConfig") ?: JSONObject()
        val v2rayObj = holder.optJSONObject("V2RayConfig")
        val objects = listOf(holder, ssh)
        val host = plainString(objects, "EncryptedHost", "host")
        val sni = plainString(
            objects, "EncryptedServerNameIndication", "sni"
        )
        val notes = mutableListOf<String>()

        val v2rayText = v2rayConfigText(v2rayObj)
        val injectMode = v2rayObj?.let {
            JsonLenient.firstBoolean(
                listOf(it), "IsInjectModeEnabled", "isInjectModeEnabled"
            )
        } ?: false
        if (v2rayText.isNotBlank() && !injectMode) {
            if (host.isNotBlank()) {
                notes.add(
                    "V2RayConfig terbaca dan dipakai; field SSH " +
                        "di file yang sama tidak dipakai"
                )
            }
            parseV2RayConfigText(
                fileName, v2rayText, sourceFormat, sni, notes
            )?.let { return it }
        } else if (v2rayText.isNotBlank() && injectMode) {
            notes.add(
                "IsInjectModeEnabled aktif: jalur SSH dipakai, " +
                    "V2RayConfig tidak dijalankan"
            )
        }

        // Sanitasi: hanya nilai polos yang masuk pemetaan
        // flat; ciphertext-like Encrypted* dibuang plainString.
        val sanitized = JSONObject()
        for (obj in objects) {
            val keys = obj.keys()
            while (keys.hasNext()) {
                val key = keys.next()
                if (key.startsWith("Encrypted") ||
                    key == "SshConfig" || key == "V2RayConfig"
                ) {
                    continue
                }
                val value = obj.opt(key)
                if (value is JSONObject) continue
                sanitized.put(key, value)
            }
        }
        fun putPlain(target: String, vararg keys: String, hex64: Boolean = false) {
            val value = plainString(objects, *keys, allowHex64 = hex64)
            if (value.isNotBlank()) sanitized.put(target, value)
        }
        putPlain("host", "EncryptedHost")
        putPlain("username", "EncryptedUsername")
        putPlain("password", "EncryptedPassword")
        putPlain("sni", "EncryptedServerNameIndication")
        putPlain("proxyHost", "EncryptedProxyHost")
        putPlain("proxyUsername", "EncryptedProxyUsername")
        putPlain("proxyPassword", "EncryptedProxyPassword")
        putPlain("dnsttServerName", "EncryptedDnsttServerName")
        putPlain("dnsttPublicKey", "EncryptedDnsttPubkey", hex64 = true)
        putPlain("dnsttUdpDnsHost", "EncryptedDnsttDnsHost")
        putPlain("udpPortRange", "EncryptedUdpPortRange")
        val payload = plainPayload(objects)
        if (payload.isNotBlank()) sanitized.put("payload", payload)
        val port = JsonLenient.firstInt(objects, 0, "EncryptedPort")
        if (port != 0) sanitized.put("port", port)
        val proxyPort = JsonLenient.firstInt(
            objects, 0, "EncryptedProxyPort"
        )
        if (proxyPort != 0) sanitized.put("proxyPort", proxyPort)
        val dnsPort = JsonLenient.firstInt(
            objects, 0, "EncryptedDnsttDnsPort"
        )
        if (dnsPort != 0) sanitized.put("dnsttUdpDnsPort", dnsPort)

        val config = FlatJsonMapper.map(
            fileName = fileName,
            json = sanitized,
            sourceFormat = sourceFormat,
            objects = listOf(sanitized),
            baseNotes = notes
        ) ?: return ImportResult.Failure(
            fileName,
            "File terbaca sebagai JSON skema Encrypted*, tapi " +
                "field server kosong/tidak terbaca — kemungkinan " +
                "isinya memang tersegel. Minta versi terbuka ke " +
                "pembuatnya atau isi manual di Config."
        )
        return finish(fileName, config, "JSON skema Encrypted*")
    }

    private fun v2rayConfigText(v2rayObj: JSONObject?): String {
        val raw = v2rayObj?.opt("EncryptedConfig") ?: return ""
        return when (raw) {
            is String -> raw.trim()
            is JSONObject -> raw.toString()
            is JSONArray -> (0 until raw.length())
                .map { raw.optString(it).trim() }
                .filter { it.isNotEmpty() }
                .joinToString("\n")
            else -> ""
        }
    }

    private fun parseV2RayConfigText(
        fileName: String,
        v2rayText: String,
        sourceFormat: ConfigFormat,
        sni: String,
        notes: List<String>
    ): ImportResult? {
        if (v2rayText.startsWith("{")) {
            try {
                val inner = JSONObject(v2rayText)
                if (!inner.has("outbounds")) {
                    parse(fileName, inner, sourceFormat)?.let {
                        return it
                    }
                }
            } catch (e: Exception) {
                return ImportResult.Failure(
                    fileName,
                    "V2RayConfig.EncryptedConfig terlihat JSON " +
                        "tapi tidak valid — periksa file-nya atau " +
                        "isi manual di Config."
                )
            }
            val summary = RawV2rayJson.summarize(v2rayText)
                ?: return ImportResult.Failure(
                    fileName,
                    "V2RayConfig.EncryptedConfig adalah JSON, " +
                        "tapi outbound tunnel-nya tidak terbaca — " +
                        "config tidak disimpan sebagai raw yang " +
                        "pasti gagal. Periksa JSON-nya di editor."
                )
            val note = (notes + listOf(
                "JSON Xray mentah dari V2RayConfig — engine " +
                    "mengumpannya utuh ke core Xray dengan " +
                    "inbound SOCKS lokal Luwaklieuk"
            )).joinToString(". ")
            val config = LuwakConfig(
                name = fileName.substringBeforeLast('.')
                    .ifBlank { summary.host },
                mode = TunnelMode.V2RAY,
                serverHost = summary.host,
                serverPort = summary.port.takeIf { it in 1..65535 }
                    ?: TunnelMode.V2RAY.defaultPort,
                sni = sni,
                sourceFormat = sourceFormat,
                sourceFileName = fileName,
                rawV2rayJson = v2rayText,
                importNote = note
            )
            return ImportResult.Success(config, note)
        }
        if (UriImporter.hasKnownCandidates(v2rayText)) {
            return when (
                val result = UriImporter().import(
                    fileName, v2rayText.encodeToByteArray()
                )
            ) {
                is ImportResult.Success -> result.copy(
                    config = result.config.copy(
                        sourceFormat = sourceFormat
                    ),
                    extraConfigs = result.extraConfigs.map {
                        it.copy(sourceFormat = sourceFormat)
                    }
                )
                is ImportResult.Failure -> result
            }
        }
        return null
    }

    private fun plainPayload(objects: List<JSONObject>): String {
        val plain = plainString(objects, "EncryptedPayload", "payload")
        if (plain.isNotBlank()) return plain
        for (obj in objects) {
            for (key in listOf("EncryptedPayload", "payload")) {
                val raw = obj.opt(key)
                if (raw is JSONArray && raw.length() > 0) {
                    val parts = (0 until raw.length())
                        .map { raw.optString(it) }
                        .filter { it.isNotBlank() }
                    if (parts.isNotEmpty()) {
                        return parts.joinToString("\r\n")
                    }
                }
            }
        }
        return ""
    }

    // ---------- Helper ----------

    /**
     * String polos dari field Encrypted*: hanya diterima
     * kalau teksnya masuk akal (tidak kosong, bukan array/
     * object, bukan blok Base64 panjang tanpa spasi yang
     * menyerupai ciphertext). Array kosong -> "".
     * [allowHex64] khusus public key DNSTT (64 hex sah).
     */
    private fun plainString(
        objects: List<JSONObject>,
        vararg keys: String,
        allowHex64: Boolean = false
    ): String {
        val value = JsonLenient.firstString(objects, *keys)
        if (value.isBlank()) return ""
        // Pengecualian public key DNSTT: 64 karakter hex persis
        // adalah bentuk pubkey yang sah, bukan ciphertext —
        // tanpa ini pubkey asli selalu dibuang heuristik di
        // bawah. Hanya untuk field pubkey (allowHex64), field
        // lain tetap ketat.
        if (allowHex64 && value.matches(Regex("^[0-9a-fA-F]{64}$"))) {
            return value
        }
        val looksCipher = value.length >= 64 &&
            value.none { it.isWhitespace() || it == '.' || it == '/' } &&
            value.all { it.isLetterOrDigit() || it == '+' || it == '=' || it == '-' || it == '_' }
        return if (looksCipher) "" else value
    }

    /** Epoch detik/ms -> sisa hari dengan pagar kewajaran. */
    private fun expiryDays(epoch: Long): Int? =
        JsonLenient.expiryDaysFromEpoch(epoch)

    private fun finish(
        fileName: String,
        config: LuwakConfig,
        schemaLabel: String
    ): ImportResult = when {
        config.serverHost.isBlank() -> ImportResult.Failure(
            fileName,
            "File terbaca sebagai $schemaLabel, tapi field server kosong/" +
                "tidak terbaca — kemungkinan isinya memang tersegel. " +
                "Minta versi terbuka ke pembuatnya atau isi manual di Config."
        )
        config.serverPort !in 1..65535 -> ImportResult.Failure(
            fileName,
            "File $schemaLabel tidak valid: port ${config.serverPort} " +
                "di luar 1-65535. Perbaiki port-nya atau isi manual di Config."
        )
        else -> ImportResult.Success(config, config.importNote)
    }
}
