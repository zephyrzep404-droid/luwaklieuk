package com.luwaklieuk.tunnel.core.config

import com.luwaklieuk.tunnel.core.TunnelMode

/**
 * Model internal Luwaklieuk — SATU format untuk semua sumber.
 *
 * Gaya Luwaklieuk (UI + nama file .lwk) tetap, tapi cara kerja
 * mode-nya mengikuti pola HTTP Custom: satu config masuk,
 * satu engine jalan, log mengalir dengan langkah yang sama.
 *
 * Semua importer (HTTP Custom, HTTP Injector, DarkTunnel, .lwk)
 * HARUS menghasilkan LuwakConfig ini. Tidak ada mode yang
 * membaca format aslinya langsung saat connect.
 */
data class LuwakConfig(
    val name: String,
    val mode: TunnelMode,
    val serverHost: String,
    val serverPort: Int,
    val sshUsername: String = "",
    val sshPassword: String = "",
    val payload: String = "",
    val sni: String = "",
    val proxyHost: String = "",
    val proxyPort: Int = 0,
    val customIp: String = "",
    val dnsServer: String = "1.1.1.1",
    val wsUseFraming: Boolean = true,
    val socksPort: Int = 1080,
    val expiredInDays: Int? = null,
    val sourceFormat: ConfigFormat,
    val sourceFileName: String
) {
    /** Nama file tampilan di Home, misal SG-VIP-LUWAK.lwk */
    val displayName: String
        get() = sourceFileName

    val isValid: Boolean
        get() = name.isNotBlank() && serverHost.isNotBlank() && serverPort in 1..65535
}
