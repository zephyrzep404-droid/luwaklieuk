package com.luwaklieuk.tunnel.core

/**
 * Kebijakan sambung ulang otomatis sesudah putus.
 * AUTH_FAILED (bukti HP OpenVPN 2026-12-28) tidak
 * di-retry diam-diam dengan kredensial yang sama:
 * server menolak auth / server publik penuh, mencoba
 * lagi 5 kali hanya membanjiri log dan server. User
 * CONNECT manual sesudah ganti server/kredensial.
 * Kill switch tetap berlaku (ditangani service).
 */
object ReconnectPolicy {

    fun allowAutoReconnect(reason: String): Boolean =
        !reason.contains("AUTH_FAILED", ignoreCase = true)
}
