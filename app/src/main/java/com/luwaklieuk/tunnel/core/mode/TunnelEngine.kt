package com.luwaklieuk.tunnel.core.mode

import com.luwaklieuk.tunnel.core.LogLine
import com.luwaklieuk.tunnel.core.config.LuwakConfig

/**
 * Cara kerja semua mode di Luwaklieuk — mengikuti pola HTTP Custom.
 *
 * Setiap mode, apapun mesinnya, HARUS melewati langkah yang sama,
 * supaya log di Home selalu bisa dibaca dengan cara yang sama:
 *
 *   1. Core initialized • Mode: <mode>
 *   2. Payload loaded: <payload / header>
 *   3. Ready to connect to <server> (latency)
 *   4. Handshake initialized... waiting for server response
 *   5. TLS handshake completed • Cipher: AES-256-GCM
 *   6. Route established • latency
 *   7. Status: Connected / Idle
 *
 * Engine di sini masih skeleton: langkah log-nya sudah benar,
 * tapi socket / core native-nya (SSH, V2Ray core, OpenVPN core,
 * dsb) belum dihubungkan. Titik itu ditandai TODO di tiap engine.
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
