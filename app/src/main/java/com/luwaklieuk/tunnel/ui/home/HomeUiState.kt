package com.luwaklieuk.tunnel.ui.home

import com.luwaklieuk.tunnel.core.LogLine
import com.luwaklieuk.tunnel.core.TunnelConfig
import com.luwaklieuk.tunnel.core.TunnelMode
import com.luwaklieuk.tunnel.core.V2RayProtocol
import com.luwaklieuk.tunnel.core.V2RayTransport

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
    val config: TunnelConfig = TunnelConfig(),
    val logs: List<LogLine> = emptyList(),
    val customIpEnabled: Boolean = true,
    val showCustomIpSettings: Boolean = false,
    val autoScrollEnabled: Boolean = true,
    val customDnsEnabled: Boolean = false,
    val logOverlayEnabled: Boolean = false,
    val notice: String? = null
) {
    val statusText: String
        get() = if (isConnected) "● CONNECTED" else "● DISCONNECTED"
    val connectButtonText: String
        get() = if (isConnected) "DISCONNECT" else "CONNECT"
    val liveText: String
        get() = if (autoScrollEnabled) "● LIVE • AUTO-SCROLL" else "○ PAUSED • AUTO-SCROLL OFF"
}
