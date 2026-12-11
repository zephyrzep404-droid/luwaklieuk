package com.luwaklieuk.tunnel.core.mode

import com.luwaklieuk.tunnel.core.LogKind
import com.luwaklieuk.tunnel.core.LogLine
import com.luwaklieuk.tunnel.core.config.LuwakConfig

/**
 * Semua mode di menu Home, cara kerjanya ala HTTP Custom.
 * Masing-masing engine hanya beda di langkah intinya (TODO),
 * langkah awal/akhirnya sama lewat BaseTunnelEngine.
 */

class SshWebsocketEngine : BaseTunnelEngine() {
    override val modeName = "SSH Over Websocket"
    override fun start(config: LuwakConfig, onLog: (LogLine) -> Unit): EngineResult {
        logInit(config, onLog)
        // TODO: SSH handshake di atas Websocket port 443, pakai payload + SNI.
        // Di HTTP Custom ini adalah mode utama: SSH + WS.
        logHandshake(onLog)
        return EngineResult.Started
    }
}

class V2RayEngine : BaseTunnelEngine() {
    override val modeName = "V2Ray"
    override fun start(config: LuwakConfig, onLog: (LogLine) -> Unit): EngineResult {
        logInit(config, onLog)
        // TODO: jalankan V2Ray core (VMess/VLESS) dengan config dari LuwakConfig.
        logHandshake(onLog)
        return EngineResult.Started
    }
}

class UdpCustomEngine : BaseTunnelEngine() {
    override val modeName = "UDP Custom"
    override fun start(config: LuwakConfig, onLog: (LogLine) -> Unit): EngineResult {
        logInit(config, onLog)
        onLog(LogLine("Custom IP: ${config.customIp.ifBlank { "auto" }}", LogKind.CYAN))
        // TODO: tunnel UDP custom, pakai Custom IP dari Home.
        logHandshake(onLog)
        return EngineResult.Started
    }
}

class SlowDnsEngine : BaseTunnelEngine() {
    override val modeName = "SlowDNS"
    override fun start(config: LuwakConfig, onLog: (LogLine) -> Unit): EngineResult {
        logInit(config, onLog)
        // TODO: DNS tunneling port 53, seperti mode SlowDNS di HTTP Custom.
        logHandshake(onLog)
        return EngineResult.Started
    }
}

class OpenVpnEngine : BaseTunnelEngine() {
    override val modeName = "OpenVPN"
    override fun start(config: LuwakConfig, onLog: (LogLine) -> Unit): EngineResult {
        logInit(config, onLog)
        // TODO: jalankan OpenVPN core dengan config dari LuwakConfig.
        logHandshake(onLog)
        return EngineResult.Started
    }
}

class PsiphonEngine : BaseTunnelEngine() {
    override val modeName = "Psiphon"
    override fun start(config: LuwakConfig, onLog: (LogLine) -> Unit): EngineResult {
        logInit(config, onLog)
        // TODO: jalankan Psiphon core.
        logHandshake(onLog)
        return EngineResult.Started
    }
}
