package com.luwaklieuk.tunnel.core

/**
 * Kebijakan sambung ulang otomatis sesudah putus.
 * Kegagalan FINAL tidak di-retry diam-diam dan kill
 * switch dilepas sendiri sesudahnya (bukti HP
 * 2026-12-28: AUTH_FAILED final, notifikasi tetap
 * "internet ditahan kill switch" sampai DISCONNECT
 * manual). Selama connecting/reconnect masih jalan
 * kill switch tetap menahan; putus tak terduga biasa
 * sesudah CONNECTED tetap perilaku lama.
 */
object ReconnectPolicy {

    fun allowAutoReconnect(reason: String): Boolean =
        !isFinalFailure(reason)

    /** Gagal total: retry sama tidak akan mengubah hasil. */
    fun isFinalFailure(reason: String): Boolean {
        val r = reason.lowercase()
        return r.contains("auth_failed") ||
            r.contains("decrypt_error berulang") ||
            r.contains("keepalive_timeout berulang") ||
            r.contains("timeout 90 detik menunggu connected") ||
            r.contains("konfig sudah lewat masa berlaku") ||
            r.contains("dynamic challenge") ||
            // Auth/host-key SSH final (audit v0.3.40):
            // retry otomatis tidak mengubah hasil, hanya
            // mengulang handshake dan berisiko kunci akun.
            r.contains("auth gagal") ||
            r.contains("auth fail") ||
            r.contains("authentication failed") ||
            r.contains("permission denied") ||
            r.contains("auth proxy ditolak") ||
            r.contains("host key ssh berubah") ||
            r.contains("host key ssh untuk") ||
            r.contains("pin fingerprint host key") ||
            r.contains("fingerprint host key ssh")
    }
}
