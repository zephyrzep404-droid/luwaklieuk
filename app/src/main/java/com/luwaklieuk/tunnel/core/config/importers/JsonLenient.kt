package com.luwaklieuk.tunnel.core.config.importers

import android.util.Base64
import org.json.JSONArray
import org.json.JSONObject

/**
 * Pembaca JSON lenient bersama untuk importer config luar
 * (.dark/.hc/.oc/.ehi-JSON). Format app lain tidak punya
 * skema terbuka yang terverifikasi penuh, jadi field dicari
 * lewat daftar alias di object utama + object bersarang
 * (beberapa varian membungkus config di "config"/"ssh"/
 * "sshTunnelConfig"/"v2rayConfig" dst).
 *
 * Aturan jujur: helper ini hanya MEMBACA yang terbaca.
 * encryptedLockedConfig tidak pernah di-parse sebagai akun
 * atau field apa pun.
 */
internal object JsonLenient {

    private val ACCOUNT_KEYS = setOf(
        "host", "server", "address", "endpoint", "sshserver",
        "serveraddress", "udpserver", "config", "account",
        "sshaccount", "udpaccount", "sshfield"
    )

    /** Object bersarang satu tingkat di dalam [json]. */
    fun nestedObjects(json: JSONObject): List<JSONObject> {
        val result = mutableListOf<JSONObject>()
        val keys = json.keys()
        while (keys.hasNext()) {
            val value = json.opt(keys.next())
            if (value is JSONObject) result.add(value)
        }
        return result
    }

    /**
     * Kandidat object: utama, bersarang 1 tingkat, lalu 2
     * tingkat (mis. sshTunnelConfig.injectConfig).
     */
    fun flatten(json: JSONObject): List<JSONObject> {
        val level1 = nestedObjects(json)
        return listOf(json) + level1 + level1.flatMap { nestedObjects(it) }
    }

    /**
     * Gabungan semua object kandidat jadi satu JSONObject
     * (yang lebih dalam menimpa yang luar) supaya parser
     * satu-object seperti V2RayImportKeys bisa membaca field
     * yang tersebar di sub-config. encryptedLockedConfig
     * SENGAJA tidak ikut.
     */
    fun merge(objects: List<JSONObject>): JSONObject {
        val merged = JSONObject()
        for (obj in objects) {
            val keys = obj.keys()
            while (keys.hasNext()) {
                val key = keys.next()
                if (key == "encryptedLockedConfig") continue
                val value = obj.opt(key)
                if (value is JSONObject || value is JSONArray) continue
                merged.put(key, value)
            }
        }
        return merged
    }

    /** Normalisasi nama key: huruf kecil, tanpa _/- /spasi. */
    fun normalizedKey(key: String): String =
        key.lowercase().filter { it.isLetterOrDigit() }

    /**
     * Nilai untuk [key] di [obj]: exact-match dulu, lalu
     * fallback nama ternormalisasi (Host/SERVER_PORT/
     * remote-proxy terbaca seperti host/serverPort/
     * remoteProxy). Exact selalu menang supaya key yang
     * hanya beda huruf besar tidak saling membajak.
     */
    fun optNormalized(obj: JSONObject, key: String): Any? {
        if (obj.has(key)) return obj.opt(key)
        val wanted = normalizedKey(key)
        val keys = obj.keys()
        while (keys.hasNext()) {
            val candidate = keys.next()
            if (normalizedKey(candidate) == wanted) {
                return obj.opt(candidate)
            }
        }
        return null
    }

    fun hasNormalized(objects: List<JSONObject>, vararg keys: String): Boolean =
        keys.any { key ->
            objects.any { obj ->
                val value = optNormalized(obj, key)
                value != null && value != JSONObject.NULL &&
                    value.toString().trim().isNotEmpty()
            }
        }

    /**
     * String pertama tidak kosong untuk salah satu [keys]:
     * tiap alias (paling spesifik dulu), lalu tiap object.
     * Nilai angka/boolean diubah jadi string; object/array
     * dan "null" dilewati. Nama key toleran huruf besar/
     * underscore (lihat [optNormalized]).
     */
    fun firstString(objects: List<JSONObject>, vararg keys: String): String {
        for (key in keys) {
            for (obj in objects) {
                val value = optNormalized(obj, key) ?: continue
                if (value is JSONObject || value is JSONArray) continue
                if (value == JSONObject.NULL) continue
                val text = value.toString().trim()
                if (text.isNotEmpty() && text != "null") return text
            }
        }
        return ""
    }

    /** Seperti [firstString] tapi port/angka: Number atau string angka. */
    fun firstInt(objects: List<JSONObject>, default: Int, vararg keys: String): Int {
        for (key in keys) {
            for (obj in objects) {
                val value = optNormalized(obj, key) ?: continue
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

    /** Long lenient (epoch expiry), 0 kalau tidak terbaca. */
    fun firstLong(objects: List<JSONObject>, vararg keys: String): Long {
        for (key in keys) {
            for (obj in objects) {
                val value = optNormalized(obj, key) ?: continue
                val parsed = when (value) {
                    is Number -> value.toLong()
                    is String -> value.trim().toLongOrNull()
                    else -> null
                }
                if (parsed != null && parsed != 0L) return parsed
            }
        }
        return 0L
    }

    /**
     * Boolean lenient: boolean asli, angka 1/0, atau string
     * "true"/"1"/"yes"/"on" (dan lawannya). Null kalau tidak
     * ada key yang terbaca.
     */
    fun firstBoolean(objects: List<JSONObject>, vararg keys: String): Boolean? {
        for (key in keys) {
            for (obj in objects) {
                val value = optNormalized(obj, key) ?: continue
                val parsed = when (value) {
                    is Boolean -> value
                    is Number -> value.toInt() != 0
                    is String -> when (value.trim().lowercase()) {
                        "true", "1", "yes", "on" -> true
                        "false", "0", "no", "off", "" -> false
                        else -> null
                    }
                    else -> null
                }
                if (parsed != null) return parsed
            }
        }
        return null
    }

    data class CombinedAccount(
        val host: String,
        /** Port tunggal, atau awal range bila [portRange] ada. */
        val port: Int,
        val username: String,
        val password: String,
        /**
         * Range port "awal-akhir": bentuk khas akun UDP
         * Custom lama. Mode itu sudah dihapus — pemanggil
         * WAJIB menolak konfig ber-range ini jelas
         * (RemovedModeException), bukan mengimpornya
         * sebagai SSH port awal range.
         */
        val portRange: String = ""
    )

    /** Range port "awal-akhir" valid, selain itu null. */
    private fun parsePortRange(text: String): Pair<Int, Int>? {
        val compact = text.trim().replace(" ", "")
        val match = Regex("""^(\d{1,5})[-:](\d{1,5})$""")
            .matchEntire(compact) ?: return null
        val start = match.groupValues[1].toIntOrNull() ?: return null
        val end = match.groupValues[2].toIntOrNull() ?: return null
        if (start !in 1..65535 || end !in 1..65535 || start > end) {
            return null
        }
        return start to end
    }

    /**
     * Parse satu baris akun gabungan
     * `host:port@username:password` atau bentuk range lama
     * `host:1-65535@username:password` (akun UDP Custom,
     * mode terhapus — hasil ber-[CombinedAccount.portRange]
     * hanya untuk dideteksi lalu ditolak pemanggil).
     * Host boleh hostname/IP tanpa spasi (IPv6 polos tanpa
     * kurung juga terbaca karena pemisah port diambil dari
     * ':' terakhir sebelum '@'). Username tidak boleh kosong
     * / mengandung '@'/spasi; password boleh mengandung ':'
     * dan '@' (diambil utuh sesudah ':' pertama) tapi tidak
     * boleh kosong; di teks polos password juga tidak boleh
     * berspasi (spasi memutus akun di baris teks), sedangkan
     * nilai string JSON boleh membawa spasi di password
     * ([allowWhitespaceInPassword] — perilaku lama akun
     * gabungan SSH di JSON dipertahankan). Null kalau bukan
     * bentuk itu — teks bebas/payload tidak boleh salah
     * dikenali akun.
     */
    fun parseAccountLine(
        line: String,
        allowWhitespaceInPassword: Boolean = false
    ): CombinedAccount? {
        val text = line.trim()
        if (text.isEmpty()) return null
        if (!allowWhitespaceInPassword &&
            text.any { it.isWhitespace() }
        ) {
            return null
        }
        val at = text.indexOf('@')
        if (at <= 0 || at == text.length - 1) return null
        val hostPort = text.substring(0, at)
        val credentials = text.substring(at + 1)
        val username = credentials.substringBefore(':')
        val password = credentials.substringAfter(':', "")
        if (username.isBlank() ||
            username.any { it.isWhitespace() } ||
            '@' in username || password.isBlank()
        ) {
            return null
        }
        val colon = hostPort.lastIndexOf(':')
        if (colon <= 0 || colon == hostPort.length - 1) return null
        val host = hostPort.substring(0, colon).trim()
            .removePrefix("[").removeSuffix("]")
        if (host.isBlank() || host.any { it.isWhitespace() }) return null
        val portPart = hostPort.substring(colon + 1)
        val range = parsePortRange(portPart)
        if (range != null) {
            return CombinedAccount(
                host = host,
                port = range.first,
                username = username,
                password = password,
                portRange = "${range.first}-${range.second}"
            )
        }
        if ('-' in portPart || ':' in portPart) return null
        val port = portPart.toIntOrNull() ?: return null
        if (port !in 1..65535) return null
        return CombinedAccount(
            host = host,
            port = port,
            username = username,
            password = password
        )
    }

    /**
     * Akun gabungan dalam satu string, dicari di nilai string
     * mana pun: "server:port@username:password" (SSH) atau
     * "server:1-65535@username:password" (akun UDP Custom
     * lama — terdeteksi supaya pemanggil menolaknya jelas).
     * Host yang mengandung spasi ditolak — itu payload/teks
     * bebas. encryptedLockedConfig tidak pernah di-parse.
     */
    fun findCombinedAccount(objects: List<JSONObject>): CombinedAccount? {
        for (obj in objects) {
            val keys = obj.keys()
            while (keys.hasNext()) {
                val key = keys.next()
                if (key == "encryptedLockedConfig") continue
                // Hanya key mirip akun/server: string bebas di
                // note/message/payload tidak boleh membajak mode.
                val normalized = normalizedKey(key)
                if (normalized !in ACCOUNT_KEYS &&
                    !normalized.contains("account") &&
                    !normalized.contains("server") &&
                    !normalized.contains("host")
                ) {
                    continue
                }
                val value = obj.opt(key)
                if (value !is String) continue
                val account = parseAccountLine(
                    value,
                    allowWhitespaceInPassword = true
                ) ?: continue
                return account
            }
        }
        return null
    }

    /**
     * Decode Base64 lenient: alfabet standar maupun URL-safe,
     * padding boleh hilang, whitespace diabaikan. Null kalau
     * bukan Base64 yang valid.
     */
    fun decodeBase64(text: String): ByteArray? {
        val normalized = text.trim()
            .replace('-', '+').replace('_', '/')
            .filter { !it.isWhitespace() }
        if (normalized.isEmpty()) return null
        // Panjang %4 == 1 tidak pernah valid untuk Base64.
        if (normalized.length % 4 == 1) return null
        val padded = normalized + "=".repeat((4 - normalized.length % 4) % 4)
        return try {
            Base64.decode(padded, Base64.DEFAULT)
        } catch (e: Exception) {
            null
        }
    }

    /** Base64 -> teks UTF-8, null kalau gagal / bukan teks terbaca. */
    fun decodeBase64Text(text: String): String? {
        val bytes = decodeBase64(text) ?: return null
        val decoded = bytes.decodeToString()
        // Tolak hasil biner acak: hampir semua karakter harus
        // bisa dicetak / whitespace biasa.
        val printable = decoded.count { it == '\n' || it == '\r' || it == '\t' || it.code >= 32 }
        return if (decoded.isNotEmpty() && printable * 10 >= decoded.length * 9) decoded else null
    }

    /**
     * YAML sangat sederhana -> JSONObject rata: baris
     * "key: value" (indentasi diabaikan, nesting diratakan),
     * komentar # dan item list "- " dilewati, kutip tunggal/
     * ganda di ujung value dilepas. Cukup untuk config
     * YAML datar; YAML rumit (anchor, multiline) tidak
     * didukung dan akan gagal jujur di importer.
     * Null kalau tidak ada satu pun pasangan key:value.
     */
    fun parseSimpleYaml(text: String): JSONObject? {
        val result = JSONObject()
        var found = false
        for (rawLine in text.lineSequence()) {
            val line = rawLine.trim()
            if (line.isEmpty() || line.startsWith("#") || line == "---") continue
            if (line.startsWith("- ")) continue
            val colon = line.indexOf(':')
            if (colon <= 0) continue
            val key = line.substring(0, colon).trim()
                .trim('"', '\'')
            // Key YAML config tidak mengandung spasi; baris
            // payload/teks bebas yang kebetulan ada ':' dilewati.
            if (key.isEmpty() || key.any { it.isWhitespace() }) continue
            var value = line.substring(colon + 1).trim()
            // Komentar di ujung value tanpa kutip.
            if (!value.startsWith("\"") && !value.startsWith("'")) {
                val hash = value.indexOf(" #")
                if (hash >= 0) value = value.substring(0, hash).trim()
            }
            value = value.trim('"', '\'')
            if (value.isEmpty()) continue // key induk nesting
            val asInt = value.toIntOrNull()
            val asBool = when (value.lowercase()) {
                "true" -> true
                "false" -> false
                else -> null
            }
            when {
                asInt != null -> result.put(key, asInt)
                asBool != null -> result.put(key, asBool)
                else -> result.put(key, value)
            }
            found = true
        }
        return if (found) result else null
    }

    /** Pisah "host:port" (proxy string); port 0 kalau tidak ada. */
    fun splitHostPort(text: String): Pair<String, Int> {
        val trimmed = text.trim()
            .removePrefix("http://").removePrefix("https://")
            .substringBefore('/')
        if (trimmed.startsWith("[")) {
            val close = trimmed.indexOf(']')
            if (close > 0) {
                val host = trimmed.substring(1, close)
                val rest = trimmed.substring(close + 1)
                val port = if (rest.startsWith(":")) {
                    rest.substring(1).toIntOrNull() ?: 0
                } else {
                    0
                }
                return host to port
            }
        }
        val colon = trimmed.lastIndexOf(':')
        if (colon <= 0) return trimmed to 0
        val port = trimmed.substring(colon + 1).toIntOrNull()
            ?: return trimmed to 0
        // IPv6 tanpa kurung punya banyak ':' — jangan potong
        // segmen terakhirnya sebagai port.
        if (trimmed.count { it == ':' } > 1) return trimmed to 0
        return trimmed.substring(0, colon) to port
    }

    data class ProxyEndpoint(
        val host: String,
        val port: Int,
        val username: String = "",
        val password: String = "",
        /** Skema bukan HTTP (mis. socks5) — tidak didukung CONNECT. */
        val unsupportedScheme: String = ""
    )

    /**
     * Parse string remote proxy lintas app:
     * "host:port", "http://user:pass@host:port",
     * "user:pass@host:port", "[ipv6]:port". Userinfo
     * di-percent-decode. Skema socks4/socks5 ditandai
     * [ProxyEndpoint.unsupportedScheme] — pemanggil wajib
     * mencatatnya, bukan diam-diam memperlakukan HTTP.
     */
    fun parseProxy(text: String): ProxyEndpoint {
        var rest = text.trim()
        var scheme = ""
        val schemeEnd = rest.indexOf("://")
        if (schemeEnd > 0) {
            scheme = rest.substring(0, schemeEnd).lowercase()
            rest = rest.substring(schemeEnd + 3)
        }
        rest = rest.substringBefore('/')
        var username = ""
        var password = ""
        val at = rest.lastIndexOf('@')
        if (at > 0) {
            val userinfo = rest.substring(0, at)
            rest = rest.substring(at + 1)
            val colon = userinfo.indexOf(':')
            if (colon >= 0) {
                username = percentDecode(userinfo.substring(0, colon))
                password = percentDecode(userinfo.substring(colon + 1))
            } else {
                username = percentDecode(userinfo)
            }
        }
        val (host, port) = splitHostPort(rest)
        return ProxyEndpoint(
            host = host,
            port = port,
            username = username,
            password = password,
            unsupportedScheme = if (
                scheme.isNotEmpty() && scheme != "http" && scheme != "https"
            ) {
                scheme
            } else {
                ""
            }
        )
    }

    /** Percent-decode UTF-8 sederhana; '+' tetap '+' (bukan spasi). */
    fun percentDecode(text: String): String {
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
            c.toString().toByteArray(Charsets.UTF_8)
                .forEach { bytes.add(it) }
            i++
        }
        return bytes.toByteArray().decodeToString()
    }

    /** IP literal IPv4/IPv6 (bukan hostname). */
    fun isIpLiteral(value: String): Boolean {
        val text = value.trim().removePrefix("[").removeSuffix("]")
        if (text.isEmpty()) return false
        if (':' in text) {
            return text.all {
                it.isDigit() || it in 'a'..'f' || it in 'A'..'F' ||
                    it == ':' || it == '.'
            } && text.count { it == ':' } >= 2
        }
        val octets = text.split('.')
        return octets.size == 4 && octets.all { octet ->
            octet.isNotEmpty() && octet.length <= 3 &&
                octet.all { it.isDigit() } &&
                (octet.toIntOrNull() ?: -1) in 0..255
        }
    }

    /**
     * DNS dari config: hanya IP literal yang boleh masuk
     * addDnsServer. "8.8.8.8:53" dibersihkan port-nya;
     * hostname dikembalikan kosong supaya pemanggil mencatat
     * penolakan, bukan crash TUN.
     */
    fun validDns(value: String): String {
        val (host, _) = splitHostPort(value.trim())
        return if (isIpLiteral(host)) host else ""
    }

    /**
     * Epoch (detik atau ms) -> sisa hari, dengan pagar
     * kewajaran. Null bila nilai di luar rentang masuk akal
     * (bukan epoch expiry). Sudah lewat = 0.
     */
    fun expiryDaysFromEpoch(raw: Long): Int? {
        if (raw <= 0L) return null
        val millis = if (raw < 100_000_000_000L) raw * 1000L else raw
        val now = System.currentTimeMillis()
        val tenYears = 10L * 365 * 24 * 60 * 60 * 1000
        if (millis < now - tenYears || millis > now + tenYears) {
            return null
        }
        val diff = millis - now
        return if (diff <= 0) {
            0
        } else {
            ((diff + 86_399_999L) / 86_400_000L).toInt()
        }
    }
}
