package com.luwaklieuk.tunnel.core.mode

import com.luwaklieuk.tunnel.core.LogLine
import com.luwaklieuk.tunnel.core.config.LuwakConfig

/** Engine tambahan dari HTTP Custom — alur log sama seperti engine lain.
 * Yang tersisa di file ini SKELETON: Hysteria2. start()
 * mengembalikan Failed dengan pesan jelas (lihat
 * BaseTunnelEngine.notImplemented), bukan Started + klaim
 * "Connected" palsu. Shadowsocks + WireGuard standalone sudah
 * beneran sejak 0.1.7 lewat outbound Xray — lihat
 * ModeEngines.kt. Engine SSH (Direct, Websocket, SSL/TLS,
 * Payload) di core/ssh/. */
class Hysteria2Engine : BaseTunnelEngine() {
    override val modeName = "Hysteria2"
    override fun start(config: LuwakConfig, onLog: (LogLine) -> Unit): EngineResult {
        logInit(config, onLog)
        // TODO: Hysteria2 (QUIC) tunnel — butuh core baru,
        // Xray tidak punya outbound hysteria2.
        return notImplemented(onLog)
    }
}
