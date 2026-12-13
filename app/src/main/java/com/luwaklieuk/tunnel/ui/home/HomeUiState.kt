package com.luwaklieuk.tunnel.ui.home

import com.luwaklieuk.tunnel.core.LogLine
import com.luwaklieuk.tunnel.core.TunnelConfig
import com.luwaklieuk.tunnel.core.TunnelMode
import com.luwaklieuk.tunnel.core.V2RayProtocol
import com.luwaklieuk.tunnel.core.V2RayTransport
import com.luwaklieuk.tunnel.core.mode.TunnelStats

/**
 * State Home — satu sumber kebenaran. Semua tombol di Home
 * mengubah state ini lewat HomeViewModel, dan hasilnya langsung
 * terlihat (status, log, chip, pill, notice).
 */
data class HomeUiState(
    val isConnected: Boolean = false,
    val selectedMode: TunnelMode = TunnelMode.SSH_WEBSOCKET,
    val v2rayProtocol: V2RayProtocol = V2RayProtocol.VMESS,
    val v2rayTransport: V2RayTransport = V2RayTransport.WEBSOCKET,
    val tlsEnabled: Boolean = true,
    val realityEnabled: Boolean = false,
    /** Config impor — NULL sampai user mengimpor config beneran.
     * Dulu default-nya config contoh SG-VIP-LUWAK dari gambar
     * referensi; sekarang Home mulai kosong sampai impor/isi
     * manual (ringkasan config tampil "—"). */
    val config: TunnelConfig? = null,
    val logs: List<LogLine> = emptyList(),
    val customIpEnabled: Boolean = true,
    val autoScrollEnabled: Boolean = true,
    val customDnsEnabled: Boolean = false,
    val logOverlayEnabled: Boolean = false,
    /** Jumlah notifikasi belum dibaca — badge/dot di ikon Bell. */
    val unreadNotifications: Int = 0,
    /** Statistik traffic live dari LuwakVpnService; null =
     * tidak terhubung / statistik tidak tersedia -> UI "—". */
    val stats: TunnelStats? = null,
    val notice: String? = null
) {
    val statusText: String
        get() = if (isConnected) "● CONNECTED" else "● DISCONNECTED"
    val connectButtonText: String
        get() = if (isConnected) "DISCONNECT" else "CONNECT"
    val liveText: String
        get() = if (autoScrollEnabled) "● LIVE • AUTO-SCROLL" else "○ PAUSED"

    /** Port yang ditampilkan: port config impor kalau ada,
     * kalau belum ada — port default mode yang dipilih. */
    val displayPort: Int
        get() = config?.serverPort ?: selectedMode.defaultPort
}
