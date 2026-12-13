package com.luwaklieuk.tunnel.core.mode

import com.luwaklieuk.tunnel.core.LogKind
import com.luwaklieuk.tunnel.core.LogLine
import com.luwaklieuk.tunnel.core.config.LuwakConfig
import com.luwaklieuk.tunnel.core.v2ray.V2RayConfigBuilder
import com.luwaklieuk.tunnel.core.v2ray.V2RayCore
import libv2ray.CoreController

/**
 * Semua mode di menu Home, cara kerjanya ala HTTP Custom.
 * Masing-masing engine hanya beda di langkah intinya (TODO),
 * langkah awalnya sama lewat BaseTunnelEngine.
 *
 * Engine di sini masih SKELETON — KECUALI V2Ray: start()
 * mengembalikan Failed dengan pesan jelas (bukan Started +
 * log "Connected" palsu), supaya CONNECT di mode ini berkata
 * jujur: belum bisa konek. Yang punya core beneran: 4 mode SSH
 * (core/ssh/, runner SshTunnelEngine) dan V2Ray (Xray-core,
 * lihat V2RayEngine di bawah).
 */

/**
 * Engine V2Ray BENERAN — Xray-core lewat libv2ray AAR
 * (2dust/AndroidLibXrayLite v26.12.11, diunduh saat build).
 *
 * Alur:
 *  1. Validasi config per protokol (UUID/password/key kosong
 *     -> Failed jujur, jangan pura-pura connect).
 *  2. V2RayConfigBuilder membangun config JSON Xray dari
 *     LuwakConfig + pilihan UI (protokol, transport, TLS,
 *     REALITY — sudah disalin HomeViewModel ke config).
 *  3. CoreController.startLoop(json, 0): 0 = TANPA TUN
 *     (mode proxy-only). TUN tetap dipegang LuwakVpnService +
 *     hev, yang meneruskan trafik ke SOCKS inbound core di
 *     127.0.0.1:{socksPort} (sama seperti SSH + Websocket).
 *     startLoop() TIDAK blocking (sumber Go: startCore parse +
 *     Start lalu return), jadi start() boleh memanggilnya
 *     langsung di thread background service, lalu cek
 *     getIsRunning().
 *  4. stop() -> controller.stopLoop().
 *
 * V2RayCore.init() dipanggil MainActivity.onCreate dan
 * LuwakVpnService sebelum engine jalan (idempotent).
 * Kalau core belum ter-init / .so tidak termuat, start()
 * menangkap Throwable dan mengembalikan Failed yang jelas.
 */
class V2RayEngine : BaseTunnelEngine() {
    override val modeName = "V2Ray"

    @Volatile
    private var controller: CoreController? = null

    override fun start(config: LuwakConfig, onLog: (LogLine) -> Unit): EngineResult {
        val problem = V2RayConfigBuilder.validate(config)
        if (problem != null) {
            onLog(LogLine("Connection failed: $problem", LogKind.PINK))
            return EngineResult.Failed(problem)
        }
        logInit(config, onLog)
        onLog(
            LogLine(
                "V2Ray: ${config.v2rayProtocol.label} • " +
                    "${config.v2rayTransport.label} • " +
                    "TLS ${if (config.v2rayTls) "ON" else "OFF"}" +
                    if (config.v2rayReality) " • REALITY ON" else "",
                LogKind.CYAN
            )
        )
        val t0 = System.currentTimeMillis()
        return try {
            onLog(LogLine("V2Ray core: ${V2RayCore.version()}", LogKind.NORMAL))
            val json = V2RayConfigBuilder.build(config)
            val c = V2RayCore.newController(onLog)
            // Simpan dulu ke field SEBELUM startLoop — supaya kalau
            // startLoop melempar, jalur catch tetap bisa stopLoop().
            controller = c
            c.startLoop(json, 0)
            if (!c.isRunning) {
                val reason = "V2Ray core tidak jalan setelah startLoop (tanpa pesan error)"
                onLog(LogLine("Connection failed: $reason", LogKind.PINK))
                stopController()
                return EngineResult.Failed(reason)
            }
            val ms = System.currentTimeMillis() - t0
            // JUJUR: angka ms ini waktu START core (lokal), bukan
            // latensi jaringan. Core Xray tidak handshake saat
            // start — koneksi ke server terjadi per permintaan
            // trafik, jadi "Started" di sini artinya core jalan
            // dan SOCKS siap, bukan server sudah menerima UUID.
            // Lihat batasan di docs/V2RAY_CORE.md.
            onLog(LogLine("V2Ray core running • SOCKS 127.0.0.1:${config.socksPort} • start ${ms}ms", LogKind.CYAN))
            EngineResult.Started
        } catch (e: Throwable) {
            stopController()
            val reason = e.message ?: "V2Ray gagal: ${e.javaClass.simpleName}"
            onLog(LogLine("Connection failed: $reason", LogKind.PINK))
            EngineResult.Failed(reason)
        }
    }

    override fun stop() {
        stopController()
    }

    private fun stopController() {
        try {
            controller?.stopLoop()
        } catch (_: Throwable) {
        }
        controller = null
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
