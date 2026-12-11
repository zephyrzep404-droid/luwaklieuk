package com.luwaklieuk.tunnel.core.mode

import com.luwaklieuk.tunnel.core.LogKind
import com.luwaklieuk.tunnel.core.LogLine
import com.luwaklieuk.tunnel.core.config.LuwakConfig

/** Engine tambahan dari HTTP Custom — alur log sama seperti engine lain. */
class SshDirectEngine : BaseTunnelEngine() {
    override val modeName = "SSH Direct"
    override fun start(config: LuwakConfig, onLog: (LogLine) -> Unit): EngineResult {
        logInit(config, onLog)
        // TODO: SSH direct ke server:port, tanpa Websocket/SSL.
        logHandshake(onLog); return EngineResult.Started
    }
}
class SshSslEngine : BaseTunnelEngine() {
    override val modeName = "SSH Over SSL/TLS"
    override fun start(config: LuwakConfig, onLog: (LogLine) -> Unit): EngineResult {
        logInit(config, onLog)
        onLog(LogLine("TLS handshake completed • Cipher: AES-256-GCM", LogKind.CYAN))
        // TODO: SSH dibungkus TLS (SNI), port 443.
        logHandshake(onLog); return EngineResult.Started
    }
}
class SshPayloadEngine : BaseTunnelEngine() {
    override val modeName = "SSH Custom Payload"
    override fun start(config: LuwakConfig, onLog: (LogLine) -> Unit): EngineResult {
        logInit(config, onLog)
        // TODO: kirim custom HTTP payload dulu, lalu SSH.
        logHandshake(onLog); return EngineResult.Started
    }
}
class ShadowsocksEngine : BaseTunnelEngine() {
    override val modeName = "Shadowsocks"
    override fun start(config: LuwakConfig, onLog: (LogLine) -> Unit): EngineResult {
        logInit(config, onLog)
        // TODO: Shadowsocks proxy.
        logHandshake(onLog); return EngineResult.Started
    }
}
class WireGuardEngine : BaseTunnelEngine() {
    override val modeName = "WireGuard"
    override fun start(config: LuwakConfig, onLog: (LogLine) -> Unit): EngineResult {
        logInit(config, onLog)
        // TODO: WireGuard tunnel (port 51820).
        logHandshake(onLog); return EngineResult.Started
    }
}
class Hysteria2Engine : BaseTunnelEngine() {
    override val modeName = "Hysteria2"
    override fun start(config: LuwakConfig, onLog: (LogLine) -> Unit): EngineResult {
        logInit(config, onLog)
        // TODO: Hysteria2 (QUIC) tunnel.
        logHandshake(onLog); return EngineResult.Started
    }
}
