package com.luwaklieuk.tunnel.core.mode

import com.luwaklieuk.tunnel.core.LogLine
import com.luwaklieuk.tunnel.core.TunnelMode
import com.luwaklieuk.tunnel.core.config.LuwakConfig

/**
 * Satu pintu masuk untuk semua mode.
 * Home / VpnService tidak perlu tahu engine mana yang dipakai —
 * cukup kirim LuwakConfig, manager yang memilih engine dari
 * config.mode, persis seperti HTTP Custom memilih mode.
 */
object TunnelEngineManager {

    private val engines: Map<TunnelMode, TunnelEngine> = mapOf(
        TunnelMode.SSH_WEBSOCKET to SshWebsocketEngine(),
        TunnelMode.V2RAY to V2RayEngine(),
        TunnelMode.UDP_CUSTOM to UdpCustomEngine(),
        TunnelMode.SLOW_DNS to SlowDnsEngine(),
        TunnelMode.OPEN_VPN to OpenVpnEngine(),
        TunnelMode.PSIPHON to PsiphonEngine()
    )

    fun engineFor(mode: TunnelMode): TunnelEngine =
        engines.getValue(mode)

    fun start(config: LuwakConfig, onLog: (LogLine) -> Unit): EngineResult {
        return engineFor(config.mode).start(config, onLog)
    }

    fun stop(mode: TunnelMode) {
        engineFor(mode).stop()
    }
}
