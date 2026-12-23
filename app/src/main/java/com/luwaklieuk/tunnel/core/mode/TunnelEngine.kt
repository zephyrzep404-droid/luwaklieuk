package com.luwaklieuk.tunnel.core.mode

import android.content.Context
import com.luwaklieuk.tunnel.core.LogLine
import com.luwaklieuk.tunnel.core.config.LuwakConfig

/**
 * Cara kerja semua mode di Luwaklieuk — mengikuti pola Luwaklieuk.
 *
 * Engine BENERAN (4 mode SSH + V2Ray + Shadowsocks + WireGuard
 * + Hysteria2 + SlowDNS + OpenVPN native)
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
 * TIDAK BOLEH menulis langkah 5-7 palsu (dulu begitu:
 * "TLS handshake completed" + "Route established • 28ms" +
 * "Status: Connected" tanpa koneksi) — engine yang gagal
 * mengembalikan Failed dengan pesan jelas. Mode kerangka
 * lama UDP Custom & Psiphon sudah dihapus seluruhnya;
 * konfig mode itu ditolak saat impor/baca, tidak pernah
 * sampai engine.
 * UI dan VpnService hanya bicara dengan TunnelEngine, bukan
 * dengan socket langsung.
 */
interface TunnelEngine {
    val modeName: String

    /**
     * Dipanggil TunnelEngineManager sebelum start() dengan
     * Context service. Default tidak melakukan apa-apa;
     * engine yang butuh Context (Hysteria2 + SlowDNS:
     * nativeLibraryDir untuk biner client subprocess;
     * OpenVPN: OpenVpnHostProvider dari VpnService untuk
     * Builder + protect) meng-override ini.
     */
    fun init(context: Context) {}

    fun start(config: LuwakConfig, onLog: (LogLine) -> Unit): EngineResult
    fun stop()

    /**
     * Pengawas kematian engine sesudah CONNECTED (antrean 1
     * audit v0.2.2): null = engine hidup / tidak diketahui;
     * selain itu alasan engine ini sudah mati (proses client
     * berhenti, core berhenti, sesi SSH terputus). Hanya
     * sinyal definitif yang boleh dikembalikan — bukan probe
     * trafik/ping gagal (itu wilayah Auto Ping). Service
     * memolling ini tiap 2 detik selama CONNECTED dengan
     * guard generasi, jadi stop manual/reconnect disengaja
     * tidak terbaca sebagai kematian. Default null: OpenVPN
     * (callback sesinya sendiri) tidak berubah.
     */
    fun deathReason(): String? = null
}

sealed interface EngineResult {
    data object Started : EngineResult
    data class Failed(val reason: String) : EngineResult
}
