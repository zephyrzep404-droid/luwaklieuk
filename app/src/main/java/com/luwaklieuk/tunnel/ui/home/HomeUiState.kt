package com.luwaklieuk.tunnel.ui.home

import com.luwaklieuk.tunnel.core.TunnelConfig
import com.luwaklieuk.tunnel.core.TunnelMode

/**
 * Pondasi state Home — SATU-SATUNYA sumber kebenaran untuk menu awal.
 *
 * Aturan pondasi:
 * 1. Semua yang tampil di Home HARUS berasal dari state ini, jangan
 *    simpan state tersebar di tiap Composable.
 * 2. State ini hanya UI state. Tidak ada logika VPN, socket, atau
 *    proses tunneling di sini.
 * 3. UI tidak boleh mengubah state langsung — hanya lewat
 *    HomeViewModel (toggleConnection, selectMode, dst).
 */
data class HomeUiState(
    val isConnected: Boolean = false,
    val selectedMode: TunnelMode = TunnelMode.SSH_WEBSOCKET,
    val config: TunnelConfig = TunnelConfig(),
    val logs: List<String> = emptyList(),
    val customDnsEnabled: Boolean = false,
    val logOverlayEnabled: Boolean = false
) {
    /** Teks status di header. Satu tempat, dipakai semua komponen. */
    val statusText: String
        get() = if (isConnected) "● CONNECTED" else "● DISCONNECTED"

    val connectButtonText: String
        get() = if (isConnected) "DISCONNECT" else "CONNECT"
}
