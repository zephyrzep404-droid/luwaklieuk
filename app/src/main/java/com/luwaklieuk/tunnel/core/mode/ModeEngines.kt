package com.luwaklieuk.tunnel.core.mode

import com.luwaklieuk.tunnel.core.LogKind
import com.luwaklieuk.tunnel.core.LogLine
import com.luwaklieuk.tunnel.core.config.LuwakConfig

/**
 * Semua mode di menu Home, cara kerjanya ala HTTP Custom.
 * Masing-masing engine hanya beda di langkah intinya (TODO),
 * langkah awalnya sama lewat BaseTunnelEngine.
 *
 * Engine di sini masih SKELETON: start() mengembalikan Failed
 * dengan pesan jelas (bukan Started + log "Connected" palsu),
 * supaya CONNECT di mode ini berkata jujur: belum bisa konek.
 * Hanya SSH + Websocket yang punya core beneran (lihat
 * SshWebsocketEngine).
 */

class V2RayEngine : BaseTunnelEngine() {
    override val modeName = "V2Ray"
    override fun start(config: LuwakConfig, onLog: (LogLine) -> Unit): EngineResult {
        logInit(config, onLog)
        // TODO: jalankan V2Ray core (VMess/VLESS) dengan config dari LuwakConfig.
        return notImplemented(onLog)
    }
}

class UdpCustomEngine : BaseTunnelEngine() {
    override val modeName = "UDP Custom"
    override fun start(config: LuwakConfig, onLog: (LogLine) -> Unit): EngineResult {
        logInit(config, onLog)
        onLog(LogLine("Custom IP: ${config.customIp.ifBlank { "auto" }}", LogKind.CYAN))
        // TODO: tunnel UDP custom, pakai Custom IP dari Home.
        return notImplemented(onLog)
    }
}

class SlowDnsEngine : BaseTunnelEngine() {
    override val modeName = "SlowDNS"
    override fun start(config: LuwakConfig, onLog: (LogLine) -> Unit): EngineResult {
        logInit(config, onLog)
        // TODO: DNS tunneling port 53, seperti mode SlowDNS di HTTP Custom.
        return notImplemented(onLog)
    }
}

class OpenVpnEngine : BaseTunnelEngine() {
    override val modeName = "OpenVPN"
    override fun start(config: LuwakConfig, onLog: (LogLine) -> Unit): EngineResult {
        logInit(config, onLog)
        // TODO: jalankan OpenVPN core dengan config dari LuwakConfig.
        return notImplemented(onLog)
    }
}

class PsiphonEngine : BaseTunnelEngine() {
    override val modeName = "Psiphon"
    override fun start(config: LuwakConfig, onLog: (LogLine) -> Unit): EngineResult {
        logInit(config, onLog)
        // TODO: jalankan Psiphon core.
        return notImplemented(onLog)
    }
}
