package com.luwaklieuk.tunnel.core.config.importers

import android.util.Base64
import com.luwaklieuk.tunnel.core.config.UdpCustom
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

    /**
     * String pertama tidak kosong untuk salah satu [keys]:
     * tiap alias (paling spesifik dulu), lalu tiap object.
     * Nilai angka/boolean diubah jadi string; object/array
     * dan "null" dilewati.
     */
    fun firstString(objects: List<JSONObject>, vararg keys: String): String {
        for (key in keys) {
            for (obj in objects) {
                val value = obj.opt(key) ?: continue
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

    /**
     * Boolean lenient: boolean asli, angka 1/0, atau string
     * "true"/"1"/"yes"/"on" (dan lawannya). Null kalau tidak
     * ada key yang terbaca.
     */
    fun firstBoolean(objects: List<JSONObject>, vararg keys: String): Boolean? {
        for (key in keys) {
            for (obj in objects) {
                val value = obj.opt(key) ?: continue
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
        /** Range port UDP "awal-akhir" (akun UDP Custom). */
        val portRange: String = ""
    )

    /**
     * Akun gabungan dalam satu string, dicari di nilai string
     * mana pun: "server:port@username:password" (SSH) atau
     * "server:1-65535@username:password" (UDP Custom — range
     * port UDP, port = awal range). Host yang mengandung
     * spasi ditolak — itu payload/teks bebas.
     * encryptedLockedConfig tidak pernah di-parse.
     */
    fun findCombinedAccount(objects: List<JSONObject>): CombinedAccount? {
        for (obj in objects) {
            val keys = obj.keys()
            while (keys.hasNext()) {
                val key = keys.next()
                if (key == "encryptedLockedConfig") continue
                val value = obj.opt(key)
                if (value !is String) continue
                val account = UdpCustom.parseAccountLine(
                    value,
                    allowWhitespaceInPassword = true
                )
                    ?: continue
                return CombinedAccount(
                    host = account.host,
                    port = account.port,
                    username = account.username,
                    password = account.password,
                    portRange = account.portRange
                )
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
        val colon = trimmed.lastIndexOf(':')
        if (colon <= 0) return trimmed to 0
        val port = trimmed.substring(colon + 1).toIntOrNull() ?: return trimmed to 0
        return trimmed.substring(0, colon) to port
    }
}
