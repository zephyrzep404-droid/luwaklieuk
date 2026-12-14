package com.luwaklieuk.tunnel.core.config.importers

import com.luwaklieuk.tunnel.core.TunnelMode
import com.luwaklieuk.tunnel.core.V2RayProtocol
import com.luwaklieuk.tunnel.core.V2RayTransport
import com.luwaklieuk.tunnel.core.config.ConfigFormat
import com.luwaklieuk.tunnel.core.config.ImportResult
import com.luwaklieuk.tunnel.core.config.LuwakConfig
import com.luwaklieuk.tunnel.core.config.UdpCustom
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
 * Deteksi dari ISI JSON, bukan ekstensi: file export bisa
 * .json/.txt/tanpa ekstensi. Config tersegel (biner/
 * encryptedLockedConfig) tidak ditangani di sini.
 */
object OpenJsonImporter {

    /** True kalau JSON cocok salah satu dari 3 skema terbuka. */
    fun looksLikeOpenJson(json: JSONObject): Boolean =
        schemaAEntries(json) != null || isSchemaB(json) || isSchemaC(json)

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
        schemaAEntries(json)?.let { entries ->
            return parseSchemaA(fileName, json, entries)
        }
        if (isSchemaC(json)) return parseSchemaC(fileName, json, sourceFormat)
        if (isSchemaB(json)) return parseSchemaB(fileName, json)
        return null
    }

    // ---------- Skema A: HTTP Custom ----------

    private fun schemaAEntries(json: JSONObject): JSONArray? {
        val arr = json.optJSONArray("config") ?: return null
        if (arr.length() == 0) return null
        val first = arr.optJSONObject(0) ?: return null
        val hasShape = first.has("protocol") || first.has("options") ||
            (first.has("host") && first.has("username"))
        return if (hasShape) arr else null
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
        val objects = listOf(entry, options)
        val protocol = JsonLenient.firstString(objects, "protocol")
            .lowercase()
        val methods = mutableListOf<String>()
        options.optJSONArray("methods")?.let { arr ->
            for (i in 0 until arr.length()) {
                arr.optString(i).takeIf { it.isNotBlank() }?.let { methods.add(it) }
            }
        }
        val methodsText = methods.joinToString(" ").lowercase()
        val payload = JsonLenient.firstString(objects, "customPayload", "payload")
        val sni = JsonLenient.firstString(objects, "sni", "serverName", "server_name")
        val transport = JsonLenient.firstString(objects, "sshTransport")
            .lowercase()

        var protocolHint: V2RayProtocol? = null
        val notes = mutableListOf<String>()
        // Akun gabungan ber-range = akun UDP Custom yang khas.
        val combinedAccount = JsonLenient.findCombinedAccount(objects)
        val mode: TunnelMode = when {
            combinedAccount?.portRange?.isNotBlank() == true ->
                TunnelMode.UDP_CUSTOM
            "slowdns" in methodsText || "dnstt" in methodsText ||
                "slowdns" in protocol -> TunnelMode.SLOW_DNS
            "hysteria" in protocol || "hysteria" in methodsText -> {
                protocolHint = V2RayProtocol.HYSTERIA2
                TunnelMode.HYSTERIA2
            }
            "vmess" in protocol -> {
                protocolHint = V2RayProtocol.VMESS
                TunnelMode.V2RAY
            }
            "vless" in protocol -> {
                protocolHint = V2RayProtocol.VLESS
                TunnelMode.V2RAY
            }
            "trojan" in protocol -> {
                protocolHint = V2RayProtocol.TROJAN
                TunnelMode.V2RAY
            }
            "shadowsocks" in protocol -> {
                protocolHint = V2RayProtocol.SHADOWSOCKS
                TunnelMode.SHADOWSOCKS
            }
            "wireguard" in protocol -> {
                protocolHint = V2RayProtocol.WIREGUARD
                TunnelMode.WIREGUARD
            }
            "v2ray" in protocol || "xray" in protocol -> TunnelMode.V2RAY
            "openvpn" in protocol -> TunnelMode.OPEN_VPN
            "psiphon" in protocol -> TunnelMode.PSIPHON
            "udp" in protocol || "udp" in methodsText -> TunnelMode.UDP_CUSTOM
            "websocket" in transport || "websocket" in methodsText ||
                isWebsocketPayload(payload) -> TunnelMode.SSH_WEBSOCKET
            sni.isNotBlank() || "ssl" in transport || "tls" in transport ||
                "sni" in methodsText -> TunnelMode.SSH_SSL_TLS
            payload.isNotBlank() -> TunnelMode.SSH_PAYLOAD
            else -> TunnelMode.SSH_DIRECT
        }
        if (mode == TunnelMode.UDP_CUSTOM) {
            notes.add(UdpCustom.ENGINE_NOTE)
        } else if (mode == TunnelMode.OPEN_VPN ||
            mode == TunnelMode.PSIPHON
        ) {
            notes.add(
                "Mode ${mode.label} tersimpan, tapi engine-nya di " +
                    "Luwaklieuk belum jalan — CONNECT akan gagal jujur."
            )
        }
        if (mode == TunnelMode.SLOW_DNS) {
            notes.add(
                "SlowDNS: engine nyata (SSH over DNSTT, resolver UDP " +
                    "saja) — butuh nameserver, public key, dan akun SSH; " +
                    "resolver kosong memakai default 8.8.8.8:53."
            )
            // slowDnsSettings di options TIDAK diparse: format
            // isinya belum terverifikasi dari contoh asli, jadi
            // tidak dikarang. Resolver diambil dari field dns
            // dan port-nya default 53 saat engine jalan —
            // periksa/lengkapi di editor bila perlu.
            notes.add(
                "slowDnsSettings belum diparse (format belum " +
                    "terverifikasi) — resolver dari field dns, port " +
                    "default 53; periksa di editor."
            )
        }

        var serverHost = JsonLenient.firstString(objects, "host", "server")
        var serverPort = JsonLenient.firstInt(objects, 0, "port")
        if (serverHost.isBlank() || serverPort == 0) {
            val address = JsonLenient.firstString(objects, "serverAddress")
            if (address.isNotBlank()) {
                val split = JsonLenient.splitHostPort(address)
                if (serverHost.isBlank()) serverHost = split.first
                if (serverPort == 0) serverPort = split.second
            }
        }
        combinedAccount?.let { combined ->
            if (serverHost.isBlank()) {
                serverHost = combined.host
                if (serverPort == 0) serverPort = combined.port
            }
        }
        // Port 0 diisi setelah parse V2Ray/Hysteria2 di bawah:
        // range hopping Hysteria2 menyumbang awal range-nya.

        var proxyHost = ""
        var proxyPort = 0
        val proxyText = JsonLenient.firstString(objects, "proxy")
        if (proxyText.isNotBlank()) {
            val split = JsonLenient.splitHostPort(proxyText)
            proxyHost = split.first
            proxyPort = split.second
        }
        if (proxyHost.isNotBlank()) {
            notes.add(
                "Proxy tersimpan di config, tapi engine SSH lewat " +
                    "CONNECT mode SSH akan lewat HTTP CONNECT proxy ini (mode lain tidak memakai proxy)."
            )
        }

        val merged = JsonLenient.merge(objects)
        val v2 = V2RayImportKeys.parse(
            merged,
            isV2RayMode = mode == TunnelMode.V2RAY || mode == TunnelMode.SHADOWSOCKS ||
                mode == TunnelMode.WIREGUARD || mode == TunnelMode.HYSTERIA2,
            protocolHint = protocolHint
        )
        if (serverPort == 0) {
            // Hysteria2 port hopping tanpa port tunggal:
            // serverPort = awal range (konvensi URI hysteria2://).
            val rangeStart = v2?.hysteriaPortRange
                ?.substringBefore('-')?.toIntOrNull()
            serverPort = rangeStart?.takeIf { it in 1..65535 }
                ?: mode.defaultPort
        }
        if (mode == TunnelMode.HYSTERIA2) {
            if ((v2?.hysteriaAuth ?: "").isBlank()) {
                notes.add(
                    "Config Hysteria2 terbaca tapi auth/password kosong — " +
                        "lengkapi manual sebelum CONNECT."
                )
            }
            if ((v2?.hysteriaObfsType ?: "").isNotBlank() &&
                (v2?.hysteriaObfsPassword ?: "").isBlank()
            ) {
                notes.add(
                    "Config Hysteria2 memakai obfs ${v2?.hysteriaObfsType} " +
                        "tapi obfs-password kosong — lengkapi manual sebelum CONNECT."
                )
            }
        }
        val dns = JsonLenient.firstString(objects, "dns")
        return LuwakConfig(
            name = JsonLenient.firstString(objects, "name", "label")
                .ifBlank { fileName.substringBeforeLast('.') },
            mode = mode,
            serverHost = serverHost,
            serverPort = serverPort,
            sshUsername = JsonLenient.firstString(objects, "username", "user")
                .ifBlank { combinedAccount?.username ?: "" },
            sshPassword = JsonLenient.firstString(objects, "password")
                .ifBlank { combinedAccount?.password ?: "" },
            payload = payload,
            sni = sni,
            proxyHost = proxyHost,
            proxyPort = proxyPort,
            dnsServer = dns.takeIf { isIpLike(it) } ?: "1.1.1.1",
            expiredInDays = expiryDays,
            v2rayProtocol = v2?.protocol ?: protocolHint ?: V2RayProtocol.VMESS,
            v2rayTransport = v2?.transport ?: V2RayTransport.WEBSOCKET,
            v2rayTls = v2?.tls ?: true,
            v2rayReality = v2?.reality ?: false,
            v2rayUuid = v2?.uuid ?: "",
            v2rayAlterId = v2?.alterId ?: 0,
            v2raySecurity = v2?.security ?: "auto",
            v2rayFlow = v2?.flow ?: "",
            // Hysteria2: auth juga ke v2rayPassword (fallback
            // engine + editor lama membaca field itu).
            v2rayPassword = (v2?.password ?: "")
                .ifBlank { v2?.hysteriaAuth ?: "" },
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
            ssPlugin = v2?.ssPlugin ?: "",
            wireguardAddress = v2?.wireguardAddress ?: "",
            wireguardAllowedIps = v2?.wireguardAllowedIps ?: "",
            wireguardMtu = v2?.wireguardMtu ?: 0,
            hysteriaAuth = v2?.hysteriaAuth ?: "",
            hysteriaObfsType = v2?.hysteriaObfsType ?: "",
            hysteriaObfsPassword = v2?.hysteriaObfsPassword ?: "",
            hysteriaInsecure = v2?.hysteriaInsecure ?: false,
            hysteriaUpMbps = v2?.hysteriaUpMbps ?: 0,
            hysteriaDownMbps = v2?.hysteriaDownMbps ?: 0,
            hysteriaPortRange = v2?.hysteriaPortRange ?: "",
            hysteriaPinSha256 = v2?.hysteriaPinSha256 ?: "",
            sourceFormat = ConfigFormat.HTTP_CUSTOM,
            sourceFileName = fileName,
            dnsttServerName = JsonLenient.firstString(objects, "ns", "nameserver")
                .takeIf { mode == TunnelMode.SLOW_DNS } ?: "",
            dnsttPublicKey = JsonLenient.firstString(objects, "pubKey", "pubkey")
                .takeIf { mode == TunnelMode.SLOW_DNS } ?: "",
            dnsttUdpDnsHost = dns.takeIf { mode == TunnelMode.SLOW_DNS } ?: "",
            configMessage = JsonLenient.firstString(objects, "note"),
            v2rayMux = v2?.mux ?: false,
            importNote = notes.joinToString(" "),
            udpPortRange = if (mode == TunnelMode.UDP_CUSTOM) {
                UdpCustom.normalizePortRange(
                    JsonLenient.firstString(
                        objects, "udpPortRange", "udp_port_range",
                        "portRange"
                    )
                ).ifBlank { combinedAccount?.portRange ?: "" }
            } else {
                ""
            }
        )
    }

    // ---------- Skema B: HTTP Injector flat ----------

    private fun isSchemaB(json: JSONObject): Boolean =
        json.has("host") && (json.has("sniHostname") ||
            json.has("remoteProxy") || json.has("dnsttNameserver") ||
            json.has("configVersionCode") || json.has("isConfigLock"))

    private fun parseSchemaB(fileName: String, json: JSONObject): ImportResult {
        val objects = listOf(json)
        val payload = JsonLenient.firstString(objects, "payload")
        val sni = JsonLenient.firstString(objects, "sniHostname", "sni")
        val dnsttNs = JsonLenient.firstString(objects, "dnsttNameserver")
        val dnsttKey = JsonLenient.firstString(objects, "dnsttPublicKey")
        val dnsttResolver = JsonLenient.firstString(objects, "dnsttDnsResolverAddr")
        val notes = mutableListOf<String>()
        val protocol = JsonLenient.firstString(objects, "protocol", "mode")
            .lowercase()
        val combinedAccount = JsonLenient.findCombinedAccount(objects)
        val mode = when {
            combinedAccount?.portRange?.isNotBlank() == true ->
                TunnelMode.UDP_CUSTOM
            // JSON flat berprotokol hysteria2/hysteria ->
            // mode HYSTERIA2 standalone, bukan SSH/V2Ray.
            "hysteria" in protocol -> TunnelMode.HYSTERIA2
            "udp" in protocol -> TunnelMode.UDP_CUSTOM
            dnsttNs.isNotBlank() || dnsttKey.isNotBlank() -> TunnelMode.SLOW_DNS
            isWebsocketPayload(payload) -> TunnelMode.SSH_WEBSOCKET
            payload.isNotBlank() -> TunnelMode.SSH_PAYLOAD
            sni.isNotBlank() -> TunnelMode.SSH_SSL_TLS
            else -> TunnelMode.SSH_DIRECT
        }
        val v2 = if (mode == TunnelMode.HYSTERIA2) {
            V2RayImportKeys.parse(
                json,
                isV2RayMode = true,
                protocolHint = V2RayProtocol.HYSTERIA2
            )
        } else {
            null
        }
        if (mode == TunnelMode.HYSTERIA2 &&
            (v2?.hysteriaAuth ?: "").isBlank()
        ) {
            notes.add(
                "Config Hysteria2 terbaca tapi auth/password kosong — " +
                    "lengkapi manual sebelum CONNECT."
            )
        }
        if (mode == TunnelMode.SLOW_DNS) {
            notes.add(
                "SlowDNS: engine nyata (SSH over DNSTT, resolver UDP " +
                    "saja) — butuh nameserver, public key, dan akun SSH; " +
                    "resolver kosong memakai default 8.8.8.8:53."
            )
        }
        if (mode == TunnelMode.UDP_CUSTOM) {
            notes.add(UdpCustom.ENGINE_NOTE)
        }
        var proxyHost = ""
        var proxyPort = 0
        val proxyText = JsonLenient.firstString(objects, "remoteProxy")
        if (proxyText.isNotBlank()) {
            val split = JsonLenient.splitHostPort(proxyText)
            proxyHost = split.first
            proxyPort = split.second
            notes.add(
                "Proxy tersimpan di config, tapi engine SSH lewat " +
                    "CONNECT mode SSH akan lewat HTTP CONNECT proxy ini (mode lain tidak memakai proxy)."
            )
        }
        val resolverSplit = if (dnsttResolver.isNotBlank()) {
            JsonLenient.splitHostPort(dnsttResolver)
        } else {
            "" to 0
        }
        val config = LuwakConfig(
            name = JsonLenient.firstString(objects, "name", "configName")
                .ifBlank { fileName.substringBeforeLast('.') },
            mode = mode,
            serverHost = JsonLenient.firstString(objects, "host")
                .ifBlank { combinedAccount?.host ?: "" },
            serverPort = JsonLenient.firstInt(objects, 0, "port")
                .takeIf { it != 0 }
                ?: combinedAccount?.port?.takeIf { it in 1..65535 }
                ?: v2?.hysteriaPortRange?.substringBefore('-')
                    ?.toIntOrNull()?.takeIf { it in 1..65535 }
                ?: mode.defaultPort,
            sshUsername = JsonLenient.firstString(objects, "user", "username")
                .ifBlank { combinedAccount?.username ?: "" },
            sshPassword = JsonLenient.firstString(objects, "password")
                .ifBlank { combinedAccount?.password ?: "" },
            payload = payload,
            sni = sni,
            proxyHost = proxyHost,
            proxyPort = proxyPort,
            dnsServer = JsonLenient.firstString(objects, "customDns1")
                .ifBlank { "1.1.1.1" },
            socksPort = JsonLenient.firstInt(objects, 1080, "localPort")
                .takeIf { it in 1..65535 } ?: 1080,
            expiredInDays = expiryDays(
                json.optLong("configExpiryTimestamp", 0L)
            ),
            v2rayProtocol = v2?.protocol ?: V2RayProtocol.VMESS,
            v2rayPassword = v2?.hysteriaAuth ?: "",
            hysteriaAuth = v2?.hysteriaAuth ?: "",
            hysteriaObfsType = v2?.hysteriaObfsType ?: "",
            hysteriaObfsPassword = v2?.hysteriaObfsPassword ?: "",
            hysteriaInsecure = v2?.hysteriaInsecure ?: false,
            hysteriaUpMbps = v2?.hysteriaUpMbps ?: 0,
            hysteriaDownMbps = v2?.hysteriaDownMbps ?: 0,
            hysteriaPortRange = v2?.hysteriaPortRange ?: "",
            hysteriaPinSha256 = v2?.hysteriaPinSha256 ?: "",
            sourceFormat = ConfigFormat.HTTP_INJECTOR,
            sourceFileName = fileName,
            dnsttServerName = dnsttNs,
            dnsttPublicKey = dnsttKey,
            dnsttUdpDnsHost = resolverSplit.first,
            dnsttUdpDnsPort = resolverSplit.second,
            importNote = notes.joinToString(" "),
            udpPortRange = if (mode == TunnelMode.UDP_CUSTOM) {
                UdpCustom.normalizePortRange(
                    JsonLenient.firstString(
                        objects, "udpPortRange", "udp_port_range",
                        "portRange"
                    )
                ).ifBlank { combinedAccount?.portRange ?: "" }
            } else {
                ""
            }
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
        // Object yang memuat field Encrypted*/SshConfig bisa
        // root-nya sendiri atau bersarang satu tingkat.
        val holders = listOf(json) + JsonLenient.nestedObjects(json)
        val holder = holders.firstOrNull {
            it.has("SshConfig") || it.has("EncryptedProxyHost") ||
                it.has("EncryptedServerNameIndication")
        } ?: json
        val ssh = holder.optJSONObject("SshConfig") ?: JSONObject()
        val v2rayObj = holder.optJSONObject("V2RayConfig")
        val objects = listOf(holder, ssh)

        val host = plainString(objects, "EncryptedHost", "host")
        val sni = plainString(objects, "EncryptedServerNameIndication", "sni")
        val payload = plainString(objects, "EncryptedPayload", "payload")
        val dnsttNs = plainString(objects, "EncryptedDnsttServerName")
        val dnsttKey = plainString(
            objects, "EncryptedDnsttPubkey", allowHex64 = true
        )
        val notes = mutableListOf<String>()

        // V2RayConfig.EncryptedConfig berisi JSON/URI terbaca.
        val v2rayRaw = v2rayObj?.opt("EncryptedConfig")
        val v2rayText = when (v2rayRaw) {
            is String -> v2rayRaw.trim()
            is JSONObject -> v2rayRaw.toString()
            else -> ""
        }
        if (host.isBlank() && v2rayText.isNotBlank()) {
            if (v2rayText.startsWith("{")) {
                try {
                    val inner = JSONObject(v2rayText)
                    parse(fileName, inner, sourceFormat)?.let { return it }
                } catch (e: Exception) {
                    // Bukan JSON valid — simpan mentah di bawah;
                    // engine akan gagal presisi menyebut sebabnya.
                }
                // JSON Xray mentah: host/port tampilan dari
                // outbound tunnel utama; engine membaca raw
                // ini sejak 0.1.17 (RawV2rayJson).
                val summary = RawV2rayJson.summarize(v2rayText)
                val note = "JSON Xray mentah dari V2RayConfig — " +
                    "engine mengumpannya utuh ke core Xray dengan " +
                    "inbound SOCKS lokal Luwaklieuk; inbound asli " +
                    "JSON tidak dijalankan." +
                    if (summary == null) {
                        " Outbound tunnel tidak terbaca dari JSON " +
                            "ini — CONNECT akan gagal presisi, " +
                            "periksa JSON-nya di editor V2Ray."
                    } else {
                        ""
                    }
                val config = LuwakConfig(
                    name = fileName.substringBeforeLast('.')
                        .ifBlank { summary?.host ?: "V2Ray Custom" },
                    mode = TunnelMode.V2RAY,
                    serverHost = summary?.host ?: "",
                    serverPort = summary?.port
                        ?.takeIf { it in 1..65535 }
                        ?: TunnelMode.V2RAY.defaultPort,
                    sni = sni,
                    sourceFormat = sourceFormat,
                    sourceFileName = fileName,
                    rawV2rayJson = v2rayText,
                    importNote = note
                )
                return ImportResult.Success(config, config.importNote)
            }
            // Isi V2RayConfig bisa link URI (satu/banyak baris).
            if (UriImporter.hasKnownCandidates(v2rayText)) {
                return UriImporter().import(
                    fileName, v2rayText.encodeToByteArray()
                )
            }
        }

        val combinedAccount = JsonLenient.findCombinedAccount(objects)
        val protocolText = plainString(
            objects, "protocol", "mode", "tunnelMode"
        ).lowercase()
        val mode = when {
            combinedAccount?.portRange?.isNotBlank() == true ->
                TunnelMode.UDP_CUSTOM
            "udp" in protocolText -> TunnelMode.UDP_CUSTOM
            dnsttNs.isNotBlank() || dnsttKey.isNotBlank() -> TunnelMode.SLOW_DNS
            isWebsocketPayload(payload) -> TunnelMode.SSH_WEBSOCKET
            payload.isNotBlank() -> TunnelMode.SSH_PAYLOAD
            sni.isNotBlank() -> TunnelMode.SSH_SSL_TLS
            else -> TunnelMode.SSH_DIRECT
        }
        if (mode == TunnelMode.SLOW_DNS) {
            notes.add(
                "SlowDNS: engine nyata (SSH over DNSTT, resolver UDP " +
                    "saja) — butuh nameserver, public key, dan akun SSH; " +
                    "resolver kosong memakai default 8.8.8.8:53."
            )
        }
        if (mode == TunnelMode.UDP_CUSTOM) {
            notes.add(UdpCustom.ENGINE_NOTE)
        }
        val proxyHost = plainString(objects, "EncryptedProxyHost")
        val proxyPort = JsonLenient.firstInt(objects, 0, "EncryptedProxyPort")
        if (proxyHost.isNotBlank()) {
            notes.add(
                "Proxy tersimpan di config, tapi engine SSH lewat " +
                    "CONNECT mode SSH akan lewat HTTP CONNECT proxy ini (mode lain tidak memakai proxy)."
            )
        }
        val config = LuwakConfig(
            name = plainString(objects, "name", "Name")
                .ifBlank { fileName.substringBeforeLast('.') },
            mode = mode,
            serverHost = host.ifBlank { combinedAccount?.host ?: "" },
            serverPort = JsonLenient.firstInt(
                objects, 0, "EncryptedPort", "port"
            ).takeIf { it in 1..65535 }
                ?: combinedAccount?.port?.takeIf { it in 1..65535 }
                ?: mode.defaultPort,
            sshUsername = plainString(objects, "EncryptedUsername", "username")
                .ifBlank { combinedAccount?.username ?: "" },
            sshPassword = plainString(objects, "EncryptedPassword", "password")
                .ifBlank { combinedAccount?.password ?: "" },
            payload = payload,
            sni = sni,
            proxyHost = proxyHost,
            proxyPort = proxyPort,
            sourceFormat = sourceFormat,
            sourceFileName = fileName,
            dnsttServerName = dnsttNs,
            dnsttPublicKey = dnsttKey,
            dnsttUdpDnsHost = plainString(objects, "EncryptedDnsttDnsHost"),
            dnsttUdpDnsPort = JsonLenient.firstInt(
                objects, 0, "EncryptedDnsttDnsPort"
            ),
            importNote = notes.joinToString(" "),
            udpPortRange = if (mode == TunnelMode.UDP_CUSTOM) {
                UdpCustom.normalizePortRange(
                    plainString(
                        objects, "udpPortRange", "udp_port_range",
                        "portRange", "EncryptedUdpPortRange"
                    )
                ).ifBlank { combinedAccount?.portRange ?: "" }
            } else {
                ""
            }
        )
        return finish(fileName, config, "JSON skema Encrypted*")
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

    private fun isWebsocketPayload(payload: String): Boolean {
        val lower = payload.lowercase()
        return "upgrade: websocket" in lower || "upgrade:websocket" in lower
    }

    private fun isIpLike(text: String): Boolean =
        text.isNotBlank() && text.all { it.isDigit() || it == '.' || it == ':' }

    /** Epoch ms -> sisa hari (null kalau tidak ada / sudah lewat). */
    private fun expiryDays(epochMs: Long): Int? {
        if (epochMs <= 0L) return null
        val remainingMs = epochMs - System.currentTimeMillis()
        if (remainingMs <= 0L) return 0
        return (remainingMs / 86_400_000L).toInt()
    }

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
