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
 * file; field Private + semua field teknis lain masuk blob
 * terenkripsi AES-256-GCM, kunci turunan kata sandi
 * (PBKDF2-HMAC-SHA256). Impor meminta kata sandi; kata
 * sandi salah = gagal jujur, tidak ada jalan pintas.
 * File .lwk polos lama tetap terbaca seperti biasa.
 */
enum class ExportField(val label: String, val keys: List<String>) {
    NAME("Nama server", listOf("name")),
    MODE("Mode", listOf("mode")),
    HOST("Host", listOf("server_host")),
    PORT("Port", listOf("server_port")),
    USERNAME("Username", listOf("ssh_username", "proxy_username")),
    PASSWORD("Password", listOf("ssh_password", "proxy_password")),
    PAYLOAD_SNI("Payload / SNI", listOf("payload", "sni")),
    PROMO("Teks promo", listOf("promo_html")),
    EXPIRY("Masa berlaku", listOf("expires_at_epoch_ms", "expired_in_days"))
}

object LockedExport {

    private const val MARKER = "luwaklieuk_locked"
    private const val ITERATIONS = 120_000

    fun isLocked(bytes: ByteArray): Boolean = runCatching {
        JSONObject(bytes.decodeToString()).optInt(MARKER, 0) == 1
    }.getOrDefault(false)

    /** Info terbaca tanpa kata sandi (untuk dialog impor). */
    fun visibleInfo(bytes: ByteArray): JSONObject? = runCatching {
        JSONObject(bytes.decodeToString()).optJSONObject("visible")
    }.getOrNull()

    fun toLockedJson(
        config: LuwakConfig,
        password: String,
        visibleFields: Set<ExportField>
    ): String {
        val full = ConfigExporter.toJsonObject(config)
        val visibleKeys = visibleFields.flatMap { it.keys }.toSet()
        val visible = JSONObject()
        val privateJson = JSONObject()
        val keys = full.keys()
        while (keys.hasNext()) {
            val key = keys.next()
            if (key in visibleKeys) {
                visible.put(key, full.get(key))
            } else {
                privateJson.put(key, full.get(key))
            }
        }
        val random = SecureRandom()
        val salt = ByteArray(16).also { random.nextBytes(it) }
        val iv = ByteArray(12).also { random.nextBytes(it) }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(
            Cipher.ENCRYPT_MODE,
            deriveKey(password, salt),
            GCMParameterSpec(128, iv)
        )
        val cipherText = cipher.doFinal(
            privateJson.toString().toByteArray(Charsets.UTF_8)
        )
        return JSONObject()
            .put(MARKER, 1)
            .put("kdf", "PBKDF2WithHmacSHA256")
            .put("iterations", ITERATIONS)
            .put("salt", Base64.encodeToString(salt, Base64.NO_WRAP))
            .put("iv", Base64.encodeToString(iv, Base64.NO_WRAP))
            .put("visible", visible)
            .put(
                "private",
                Base64.encodeToString(cipherText, Base64.NO_WRAP)
            )
            .toString(2)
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
            require(root.optInt(MARKER, 0) == 1)
            val salt = Base64.decode(root.getString("salt"), Base64.NO_WRAP)
            val iv = Base64.decode(root.getString("iv"), Base64.NO_WRAP)
            val cipherText = Base64.decode(
                root.getString("private"), Base64.NO_WRAP
            )
            // Kunci manual UTF-8 dulu (jalan API 24+);
            // file lama non-ASCII dari PBKDF2 sistem
            // (API 26+) dicoba sebagai fallback.
            val iterations = root.optInt("iterations", ITERATIONS)
            var plainText: String? = null
            for (key in deriveKeys(password, salt, iterations)) {
                plainText = runCatching {
                    val cipher = Cipher.getInstance(
                        "AES/GCM/NoPadding"
                    )
                    cipher.init(
                        Cipher.DECRYPT_MODE, key,
                        GCMParameterSpec(128, iv)
                    )
                    cipher.doFinal(cipherText).decodeToString()
                }.getOrNull()
                if (plainText != null) break
            }
            val privateJson = JSONObject(
                plainText ?: error("kata sandi salah")
            )
            val merged = JSONObject()
            val visible = root.optJSONObject("visible") ?: JSONObject()
            // Private menang atas visible untuk key yang sama:
            // nilai asli konfig ada di blob terenkripsi.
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

    private fun deriveKeys(
        password: String,
        salt: ByteArray,
        iterations: Int
    ): List<SecretKeySpec> {
        val keys = mutableListOf(deriveKey(password, salt, iterations))
        // Fallback file lama: PBKDF2WithHmacSHA256 sistem
        // hanya ada API 26+; di API 24/25 runCatching gagal
        // dan kunci manual di atas yang dipakai.
        runCatching {
            val spec = PBEKeySpec(
                password.toCharArray(), salt, iterations, 256
            )
            val legacy = SecretKeyFactory
                .getInstance("PBKDF2WithHmacSHA256")
                .generateSecret(spec).encoded
            val legacyKey = SecretKeySpec(legacy, "AES")
            if (!legacy.contentEquals(keys[0].encoded)) {
                keys.add(legacyKey)
            }
        }
        return keys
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
