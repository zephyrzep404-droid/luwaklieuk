package com.luwaklieuk.tunnel.service

import android.net.VpnService
import com.luwaklieuk.tunnel.core.LogKind
import com.luwaklieuk.tunnel.core.LogLine
import com.luwaklieuk.tunnel.core.config.LuwakConfig
import com.luwaklieuk.tunnel.core.mode.TunnelEngineManager

/**
 * VpnService Luwaklieuk — masih skeleton, tapi jalurnya sudah benar.
 *
 * Alur ala HTTP Custom:
 *   Home CONNECT -> HomeViewModel -> LuwakVpnService.startTunnel(config)
 *     -> TunnelEngineManager.start(config) -> engine mode yang dipilih
 *     -> log mengalir ke Home lewat onLog
 *
 * Yang BELUM ada di sini (TODO tahap core):
 * - VpnService.Builder + TUN interface + routing paket
 * - Socket / SSH / V2Ray core / OpenVPN core yang sebenarnya
 * - Foreground notification
 * Jangan mengira service ini sudah bisa connect ke server.
 */
class LuwakVpnService : VpnService() {

    fun startTunnel(config: LuwakConfig, onLog: (LogLine) -> Unit) {
        onLog(LogLine("Core initialized • Mode: ${config.mode.engineName}", LogKind.NORMAL))
        // TODO: VpnService.Builder().addAddress(...).addRoute(...).establish()
        // TODO: jalankan engine di thread background, bukan di main thread.
        TunnelEngineManager.start(config, onLog)
    }

    fun stopTunnel() {
        // TODO: tutup TUN + engine yang sedang jalan.
    }
}
