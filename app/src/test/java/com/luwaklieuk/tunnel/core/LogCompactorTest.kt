package com.luwaklieuk.tunnel.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LogCompactorTest {

    @Test
    fun `channel ditolak berulang digabung satu baris hitungan`() {
        var lines = emptyList<LogLine>()
        lines = LogCompactor.append(
            lines,
            LogLine(
                "SOCKS contoh.invalid:443 gagal: " +
                    "channel is not opened.",
                LogKind.PINK, 1_000L
            )
        )
        lines = LogCompactor.append(
            lines, LogLine("TERHUBUNG", LogKind.GREEN, 2_000L)
        )
        lines = LogCompactor.append(
            lines,
            LogLine(
                "SOCKS contoh.invalid:443 gagal: " +
                    "channel is not opened.",
                LogKind.PINK, 3_000L
            )
        )
        lines = LogCompactor.append(
            lines,
            LogLine(
                "SOCKS contoh.invalid:443 gagal: " +
                    "channel is not opened.",
                LogKind.PINK, 4_000L
            )
        )
        assertEquals(2, lines.size)
        assertTrue(lines[0].text.contains("channel ditolak server"))
        assertTrue(lines[0].text.contains("(×3, diringkas)"))
        // Jam pertama dipertahankan, host mentah tidak ikut.
        assertEquals(1_000L, lines[0].timestampMillis)
        assertTrue(!lines[0].text.contains("contoh.invalid"))
        assertEquals("TERHUBUNG", lines[1].text)
    }

    @Test
    fun `log mini hanya teks perlu detail ringkas`() {
        val lines = listOf(
            LogLine("Menghubungkan • SSH + SSL/TLS (SNI)", LogKind.CYAN, 1L),
            LogLine("Trust manager sistem • verifikasi hostname: OFF", LogKind.CYAN, 2L),
            LogLine("TLS handshake OK • TLSv1.2", LogKind.CYAN, 3L),
            LogLine("tun2socks: hev-socks5-tunnel native tersedia", LogKind.CYAN, 4L),
            LogLine("Tes koneksi: DNS OK • contoh.invalid", LogKind.CYAN, 5L),
            LogLine(
                "TERHUBUNG • Connected — internet OK " +
                    "(tes DNS + HTTP lolos)",
                LogKind.GREEN, 6L
            ),
            LogLine("DNS AAAA disaring di tunnel SSH", LogKind.CYAN, 7L),
            LogLine(
                "Kill switch dilepas: sambung ulang gagal",
                LogKind.PINK, 8L
            )
        )
        val mini = LogCompactor.miniDisplay(lines)
        assertEquals(
            listOf(
                "Menghubungkan • SSH + SSL/TLS (SNI)",
                "TERHUBUNG",
                "Kill switch dilepas: sambung ulang gagal"
            ),
            mini.map { it.text }
        )
        // Data log penuh tidak dibuang saringan tampilan.
        assertEquals(8, lines.size)
        // Teks perlu dipadatkan, host tidak tampil.
        val padat = LogCompactor.miniDisplay(
            listOf(
                LogLine(
                    "Konfig aktif: contoh.lwk • SSH SSL/TLS " +
                        "• contoh.invalid:443",
                    LogKind.CYAN, 1L
                ),
                LogLine(
                    "Connection failed: server tidak menjawab",
                    LogKind.PINK, 2L
                ),
                LogLine(
                    "Ketuk CONNECT untuk mulai tunnel",
                    LogKind.PINK, 3L
                )
            )
        )
        assertEquals(
            listOf(
                "Gagal: server tidak menjawab"
            ),
            padat.map { it.text }
        )
    }

    @Test
    fun `log mini sembunyikan counter dan istilah teknis`() {
        val lines = listOf(
            LogLine("Menghubungkan • SSH SSL/TLS", LogKind.CYAN, 1L),
            LogLine("Metode: TLS/SNI", LogKind.CYAN, 2L),
            LogLine("QUIC ditolak cepat", LogKind.CYAN, 3L),
            LogLine("TCP IPv6 ditolak cepat", LogKind.CYAN, 4L),
            LogLine("SOCKS gagal: channel is not opened", LogKind.PINK, 5L),
            LogLine("TERHUBUNG", LogKind.GREEN, 6L),
            LogLine("IP tunnel: 203.0.113.1", LogKind.GREEN, 7L),
            LogLine("Ping: 400 ms", LogKind.CYAN, 8L),
            LogLine("Auto Ping: HTTP OK", LogKind.CYAN, 9L)
        )
        assertEquals(
            listOf(
                "Menghubungkan • SSH SSL/TLS",
                "TERHUBUNG",
                "IP tunnel: 203.0.113.1",
                "Ping: 400 ms"
            ),
            LogCompactor.miniDisplay(lines).map { it.text }
        )
        assertEquals(9, lines.size)
    }

    @Test
    fun `baris sebab lain tidak diringkas`() {
        val lines = LogCompactor.append(
            listOf(LogLine("Sesi SSH terputus", LogKind.PINK, 1L)),
            LogLine("Sesi SSH terputus", LogKind.PINK, 2L)
        )
        assertEquals(2, lines.size)
    }
}
