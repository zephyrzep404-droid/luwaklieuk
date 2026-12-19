package com.luwaklieuk.tunnel.core.mode

import android.content.Context
import com.luwaklieuk.tunnel.core.LogLine
import com.luwaklieuk.tunnel.core.TunnelMode
import com.luwaklieuk.tunnel.core.config.LuwakConfig
import com.luwaklieuk.tunnel.core.openvpn.OpenVpnEngine
import com.luwaklieuk.tunnel.core.ssh.SshDirectEngine
import com.luwaklieuk.tunnel.core.ssh.SshPayloadEngine
import com.luwaklieuk.tunnel.core.ssh.SshSslEngine
import com.luwaklieuk.tunnel.core.ssh.SshWebsocketEngine

/**
 * Satu pintu masuk untuk semua mode.
 * Home / VpnService tidak perlu tahu engine mana yang dipakai —
 * cukup kirim LuwakConfig, manager yang memilih engine dari
 * config.mode, persis khas Luwaklieuk memilih mode.
 */
object TunnelEngineManager {

    private val engines: Map<TunnelMode, TunnelEngine> = mapOf(
        TunnelMode.SSH_DIRECT to SshDirectEngine(),
        TunnelMode.SSH_WEBSOCKET to SshWebsocketEngine(),
        TunnelMode.SSH_SSL_TLS to SshSslEngine(),
        TunnelMode.SSH_PAYLOAD to SshPayloadEngine(),
        TunnelMode.V2RAY to V2RayEngine(),
        TunnelMode.UDP_CUSTOM to UdpCustomEngine(),
        TunnelMode.SLOW_DNS to SlowDnsEngine(),
        TunnelMode.OPEN_VPN to OpenVpnEngine(),
        TunnelMode.PSIPHON to PsiphonEngine(),
        TunnelMode.SHADOWSOCKS to ShadowsocksEngine(),
        TunnelMode.WIREGUARD to WireGuardEngine(),
        TunnelMode.HYSTERIA2 to Hysteria2Engine()
    )

    fun engineFor(mode: TunnelMode): TunnelEngine =
        engines.getValue(mode)

    fun start(
        config: LuwakConfig,
        context: Context,
        onLog: (LogLine) -> Unit
    ): EngineResult {
        // Metode SlowDNS pada mode SSH (0.1.23): jalur dasar
        // DNSTT dari SlowDnsEngine, lapisan TLS/payload/HCR
        // di atasnya. Mode non-SSH tidak dialihkan (metode
        // SlowDNS di sana tersimpan, log jujur di logInit).
        val engine = if (
            config.useSlowDns && config.mode in SSH_MODES
        ) {
            engineFor(TunnelMode.SLOW_DNS)
        } else {
            engineFor(config.mode)
        }
        // Beri Context dulu (Hysteria2 + SlowDNS membutuhkannya
        // untuk nativeLibraryDir); engine lain mengabaikannya.
        engine.init(context)
        return engine.start(config, onLog)
    }

    /**
     * Alasan engine sesi ini mati sesudah CONNECTED, atau
     * null bila hidup. Redirect SlowDNS sama seperti
     * start(): SSH + metode SlowDNS jalan di SlowDnsEngine,
     * jadi yang ditanya engine itu, bukan engine SSH mode.
     */
    fun deathReason(mode: TunnelMode, useSlowDns: Boolean): String? {
        val engine = if (useSlowDns && mode in SSH_MODES) {
            engineFor(TunnelMode.SLOW_DNS)
        } else {
            engineFor(mode)
        }
        return try {
            engine.deathReason()
        } catch (_: Exception) {
            null
        }
    }

    fun stop(mode: TunnelMode) {
        engineFor(mode).stop()
        // SSH + metode SlowDNS jalan di SlowDnsEngine (lihat
        // start) — hentikan juga supaya proses dnstt tidak
        // tertinggal. stop() idempoten.
        if (mode in SSH_MODES) {
            engineFor(TunnelMode.SLOW_DNS).stop()
        }
    }

    private val SSH_MODES = setOf(
        TunnelMode.SSH_DIRECT, TunnelMode.SSH_WEBSOCKET,
        TunnelMode.SSH_SSL_TLS, TunnelMode.SSH_PAYLOAD
    )
}
