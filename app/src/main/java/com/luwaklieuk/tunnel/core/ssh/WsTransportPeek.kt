package com.luwaklieuk.tunnel.core.ssh

import java.io.ByteArrayInputStream
import java.io.InputStream
import java.io.SequenceInputStream
import java.net.SocketTimeoutException

/**
 * Deteksi transport sesudah handshake WebSocket (101).
 *
 * Dua keluarga server SSH Websocket di lapangan:
 *  1. WS-to-TCP mentah (paling umum untuk akun SSH WS):
 *     sesudah 101 server mengirim blok HTTP kedua
 *     (mis. "HTTP/1.0 200 Connection established") lalu
 *     banner SSH mentah. Byte SSH TIDAK dibungkus frame.
 *  2. WebSocket RFC 6455 sejati: byte SSH di dalam frame
 *     binary/text.
 *
 * Memasang framing ke keluarga 1 membuat banner mentah
 * dibaca sebagai frame rusak (opcode close/EOF =
 * "WebSocket: stream berakhir" sebelum auth) — terbukti
 * di HP conk 2026-12-27, akun sama konek di aplikasi
 * referensi yang mengalirkan SSH mentah sesudah 101+200.
 *
 * Jadi transport dideteksi dari byte pertama sesudah 101,
 * bukan ditebak dari config lama (wsUseFraming tersimpan
 * true di konfig editor lama dan tidak ada toggle-nya):
 *  - "HTTP/"  -> blok respons kedua dikonsumsi, lalu RAW.
 *  - "SSH-"   -> RAW, prefix disajikan kembali ke JSch.
 *  - byte >= 0x80 (FIN + opcode frame) -> FRAMED.
 *  - teks lain (pre-banner server) -> RAW + prefix.
 *  - tidak ada byte dalam batas peek (server menunggu
 *    banner client dulu) -> fallback wsUseFraming config.
 */
internal enum class WsTransport { RAW, FRAMED }

internal data class WsPeekResult(
    val transport: WsTransport,
    /** Byte yang sudah dibaca dan milik stream SSH/WS. */
    val prefix: ByteArray,
    /** Status line blok HTTP kedua bila ada (untuk log). */
    val secondStatusLine: String? = null,
    /** True bila tidak ada byte dan fallback config dipakai. */
    val usedFallback: Boolean = false
)

internal fun peekWsTransport(
    input: InputStream,
    fallbackFraming: Boolean
): WsPeekResult {
    val prefix = mutableListOf<Byte>()
    fun fallback(): WsPeekResult = WsPeekResult(
        transport = if (fallbackFraming) {
            WsTransport.FRAMED
        } else {
            WsTransport.RAW
        },
        prefix = prefix.toByteArray(),
        usedFallback = prefix.isEmpty()
    )
    try {
        val first = input.read()
        if (first == -1) {
            // Server menutup sesudah 101: biarkan JSch
            // membaca EOF yang sama, jangan karang sukses.
            return WsPeekResult(WsTransport.RAW, ByteArray(0))
        }
        prefix.add(first.toByte())
        if (first and 0x80 != 0) {
            // FIN/opcode frame WS (0x80/0x81/0x82/0x88...).
            return WsPeekResult(
                WsTransport.FRAMED, prefix.toByteArray()
            )
        }
        // Baca sampai 5 byte untuk mengenali HTTP/ / SSH-.
        while (prefix.size < 5) {
            val b = input.read()
            if (b == -1) break
            prefix.add(b.toByte())
            val text = String(prefix.toByteArray(), Charsets.US_ASCII)
            if (!"HTTP/".startsWith(text) &&
                !"SSH-".startsWith(text)
            ) {
                break
            }
        }
        val head = String(prefix.toByteArray(), Charsets.US_ASCII)
        return when {
            head.startsWith("HTTP/") -> {
                val block = readHttpHeaderBlock(
                    SequenceInputStream(
                        ByteArrayInputStream(prefix.toByteArray()),
                        input
                    )
                )
                WsPeekResult(
                    transport = WsTransport.RAW,
                    prefix = ByteArray(0),
                    secondStatusLine = block.lineSequence()
                        .firstOrNull()?.trim()
                )
            }
            else -> WsPeekResult(
                WsTransport.RAW, prefix.toByteArray()
            )
        }
    } catch (_: SocketTimeoutException) {
        return fallback()
    }
}
