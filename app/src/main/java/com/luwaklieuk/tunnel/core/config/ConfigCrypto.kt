package com.luwaklieuk.tunnel.core.config

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Enkripsi konfig tersimpan (0.1.47): AES-256-GCM dengan
 * kunci di Android Keystore — kunci tidak pernah keluar
 * dari Keystore dan tidak ikut file prefs. Format nilai:
 * "enc1:<base64 iv>:<base64 ciphertext>".
 *
 * Semua fungsi mengembalikan null saat gagal (Keystore
 * tidak tersedia, kunci hilang, data rusak) — pemanggil
 * WAJIB memperlakukan null sebagai "jangan timpa data
 * lama", bukan sebagai daftar kosong.
 */
object ConfigCrypto {

    private const val KEY_ALIAS = "luwaklieuk_config_key"
    private const val PREFIX = "enc1:"
    private const val TRANSFORMATION = "AES/GCM/NoPadding"
    private const val GCM_TAG_BITS = 128

    fun isEncrypted(raw: String): Boolean = raw.startsWith(PREFIX)

    /** Enkripsi; null bila Keystore/cipher gagal. */
    fun encrypt(plain: String): String? = runCatching {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, secretKey())
        val iv = cipher.iv
        val ciphertext = cipher.doFinal(plain.toByteArray(Charsets.UTF_8))
        PREFIX +
            Base64.encodeToString(iv, Base64.NO_WRAP) + ":" +
            Base64.encodeToString(ciphertext, Base64.NO_WRAP)
    }.getOrNull()

    /** Dekripsi; null bila format/kunci/data tidak cocok. */
    fun decrypt(raw: String): String? = runCatching {
        if (!isEncrypted(raw)) return null
        val parts = raw.removePrefix(PREFIX).split(":")
        if (parts.size != 2) return null
        val iv = Base64.decode(parts[0], Base64.NO_WRAP)
        val ciphertext = Base64.decode(parts[1], Base64.NO_WRAP)
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(
            Cipher.DECRYPT_MODE,
            secretKey(),
            GCMParameterSpec(GCM_TAG_BITS, iv)
        )
        String(cipher.doFinal(ciphertext), Charsets.UTF_8)
    }.getOrNull()

    /**
     * Kunci Keystore yang sudah ada, atau buat baru.
     * Melempar bila Keystore gagal — ditangkap runCatching
     * pemanggil di atas.
     */
    private fun secretKey(): SecretKey {
        val keyStore = KeyStore.getInstance("AndroidKeyStore")
        keyStore.load(null)
        (keyStore.getEntry(KEY_ALIAS, null) as? KeyStore.SecretKeyEntry)
            ?.secretKey?.let { return it }
        val generator = KeyGenerator.getInstance(
            KeyProperties.KEY_ALGORITHM_AES,
            "AndroidKeyStore"
        )
        generator.init(
            KeyGenParameterSpec.Builder(
                KEY_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or
                    KeyProperties.PURPOSE_DECRYPT
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(
                    KeyProperties.ENCRYPTION_PADDING_NONE
                )
                .setKeySize(256)
                .build()
        )
        return generator.generateKey()
    }
}
