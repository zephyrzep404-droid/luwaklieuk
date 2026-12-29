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

    @Test
    fun `log mini OpenVPN tidak kosong saat banjir baris core`() {
        // Bukti HP 2026-12-28: baris teknis core
        // menyaring habis mini sampai "Belum ada log"
        // padahal log penuh ada. Tahap + sebab gagal
        // harus tampil, duplikat beruntun diringkas.
        val lines = listOf(
            LogLine(
                "OpenVPN: menghubungkan contoh.invalid " +
                    "(menunggu event CONNECTED core)",
                LogKind.CYAN, 1L
            ),
            LogLine(
                "OpenVPN: IV_VER=3.11.8",
                LogKind.NORMAL, 2L
            ),
            LogLine(
                "OpenVPN: Creds: Username/Password",
                LogKind.NORMAL, 3L
            ),
            LogLine(
                "OpenVPN: Client exception in " +
                    "transport_recv_excode: mbed TLS: " +
                    "SSL read error",
                LogKind.NORMAL, 4L
            ),
            LogLine(
                "OpenVPN event: RECONNECTING",
                LogKind.CYAN, 5L
            ),
            LogLine(
                "OpenVPN: Client exception in " +
                    "transport_recv_excode: mbed TLS: " +
                    "SSL read error",
                LogKind.NORMAL, 6L
            ),
            LogLine(
                "OpenVPN: Client exception in " +
                    "transport_recv_excode: mbed TLS: " +
                    "SSL read error",
                LogKind.NORMAL, 7L
            ),
            LogLine(
                "OpenVPN: timeout 90 detik menunggu " +
                    "CONNECTED",
                LogKind.PINK, 8L
            )
        )
        val mini = LogCompactor.miniDisplay(lines)
        assertEquals(
            listOf(
                "Menghubungkan • OpenVPN",
                "Gagal: OpenVPN ditolak core — " +
                    "mbed TLS: SSL read error",
                "Sambung ulang • OpenVPN",
                "Gagal: OpenVPN ditolak core — " +
                    "mbed TLS: SSL read error " +
                    "(×2, diringkas)",
                "Gagal: timeout 90 detik menunggu " +
                    "CONNECTED"
            ),
            mini.map { it.text }
        )
        assertEquals(8, lines.size)
    }

    @Test
    fun `log lengkap ringkas dump sertifikat sebab gagal tetap`() {
        val lines = listOf(
            LogLine("OpenVPN: VERIFY OK : depth=1", LogKind.NORMAL, 1L),
            LogLine("OpenVPN: issuer name : CN=Contoh", LogKind.NORMAL, 2L),
            LogLine("OpenVPN: subject name : CN=server.example.com", LogKind.NORMAL, 3L),
            LogLine("OpenVPN: IV_VER=3.11.8", LogKind.NORMAL, 4L),
            LogLine("OpenVPN: Sending PUSH_REQUEST to server...", LogKind.NORMAL, 5L),
            LogLine("OpenVPN: Sending PUSH_REQUEST to server...", LogKind.NORMAL, 6L),
            LogLine("OpenVPN event: CONNECTED", LogKind.CYAN, 7L),
            LogLine("OpenVPN: Session invalidated: DECRYPT_ERROR", LogKind.NORMAL, 8L),
            LogLine("OpenVPN: AUTH_FAILED", LogKind.NORMAL, 9L)
        )
        val full = LogCompactor.fullDisplay(lines)
        assertEquals(
            listOf(
                "OpenVPN: sertifikat server terverifikasi " +
                    "(dump 3 baris diringkas)",
                "OpenVPN: Sending PUSH_REQUEST to server... " +
                    "(×2, diringkas)",
                "OpenVPN event: CONNECTED",
                "OpenVPN: Session invalidated: DECRYPT_ERROR",
                "OpenVPN: AUTH_FAILED"
            ),
            full.map { it.text }
        )
        // Data asli tidak dibuang.
        assertEquals(9, lines.size)
        val mini = LogCompactor.miniDisplay(lines)
        assertTrue(mini.any { it.text.contains("DECRYPT_ERROR") })
        assertTrue(mini.any { it.text.contains("AUTH_FAILED") })
    }

    @Test
    fun `log lengkap ringkas OPTIONS dan peer info sebab tetap`() {
        fun line(text: String) = LogLine(text, LogKind.NORMAL)
        val lines = listOf(
            line("OpenVPN: Sending Peer Info:"),
            line("OpenVPN: IV_VER=3.11.8"),
            line("OpenVPN: IV_PLAT=android"),
            line("OpenVPN: OPTIONS:"),
            line("OpenVPN: 0 [ping] 10"),
            line("OpenVPN: 1 [ping-restart] 60"),
            line("OpenVPN: 2 [ifconfig] [10.0.0.2] [10.0.0.1]"),
            line("OpenVPN: PROTOCOL OPTIONS:"),
            line("OpenVPN: key-derivation: OpenVPN PRF"),
            line("OpenVPN: data channel: cipher AES-128-CBC"),
            line("OpenVPN: Session invalidated: KEEPALIVE_TIMEOUT"),
            line("OpenVPN event: AUTH_FAILED")
        )
        val full = LogCompactor.fullDisplay(lines)
        assertTrue(full.none { it.text.contains("IV_") })
        assertTrue(full.none { it.text.contains("[ping]") })
        assertTrue(
            full.any { it.text.contains("opsi push server") }
        )
        assertTrue(
            full.any { it.text.contains("KEEPALIVE_TIMEOUT") }
        )
        assertTrue(full.any { it.text.contains("AUTH_FAILED") })
    }
}
