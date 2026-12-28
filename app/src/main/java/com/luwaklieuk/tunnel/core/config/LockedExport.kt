package com.luwaklieuk.tunnel.core.config

import android.util.Base64
import org.json.JSONObject
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.Mac
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/**
 * Ekspor .lwk terkunci kata sandi (0.1.48, mock penjual
 * disetujui user). Field yang dipilih Tampil terbaca di
 * file; blob terenkripsi AES-256-GCM, kunci turunan kata
 * sandi (PBKDF2-HMAC-SHA256). Impor meminta kata sandi;
 * kata sandi salah = gagal jujur, tidak ada jalan pintas.
 * File .lwk polos lama tetap terbaca seperti biasa.
 *
 * Format v2 (0.1.100): marker 2, PBKDF2 600.000 iterasi,
 * kata sandi minimum 8, header+visible terikat AAD, dan
 * blob private berisi konfig UTUH yang otoritatif (visible
 * hanya salinan display, tidak di-merge) — masa berlaku/
 * nama/mode/promo Tampil tidak bisa diedit tanpa kata
 * sandi. File v2 tidak bisa dibuka app <=0.1.99 (marker
 * tidak dikenal, gagal jujur). Format v1 lama tetap bisa
 * diimpor apa adanya; visible v1 memang tidak
 * terautentikasi dan itu tidak bisa diperbaiki retroaktif.
 */
enum class ExportField(val label: String, val keys: List<String>) {
    NAME("Nama server", listOf("name")),
    MODE("Mode", listOf("mode")),
    HOST("Host", listOf("server_host")),
    PORT("Port", listOf("server_port")),
    USERNAME("Nama pengguna", listOf("ssh_username", "proxy_username")),
    PASSWORD("Kata sandi", listOf("ssh_password", "proxy_password")),
    PAYLOAD_SNI("Payload / SNI", listOf("payload", "sni")),
    PROMO("Teks promo", listOf("promo_html")),
    EXPIRY("Masa berlaku", listOf("expires_at_epoch_ms", "expired_in_days"))
}

object LockedExport {

    private const val MARKER = "luwaklieuk_locked"
    private const val VERSION = 2
    private const val ITERATIONS = 600_000
    private const val MIN_PASSWORD = 8
    // Batas iterasi impor (anti DoS file jahat): file legit
    // v1 selalu 120.000, v2 selalu >= 600.000. Di luar
    // rentang ditolak SEBELUM derivasi, bukan di-clamp.
    private const val MIN_ITERATIONS_V1 = 10_000
    private const val MAX_ITERATIONS = 2_000_000

    fun isLocked(bytes: ByteArray): Boolean =
        version(bytes) != null

    /**
     * Versi format terkunci (1 atau 2), null bila bukan
     * file terkunci. Pemanggil impor memakainya untuk
     * memperingatkan format v1 lama: field Tampil v1 tidak
     * terikat AAD kata sandi (lihat catatan format di atas),
     * jadi nama/mode/host/masa berlaku/promo Tampil bisa
     * diubah tanpa kata sandi dan hasil unlock v1 me-merge
     * visible apa adanya. V2 tidak punya masalah itu.
     */
    fun version(bytes: ByteArray): Int? = runCatching {
        JSONObject(bytes.decodeToString())
            .optInt(MARKER, 0)
            .takeIf { it in 1..3 }
    }.getOrNull()

    /** Info terbaca tanpa kata sandi (untuk dialog impor). */
    fun visibleInfo(bytes: ByteArray): JSONObject? = runCatching {
        JSONObject(bytes.decodeToString()).optJSONObject("visible")
    }.getOrNull()

    fun toLockedJson(
        config: LuwakConfig,
        password: String,
        visibleFields: Set<ExportField>
    ): String {
        require(password.trim().length >= MIN_PASSWORD) {
            "Kata sandi ekspor terkunci minimal $MIN_PASSWORD karakter."
        }
        val full = ConfigExporter.toJsonObject(config)
        val visibleKeys = visibleFields.flatMap { it.keys }.toSet()
        val visible = JSONObject()
        val keys = full.keys()
        while (keys.hasNext()) {
            val key = keys.next()
            if (key in visibleKeys) {
                visible.put(key, full.get(key))
            }
        }
        val random = SecureRandom()
        val salt = ByteArray(16).also { random.nextBytes(it) }
        val iv = ByteArray(12).also { random.nextBytes(it) }
        val saltB64 = Base64.encodeToString(salt, Base64.NO_WRAP)
        val ivB64 = Base64.encodeToString(iv, Base64.NO_WRAP)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(
            Cipher.ENCRYPT_MODE,
            deriveKey(password, salt),
            GCMParameterSpec(128, iv)
        )
        cipher.updateAAD(
            aad(VERSION, ITERATIONS, saltB64, ivB64, visible)
        )
        // Blob = konfig UTUH (v2): hasil unlock hanya dari
        // blob, visible tidak di-merge — edit visible tanpa
        // kata sandi tidak mengubah apa pun (dan AAD membuat
        // unlock-nya gagal sekalian).
        val cipherText = cipher.doFinal(
            full.toString().toByteArray(Charsets.UTF_8)
        )
        return JSONObject()
            .put(MARKER, VERSION)
            .put("kdf", "PBKDF2WithHmacSHA256")
            .put("iterations", ITERATIONS)
            .put("salt", saltB64)
            .put("iv", ivB64)
            .put("visible", visible)
            .put(
                "private",
                Base64.encodeToString(cipherText, Base64.NO_WRAP)
            )
            .toString(2)
    }


    /** Server kunci bawaan (Worker milik pembuat app). */
    const val DEFAULT_KEY_SERVER =
        "https://luwaklieuk-kunci.zephyrzep404.workers.dev"

    /** Info server v3: (config_id, alamat server) atau null. */
    fun serverInfo(bytes: ByteArray): Pair<String, String>? =
        runCatching {
            val root = JSONObject(bytes.decodeToString())
            if (root.optInt(MARKER, 0) != 3) return@runCatching null
            val id = root.getString("config_id")
            val server = root.getString("key_server")
            require(id.matches(Regex("[0-9a-f]{32,64}")))
            require(server.startsWith("https://"))
            id to server
        }.getOrNull()

    fun newConfigId(): String {
        val b = ByteArray(16).also { SecureRandom().nextBytes(it) }
        return b.joinToString("") { "%02x".format(it) }
    }

    /**
     * Format v3 terkunci server (0.3.8): kunci AES =
     * HMAC-SHA256(kunci turunan server, kunci kata sandi
     * PBKDF2). Kunci turunan server tidak ikut di file/APK;
     * tanpa server + kata sandi file tidak terbuka offline.
     * Bukan jaminan mutlak: pemegang kata sandi dengan app
     * sah tetap bisa memakai konfig.
     */
    fun toLockedJsonV3(
        config: LuwakConfig,
        password: String,
        visibleFields: Set<ExportField>,
        configId: String,
        keyServer: String,
        serverKey: ByteArray
    ): String {
        require(password.trim().length >= MIN_PASSWORD) {
            "Kata sandi ekspor terkunci minimal $MIN_PASSWORD karakter."
        }
        require(serverKey.size == 32) { "Kunci server tidak valid." }
        val full = ConfigExporter.toJsonObject(config)
        val visibleKeys = visibleFields.flatMap { it.keys }.toSet()
        val visible = JSONObject()
        val keys = full.keys()
        while (keys.hasNext()) {
            val key = keys.next()
            if (key in visibleKeys) visible.put(key, full.get(key))
        }
        val random = SecureRandom()
        val salt = ByteArray(16).also { random.nextBytes(it) }
        val iv = ByteArray(12).also { random.nextBytes(it) }
        val saltB64 = Base64.encodeToString(salt, Base64.NO_WRAP)
        val ivB64 = Base64.encodeToString(iv, Base64.NO_WRAP)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(
            Cipher.ENCRYPT_MODE,
            combinedKey(password, salt, ITERATIONS, serverKey),
            GCMParameterSpec(128, iv)
        )
        cipher.updateAAD(
            aadV3(configId, keyServer, ITERATIONS, saltB64, ivB64, visible)
        )
        val cipherText = cipher.doFinal(
            full.toString().toByteArray(Charsets.UTF_8)
        )
        return JSONObject()
            .put(MARKER, 3)
            .put("config_id", configId)
            .put("key_server", keyServer)
            .put("kdf", "PBKDF2WithHmacSHA256+server")
            .put("iterations", ITERATIONS)
            .put("salt", saltB64)
            .put("iv", ivB64)
            .put("visible", visible)
            .put("private", Base64.encodeToString(cipherText, Base64.NO_WRAP))
            .toString(2)
    }

    fun unlockV3(
        bytes: ByteArray,
        password: String,
        serverKey: ByteArray
    ): ByteArray? {
        unlockV3Exact(bytes, password, serverKey)?.let { return it }
        val trimmed = password.trim()
        return if (trimmed != password) {
            unlockV3Exact(bytes, trimmed, serverKey)
        } else null
    }

    private fun unlockV3Exact(
        bytes: ByteArray,
        password: String,
        serverKey: ByteArray
    ): ByteArray? = runCatching {
        require(serverKey.size == 32)
        val root = JSONObject(bytes.decodeToString())
        require(root.optInt(MARKER, 0) == 3)
        val configId = root.getString("config_id")
        val keyServer = root.getString("key_server")
        val iterations = root.optInt("iterations", 0)
        require(iterations in ITERATIONS..MAX_ITERATIONS)
        val saltB64 = root.getString("salt")
        val ivB64 = root.getString("iv")
        val salt = Base64.decode(saltB64, Base64.NO_WRAP)
        val iv = Base64.decode(ivB64, Base64.NO_WRAP)
        require(salt.size in 16..64)
        require(iv.size == 12)
        val cipherText = Base64.decode(root.getString("private"), Base64.NO_WRAP)
        require(cipherText.isNotEmpty())
        val visible = root.optJSONObject("visible") ?: JSONObject()
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(
            Cipher.DECRYPT_MODE,
            combinedKey(password, salt, iterations, serverKey),
            GCMParameterSpec(128, iv)
        )
        cipher.updateAAD(
            aadV3(configId, keyServer, iterations, saltB64, ivB64, visible)
        )
        JSONObject(cipher.doFinal(cipherText).decodeToString())
            .toString().toByteArray(Charsets.UTF_8)
    }.getOrNull()

    private fun combinedKey(
        password: String,
        salt: ByteArray,
        iterations: Int,
        serverKey: ByteArray
    ): SecretKeySpec {
        val pwKey = pbkdf2HmacSha256(
            password.toByteArray(Charsets.UTF_8), salt, iterations, 32
        )
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(SecretKeySpec(serverKey, "HmacSHA256"))
        return SecretKeySpec(mac.doFinal(pwKey), "AES")
    }

    private fun aadV3(
        configId: String,
        keyServer: String,
        iterations: Int,
        saltB64: String,
        ivB64: String,
        visible: JSONObject
    ): ByteArray {
        val base = aad(3, iterations, saltB64, ivB64, visible)
        return "luwaklieuk-locked-v3\u0000$configId\u0000$keyServer\u0000"
            .toByteArray(Charsets.UTF_8) + base
    }

    /**
     * AAD v2: header + visible kanonis. Kanonisasi tidak
     * mengandalkan urutan key JSONObject: key terurut, nilai
     * skalar bertanda tipe, angka integral dinormalisasi ke
     * Long (epoch ms terbaca Long saat parse). Visible
     * non-skalar ditolak.
     */
    private fun aad(
        version: Int,
        iterations: Int,
        saltB64: String,
        ivB64: String,
        visible: JSONObject
    ): ByteArray {
        val sb = StringBuilder()
        sb.append("luwaklieuk-locked-v2\u0000")
        sb.append(version).append('\u0000')
        sb.append("PBKDF2WithHmacSHA256\u0000")
        sb.append(iterations).append('\u0000')
        sb.append(saltB64).append('\u0000')
        sb.append(ivB64).append('\u0000')
        val keys = mutableListOf<String>()
        val it = visible.keys()
        while (it.hasNext()) keys += it.next()
        for (key in keys.sorted()) {
            val value = visible.get(key)
            sb.append(key.length).append(':').append(key)
            when (value) {
                is String ->
                    sb.append("s:").append(value.length)
                        .append(':').append(value)
                is Boolean -> sb.append("b:").append(value)
                is Number -> {
                    val d = value.toDouble()
                    if (d == d.toLong().toDouble()) {
                        sb.append("n:").append(d.toLong())
                    } else {
                        sb.append("n:").append(d)
                    }
                }
                else -> error("visible non-skalar tidak didukung")
            }
            sb.append('\u0000')
        }
        return sb.toString().toByteArray(Charsets.UTF_8)
    }

    /**
     * Buka file terkunci -> JSON .lwk utuh (bytes), atau null
     * bila kata sandi salah / file rusak.
     */
    fun unlock(bytes: ByteArray, password: String): ByteArray? {
        // Keyboard HP kadang menambah spasi tak terlihat di
        // ujung kata sandi ekspor/impor (0.1.74): coba persis
        // dulu, lalu versi trim — bukan jalan pintas, kata
        // sandi intinya tetap harus benar.
        unlockExact(bytes, password)?.let { return it }
        val trimmed = password.trim()
        return if (trimmed != password) {
            unlockExact(bytes, trimmed)
        } else {
            null
        }
    }

    private fun unlockExact(
        bytes: ByteArray,
        password: String
    ): ByteArray? =
        runCatching {
            val root = JSONObject(bytes.decodeToString())
            val version = root.optInt(MARKER, 0)
            require(version in 1..2) // v3 lewat unlockV3
            require(
                root.optString("kdf") == "PBKDF2WithHmacSHA256"
            )
            val iterations = root.optInt("iterations", 0)
            // Tolak iterasi di luar rentang SEBELUM derivasi
            // (file jahat tidak bisa menggantung unlock).
            require(
                iterations in
                    (if (version == 2) ITERATIONS
                    else MIN_ITERATIONS_V1)..MAX_ITERATIONS
            )
            val saltB64 = root.getString("salt")
            val ivB64 = root.getString("iv")
            val salt = Base64.decode(saltB64, Base64.NO_WRAP)
            val iv = Base64.decode(ivB64, Base64.NO_WRAP)
            require(salt.size in 16..64)
            require(iv.size == 12)
            val cipherText = Base64.decode(
                root.getString("private"), Base64.NO_WRAP
            )
            require(cipherText.isNotEmpty())
            val visible = root.optJSONObject("visible") ?: JSONObject()
            val aadBytes = if (version == 2) {
                aad(version, iterations, saltB64, ivB64, visible)
            } else {
                null
            }
            // Kunci manual UTF-8 dulu (jalan API 24+); kunci
            // legacy sistem hanya dicoba bila manual gagal
            // DAN kata sandi non-ASCII (ASCII identik) dan
            // format v1 — v2 selalu manual.
            fun tryDecrypt(key: SecretKeySpec): String? =
                runCatching {
                    val cipher = Cipher.getInstance(
                        "AES/GCM/NoPadding"
                    )
                    cipher.init(
                        Cipher.DECRYPT_MODE, key,
                        GCMParameterSpec(128, iv)
                    )
                    if (aadBytes != null) cipher.updateAAD(aadBytes)
                    cipher.doFinal(cipherText).decodeToString()
                }.getOrNull()
            var plainText = tryDecrypt(
                deriveKey(password, salt, iterations)
            )
            if (plainText == null && version == 1 &&
                password.any { it.code > 127 }
            ) {
                for (key in deriveLegacyKeys(password, salt, iterations)) {
                    plainText = tryDecrypt(key)
                    if (plainText != null) break
                }
            }
            val privateJson = JSONObject(
                plainText ?: error("kata sandi salah")
            )
            if (version == 2) {
                // Blob utuh otoritatif; visible tidak di-merge.
                return@runCatching privateJson.toString()
                    .toByteArray(Charsets.UTF_8)
            }
            val merged = JSONObject()
            listOf(visible, privateJson).forEach { part ->
                val partKeys = part.keys()
                while (partKeys.hasNext()) {
                    val key = partKeys.next()
                    merged.put(key, part.get(key))
                }
            }
            merged.toString().toByteArray(Charsets.UTF_8)
        }.getOrNull()

    private fun deriveKey(
        password: String,
        salt: ByteArray,
        iterations: Int = ITERATIONS
    ): SecretKeySpec = SecretKeySpec(
        pbkdf2HmacSha256(
            password.toByteArray(Charsets.UTF_8),
            salt, iterations, 32
        ),
        "AES"
    )

    private fun deriveLegacyKeys(
        password: String,
        salt: ByteArray,
        iterations: Int
    ): List<SecretKeySpec> {
        // Fallback file v1 lama: PBKDF2WithHmacSHA256 sistem
        // hanya ada API 26+; di API 24/25 runCatching gagal
        // dan kunci manual yang dipakai.
        return runCatching {
            val spec = PBEKeySpec(
                password.toCharArray(), salt, iterations, 256
            )
            val legacy = SecretKeyFactory
                .getInstance("PBKDF2WithHmacSHA256")
                .generateSecret(spec).encoded
            listOf(SecretKeySpec(legacy, "AES"))
        }.getOrDefault(emptyList())
    }

    /**
     * PBKDF2-HMAC-SHA256 manual (0.1.75): deterministik
     * UTF-8 dan jalan di Android 7 (API 24), tidak
     * bergantung PBKDF2WithHmacSHA256 yang baru ada API 26.
     */
    private fun pbkdf2HmacSha256(
        password: ByteArray,
        salt: ByteArray,
        iterations: Int,
        keyLength: Int
    ): ByteArray {
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(SecretKeySpec(password, "HmacSHA256"))
        val hashLength = mac.macLength
        val blocks = (keyLength + hashLength - 1) / hashLength
        val derived = ByteArray(blocks * hashLength)
        for (block in 1..blocks) {
            mac.update(salt)
            mac.update(
                byteArrayOf(
                    (block ushr 24).toByte(),
                    (block ushr 16).toByte(),
                    (block ushr 8).toByte(),
                    block.toByte()
                )
            )
            var u = mac.doFinal()
            val t = u.copyOf()
            repeat(iterations - 1) {
                u = mac.doFinal(u)
                for (i in t.indices) {
                    t[i] = (t[i].toInt() xor u[i].toInt()).toByte()
                }
            }
            System.arraycopy(
                t, 0, derived, (block - 1) * hashLength, hashLength
            )
        }
        return derived.copyOf(keyLength)
    }
}
