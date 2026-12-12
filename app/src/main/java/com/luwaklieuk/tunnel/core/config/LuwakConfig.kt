package com.luwaklieuk.tunnel.core.config

import com.luwaklieuk.tunnel.core.TunnelMode
import com.luwaklieuk.tunnel.core.V2RayProtocol
import com.luwaklieuk.tunnel.core.V2RayTransport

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
    // --- V2Ray (dipakai V2RayEngine; default kosong/aman supaya
    // config SSH lama tetap valid dan tetap bisa diimpor) ---
    // Pilihan UI Home — HomeViewModel menyalin pilihan chip/toggle
    // ke sini saat CONNECT (lihat toggleConnection). Config impor
    // yang membawa field ini juga mengisi UI (setActiveConfig).
    val v2rayProtocol: V2RayProtocol = V2RayProtocol.VMESS,
    val v2rayTransport: V2RayTransport = V2RayTransport.WEBSOCKET,
    val v2rayTls: Boolean = true,
    val v2rayReality: Boolean = false,
    // Kredensial + parameter per protokol (diisi importer .lwk/.hc/
    // .dtunnel; kosong = engine gagal jujur, lihat
    // V2RayConfigBuilder.validate).
    val v2rayUuid: String = "",
    val v2rayAlterId: Int = 0,
    val v2raySecurity: String = "auto",
    val v2rayFlow: String = "",
    val v2rayPassword: String = "",
    val v2rayMethod: String = "aes-128-gcm",
    val v2rayPath: String = "",
    val v2rayHost: String = "",
    val v2rayServiceName: String = "",
    val v2rayRealityPublicKey: String = "",
    val v2rayRealityShortId: String = "",
    val v2rayRealityFingerprint: String = "chrome",
    val v2rayWireguardPrivateKey: String = "",
    val v2rayWireguardPublicKey: String = "",
    val v2rayWireguardPresharedKey: String = "",
    val sourceFormat: ConfigFormat,
    val sourceFileName: String
) {
    /** Nama file tampilan di Home, misal config-saya.lwk */
    val displayName: String
        get() = sourceFileName

    val isValid: Boolean
        get() = name.isNotBlank() && serverHost.isNotBlank() && serverPort in 1..65535
}
