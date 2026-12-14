package com.luwaklieuk.tunnel.core.config.importers

import com.luwaklieuk.tunnel.core.TunnelMode
import com.luwaklieuk.tunnel.core.V2RayProtocol
import com.luwaklieuk.tunnel.core.V2RayTransport
import com.luwaklieuk.tunnel.core.config.ConfigFormat
import com.luwaklieuk.tunnel.core.config.ConfigImporter
import com.luwaklieuk.tunnel.core.config.ImportResult
import com.luwaklieuk.tunnel.core.config.LuwakConfig
import com.luwaklieuk.tunnel.core.config.UdpCustom
import org.json.JSONObject

/**
 * Link URI standar publik: vmess://, vless://, trojan://,
 * ss:// (SIP002 + legacy), ssh://, hysteria2:// / hy2:// —
 * dari file teks maupun teks clipboard-like (beberapa baris,
 * diambil URI pertama).
 *
 * Format ini spesifikasi terbuka (link berbagi V2Ray/
 * Shadowsocks/Hysteria2), bukan format terkunci app mana pun.
 * - vmess://Base64(JSON): v/ps/add/port/id/aid/scy/net/
 *   type/host/path/tls/sni/fp.
 * - vless://uuid@host:port?security=&type=&host=&path=&
 *   sni=&fp=&pbk=&sid=&flow=&serviceName=#nama
 * - trojan://password@host:port?...#nama (TLS default on)
 * - ss://Base64(method:password)@host:port#nama (SIP002),
 *   ss://method:password@host:port, dan legacy
 *   ss://Base64(method:password@host:port)#nama.
 * - ssh://user:password@host:port#nama -> SSH Direct.
 * - hysteria2://auth@host:port/?sni=&insecure=1&
 *   obfs=salamander&obfs-password=&pinSHA256=&upmbps=&
 *   downmbps=#nama -> mode HYSTERIA2 standalone (bukan
 *   sub-protokol V2Ray). Auth bisa "user:pass" (digabung
 *   apa adanya sebagai auth), port bisa range hopping
 *   host:20000-30000 (serverPort = awal range,
 *   hysteriaPortRange = "20000-30000"), alias hy2:// sama.
 * - Akun UDP Custom polos (tanpa skema) di teks:
 *   host:1-65535@username:password atau
 *   host:port@username:password -> mode UDP_CUSTOM
 *   (persiapan jujur 0.1.14: tersimpan apa adanya, engine
 *   belum jalan karena client resmi tertutup — catatan
 *   impor mengatakannya, lihat UdpCustom.kt).
 *
 * Percent-encoding di-decode manual (%XX saja; '+' TIDAK
 * diubah jadi spasi — itu aturan form, bukan URI, dan
 * password bisa mengandung '+').
 */
class UriImporter : ConfigImporter {
    override val format = ConfigFormat.URI_LINK

    override fun import(fileName: String, bytes: ByteArray): ImportResult {
        val text = bytes.decodeToString()
        findUri(text)?.let { return parseUri(fileName, it) }
        // Bukan URI: akun UDP Custom polos di teks
        // (host:1-65535@username:password / host:port@...).
        UdpCustom.findAccount(text)?.let { account ->
            return udpAccountResult(fileName, account)
        }
        return ImportResult.Failure(
            fileName,
            "Tidak ada link vmess://, vless://, trojan://, ss://, ssh://, " +
                "hysteria2://, atau akun UDP Custom " +
                "(host:1-65535@username:password) yang terbaca di file " +
                "ini. Tempel satu link/akun config yang utuh, atau " +
                "impor file .lwk/.hc/.dark."
        )
    }

    companion object {
        private val PREFIXES = listOf(
            "vmess://", "vless://", "trojan://", "ss://", "ssh://",
            "hysteria2://", "hy2://"
        )

        /** True kalau teks (setelah trim) diawali URI config. */
        fun looksLikeUri(text: String): Boolean {
            val trimmed = text.trimStart()
            return PREFIXES.any { trimmed.startsWith(it, ignoreCase = true) }
        }

        /**
         * URI config pertama di teks (clipboard-like: boleh
         * ada baris lain sebelum/sesudahnya). Spasi di dalam
         * URI memutusnya — link yang benar tidak berspasi.
         */
        fun findUri(text: String): String? {
            for (line in text.lineSequence()) {
                val trimmed = line.trim()
                val prefix = PREFIXES.firstOrNull {
                    trimmed.startsWith(it, ignoreCase = true)
                } ?: continue
                return trimmed.substringBefore(' ').substringBefore('\t')
            }
            return null
        }

        /** Akun UDP Custom polos -> config mode UDP_CUSTOM. */
        fun udpAccountResult(
            fileName: String,
            account: UdpCustom.Account
        ): ImportResult {
            val config = LuwakConfig(
                name = account.host,
                mode = TunnelMode.UDP_CUSTOM,
                serverHost = account.host,
                serverPort = account.port,
                sshUsername = account.username,
                sshPassword = account.password,
                udpPortRange = account.portRange,
                sourceFormat = ConfigFormat.URI_LINK,
                sourceFileName = fileName,
                importNote = UdpCustom.ENGINE_NOTE
            )
            return ImportResult.Success(config, config.importNote)
        }

        fun parseUri(fileName: String, uri: String): ImportResult {
            val lower = uri.lowercase()
            return try {
                when {
                    lower.startsWith("vmess://") -> parseVmess(fileName, uri)
                    lower.startsWith("vless://") -> parseVlessTrojan(fileName, uri, isTrojan = false)
                    lower.startsWith("trojan://") -> parseVlessTrojan(fileName, uri, isTrojan = true)
                    lower.startsWith("ss://") -> parseShadowsocks(fileName, uri)
                    lower.startsWith("ssh://") -> parseSsh(fileName, uri)
                    lower.startsWith("hysteria2://") ->
                        parseHysteria(fileName, uri, "hysteria2://")
                    lower.startsWith("hy2://") ->
                        parseHysteria(fileName, uri, "hy2://")
                    else -> ImportResult.Failure(
                        fileName,
                        "Skema link tidak dikenali. Yang didukung: vmess://, " +
                            "vless://, trojan://, ss://, ssh://, hysteria2://."
                    )
                }
            } catch (e: Exception) {
                ImportResult.Failure(
                    fileName,
                    "Link config gagal dibaca (${e.message ?: "format tidak valid"}). " +
                        "Pastikan link tersalin utuh tanpa terpotong, atau isi manual di Config."
                )
            }
        }

        // ---------- vmess://Base64(JSON) ----------

        private fun parseVmess(fileName: String, uri: String): ImportResult {
            val body = uri.substring("vmess://".length).substringBefore('#')
            val jsonText = JsonLenient.decodeBase64Text(body)
                ?: return failure(fileName, "vmess://", "isi Base64-nya tidak terbaca")
            val json = try {
                JSONObject(jsonText)
            } catch (e: Exception) {
                return failure(fileName, "vmess://", "isi Base64-nya bukan JSON vmess")
            }
            val host = json.optString("add").trim()
            val port = when (val raw = json.opt("port")) {
                is Number -> raw.toInt()
                is String -> raw.trim().toIntOrNull() ?: 443
                else -> 443
            }
            val uuid = json.optString("id").trim()
            if (host.isBlank()) return failure(fileName, "vmess://", "field server (add) kosong")
            if (port !in 1..65535) return failure(fileName, "vmess://", "port $port di luar 1-65535")
            val tlsText = json.optString("tls").trim().lowercase()
            val config = LuwakConfig(
                name = json.optString("ps").trim().ifBlank { host },
                mode = TunnelMode.V2RAY,
                serverHost = host,
                serverPort = port,
                sni = json.optString("sni").trim(),
                v2rayProtocol = V2RayProtocol.VMESS,
                v2rayTransport = transportOf(json.optString("net")),
                v2rayTls = tlsText == "tls" || tlsText == "reality",
                v2rayReality = tlsText == "reality",
                v2rayUuid = uuid,
                v2rayAlterId = when (val raw = json.opt("aid")) {
                    is Number -> raw.toInt()
                    is String -> raw.trim().toIntOrNull() ?: 0
                    else -> 0
                },
                v2raySecurity = json.optString("scy").trim().ifBlank { "auto" },
                v2rayPath = json.optString("path").trim(),
                v2rayHost = json.optString("host").trim(),
                v2rayServiceName = json.optString("path").trim(),
                v2rayRealityFingerprint = json.optString("fp").trim().ifBlank { "chrome" },
                sourceFormat = ConfigFormat.URI_LINK,
                sourceFileName = fileName,
                importNote = if (uuid.isBlank()) {
                    "Link vmess terbaca tapi UUID (id) kosong — lengkapi manual sebelum CONNECT."
                } else {
                    ""
                }
            )
            return ImportResult.Success(config, config.importNote)
        }

        // ---------- vless:// / trojan:// ----------

        private fun parseVlessTrojan(
            fileName: String,
            uri: String,
            isTrojan: Boolean
        ): ImportResult {
            val scheme = if (isTrojan) "trojan://" else "vless://"
            val parts = splitUri(uri, scheme)
                ?: return failure(fileName, scheme, "tidak ada host server setelah '@'")
            val credential = pctDecode(parts.userInfo)
            if (parts.host.isBlank()) return failure(fileName, scheme, "host server kosong")
            if (parts.port !in 1..65535) {
                return failure(fileName, scheme, "port ${parts.port} di luar 1-65535")
            }
            val query = parts.query
            val security = (query["security"] ?: if (isTrojan) "tls" else "none").lowercase()
            val transport = transportOf(query["type"] ?: "tcp")
            val config = LuwakConfig(
                name = parts.name.ifBlank { parts.host },
                mode = TunnelMode.V2RAY,
                serverHost = parts.host,
                serverPort = parts.port,
                sni = query["sni"] ?: query["peer"] ?: "",
                v2rayProtocol = if (isTrojan) V2RayProtocol.TROJAN else V2RayProtocol.VLESS,
                v2rayTransport = transport,
                v2rayTls = security == "tls" || security == "reality",
                v2rayReality = security == "reality",
                v2rayUuid = if (isTrojan) "" else credential,
                v2rayPassword = if (isTrojan) credential else "",
                v2rayFlow = query["flow"] ?: "",
                v2rayPath = query["path"] ?: "",
                v2rayHost = query["host"] ?: "",
                v2rayServiceName = query["serviceName"] ?: query["servicename"] ?: "",
                v2rayRealityPublicKey = query["pbk"] ?: "",
                v2rayRealityShortId = query["sid"] ?: "",
                v2rayRealityFingerprint = (query["fp"] ?: "").ifBlank { "chrome" },
                sourceFormat = ConfigFormat.URI_LINK,
                sourceFileName = fileName,
                importNote = if (credential.isBlank()) {
                    if (isTrojan) {
                        "Link trojan terbaca tapi password kosong — lengkapi manual sebelum CONNECT."
                    } else {
                        "Link vless terbaca tapi UUID kosong — lengkapi manual sebelum CONNECT."
                    }
                } else {
                    ""
                }
            )
            return ImportResult.Success(config, config.importNote)
        }

        // ---------- ss:// (SIP002 + legacy) ----------

        private fun parseShadowsocks(fileName: String, uri: String): ImportResult {
            val rest = uri.substring("ss://".length)
            val name = pctDecode(rest.substringAfter('#', ""))
            val main = rest.substringBefore('#')
            val queryText = main.substringAfter('?', "")
            val authority = main.substringBefore('?')

            var method = ""
            var password = ""
            var host = ""
            var port = 8388

            if ('@' in authority) {
                // SIP002: userinfo = Base64(method:password)
                // atau method:password polos (percent-encoded).
                val userInfo = authority.substringBeforeLast('@')
                val hostPort = authority.substringAfterLast('@')
                val decoded = JsonLenient.decodeBase64Text(pctDecode(userInfo))
                val credentials = if (decoded != null && ':' in decoded) {
                    decoded
                } else {
                    pctDecode(userInfo)
                }
                method = credentials.substringBefore(':')
                password = credentials.substringAfter(':', "")
                val split = splitHostPortStrict(hostPort)
                host = split.first
                port = split.second
            } else {
                // Legacy: seluruh authority Base64 dari
                // "method:password@host:port".
                val decoded = JsonLenient.decodeBase64Text(authority)
                    ?: return failure(fileName, "ss://", "isi Base64 legacy tidak terbaca")
                val credentials = decoded.substringBeforeLast('@')
                val hostPort = decoded.substringAfterLast('@', "")
                method = credentials.substringBefore(':')
                password = credentials.substringAfter(':', "")
                val split = splitHostPortStrict(hostPort)
                host = split.first
                port = split.second
            }
            if (host.isBlank()) return failure(fileName, "ss://", "host server kosong")
            if (port !in 1..65535) return failure(fileName, "ss://", "port $port di luar 1-65535")
            val pluginValue = queryText.split('&')
                .firstOrNull { it.substringBefore('=').equals("plugin", ignoreCase = true) }
                ?.substringAfter('=', "")?.let { pctDecode(it) } ?: ""
            val hasPlugin = pluginValue.isNotBlank()
            val note = when {
                hasPlugin -> "Link ss memakai plugin SIP003 — plugin tidak " +
                    "didukung engine — CONNECT akan gagal jujur sampai plugin dihapus."
                password.isBlank() ->
                    "Link ss terbaca tapi password kosong — lengkapi manual sebelum CONNECT."
                else -> ""
            }
            val config = LuwakConfig(
                name = name.ifBlank { host },
                mode = TunnelMode.SHADOWSOCKS,
                serverHost = host,
                serverPort = port,
                v2rayProtocol = V2RayProtocol.SHADOWSOCKS,
                v2rayTransport = V2RayTransport.RAW,
                v2rayTls = false,
                v2rayPassword = password,
                v2rayMethod = method.ifBlank { "aes-128-gcm" },
                ssPlugin = pluginValue,
                sourceFormat = ConfigFormat.URI_LINK,
                sourceFileName = fileName,
                importNote = note
            )
            return ImportResult.Success(config, note)
        }

        // ---------- ssh://user:pass@host:port ----------

        private fun parseSsh(fileName: String, uri: String): ImportResult {
            val parts = splitUri(uri, "ssh://", defaultPort = 22)
                ?: return failure(fileName, "ssh://", "tidak ada host server setelah '@'")
            if (parts.host.isBlank()) return failure(fileName, "ssh://", "host server kosong")
            if (parts.port !in 1..65535) {
                return failure(fileName, "ssh://", "port ${parts.port} di luar 1-65535")
            }
            val userInfo = parts.userInfo
            val username = pctDecode(userInfo.substringBefore(':'))
            val password = pctDecode(userInfo.substringAfter(':', ""))
            val note = if (username.isBlank() || password.isBlank()) {
                "Link ssh terbaca tapi username/password belum lengkap — " +
                    "lengkapi manual sebelum CONNECT."
            } else {
                ""
            }
            val config = LuwakConfig(
                name = parts.name.ifBlank { parts.host },
                mode = TunnelMode.SSH_DIRECT,
                serverHost = parts.host,
                serverPort = parts.port,
                sshUsername = username,
                sshPassword = password,
                sourceFormat = ConfigFormat.URI_LINK,
                sourceFileName = fileName,
                importNote = note
            )
            return ImportResult.Success(config, note)
        }

        // ---------- hysteria2:// / hy2:// ----------

        /**
         * hysteria2://auth@host:port/?sni=&insecure=1&
         * obfs=salamander&obfs-password=&pinSHA256=&upmbps=&
         * downmbps=#nama
         *
         * - Auth = userinfo utuh setelah percent-decode:
         *   "user:pass" tetap "user:pass" (auth Hysteria2
         *   memang satu string; server userpass mencocokkan
         *   persis bentuk itu). Tanpa '@', auth diambil dari
         *   query auth= bila ada.
         * - Port bisa range hopping host:20000-30000:
         *   serverPort = awal range, hysteriaPortRange =
         *   "20000-30000". Query mport=/ports= (dipakai
         *   beberapa client) juga dibaca sebagai range bila
         *   authority port-nya tunggal.
         * - Query key tidak peka huruf besar/kecil
         *   (pinSHA256 == pinsha256).
         */
        private fun parseHysteria(
            fileName: String,
            uri: String,
            scheme: String
        ): ImportResult {
            val rest = uri.substring(scheme.length)
            val name = pctDecode(rest.substringAfter('#', ""))
            val main = rest.substringBefore('#')
            val queryText = main.substringAfter('?', "")
            // Path "/" di belakang authority (host:443/?...)
            // bukan bagian host/port.
            val authority = main.substringBefore('?').substringBefore('/')
            val query = mutableMapOf<String, String>()
            for (pair in queryText.split('&')) {
                if (pair.isBlank()) continue
                val key = pctDecode(pair.substringBefore('=')).lowercase()
                val value = pctDecode(pair.substringAfter('=', ""))
                if (key.isNotEmpty()) query[key] = value
            }

            val userInfo: String
            val hostPort: String
            if ('@' in authority) {
                userInfo = authority.substringBeforeLast('@')
                hostPort = authority.substringAfterLast('@')
            } else {
                userInfo = ""
                hostPort = authority
            }
            val auth = pctDecode(userInfo).ifBlank { query["auth"] ?: "" }

            // Host/port/range: "[ipv6]:port", "host:port",
            // "host:awal-akhir", atau "host" (port 443).
            val host: String
            val portPart: String
            if (hostPort.startsWith("[")) {
                val close = hostPort.indexOf(']')
                if (close <= 0) {
                    return failure(fileName, scheme, "host IPv6 tidak tertutup ']'")
                }
                host = hostPort.substring(1, close)
                portPart = hostPort.substring(close + 1).removePrefix(":")
            } else {
                val colon = hostPort.lastIndexOf(':')
                if (colon <= 0) {
                    host = pctDecode(hostPort)
                    portPart = ""
                } else {
                    host = pctDecode(hostPort.substring(0, colon))
                    portPart = hostPort.substring(colon + 1)
                }
            }
            if (host.isBlank()) return failure(fileName, scheme, "host server kosong")

            var port = 443
            var portRange = ""
            if (portPart.isNotBlank()) {
                val range = parsePortRange(portPart)
                val single = portPart.toIntOrNull()
                when {
                    range != null -> {
                        port = range.first
                        portRange = "${range.first}-${range.second}"
                    }
                    single != null -> port = single
                    '-' in portPart -> return failure(
                        fileName, scheme,
                        "range port hopping '$portPart' tidak valid " +
                            "(format: awal-akhir, mis. 20000-30000, " +
                            "keduanya 1-65535 dan awal <= akhir)"
                    )
                    else -> return failure(
                        fileName, scheme, "port '$portPart' bukan angka"
                    )
                }
            }
            if (port !in 1..65535) {
                return failure(fileName, scheme, "port $port di luar 1-65535")
            }
            // Range dari query (mport/ports/portRange) hanya
            // kalau authority tidak membawa range sendiri.
            if (portRange.isBlank()) {
                val queryRangeText = query["mport"] ?: query["ports"]
                    ?: query["portrange"] ?: ""
                if (queryRangeText.isNotBlank()) {
                    val range = parsePortRange(queryRangeText.trim())
                        ?: return failure(
                            fileName, scheme,
                            "range port hopping '$queryRangeText' tidak valid " +
                                "(format: awal-akhir, mis. 20000-30000)"
                        )
                    portRange = "${range.first}-${range.second}"
                    if (portPart.isBlank()) port = range.first
                }
            }

            val obfsType = (query["obfs"] ?: "").trim().lowercase()
                .let { if (it == "none") "" else it }
            val obfsPassword = query["obfs-password"]
                ?: query["obfs_password"] ?: query["obfspassword"] ?: ""
            val insecure = (query["insecure"] ?: query["allowinsecure"] ?: "")
                .trim().lowercase() in setOf("1", "true", "yes", "on")
            val notes = mutableListOf<String>()
            if (auth.isBlank()) {
                notes.add(
                    "Link hysteria2 terbaca tapi auth kosong — " +
                        "lengkapi manual sebelum CONNECT."
                )
            }
            if (obfsType.isNotBlank() && obfsPassword.isBlank()) {
                notes.add(
                    "Link hysteria2 memakai obfs $obfsType tapi " +
                        "obfs-password kosong — lengkapi manual sebelum CONNECT."
                )
            }
            if (obfsType.isNotBlank() && obfsType !in setOf("salamander", "gecko")) {
                notes.add(
                    "Tipe obfs '$obfsType' tidak dikenal (yang dikenal: " +
                        "salamander, gecko) — CONNECT mungkin gagal jujur."
                )
            }
            val note = notes.joinToString(" ")
            val config = LuwakConfig(
                name = name.ifBlank { host },
                mode = TunnelMode.HYSTERIA2,
                serverHost = host,
                serverPort = port,
                sni = query["sni"] ?: query["peer"] ?: "",
                v2rayProtocol = V2RayProtocol.HYSTERIA2,
                v2rayTransport = V2RayTransport.RAW,
                v2rayTls = true,
                // Auth juga ditulis ke v2rayPassword: engine
                // membaca hysteriaAuth, fallback v2rayPassword,
                // dan editor lama menampilkan field itu.
                v2rayPassword = auth,
                hysteriaAuth = auth,
                hysteriaObfsType = obfsType,
                hysteriaObfsPassword = obfsPassword,
                hysteriaInsecure = insecure,
                hysteriaUpMbps = parseMbps(query["upmbps"] ?: query["up"]),
                hysteriaDownMbps = parseMbps(query["downmbps"] ?: query["down"]),
                hysteriaPortRange = portRange,
                hysteriaPinSha256 = query["pinsha256"] ?: "",
                sourceFormat = ConfigFormat.URI_LINK,
                sourceFileName = fileName,
                importNote = note
            )
            return ImportResult.Success(config, note)
        }

        /** "20000-30000" -> (20000, 30000); null kalau tidak valid. */
        private fun parsePortRange(text: String): Pair<Int, Int>? {
            val parts = text.split('-')
            if (parts.size != 2) return null
            val start = parts[0].trim().toIntOrNull() ?: return null
            val end = parts[1].trim().toIntOrNull() ?: return null
            if (start !in 1..65535 || end !in 1..65535 || start > end) {
                return null
            }
            return start to end
        }

        /** Mbps dari query: angka depan saja; kosong/salah -> 0 (auto BBR). */
        private fun parseMbps(text: String?): Int =
            text?.trim()?.takeWhile { it.isDigit() }?.toIntOrNull() ?: 0

        // ---------- pembantu ----------

        private data class UriParts(
            val userInfo: String,
            val host: String,
            val port: Int,
            val query: Map<String, String>,
            val name: String
        )

        /**
         * Pecah "scheme://userinfo@host:port?query#nama".
         * Host IPv6 dalam [kurung] didukung. Null kalau
         * tidak ada '@' (userinfo wajib untuk format ini).
         */
        private fun splitUri(uri: String, scheme: String, defaultPort: Int = 443): UriParts? {
            val rest = uri.substring(scheme.length)
            val name = pctDecode(rest.substringAfter('#', ""))
            val main = rest.substringBefore('#')
            val queryText = main.substringAfter('?', "")
            val authority = main.substringBefore('?')
            if ('@' !in authority) return null
            val userInfo = authority.substringBeforeLast('@')
            val hostPort = authority.substringAfterLast('@')
            val (host, port) = splitHostPortStrict(hostPort, defaultPort)
            val query = mutableMapOf<String, String>()
            for (pair in queryText.split('&')) {
                if (pair.isBlank()) continue
                val key = pctDecode(pair.substringBefore('='))
                val value = pctDecode(pair.substringAfter('=', ""))
                if (key.isNotEmpty()) query[key] = value
            }
            return UriParts(userInfo, host, port, query, name)
        }

        /** "host:port" / "[ipv6]:port" / "host" (port default). */
        private fun splitHostPortStrict(
            text: String,
            defaultPort: Int = 8388
        ): Pair<String, Int> {
            val trimmed = text.trim().substringBefore('/')
            if (trimmed.startsWith("[")) {
                val close = trimmed.indexOf(']')
                if (close > 0) {
                    val host = trimmed.substring(1, close)
                    val port = trimmed.substring(close + 1)
                        .removePrefix(":").toIntOrNull() ?: defaultPort
                    return host to port
                }
            }
            val colon = trimmed.lastIndexOf(':')
            if (colon <= 0) return pctDecode(trimmed) to defaultPort
            val port = trimmed.substring(colon + 1).toIntOrNull()
                ?: return pctDecode(trimmed) to defaultPort
            return pctDecode(trimmed.substring(0, colon)) to port
        }

        private fun transportOf(raw: String): V2RayTransport =
            when (raw.trim().lowercase()) {
                "ws", "websocket" -> V2RayTransport.WEBSOCKET
                "grpc" -> V2RayTransport.GRPC
                "httpupgrade", "http-upgrade" -> V2RayTransport.HTTP_UPGRADE
                "xhttp", "splithttp" -> V2RayTransport.XHTTP
                "kcp", "mkcp" -> V2RayTransport.MKCP
                // tcp/raw/quic/h2/http: quic & h2 tidak punya
                // chip sendiri; RAW/HTTP_UPGRADE terdekat.
                "h2", "http" -> V2RayTransport.HTTP_UPGRADE
                else -> V2RayTransport.RAW
            }

        /** Decode %XX UTF-8; '+' dibiarkan apa adanya. */
        fun pctDecode(text: String): String {
            if ('%' !in text) return text
            val bytes = mutableListOf<Byte>()
            var i = 0
            while (i < text.length) {
                val c = text[i]
                if (c == '%' && i + 2 < text.length) {
                    val hex = text.substring(i + 1, i + 3).toIntOrNull(16)
                    if (hex != null) {
                        bytes.add(hex.toByte())
                        i += 3
                        continue
                    }
                }
                for (b in c.toString().encodeToByteArray()) bytes.add(b)
                i++
            }
            return bytes.toByteArray().decodeToString()
        }

        private fun failure(fileName: String, scheme: String, cause: String) =
            ImportResult.Failure(
                fileName,
                "Link $scheme tidak bisa diimpor: $cause. " +
                    "Pastikan link tersalin utuh dari sumbernya, atau isi manual di Config."
            )
    }
}
