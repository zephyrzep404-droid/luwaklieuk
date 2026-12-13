package com.luwaklieuk.tunnel.core.mode

import com.luwaklieuk.tunnel.core.LogLine
import com.luwaklieuk.tunnel.core.config.LuwakConfig

/** Engine tambahan dari HTTP Custom — alur log sama seperti engine lain.
 * Yang di file ini masih SKELETON: start() mengembalikan Failed
 * dengan pesan jelas (lihat BaseTunnelEngine.notImplemented),
 * bukan Started + klaim "Connected" palsu. Engine SSH (Direct,
 * Websocket, SSL/TLS, Payload) sudah beneran — lihat core/ssh/. */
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
