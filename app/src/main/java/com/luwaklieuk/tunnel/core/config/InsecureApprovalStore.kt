package com.luwaklieuk.tunnel.core.config

import android.content.Context
import java.security.MessageDigest

/**
 * Persetujuan peringatan sertifikat tampil-sekali
 * (0.2.6, keputusan conk): dialog panjang jelas tampil
 * sekali per konfig; bila user mencentang "Jangan tanya
 * lagi untuk konfig ini" dan memilih Tetap CONNECT,
 * persetujuan disimpan dan CONNECT berikutnya untuk
 * konfig yang sama langsung jalan. Konfig baru tetap
 * ditanya. Batal tidak menyimpan apa pun.
 *
 * Kunci persetujuan = SHA-256 dari sidik jari field
 * KEAMANAN konfig saja (mode, host, port, SNI, TLS,
 * allowInsecure, parameter V2Ray TLS, Hysteria2
 * insecure/pin, isi raw JSON). Tidak ada kredensial
 * mentah (password/UUID/private key) yang disimpan di
 * tempat baru ini — hanya hash heksadesimalnya.
 * Mengedit host/SNI/mode/field keamanan mengubah sidik
 * jari, jadi dialog tampil lagi otomatis. Reset semua
 * persetujuan ada di Keamanan & Koneksi.
 */
object InsecureApprovalStore {

    private const val PREFS_NAME =
        "luwaklieuk_insecure_approvals"
    private const val KEY_APPROVED = "approved_fingerprints"

    /** Sidik jari keamanan konfig (SHA-256 heksadesimal). */
    fun fingerprint(config: LuwakConfig): String {
        val parts = listOf(
            config.mode.name,
            config.serverHost.trim().lowercase(),
            config.serverPort.toString(),
            config.sni.trim().lowercase(),
            config.useTls.toString(),
            config.allowInsecure.toString(),
            config.proxyHost.trim().lowercase(),
            config.proxyPort.toString(),
            config.proxyScheme.trim().lowercase(),
            config.v2rayProtocol.name,
            config.v2rayTls.toString(),
            config.v2rayReality.toString(),
            config.v2rayHost.trim().lowercase(),
            config.hysteriaInsecure.toString(),
            config.hysteriaPinSha256.trim().lowercase()
                .replace(":", ""),
            config.rawV2rayJson.trim()
        )
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(parts.joinToString("\u0000")
                .toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }

    fun isApproved(context: Context, config: LuwakConfig): Boolean =
        runCatching {
            prefs(context).getStringSet(KEY_APPROVED, emptySet())
                ?.contains(fingerprint(config)) == true
        }.getOrDefault(false)

    fun approve(context: Context, config: LuwakConfig) {
        runCatching {
            val current = prefs(context)
                .getStringSet(KEY_APPROVED, emptySet())
                ?.toMutableSet() ?: mutableSetOf()
            current += fingerprint(config)
            prefs(context).edit()
                .putStringSet(KEY_APPROVED, current)
                .apply()
        }
    }

    fun approvedCount(context: Context): Int =
        runCatching {
            prefs(context).getStringSet(KEY_APPROVED, emptySet())
                ?.size ?: 0
        }.getOrDefault(0)

    fun resetAll(context: Context) {
        runCatching {
            prefs(context).edit().remove(KEY_APPROVED).apply()
        }
    }

    private fun prefs(context: Context) =
        context.getSharedPreferences(
            PREFS_NAME, Context.MODE_PRIVATE
        )
}
