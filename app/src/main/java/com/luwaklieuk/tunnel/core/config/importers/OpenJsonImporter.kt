package com.luwaklieuk.tunnel.core.config.importers

import com.luwaklieuk.tunnel.core.RemovedModeException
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
 * A. app lain export JSON:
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
 * B. app lain export JSON (flat):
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
 *    semi-terbaca tidak dibajak jalur ini.
 *
 * E. profil unlocked (0.1.24): {app, format:"suryavpn-config",
 *    profiles:[{modeIndex, useWebSocket, ignoreCertErrors,
 *    accountName, note, lockMode, _locked, unlocked:{host,
 *    port, username, password, sni, payload, proxyHost,
 *    proxyPort, tlsVersion, wsPath, proxyRawMode, xrayLink,
 *    customHeaders, dns1, dns2, tlsEnabled, proxyEnabled,
 *    payloadEnabled, enhancedEnabled, expiresAt}}]}.
 *    Hanya bagian unlocked yang diimpor; _locked TIDAK
 *    dibobol. Arti modeIndex tidak diketahui — mode
 *    diturunkan dari toggle + dicatat.
 *
 * F. app lain config[] lama (0.1.24): entri {payload,
 *    proxy (boleh tanpa port), sshField:"host:port@user:
 *    pass", sni, connectionMode:"0|1|3", v2rayEnabled,
 *    slowdnsEnabled, v2rayConfig}. connectionMode 0=V2Ray
 *    (v2rayConfig raw Xray di entri), 1=payload/proxy SSH,
 *    3=websocket SSH. Payload literal \r\n diteruskan ke
 *    PayloadExpander yang memang men-decode escape itu.
 *
 * G. app lain app_version (skema A diperluas 0.1.24):
 *    options.outbounds[] sederhana dipetakan,
 *    selectedMethods -> metode gabungan, slowDnsNs/
 *    slowDnsPubKey/slowDnsDns (auto:// = otomatis),
 *    payloadSni/payloadSniVersion/payloadSslBypass,
 *    slowDnsSettings sessions/kcpWindow dll dicatat tidak
 *    didukung dnstt terpin (FlatJsonMapper).
 *
 * H. xray+slowdns (0.1.24): {application:"xray+slowdns",
 *    format:"1FT1", metadata:{configType, lockMode,
 *    algorithm}, config:{name, ssh, inject, dns, xray:
 *    {protocol, host, port, uuid, password, security,
 *    network, path, serviceName, sni, hostHeader,
 *    allowInsecure, alpn, flow, fingerprint,
 *    realityPublicKey, shortId, spiderX, mode, slowdns:
 *    {mode, nameserver, publicKey}}}}. Metadata AES hanya
 *    dicatat — tidak ada dekripsi; yang terbaca diimpor.
 *
 * Deteksi dari ISI JSON, bukan ekstensi: file export bisa
 * .json/.txt/tanpa ekstensi. Config tersegel (biner/
 * encryptedLockedConfig) tidak ditangani di sini.
 *
 * Mode terhapus (UDP Custom/Psiphon): entri mode itu
 * ditolak jelas — di file multi-entri entri lain yang
 * valid tetap diimpor dan penolakannya dicatat; bila
 * semua entri mode terhapus, hasil Failure menyebut
 * mode terhapusnya, bukan pesan generik.
 */
object OpenJsonImporter {

    /** True kalau JSON cocok skema terbuka/generik. */
    fun looksLikeOpenJson(json: JSONObject): Boolean =
        isSurya(json) || isOneF(json) ||
            legacyHcEntries(json) != null ||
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
    ): ImportResult? = try {
        parseInternal(fileName, json, sourceFormat)
    } catch (e: RemovedModeException) {
        // Skema satu-konfig mode terhapus: penolakan jelas
        // diteruskan, pemanggil TIDAK lanjut menebak rute
        // lain yang mengubahnya jadi mode lain.
        ImportResult.Failure(
            fileName,
            e.message ?: TunnelMode.removedMessage(e.label)
        )
    }

    private fun parseInternal(
        fileName: String,
        json: JSONObject,
        sourceFormat: ConfigFormat
    ): ImportResult? {
        if (json.has("outbounds")) return null
        if (isSurya(json)) return parseSurya(fileName, json)
        if (isOneF(json)) return parseOneF(fileName, json)
        legacyHcEntries(json)?.let { entries ->
            return parseLegacyHc(fileName, json, entries)
        }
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

    // ---------- Skema A: app lain ----------

    private fun schemaAEntries(json: JSONObject): JSONArray? {
        val arr = json.optJSONArray("config") ?: return null
        if (arr.length() == 0) return null
        // Entri pertama rusak tidak membatalkan skema A bila
        // entri lain berbentuk config app lain.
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
        val removedLabels = mutableListOf<String>()
        for (i in 0 until entries.length()) {
            val entry = entries.optJSONObject(i)
            val config = try {
                entry?.let {
                    mapSchemaAEntry(fileName, it, expiryDays)
                }
            } catch (e: RemovedModeException) {
                removedLabels.add(e.label)
                null
            }
            if (config != null && config.isValid) configs.add(config) else skipped++
        }
        if (configs.isEmpty()) {
            return ImportResult.Failure(
                fileName,
                if (removedLabels.isNotEmpty()) {
                    removedFailureText(removedLabels)
                } else {
                    "File terbaca sebagai ekspor terbuka JSON, tapi tidak " +
                        "ada entri konfig dengan server yang valid di dalamnya. " +
                        "Periksa isi file-nya atau isi manual di Konfig."
                }
            )
        }
        val notes = mutableListOf<String>()
        if (configs.size > 1) {
            notes.add(
                "${configs.size} konfig dari file ini diimpor ke daftar " +
                    "server; yang pertama jadi aktif."
            )
        }
        if (removedLabels.isNotEmpty()) {
            notes.add(removedSkippedText(removedLabels))
        }
        if (skipped > removedLabels.size) {
            notes.add(
                "${skipped - removedLabels.size} entri dilewati " +
                    "karena server/port tidak valid."
            )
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
        val notes = mutableListOf<String>()
        // app_version: options.outbounds[] sederhana ->
        // object flat sintetis yang didahulukan (alamat/
        // protokol outbound menang atas host entri).
        val outbound = synthesizeOutbound(options, notes)
        val objects = if (outbound != null) {
            listOf(outbound, entry, options)
        } else {
            listOf(entry, options)
        }
        val config = FlatJsonMapper.map(
            fileName = fileName,
            json = entry,
            sourceFormat = ConfigFormat.HTTP_CUSTOM,
            objects = objects,
            dnsAsDnsttResolver = true
        ) ?: return null
        for (key in listOf("proxyHandling", "slowDnsHandling")) {
            val value = JsonLenient.firstString(listOf(options), key)
            if (value.isNotBlank()) {
                notes.add(
                    "$key=\"$value\" semantiknya belum " +
                        "terverifikasi — field proxy/SlowDNS " +
                        "dipetakan apa adanya"
                )
            }
        }
        if (options.has("v2ray_fragment")) {
            notes.add(
                "v2ray_fragment ada tapi fragment Xray belum " +
                    "diterapkan engine — diabaikan"
            )
        }
        val unmappedV2rayKeys = mutableListOf<String>()
        val optionKeys = options.keys()
        while (optionKeys.hasNext()) {
            val key = optionKeys.next()
            if (key.startsWith("v2ray_") && key != "v2ray_fragment") {
                unmappedV2rayKeys.add(key)
            }
        }
        if (unmappedV2rayKeys.isNotEmpty()) {
            notes.add(
                "Key options belum dipetakan: " +
                    unmappedV2rayKeys.joinToString(", ")
            )
        }
        if (hasCustomHeaders(options) || hasCustomHeaders(entry)) {
            notes.add(
                "customHeaders ada tapi header kustom belum " +
                    "diterapkan engine — diabaikan"
            )
        }
        return config.copy(
            expiredInDays = expiryDays ?: config.expiredInDays,
            configMessage = config.configMessage.ifBlank {
                JsonLenient.firstString(listOf(entry, options), "note")
            },
            importNote = listOf(config.importNote, notes.joinToString(". "))
                .filter { it.isNotBlank() }.joinToString(". ")
        )
    }

    /**
     * options.outbounds[0] bentuk sederhana -> flat sintetis:
     * {protocol, settings:{address, port, id, password,
     * security, encryption, flow}, streamSettings:{network,
     * security, wsSettings:{path, host}, grpcSettings:
     * {serviceName}, httpupgradeSettings/xhttpSettings:
     * {path, host}, tlsSettings:{serverName, allowInsecure,
     * fingerprint, alpn}, realitySettings:{serverName,
     * publicKey, shortId, fingerprint, spiderX}}}.
     * Outbound tambahan tidak dipetakan (dicatat).
     */
    private fun synthesizeOutbound(
        options: JSONObject,
        notes: MutableList<String>
    ): JSONObject? {
        val outbounds = options.optJSONArray("outbounds")
            ?: return null
        if (outbounds.length() == 0) return null
        val first = outbounds.optJSONObject(0) ?: return null
        if (outbounds.length() > 1) {
            notes.add(
                "${outbounds.length()} outbound di options — " +
                    "hanya outbound pertama yang dipetakan"
            )
        }
        val settings = first.optJSONObject("settings") ?: JSONObject()
        val stream = first.optJSONObject("streamSettings")
            ?: JSONObject()
        val synth = JSONObject()
        fun put(key: String, value: Any?) {
            if (value == null || value == JSONObject.NULL) return
            if (value is String && value.isBlank()) return
            synth.put(key, value)
        }
        put("protocol", first.optString("protocol"))
        put("host", settings.optString("address"))
        put("port", settings.opt("port"))
        put("uuid", settings.optString("id"))
        put("password", settings.optString("password"))
        put("security", settings.optString("security"))
        put("encryption", settings.optString("encryption"))
        put("flow", settings.optString("flow"))
        put("method", settings.optString("method"))
        put("network", stream.optString("network"))
        val streamSecurity = stream.optString("security")
        if (streamSecurity.isNotBlank()) {
            put("tls", streamSecurity)
        }
        val ws = stream.optJSONObject("wsSettings")
        if (ws != null) {
            put("path", ws.optString("path"))
            val headers = ws.optJSONObject("headers")
            put(
                "hostHeader",
                ws.optString("host").ifBlank {
                    headers?.optString("Host") ?: ""
                }
            )
        }
        val grpc = stream.optJSONObject("grpcSettings")
        if (grpc != null) {
            put("serviceName", grpc.optString("serviceName"))
        }
        for (key in listOf("httpupgradeSettings", "xhttpSettings")) {
            val http = stream.optJSONObject(key) ?: continue
            put("path", http.optString("path"))
            put("hostHeader", http.optString("host"))
        }
        val tlsSettings = stream.optJSONObject("tlsSettings")
        if (tlsSettings != null) {
            put("sni", tlsSettings.optString("serverName"))
            put("allowInsecure", tlsSettings.opt("allowInsecure"))
            put("fingerprint", tlsSettings.optString("fingerprint"))
            put("alpn", alpnText(tlsSettings.opt("alpn")))
        }
        val reality = stream.optJSONObject("realitySettings")
        if (reality != null) {
            put("sni", reality.optString("serverName"))
            put("realityPublicKey", reality.optString("publicKey"))
            put("shortId", reality.optString("shortId"))
            put("fingerprint", reality.optString("fingerprint"))
            if (reality.optString("spiderX").isNotBlank()) {
                notes.add(
                    "spiderX REALITY ada tapi belum diterapkan " +
                        "engine — diabaikan"
                )
            }
        }
        return synth
    }

    /** alpn string / array string -> koma-terpisah. */
    private fun alpnText(raw: Any?): String = when (raw) {
        is String -> raw.trim()
        is JSONArray -> (0 until raw.length())
            .map { raw.optString(it).trim() }
            .filter { it.isNotEmpty() }
            .joinToString(",")
        else -> ""
    }

    private fun hasCustomHeaders(obj: JSONObject): Boolean {
        val raw = obj.opt("customHeaders") ?: return false
        val text = raw.toString().trim()
        return text.isNotEmpty() && text != "{}" && text != "[]"
    }

    // ---------- Skema B: app lain flat ----------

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
            "File terbaca sebagai ekspor terbuka JSON, tapi " +
                "field server kosong/tidak terbaca — kemungkinan " +
                "isinya tersegel. Minta versi terbuka ke " +
                "pembuatnya atau isi manual di Konfig."
        )
        return finish(fileName, config, "ekspor terbuka JSON")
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
        // Field range UDP Custom lama: diteruskan supaya
        // FlatJsonMapper mencatat pengabaianya jelas
        // (mode UDP Custom sudah dihapus), bukan hilang
        // diam-diam di sanitasi ini.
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
            "File terbaca sebagai ekspor terbuka JSON, tapi " +
                "field server kosong/tidak terbaca — kemungkinan " +
                "isinya memang tersegel. Minta versi terbuka ke " +
                "pembuatnya atau isi manual di Konfig."
        )
        return finish(fileName, config, "ekspor terbuka JSON")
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
                        "isi manual di Konfig."
                )
            }
            val summary = RawV2rayJson.summarize(v2rayText)
                ?: return ImportResult.Failure(
                    fileName,
                    "V2RayConfig.EncryptedConfig adalah JSON, " +
                        "tapi outbound tunnel-nya tidak terbaca — " +
                        "konfig tidak disimpan sebagai raw yang " +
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


    // ---------- Skema E: profil unlocked ----------

    private fun isSurya(json: JSONObject): Boolean {
        if (json.optString("format").equals(
                "suryavpn-config", ignoreCase = true
            ) ||
            json.optString("app").equals("SuryaVPN", ignoreCase = true)
        ) {
            return json.optJSONArray("profiles") != null
        }
        val profiles = json.optJSONArray("profiles") ?: return false
        for (i in 0 until profiles.length()) {
            val profile = profiles.optJSONObject(i) ?: continue
            if (profile.has("unlocked") || profile.has("_locked")) {
                return true
            }
        }
        return false
    }

    private fun parseSurya(
        fileName: String,
        json: JSONObject
    ): ImportResult {
        val profiles = json.optJSONArray("profiles")
            ?: return ImportResult.Failure(
                fileName,
                "File terbaca sebagai ekspor terbuka JSON, tapi profiles[] " +
                    "tidak ditemukan. Periksa isi file-nya atau " +
                    "isi manual di Konfig."
            )
        val configs = mutableListOf<LuwakConfig>()
        var skipped = 0
        val removedLabels = mutableListOf<String>()
        for (i in 0 until profiles.length()) {
            val profile = profiles.optJSONObject(i)
            val config = try {
                profile?.let { mapSuryaProfile(fileName, it) }
            } catch (e: RemovedModeException) {
                removedLabels.add(e.label)
                null
            }
            if (config != null && config.isValid) {
                configs.add(config)
            } else {
                skipped++
            }
        }
        if (configs.isEmpty()) {
            return ImportResult.Failure(
                fileName,
                if (removedLabels.isNotEmpty()) {
                    removedFailureText(removedLabels)
                } else {
                    "File terbaca, tapi tidak ada profil " +
                        "dengan bagian unlocked yang bisa diimpor — " +
                        "bagian _locked tersegel dan tidak dibobol. " +
                        "Minta versi unlock ke pembuatnya atau isi " +
                        "manual di Konfig."
                }
            )
        }
        return finishMulti(
            fileName, configs, skipped, "profil ekspor terbuka",
            removedLabels
        )
    }

    private fun mapSuryaProfile(
        fileName: String,
        profile: JSONObject
    ): LuwakConfig? {
        val unlocked = profile.optJSONObject("unlocked")
            ?: return null
        val notes = mutableListOf<String>()
        if (profile.optString("_locked").isNotBlank()) {
            notes.add(
                "Bagian _locked tersegel diabaikan (tidak " +
                    "dibobol) — hanya bagian unlocked yang diimpor"
            )
        }
        val lockMode = profile.optString("lockMode").trim()
        if (lockMode.isNotBlank()) {
            notes.add("lockMode: $lockMode")
        }
        if (profile.has("modeIndex")) {
            notes.add(
                "Arti modeIndex tidak diketahui — " +
                    "mode diturunkan dari toggle " +
                    "payload/proxy/TLS/websocket"
            )
        }
        val name = profile.optString("accountName").trim()
            .ifBlank { fileName.substringBeforeLast('.') }
        val noteText = profile.optString("note").trim()
        val ignoreCert = JsonLenient.firstBoolean(
            listOf(profile, unlocked), "ignoreCertErrors"
        ) ?: false
        val expiry = suryaExpiryDays(unlocked, notes)
        val dns1 = JsonLenient.validDns(unlocked.optString("dns1"))
        val dns2 = JsonLenient.validDns(unlocked.optString("dns2"))

        val xrayLink = unlocked.optString("xrayLink").trim()
        if (xrayLink.isNotBlank() &&
            UriImporter.hasKnownCandidates(xrayLink)
        ) {
            val result = UriImporter().import(
                fileName, xrayLink.encodeToByteArray()
            )
            if (result is ImportResult.Failure &&
                TunnelMode.isRemovedMessage(result.reason)
            ) {
                // xrayLink akun UDP Custom lama: profil ini
                // ditolak jelas, TIDAK jatuh diam-diam ke
                // field SSH unlocked seolah mode SSH.
                throw RemovedModeException(
                    if ("Psiphon" in result.reason) {
                        "Psiphon"
                    } else {
                        "UDP Custom"
                    }
                )
            }
            if (result is ImportResult.Success) {
                val base = result.config
                val mergedNotes = (notes + listOf(
                    "xrayLink dipakai sebagai konfig " +
                        "V2Ray utama"
                )).joinToString(". ")
                return base.copy(
                    name = name.ifBlank { base.name },
                    sourceFormat = ConfigFormat.OPEN_JSON,
                    dnsServer = dns1.ifBlank { base.dnsServer },
                    dnsServer2 = if (dns2.isNotBlank() &&
                        dns2 != dns1
                    ) {
                        dns2
                    } else {
                        base.dnsServer2
                    },
                    allowInsecure = ignoreCert || base.allowInsecure,
                    expiredInDays = expiry ?: base.expiredInDays,
                    configMessage = noteText,
                    importNote = listOf(base.importNote, mergedNotes)
                        .filter { it.isNotBlank() }
                        .joinToString(". ")
                )
            }
            notes.add(
                "xrayLink tidak terbaca — field SSH " +
                    "unlocked dipakai bila ada"
            )
        }

        val host = unlocked.optString("host").trim()
        if (host.isBlank()) return null
        val port = JsonLenient.firstInt(listOf(unlocked), 0, "port")
        val payloadEnabled = JsonLenient.firstBoolean(
            listOf(unlocked), "payloadEnabled"
        ) ?: unlocked.optString("payload").isNotBlank()
        val proxyEnabled = JsonLenient.firstBoolean(
            listOf(unlocked), "proxyEnabled"
        ) ?: unlocked.optString("proxyHost").isNotBlank()
        val tlsEnabled = JsonLenient.firstBoolean(
            listOf(unlocked), "tlsEnabled"
        ) ?: unlocked.optString("sni").isNotBlank()
        val enhancedEnabled = JsonLenient.firstBoolean(
            listOf(unlocked), "enhancedEnabled"
        ) ?: false
        val useWebSocket = JsonLenient.firstBoolean(
            listOf(profile, unlocked), "useWebSocket"
        ) ?: false
        val payload = unlocked.optString("payload")
        val mode = when {
            useWebSocket -> TunnelMode.SSH_WEBSOCKET
            tlsEnabled -> TunnelMode.SSH_SSL_TLS
            payloadEnabled && payload.isNotBlank() ->
                TunnelMode.SSH_PAYLOAD
            else -> TunnelMode.SSH_DIRECT
        }
        if (!payloadEnabled && payload.isNotBlank()) {
            notes.add(
                "Payload tersimpan tapi payloadEnabled mati — " +
                    "metode Payload tidak diaktifkan"
            )
        }
        if (!proxyEnabled &&
            unlocked.optString("proxyHost").isNotBlank()
        ) {
            notes.add(
                "Proxy ada tapi proxyEnabled mati — proxy " +
                    "tidak dipasang"
            )
        }
        if (hasCustomHeaders(unlocked)) {
            notes.add(
                "customHeaders ada tapi header kustom belum " +
                    "diterapkan engine — diabaikan"
            )
        }
        val proxyRawMode = unlocked.optString("proxyRawMode").trim()
        if (proxyRawMode.isNotBlank()) {
            notes.add(
                "proxyRawMode=\"$proxyRawMode\" semantiknya " +
                    "belum terverifikasi — proxy dipetakan " +
                    "apa adanya"
            )
        }
        val wsPath = unlocked.optString("wsPath").trim()
        if (wsPath.isNotBlank() && !useWebSocket) {
            notes.add(
                "wsPath tersimpan tapi websocket mati di " +
                    "profil ini"
            )
        }
        return LuwakConfig(
            name = name,
            mode = mode,
            serverHost = host,
            serverPort = if (port in 1..65535) {
                port
            } else {
                mode.defaultPort
            },
            sshUsername = unlocked.optString("username").trim(),
            sshPassword = unlocked.optString("password"),
            payload = payload,
            sni = unlocked.optString("sni").trim(),
            proxyHost = if (proxyEnabled) {
                unlocked.optString("proxyHost").trim()
            } else {
                ""
            },
            proxyPort = if (proxyEnabled) {
                JsonLenient.firstInt(
                    listOf(unlocked), 0, "proxyPort"
                )
            } else {
                0
            },
            dnsServer = dns1.ifBlank { "1.1.1.1" },
            dnsServer2 = if (dns2.isNotBlank() && dns2 != dns1) {
                dns2
            } else {
                ""
            },
            v2rayPath = wsPath,
            expiredInDays = expiry,
            sourceFormat = ConfigFormat.OPEN_JSON,
            sourceFileName = fileName,
            configMessage = noteText,
            payloadEnhanced = enhancedEnabled,
            importNote = notes.joinToString(". "),
            usePayload = payloadEnabled &&
                (payload.isNotBlank() || useWebSocket),
            useEnhanced = enhancedEnabled,
            useTls = tlsEnabled,
            useSlowDns = false,
            sniVersion = FlatJsonMapper.normalizeTlsVersion(
                unlocked.optString("tlsVersion")
            ),
            allowInsecure = ignoreCert
        )
    }

    private fun suryaExpiryDays(
        unlocked: JSONObject,
        notes: MutableList<String>
    ): Int? {
        val raw = unlocked.opt("expiresAt") ?: return null
        val epoch = when (raw) {
            is Number -> raw.toLong()
            is String -> raw.trim().toLongOrNull()
            else -> null
        }
        if (epoch == null) {
            if (raw.toString().isNotBlank()) {
                notes.add(
                    "expiresAt formatnya tidak " +
                        "terbaca sebagai epoch — masa berlaku " +
                        "tidak dipasang"
                )
            }
            return null
        }
        return JsonLenient.expiryDaysFromEpoch(epoch)
    }

    // ---------- Skema F: HC config[] lama ----------

    private fun legacyHcEntries(json: JSONObject): JSONArray? {
        val arr = json.optJSONArray("config") ?: return null
        if (arr.length() == 0) return null
        for (i in 0 until arr.length()) {
            val entry = arr.optJSONObject(i) ?: continue
            if (entry.has("sshField") ||
                entry.has("connectionMode")
            ) {
                return arr
            }
        }
        return null
    }

    private fun parseLegacyHc(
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
        val removedLabels = mutableListOf<String>()
        for (i in 0 until entries.length()) {
            val entry = entries.optJSONObject(i)
            val config = try {
                entry?.let {
                    mapLegacyHcEntry(fileName, it, expiryDays)
                }
            } catch (e: RemovedModeException) {
                removedLabels.add(e.label)
                null
            }
            if (config != null && config.isValid) {
                configs.add(config)
            } else {
                skipped++
            }
        }
        if (configs.isEmpty()) {
            return ImportResult.Failure(
                fileName,
                if (removedLabels.isNotEmpty()) {
                    removedFailureText(removedLabels)
                } else {
                    "File terbaca sebagai ekspor terbuka JSON lama " +
                        "(connectionMode/sshField), tapi tidak ada " +
                        "entri dengan server yang valid. Periksa " +
                        "isi file-nya atau isi manual di Konfig."
                }
            )
        }
        return finishMulti(
            fileName, configs, skipped,
            "konfig ekspor terbuka lama", removedLabels
        )
    }

    private fun mapLegacyHcEntry(
        fileName: String,
        entry: JSONObject,
        expiryDays: Int?
    ): LuwakConfig? {
        val notes = mutableListOf<String>()
        val connectionMode = entry.opt("connectionMode")
            ?.toString()?.trim() ?: ""
        val slowEnabled = JsonLenient.firstBoolean(
            listOf(entry), "slowdnsEnabled", "slowDnsEnabled"
        ) ?: false
        val entryName = JsonLenient.firstString(
            listOf(entry), "name", "label", "remark"
        )
        if (connectionMode == "0") {
            val config = legacyV2rayConfig(fileName, entry, notes)
                ?: return null
            if (slowEnabled) {
                notes.add(
                    "slowdnsEnabled aktif di entri V2Ray — " +
                        "metode SlowDNS diaktifkan, lengkapi " +
                        "nameserver/public key bila kosong"
                )
            }
            return config.copy(
                name = entryName.ifBlank { config.name },
                expiredInDays = expiryDays ?: config.expiredInDays,
                useSlowDns = slowEnabled || config.useSlowDns,
                importNote = listOf(
                    config.importNote, notes.joinToString(". ")
                ).filter { it.isNotBlank() }.joinToString(". ")
            )
        }
        val base = FlatJsonMapper.map(
            fileName = fileName,
            json = entry,
            sourceFormat = ConfigFormat.HTTP_CUSTOM,
            objects = listOf(entry),
            dnsAsDnsttResolver = true
        ) ?: return null
        if (JsonLenient.firstBoolean(
                listOf(entry), "v2rayEnabled"
            ) == true
        ) {
            notes.add(
                "v2rayEnabled aktif tapi connectionMode bukan " +
                    "0 — jalur SSH dipakai apa adanya"
            )
        }
        val mapped = when (connectionMode) {
            "1" -> {
                val useTls = base.sni.isNotBlank()
                if (useTls) {
                    notes.add(
                        "SNI terbaca di entri payload/proxy — " +
                            "metode TLS diaktifkan"
                    )
                }
                base.copy(
                    mode = if (base.payload.isNotBlank()) {
                        TunnelMode.SSH_PAYLOAD
                    } else {
                        TunnelMode.SSH_DIRECT
                    },
                    usePayload = base.payload.isNotBlank(),
                    useTls = useTls
                )
            }
            "3" -> base.copy(
                mode = TunnelMode.SSH_WEBSOCKET,
                usePayload = true
            )
            "" -> base
            else -> {
                notes.add(
                    "connectionMode \"$connectionMode\" tidak " +
                        "dikenal (yang dikenal 0/1/3) — mode " +
                        "diturunkan dari isi entri"
                )
                base
            }
        }
        if (slowEnabled &&
            (mapped.dnsttServerName.isBlank() ||
                mapped.dnsttPublicKey.isBlank())
        ) {
            notes.add(
                "slowdnsEnabled aktif tapi nameserver/public " +
                    "key SlowDNS tidak terbaca — lengkapi " +
                    "manual sebelum CONNECT"
            )
        }
        return mapped.copy(
            expiredInDays = expiryDays ?: mapped.expiredInDays,
            useSlowDns = slowEnabled || mapped.useSlowDns,
            importNote = listOf(
                mapped.importNote, notes.joinToString(". ")
            ).filter { it.isNotBlank() }.joinToString(". ")
        )
    }

    /** connectionMode 0: v2rayConfig raw Xray / JSON / link. */
    private fun legacyV2rayConfig(
        fileName: String,
        entry: JSONObject,
        notes: MutableList<String>
    ): LuwakConfig? {
        val raw = entry.opt("v2rayConfig")
            ?: entry.opt("v2ray_config")
        val text = when (raw) {
            is JSONObject -> raw.toString()
            is String -> raw.trim()
            else -> ""
        }
        if (text.isBlank()) {
            notes.add(
                "connectionMode 0 (V2Ray) tapi v2rayConfig " +
                    "kosong/tidak terbaca"
            )
            // Field flat entri mungkin tetap membawa server.
            return FlatJsonMapper.map(
                fileName = fileName,
                json = entry,
                sourceFormat = ConfigFormat.HTTP_CUSTOM,
                objects = listOf(entry)
            )
        }
        if (text.startsWith("{")) {
            val inner = try {
                JSONObject(text)
            } catch (e: Exception) {
                null
            }
            if (inner != null && !inner.has("outbounds")) {
                parse(fileName, inner, ConfigFormat.HTTP_CUSTOM)
                    ?.let { result ->
                        if (result is ImportResult.Success) {
                            return result.config
                        }
                    }
                return FlatJsonMapper.map(
                    fileName = fileName,
                    json = inner,
                    sourceFormat = ConfigFormat.HTTP_CUSTOM,
                    objects = listOf(inner, entry)
                )
            }
            val summary = RawV2rayJson.summarize(text)
            if (summary == null) {
                notes.add(
                    "v2rayConfig JSON Xray tapi outbound " +
                        "tunnel-nya tidak terbaca"
                )
                return null
            }
            notes.add(
                "JSON Xray mentah dari v2rayConfig — engine " +
                    "mengumpannya utuh ke core Xray dengan " +
                    "inbound SOCKS lokal Luwaklieuk"
            )
            return LuwakConfig(
                name = fileName.substringBeforeLast('.')
                    .ifBlank { summary.host },
                mode = TunnelMode.V2RAY,
                serverHost = summary.host,
                serverPort = summary.port.takeIf {
                    it in 1..65535
                } ?: TunnelMode.V2RAY.defaultPort,
                sni = entry.optString("sni").trim(),
                sourceFormat = ConfigFormat.HTTP_CUSTOM,
                sourceFileName = fileName,
                rawV2rayJson = text,
                importNote = notes.joinToString(". ")
            )
        }
        if (UriImporter.hasKnownCandidates(text)) {
            val result = UriImporter().import(
                fileName, text.encodeToByteArray()
            )
            if (result is ImportResult.Failure &&
                TunnelMode.isRemovedMessage(result.reason)
            ) {
                throw RemovedModeException(
                    if ("Psiphon" in result.reason) {
                        "Psiphon"
                    } else {
                        "UDP Custom"
                    }
                )
            }
            if (result is ImportResult.Success) {
                return result.config.copy(
                    sourceFormat = ConfigFormat.HTTP_CUSTOM
                )
            }
        }
        notes.add("v2rayConfig tidak terbaca sebagai JSON/link")
        return null
    }

    // ---------- Skema H: xray+slowdns ----------

    private fun isOneF(json: JSONObject): Boolean {
        if (json.optString("application").equals(
                "1FTunnel", ignoreCase = true
            ) ||
            json.optString("format").equals(
                "1FT1", ignoreCase = true
            )
        ) {
            return json.optJSONObject("config") != null
        }
        val config = json.optJSONObject("config") ?: return false
        return config.optJSONObject("xray") != null &&
            json.optJSONObject("metadata") != null
    }

    private fun parseOneF(
        fileName: String,
        json: JSONObject
    ): ImportResult {
        val configObj = json.optJSONObject("config")
            ?: return ImportResult.Failure(
                fileName,
                "File terbaca sebagai ekspor terbuka JSON, tapi object " +
                    "konfig tidak ditemukan. Periksa isi " +
                    "file-nya atau isi manual di Konfig."
            )
        val notes = mutableListOf<String>()
        val metadata = json.optJSONObject("metadata")
        if (metadata != null) {
            val algorithm = metadata.optString("algorithm").trim()
            val lockMode = metadata.optString("lockMode").trim()
            val configType = metadata.optString("configType").trim()
            val parts = listOfNotNull(
                configType.takeIf { it.isNotBlank() }
                    ?.let { "configType $it" },
                lockMode.takeIf { it.isNotBlank() }
                    ?.let { "lockMode $it" },
                algorithm.takeIf { it.isNotBlank() }
                    ?.let { "algorithm $it" }
            )
            if (parts.isNotEmpty()) {
                notes.add(
                    "Metadata konfig (${parts.joinToString(", ")}) " +
                        "hanya dicatat — tidak ada dekripsi, " +
                        "bagian konfig yang terbaca yang diimpor"
                )
            }
        }
        val xray = configObj.optJSONObject("xray")
        val ssh = configObj.optJSONObject("ssh")
        val inject = configObj.optJSONObject("inject")
        val dns = configObj.optJSONObject("dns")
        if (xray != null) {
            if (xray.optString("spiderX").isNotBlank()) {
                notes.add(
                    "spiderX REALITY ada tapi belum diterapkan " +
                        "engine — diabaikan"
                )
            }
            val xrayMode = xray.optString("mode").trim()
            if (xrayMode.isNotBlank()) {
                notes.add(
                    "xray.mode=\"$xrayMode\" semantiknya belum " +
                        "terverifikasi — field xray dipetakan " +
                        "apa adanya"
                )
            }
            if (ssh != null) {
                notes.add(
                    "Konfig membawa xray + ssh — " +
                        "xray dipakai sebagai jalur utama"
                )
            }
        }
        val objects = listOfNotNull(
            xray, inject, ssh, dns, configObj
        )
        if (objects.isEmpty()) {
            return ImportResult.Failure(
                fileName,
                "File terbaca, tapi config.xray/ssh " +
                    "tidak ditemukan — kemungkinan tersegel. " +
                    "Minta versi terbuka ke pembuatnya atau " +
                    "isi manual di Konfig."
            )
        }
        val config = FlatJsonMapper.map(
            fileName = fileName,
            json = configObj,
            sourceFormat = ConfigFormat.OPEN_JSON,
            objects = objects,
            baseNotes = notes
        ) ?: return ImportResult.Failure(
            fileName,
            "File terbaca, tapi field server di " +
                "config.xray/ssh kosong — kemungkinan " +
                "tersegel. Minta versi terbuka ke " +
                "pembuatnya atau isi manual di Konfig."
        )
        val named = config.copy(
            name = configObj.optString("name").trim()
                .ifBlank { config.name }
        )
        return finish(fileName, named, "ekspor terbuka JSON")
    }

    /** Teks penolakan bila semua entri mode terhapus. */
    private fun removedFailureText(
        removedLabels: List<String>
    ): String = removedLabels.distinct().joinToString(" ") {
        TunnelMode.removedMessage(it)
    } + if (removedLabels.size > 1) {
        " (${removedLabels.size} entri mode terhapus " +
            "di file ini.)"
    } else {
        ""
    }

    /** Catatan entri mode terhapus yang dilewati. */
    private fun removedSkippedText(
        removedLabels: List<String>
    ): String =
        "${removedLabels.size} entri mode terhapus (" +
            removedLabels.distinct().joinToString(", ") +
            ") ditolak dan dilewati — mode itu " +
            TunnelMode.REMOVED_MARKER +
            " dan tidak diubah jadi mode lain."

    /** Multi-config: pertama aktif, sisanya extraConfigs. */
    private fun finishMulti(
        fileName: String,
        configs: List<LuwakConfig>,
        skipped: Int,
        label: String,
        removedLabels: List<String> = emptyList()
    ): ImportResult {
        val notes = mutableListOf<String>()
        if (configs.size > 1) {
            notes.add(
                "${configs.size} $label dari file ini diimpor " +
                    "ke daftar server; yang pertama jadi aktif."
            )
        }
        if (removedLabels.isNotEmpty()) {
            notes.add(removedSkippedText(removedLabels))
        }
        if (skipped > removedLabels.size) {
            notes.add(
                "${skipped - removedLabels.size} entri dilewati " +
                    "karena tidak ada bagian terbaca/server valid."
            )
        }
        notes.addAll(
            configs.map { it.importNote }.filter { it.isNotBlank() }
        )
        val note = notes.distinct().joinToString(" ")
        val first = configs.first().copy(importNote = note)
        return ImportResult.Success(first, note, configs.drop(1), skipped)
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
                "Minta versi terbuka ke pembuatnya atau isi manual di Konfig."
        )
        config.serverPort !in 1..65535 -> ImportResult.Failure(
            fileName,
            "File $schemaLabel tidak valid: port ${config.serverPort} " +
                "di luar 1-65535. Perbaiki port-nya atau isi manual di Konfig."
        )
        else -> ImportResult.Success(config, config.importNote)
    }
}
