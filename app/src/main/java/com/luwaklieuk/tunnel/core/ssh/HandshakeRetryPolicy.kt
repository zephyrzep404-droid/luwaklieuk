package com.luwaklieuk.tunnel.core.ssh

import com.luwaklieuk.tunnel.core.config.LuwakConfig
import java.security.MessageDigest

/**
 * Kebijakan coba ulang handshake SSH SSL/TLS (v0.2.69):
 * jeda tetap 3 detik per percobaan ulang
 * selama 7 percobaan (koreksi conk 2026-12-24), dan metode
 * terakhir yang berhasil diingat per sidik jari konfig
 * (tanpa kredensial) supaya CONNECT berikutnya mulai
 * dari metode yang terbukti, bukan selalu TLS langsung.
 */
object HandshakeRetryPolicy {

    enum class Method { TLS_DIRECT, PAYLOAD_ENHANCED }

    /** Jeda tetap sesudah percobaan ke-1..6 gagal: 3 detik. */
    val delaysSec = listOf(3, 3, 3, 3, 3, 3)

    fun delayAfterAttemptSec(attempt: Int): Int =
        delaysSec.getOrElse(attempt - 1) { delaysSec.last() }

    /**
     * Urutan metode 7 percobaan: mulai dari metode
     * terakhir berhasil (atau TLS langsung bila belum
     * ada ingatan), lalu bergantian.
     */
    fun methodOrder(
        remembered: Method?,
        maxAttempts: Int = 7
    ): List<Method> {
        val first = remembered ?: Method.TLS_DIRECT
        val second = if (first == Method.TLS_DIRECT) {
            Method.PAYLOAD_ENHANCED
        } else {
            Method.TLS_DIRECT
        }
        return List(maxAttempts) { index ->
            if (index % 2 == 0) first else second
        }
    }

    /**
     * Sidik jari konfig untuk ingatan metode: mode, host,
     * port, SNI, dan bentuk payload. Username/password
     * TIDAK ikut — ingatan metode bukan kredensial dan
     * tidak boleh menyimpan jejaknya. Payload hanya
     * di-hash, tidak disimpan mentah.
     */
    fun configFingerprint(config: LuwakConfig): String {
        val material = listOf(
            config.mode.name,
            config.serverHost.lowercase(),
            config.serverPort.toString(),
            config.sni.lowercase(),
            config.usePayload.toString(),
            config.payload
        ).joinToString("|")
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(material.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }
}
