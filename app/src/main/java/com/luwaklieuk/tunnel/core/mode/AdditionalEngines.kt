package com.luwaklieuk.tunnel.core.mode

import com.luwaklieuk.tunnel.core.LogLine
import com.luwaklieuk.tunnel.core.config.LuwakConfig

/** Engine tambahan dari HTTP Custom — alur log sama seperti engine lain.
 * Semuanya masih SKELETON: start() mengembalikan Failed dengan
 * pesan jelas (lihat BaseTunnelEngine.notImplemented), bukan
 * Started + klaim "Connected" palsu. */
class SshDirectEngine : BaseTunnelEngine() {
    override val modeName = "SSH Direct"
    override fun start(config: LuwakConfig, onLog: (LogLine) -> Unit): EngineResult {
        logInit(config, onLog)
        // TODO: SSH direct ke server:port, tanpa Websocket/SSL.
        return notImplemented(onLog)
    }
}
class SshSslEngine : BaseTunnelEngine() {
    override val modeName = "SSH Over SSL/TLS"
    override fun start(config: LuwakConfig, onLog: (LogLine) -> Unit): EngineResult {
        logInit(config, onLog)
        // TODO: SSH dibungkus TLS (SNI), port 443.
        return notImplemented(onLog)
    }
}
class SshPayloadEngine : BaseTunnelEngine() {
    override val modeName = "SSH Custom Payload"
    override fun start(config: LuwakConfig, onLog: (LogLine) -> Unit): EngineResult {
        logInit(config, onLog)
        // TODO: kirim custom HTTP payload dulu, lalu SSH.
        return notImplemented(onLog)
    }
}
class ShadowsocksEngine : BaseTunnelEngine() {
    override val modeName = "Shadowsocks"
    override fun start(config: LuwakConfig, onLog: (LogLine) -> Unit): EngineResult {
        logInit(config, onLog)
        // TODO: Shadowsocks proxy.
        return notImplemented(onLog)
    }
}
class WireGuardEngine : BaseTunnelEngine() {
    override val modeName = "WireGuard"
    override fun start(config: LuwakConfig, onLog: (LogLine) -> Unit): EngineResult {
        logInit(config, onLog)
        // TODO: WireGuard tunnel (port 51820).
        return notImplemented(onLog)
    }
}
class Hysteria2Engine : BaseTunnelEngine() {
    override val modeName = "Hysteria2"
    override fun start(config: LuwakConfig, onLog: (LogLine) -> Unit): EngineResult {
        logInit(config, onLog)
        // TODO: Hysteria2 (QUIC) tunnel.
        return notImplemented(onLog)
    }
}
