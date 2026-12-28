package com.luwaklieuk.tunnel.core.config.importers

import com.luwaklieuk.tunnel.core.TunnelMode
import com.luwaklieuk.tunnel.core.V2RayProtocol
import com.luwaklieuk.tunnel.core.V2RayTransport
import com.luwaklieuk.tunnel.core.config.ConfigFormat
import com.luwaklieuk.tunnel.core.config.ImportResult
import com.luwaklieuk.tunnel.core.config.LuwakConfig
import com.luwaklieuk.tunnel.core.config.ServerListStore
import org.json.JSONArray
import org.json.JSONObject

/**
 * JSON langganan gaya sing-box (0.3.10): object ber-
 * "outbounds" yang tiap entri-nya ber-field "type" +
 * "tag" + "server"/"server_port" (BUKAN "protocol" gaya
 * Xray — itu tetap jalur RawV2rayJson), "endpoints"
 * (WireGuard gaya sing-box baru), atau root array berisi
 * outbound object yang sama.
 *
 * Isi link langganan HTTPS sebagian penyedia memang
 * bentuk ini; sebelum 0.3.10 JSON-nya salah masuk jalur
 * Xray mentah dan gagal "outbounds[0] tidak punya field
 * protocol".
 *
 * Pemetaan ke mode Luwaklieuk: hysteria2, vless, vmess,
 * trojan, shadowsocks, wireguard, socks, http, ssh.
 * Tipe lain (selector, urltest, direct, block, dns,
 * tuic, anytls, dll) DILEWATI dan dihitung gagal jujur
 * di note + failedCount, tidak menggagalkan entri lain.
 * Nama config dari "tag" bila ada. Kredensial kosong
 * tetap diimpor dengan catatan lengkapi manual (sama
 * seperti UriImporter), host/port tidak valid = entri
 * gagal terhitung.
 *
 * Kredensial tidak pernah masuk note/pesan gagal; yang
 * disebut hanya tipe + jumlah.
 */
object SingBoxJsonImporter {

    private val SUPPORTED = setOf(
        "hysteria2", "vless", "vmess", "trojan",
        "shadowsocks", "wireguard", "socks", "http", "ssh"
    )

    /**
     * True kalau JSON ini bentuk sing-box: ada outbounds/
     * endpoints ber-"type" dan TIDAK ada outbound
     * ber-"protocol" (campuran ambigu tetap jalur Xray
     * lama supaya tidak ada yang berkurang).
     */
    fun looksLike(jsonText: String): Boolean {
        val trimmed = jsonText.trim()
        return try {
            when {
                trimmed.startsWith("{") -> {
                    val root = JSONObject(trimmed)
                    val outbounds = root.optJSONArray("outbounds")
                    val endpoints = root.optJSONArray("endpoints")
                    val entries = listOfNotNull(outbounds, endpoints)
                    entries.isNotEmpty() &&
                        entries.any { arrayHasType(it) } &&
                        (outbounds == null || !arrayHasProtocol(outbounds))
                }
                trimmed.startsWith("[") -> {
                    val array = JSONArray(trimmed)
                    array.length() > 0 && arrayHasType(array) &&
                        !arrayHasProtocol(array)
                }
                else -> false
            }
        } catch (e: Exception) {
            false
        }
    }

    private fun arrayHasType(array: JSONArray): Boolean =
        (0 until array.length()).any { i ->
            array.optJSONObject(i)
                ?.optString("type")?.isNotBlank() == true
        }

    private fun arrayHasProtocol(array: JSONArray): Boolean =
        (0 until array.length()).any { i ->
            array.optJSONObject(i)
                ?.optString("protocol")?.isNotBlank() == true
        }

    /**
     * Parse JSON langganan sing-box. Null = bukan bentuk
     * ini (jalur lain yang menangani); Success/Failure =
     * bentuk ini tapi isinya yang menentukan.
     */
    fun parse(fileName: String, jsonText: String): ImportResult? {
        if (!looksLike(jsonText)) return null
        val trimmed = jsonText.trim()
        val entries = mutableListOf<JSONObject>()
        try {
            if (trimmed.startsWith("[")) {
                val array = JSONArray(trimmed)
                for (i in 0 until array.length()) {
                    array.optJSONObject(i)?.let { entries.add(it) }
                }
            } else {
                val root = JSONObject(trimmed)
                for (key in listOf("outbounds", "endpoints")) {
                    val array = root.optJSONArray(key) ?: continue
                    for (i in 0 until array.length()) {
                        array.optJSONObject(i)?.let { entries.add(it) }
                    }
                }
            }
        } catch (e: Exception) {
            return ImportResult.Failure(
                fileName,
                "JSON langganan tidak terbaca utuh — periksa " +
                    "isi link/file-nya, atau impor link URI " +
                    "langsung (hysteria2://, vless://, ss://)."
            )
        }
        if (entries.isEmpty()) {
            return ImportResult.Failure(
                fileName,
                "JSON langganan terbaca tapi daftar servernya " +
                    "(outbounds) kosong — tidak ada konfig " +
                    "yang bisa diimpor."
            )
        }

        val configs = mutableListOf<LuwakConfig>()
        val seenKeys = mutableSetOf<String>()
        var duplicates = 0
        var failed = 0
        val skippedTypes = mutableListOf<String>()
        var firstFailureReason = ""
        for (entry in entries) {
            val type = entry.optString("type").trim().lowercase()
            if (type !in SUPPORTED) {
                failed++
                if (type.isNotBlank() && type !in skippedTypes) {
                    skippedTypes.add(type)
                }
                continue
            }
            val config = try {
                mapEntry(fileName, entry, type)
            } catch (e: Exception) {
                null
            }
            if (config == null) {
                failed++
                if (firstFailureReason.isBlank()) {
                    firstFailureReason =
                        "entri $type host/port-nya tidak valid"
                }
                continue
            }
            val key = ServerListStore.dedupKey(config)
            if (key != null && !seenKeys.add(key)) {
                duplicates++
                continue
            }
            configs.add(config)
        }

        if (configs.isEmpty()) {
            val skippedText = if (skippedTypes.isEmpty()) {
                ""
            } else {
                " Tipe yang tidak didukung: " +
                    skippedTypes.joinToString(", ") + "."
            }
            return ImportResult.Failure(
                fileName,
                "JSON langganan terbaca (${entries.size} entri) " +
                    "tapi tidak ada yang bisa diimpor ke mode " +
                    "Luwaklieuk (yang didukung: " +
                    SUPPORTED.joinToString(", ") + ")." +
                    skippedText +
                    if (firstFailureReason.isNotBlank()) {
                        " Alasan pertama: $firstFailureReason."
                    } else {
                        ""
                    } +
                    " Minta format link URI (hysteria2://, " +
                    "vless://, ss://) ke penyedianya, atau isi " +
                    "manual di Konfig."
            )
        }

        val notes = mutableListOf<String>()
        notes.add(
            "JSON langganan: ${configs.size} konfig diimpor" +
                if (configs.size > 1) {
                    " ke daftar server; yang pertama jadi aktif."
                } else {
                    "."
                }
        )
        if (duplicates > 0) {
            notes.add(
                "$duplicates duplikat (konfig benar-benar " +
                    "sama) dilewati."
            )
        }
        if (failed > 0) {
            notes.add(
                "$failed entri dilewati/gagal dibaca" +
                    if (skippedTypes.isNotEmpty()) {
                        " (tipe tidak didukung: " +
                            skippedTypes.joinToString(", ") + ")"
                    } else {
                        ""
                    } +
                    if (firstFailureReason.isNotBlank()) {
                        "; alasan pertama: $firstFailureReason"
                    } else {
                        ""
                    } + "."
            )
        }
        val note = notes.joinToString(" ")
        return ImportResult.Success(
            config = configs.first().copy(
                importNote = listOf(configs.first().importNote, note)
                    .filter { it.isNotBlank() }
                    .distinct()
                    .joinToString(" ")
            ),
            note = note,
            extraConfigs = configs.drop(1),
            failedCount = failed
        )
    }

    // ---------- pemetaan per tipe ----------

    private fun mapEntry(
        fileName: String,
        entry: JSONObject,
        type: String
    ): LuwakConfig? {
        val host = entry.optString("server").trim()
            .ifBlank { entry.optString("address").trim() }
        var port = intOf(entry, "server_port")
            .takeIf { it in 1..65535 }
            ?: intOf(entry, "port").takeIf { it in 1..65535 }
            ?: 0
        // Hysteria2 port hopping: server_ports ["20000:30000"]
        // (gaya sing-box, titik dua) atau ["20000-30000"].
        var portRange = ""
        if (type == "hysteria2") {
            val ports = entry.optJSONArray("server_ports")
            val firstRange = ports?.optString(0)?.trim().orEmpty()
            val range = parseRange(firstRange)
            if (range != null) {
                portRange = "${range.first}-${range.second}"
                if (port == 0) port = range.first
            }
        }
        if (host.isBlank() || port !in 1..65535) return null

        val name = entry.optString("tag").trim()
            .ifBlank { entry.optString("name").trim() }
            .ifBlank { host }
        val tls = entry.optJSONObject("tls")
        val tlsEnabled = tls?.optBoolean("enabled", true) == true
        val sni = tls?.optString("server_name")?.trim().orEmpty()
        val insecure = tls?.optBoolean("insecure", false) == true
        val alpn = stringList(tls?.optJSONArray("alpn"))
            .joinToString(",")
        val reality = tls?.optJSONObject("reality")
        val realityEnabled =
            reality?.optBoolean("enabled", false) == true
        val fingerprint = tls?.optJSONObject("utls")
            ?.optString("fingerprint")?.trim().orEmpty()
            .ifBlank { "chrome" }

        val transport = entry.optJSONObject("transport")
        val transportType = transport?.optString("type")
            ?.trim()?.lowercase().orEmpty()
        val transportPath = transport?.optString("path")
            ?.trim().orEmpty()
        val transportHost = transport?.optString("host")
            ?.trim().orEmpty()
            .ifBlank {
                transport?.optJSONObject("headers")
                    ?.optString("Host")?.trim().orEmpty()
            }
        val serviceName = transport?.optString("service_name")
            ?.trim().orEmpty()

        val base = LuwakConfig(
            name = name,
            mode = TunnelMode.V2RAY,
            serverHost = host,
            serverPort = port,
            sni = sni,
            sourceFormat = ConfigFormat.OPEN_JSON,
            sourceFileName = fileName
        )
        return when (type) {
            "hysteria2" -> {
                val auth = entry.optString("password").trim()
                val obfs = entry.optJSONObject("obfs")
                val obfsType = obfs?.optString("type")
                    ?.trim()?.lowercase().orEmpty()
                    .let { if (it == "none") "" else it }
                val obfsPassword = obfs?.optString("password")
                    ?.trim().orEmpty()
                val notes = mutableListOf<String>()
                if (auth.isBlank()) {
                    notes.add(
                        "Entri hysteria2 terbaca tapi auth " +
                            "kosong — lengkapi manual sebelum " +
                            "CONNECT."
                    )
                }
                if (obfsType.isNotBlank() &&
                    obfsPassword.isBlank()
                ) {
                    notes.add(
                        "Entri hysteria2 memakai obfs " +
                            "$obfsType tapi password obfs " +
                            "kosong — lengkapi manual sebelum " +
                            "CONNECT."
                    )
                }
                base.copy(
                    mode = TunnelMode.HYSTERIA2,
                    v2rayProtocol = V2RayProtocol.HYSTERIA2,
                    v2rayTransport = V2RayTransport.RAW,
                    v2rayTls = true,
                    v2rayPassword = auth,
                    hysteriaAuth = auth,
                    hysteriaObfsType = obfsType,
                    hysteriaObfsPassword = obfsPassword,
                    hysteriaInsecure = insecure,
                    hysteriaUpMbps = intOf(entry, "up_mbps")
                        .coerceAtLeast(0),
                    hysteriaDownMbps = intOf(entry, "down_mbps")
                        .coerceAtLeast(0),
                    hysteriaPortRange = portRange,
                    v2rayAlpn = alpn,
                    importNote = notes.joinToString(" ")
                )
            }
            "vless", "vmess", "trojan" -> {
                val uuid = entry.optString("uuid").trim()
                val password = entry.optString("password").trim()
                val credentialBlank = when (type) {
                    "trojan" -> password.isBlank()
                    else -> uuid.isBlank()
                }
                base.copy(
                    mode = TunnelMode.V2RAY,
                    v2rayProtocol = when (type) {
                        "vless" -> V2RayProtocol.VLESS
                        "vmess" -> V2RayProtocol.VMESS
                        else -> V2RayProtocol.TROJAN
                    },
                    v2rayTransport = transportOf(transportType),
                    v2rayTls = tlsEnabled || realityEnabled ||
                        type == "trojan",
                    v2rayReality = realityEnabled,
                    v2rayUuid = if (type == "trojan") "" else uuid,
                    v2rayPassword =
                        if (type == "trojan") password else "",
                    v2rayAlterId = intOf(entry, "alter_id")
                        .coerceAtLeast(0),
                    v2raySecurity = entry.optString("security")
                        .trim().ifBlank { "auto" },
                    v2rayFlow = entry.optString("flow").trim(),
                    v2rayPath = transportPath,
                    v2rayHost = transportHost,
                    v2rayServiceName = serviceName
                        .ifBlank { transportPath },
                    v2rayRealityPublicKey = reality
                        ?.optString("public_key")?.trim().orEmpty(),
                    v2rayRealityShortId = reality
                        ?.optString("short_id")?.trim().orEmpty(),
                    v2rayRealityFingerprint = fingerprint,
                    allowInsecure = insecure,
                    v2rayAlpn = alpn,
                    importNote = if (credentialBlank) {
                        "Entri $type terbaca tapi " +
                            (if (type == "trojan") {
                                "password"
                            } else {
                                "UUID"
                            }) +
                            " kosong — lengkapi manual " +
                            "sebelum CONNECT."
                    } else {
                        ""
                    }
                )
            }
            "shadowsocks" -> {
                val method = entry.optString("method").trim()
                val password = entry.optString("password").trim()
                val plugin = entry.optString("plugin").trim()
                val pluginOpts =
                    entry.optString("plugin_opts").trim()
                val ssPlugin = listOf(plugin, pluginOpts)
                    .filter { it.isNotBlank() }
                    .joinToString(";")
                base.copy(
                    mode = TunnelMode.SHADOWSOCKS,
                    v2rayProtocol = V2RayProtocol.SHADOWSOCKS,
                    v2rayTransport = V2RayTransport.RAW,
                    v2rayTls = false,
                    v2rayPassword = password,
                    v2rayMethod = method.ifBlank { "aes-128-gcm" },
                    ssPlugin = ssPlugin,
                    importNote = when {
                        ssPlugin.isNotBlank() ->
                            "Entri shadowsocks memakai plugin " +
                                "SIP003 — plugin obfs-local " +
                                "jalan di jalur legacy cipher " +
                                "stream."
                        password.isBlank() ->
                            "Entri shadowsocks terbaca tapi " +
                                "password kosong — lengkapi " +
                                "manual sebelum CONNECT."
                        else -> ""
                    }
                )
            }
            "wireguard" -> {
                val privateKey =
                    entry.optString("private_key").trim()
                val peerPublicKey = entry
                    .optString("peer_public_key").trim()
                    .ifBlank {
                        entry.optJSONArray("peers")
                            ?.optJSONObject(0)
                            ?.optString("public_key")
                            ?.trim().orEmpty()
                    }
                val presharedKey = entry
                    .optString("pre_shared_key").trim()
                    .ifBlank {
                        entry.optJSONArray("peers")
                            ?.optJSONObject(0)
                            ?.optString("pre_shared_key")
                            ?.trim().orEmpty()
                    }
                val address = stringList(
                    entry.optJSONArray("local_address")
                ).joinToString(",")
                    .ifBlank {
                        stringList(entry.optJSONArray("address"))
                            .joinToString(",")
                    }
                val allowedIps = stringList(
                    entry.optJSONArray("peers")
                        ?.optJSONObject(0)
                        ?.optJSONArray("allowed_ips")
                ).joinToString(",")
                base.copy(
                    mode = TunnelMode.WIREGUARD,
                    v2rayProtocol = V2RayProtocol.WIREGUARD,
                    v2rayTransport = V2RayTransport.RAW,
                    v2rayTls = false,
                    v2rayWireguardPrivateKey = privateKey,
                    v2rayWireguardPublicKey = peerPublicKey,
                    v2rayWireguardPresharedKey = presharedKey,
                    wireguardAddress = address,
                    wireguardAllowedIps = allowedIps,
                    wireguardMtu = intOf(entry, "mtu")
                        .coerceAtLeast(0),
                    importNote = if (privateKey.isBlank() ||
                        peerPublicKey.isBlank() ||
                        address.isBlank()
                    ) {
                        "Entri wireguard terbaca tapi private " +
                            "key / peer public key / address " +
                            "belum lengkap — lengkapi manual " +
                            "sebelum CONNECT."
                    } else {
                        ""
                    }
                )
            }
            "socks", "http" -> base.copy(
                mode = TunnelMode.V2RAY,
                v2rayProtocol = if (type == "socks") {
                    V2RayProtocol.SOCKS5
                } else {
                    V2RayProtocol.HTTP
                },
                v2rayTransport = V2RayTransport.RAW,
                v2rayTls = tlsEnabled,
                sshUsername =
                    entry.optString("username").trim(),
                v2rayPassword =
                    entry.optString("password").trim(),
                allowInsecure = insecure,
                v2rayAlpn = alpn
            )
            "ssh" -> {
                val user = entry.optString("user").trim()
                    .ifBlank {
                        entry.optString("username").trim()
                    }
                val password = entry.optString("password").trim()
                base.copy(
                    mode = TunnelMode.SSH_DIRECT,
                    sshUsername = user,
                    sshPassword = password,
                    importNote = if (user.isBlank() ||
                        password.isBlank()
                    ) {
                        "Entri ssh terbaca tapi " +
                            "username/password belum lengkap " +
                            "— lengkapi manual sebelum CONNECT."
                    } else {
                        ""
                    }
                )
            }
            else -> null
        }
    }

    // ---------- pembantu ----------

    private fun intOf(json: JSONObject, key: String): Int =
        when (val raw = json.opt(key)) {
            is Number -> raw.toInt()
            is String -> raw.trim().toIntOrNull() ?: 0
            else -> 0
        }

    private fun stringList(array: JSONArray?): List<String> {
        if (array == null) return emptyList()
        return (0 until array.length())
            .map { array.optString(it).trim() }
            .filter { it.isNotEmpty() }
    }

    /** "20000:30000" / "20000-30000" -> (20000, 30000). */
    private fun parseRange(text: String): Pair<Int, Int>? {
        val parts = text.split(':', '-')
        if (parts.size != 2) return null
        val start = parts[0].trim().toIntOrNull() ?: return null
        val end = parts[1].trim().toIntOrNull() ?: return null
        if (start !in 1..65535 || end !in 1..65535 ||
            start > end
        ) {
            return null
        }
        return start to end
    }

    private fun transportOf(raw: String): V2RayTransport =
        when (raw.trim().lowercase()) {
            "ws", "websocket" -> V2RayTransport.WEBSOCKET
            "grpc" -> V2RayTransport.GRPC
            "httpupgrade", "http-upgrade" ->
                V2RayTransport.HTTP_UPGRADE
            "xhttp", "splithttp" -> V2RayTransport.XHTTP
            "h2", "http" -> V2RayTransport.HTTP_UPGRADE
            else -> V2RayTransport.RAW
        }
}
