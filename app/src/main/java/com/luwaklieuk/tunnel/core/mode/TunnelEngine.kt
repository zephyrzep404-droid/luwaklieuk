package com.luwaklieuk.tunnel.core.mode

import com.luwaklieuk.tunnel.core.LogLine
import com.luwaklieuk.tunnel.core.config.LuwakConfig

/**
 * Cara kerja semua mode di Luwaklieuk — mengikuti pola HTTP Custom.
 *
 * Engine BENERAN (4 mode SSH + V2Ray + Shadowsocks + WireGuard)
 * melewati langkah ini:
 *   1. Core initialized • Mode: <mode>
 *   2. Payload loaded: <payload / header>
 *   3. Ready to connect to <server> (port)
 *   4. Handshake initialized... waiting for server response
 *   5. TLS handshake completed • Cipher: AES-256-GCM (hanya
 *      kalau handshake beneran berhasil)
 *   6. Route established • latency: <ms terukur>
 *   7. Status: Connected / Idle
 *
 * Engine SKELETON (5 mode lain: UDP Custom, SlowDNS, OpenVPN,
 * Psiphon, Hysteria2) berhenti di
 * langkah 3 lalu
 * mengembalikan Failed dengan pesan jelas — TIDAK BOLEH menulis
 * langkah 5-7 palsu (dulu begitu: "TLS handshake completed" +
 * "Route established • 28ms" + "Status: Connected" tanpa koneksi).
 * UI dan VpnService hanya bicara dengan TunnelEngine, bukan
 * dengan socket langsung.
 */
interface TunnelEngine {
    val modeName: String
    fun start(config: LuwakConfig, onLog: (LogLine) -> Unit): EngineResult
    fun stop()
}

sealed interface EngineResult {
    data object Started : EngineResult
    data class Failed(val reason: String) : EngineResult
}
