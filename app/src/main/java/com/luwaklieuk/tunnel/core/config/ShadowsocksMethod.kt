package com.luwaklieuk.tunnel.core.config

/**
 * Normalisasi nama method Shadowsocks dari penyedia ke nama
 * yang dikenal core Xray (v0.3.16).
 *
 * Penyedia menulis cipher yang sama dengan nama alias:
 * "chacha20-ietf-poly1305" adalah cipher yang sama dengan
 * "chacha20-poly1305" di Xray, begitu pula varian xchacha.
 * Tanpa normalisasi, config terimpor lolos tapi CONNECT
 * dibatalkan validator (bukti HP 2026-12-29).
 *
 * Method tak dikenal dikembalikan apa adanya (trim saja)
 * supaya validator tetap menolaknya dengan pesan jujur.
 */
object ShadowsocksMethod {

    private val ALIASES: Map<String, String> = mapOf(
        "chacha20-ietf-poly1305" to "chacha20-poly1305",
        "xchacha20-ietf-poly1305" to "xchacha20-poly1305"
    )

    fun normalize(raw: String): String {
        val key = raw.trim().lowercase()
        ALIASES[key]?.let { return it }
        // Nama yang sudah dikenal core ditulis ulang dalam
        // bentuk baku huruf kecil; yang tak dikenal dibiarkan
        // apa adanya agar pesan penolakan menyebut aslinya.
        return if (key in KNOWN) key else raw.trim()
    }

    private val KNOWN: Set<String> = setOf(
        "aes-128-gcm", "aes-256-gcm", "chacha20-poly1305",
        "xchacha20-poly1305", "aes-128-ctr", "aes-192-ctr",
        "aes-256-ctr", "aes-128-cfb", "aes-192-cfb",
        "aes-256-cfb", "2022-blake3-aes-128-gcm",
        "2022-blake3-aes-256-gcm",
        "2022-blake3-chacha20-poly1305", "plain", "none"
    )
}
