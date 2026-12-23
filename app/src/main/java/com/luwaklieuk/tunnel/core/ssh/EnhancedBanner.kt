package com.luwaklieuk.tunnel.core.ssh

import com.luwaklieuk.tunnel.core.LogKind
import com.luwaklieuk.tunnel.core.LogLine
import java.io.ByteArrayInputStream
import java.io.IOException
import java.io.InputStream
import java.io.SequenceInputStream
import java.net.Socket
import java.net.SocketTimeoutException

/**
 * Payload Enhanced (0.1.32) — semantik catatan rilisnya:
 * dicentang bila server macet di banner SSH
 * (SSH-2.0-dropbear/OpenSSH) setelah payload terkirim.
 *
 * Cara kerja nyata di sini: setelah lapisan payload (atau
 * TLS/HCR) selesai dan SEBELUM handshake JSch dimulai,
 * banner SSH server dibaca & dilepas dari socket (socket
 * wrapper di factory), baris-baris pra-banner non-SSH
 * dibuang + di-log (baris seperti itu yang membuat
 * handshake macet/gagal di sebagian server), lalu banner
 * yang dilepas disajikan KEMBALI di depan stream yang
 * dibaca JSch ([prependStream]) supaya handshake JSch
 * tetap utuh persis seperti tanpa Enhanced.
 *
 * Batas jujur:
 * - Banner tidak datang dalam [BANNER_TIMEOUT_MS]: lanjut
 *   tanpa melepas apa pun, JSch membaca banner sendiri
 *   (byte parsial yang terlanjur terbaca dikembalikan
 *   utuh lewat prepend, tidak ada byte hilang). Server
 *   yang menunggu banner klien dulu jadi terlambat
 *   sebesar timeout ini — itu harga mencentang Enhanced.
 * - Server menutup koneksi sebelum banner: gagal jujur
 *   dengan pesan jelas (JSch pun akan gagal di titik sama).
 * - Framing WebSocket aktif: banner ada di dalam frame
 *   WS, tidak dilepas terpisah (factory me-log itu).
 */
internal const val ENHANCED_BANNER_TIMEOUT_MS = 5_000

private const val MAX_BANNER_LINE_BYTES = 1024
private const val MAX_PRE_BANNER_LINES = 32

/**
 * Baca & lepas banner SSH dari [socket]. Mengembalikan
 * byte yang harus di-prepend ke stream JSch: baris banner
 * persis apa adanya, atau byte parsial bila timeout.
 * Baris pra-banner non-SSH yang utuh TIDAK dikembalikan
 * (dibuang + di-log) — itulah inti Enhanced.
 */
internal fun drainSshBanner(
    socket: Socket,
    onLog: (LogLine) -> Unit
): ByteArray {
    val oldTimeout = try {
        socket.soTimeout
    } catch (_: Exception) {
        0
    }
    val input = socket.getInputStream()
    val line = mutableListOf<Byte>()
    var preBannerLines = 0
    try {
        socket.soTimeout = ENHANCED_BANNER_TIMEOUT_MS
        while (true) {
            val b = try {
                input.read()
            } catch (e: SocketTimeoutException) {
                onLog(
                    LogLine(
                        "Enhanced: banner SSH belum datang dalam " +
                            "${ENHANCED_BANNER_TIMEOUT_MS / 1000} dtk " +
                            "setelah payload — lanjut, JSch membaca " +
                            "banner sendiri",
                        LogKind.PINK
                    )
                )
                return ByteArray(line.size) { line[it] }
            }
            if (b == -1) {
                throw IOException(
                    "Enhanced: server menutup koneksi sebelum " +
                        "banner SSH (SSH-2.0-...) terkirim — " +
                        "payload diterima tapi SSH di belakangnya " +
                        "tidak menjawab"
                )
            }
            line.add(b.toByte())
            if (line.size > MAX_BANNER_LINE_BYTES) {
                throw IOException(
                    "Enhanced: baris sebelum banner SSH melebihi " +
                        "$MAX_BANNER_LINE_BYTES byte tanpa newline — " +
                        "ini bukan server SSH di belakang payload"
                )
            }
            if (b != '\n'.code) continue
            val text = String(
                ByteArray(line.size) { line[it] },
                Charsets.UTF_8
            ).trim()
            if (text.startsWith("SSH-")) {
                // Log ringkas (koreksi mock v0.2.51):
                // baris pra-banner tidak di-log satu-satu,
                // cukup hitungannya sekali.
                if (preBannerLines > 0) {
                    onLog(
                        LogLine(
                            "Enhanced: $preBannerLines baris " +
                                "pra-banner dibuang sebelum " +
                                "banner SSH",
                            LogKind.PINK
                        )
                    )
                }
                onLog(
                    LogLine(
                        "Enhanced: banner SSH server dilepas " +
                            "sebelum handshake",
                        LogKind.CYAN
                    )
                )
                return ByteArray(line.size) { line[it] }
            }
            preBannerLines++
            if (preBannerLines >= MAX_PRE_BANNER_LINES) {
                throw IOException(
                    "Enhanced: lebih dari $MAX_PRE_BANNER_LINES " +
                        "baris sebelum banner SSH — berhenti, " +
                        "server tidak mengirim banner SSH"
                )
            }
            line.clear()
        }
    } catch (e: IOException) {
        throw e
    } catch (e: Exception) {
        throw IOException(
            "Enhanced: gagal membaca banner SSH: ${e.message}",
            e
        )
    } finally {
        try {
            socket.soTimeout = oldTimeout
        } catch (_: Exception) {
            // Socket sudah mati; error aslinya yang dilaporkan.
        }
    }
}

/**
 * Stream untuk JSch: [prefix] (banner hasil drain) di
 * depan stream socket asli. Prefix kosong = stream asli
 * apa adanya.
 */
internal fun prependStream(
    prefix: ByteArray?,
    real: InputStream
): InputStream =
    if (prefix == null || prefix.isEmpty()) {
        real
    } else {
        SequenceInputStream(ByteArrayInputStream(prefix), real)
    }

