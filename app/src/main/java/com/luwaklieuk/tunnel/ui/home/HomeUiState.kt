package com.luwaklieuk.tunnel.ui.home

import com.luwaklieuk.tunnel.core.LogLine
import com.luwaklieuk.tunnel.core.TunnelConfig
import com.luwaklieuk.tunnel.core.TunnelMode

/**
 * Pondasi state Home — SATU-SATUNYA sumber kebenaran untuk menu awal.
 * 1. Semua yang tampil di Home HARUS berasal dari state ini.
 * 2. State ini hanya UI state. Tidak ada logika VPN di sini.
 * 3. UI tidak boleh mengubah state langsung — hanya lewat HomeViewModel.
 * Sesuai gambar referensi: customIpEnabled=true (checkbox tercentang),
 * customDnsEnabled=false dan logOverlayEnabled=false (tanda X di gambar).
 */
data class HomeUiState(
    val isConnected: Boolean = false,
    val selectedMode: TunnelMode = TunnelMode.SSH_WEBSOCKET,
    val config: TunnelConfig = TunnelConfig(),
    val logs: List<LogLine> = emptyList(),
    val customIpEnabled: Boolean = true,
    val customDnsEnabled: Boolean = false,
    val logOverlayEnabled: Boolean = false
) {
    val statusText: String
        get() = if (isConnected) "● CONNECTED" else "● DISCONNECTED"

    val connectButtonText: String
        get() = if (isConnected) "DISCONNECT" else "CONNECT"
}
