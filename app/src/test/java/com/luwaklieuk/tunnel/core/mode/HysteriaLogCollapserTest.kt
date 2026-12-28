package com.luwaklieuk.tunnel.core.mode

import com.luwaklieuk.tunnel.core.LogCompactor
import com.luwaklieuk.tunnel.core.LogKind
import com.luwaklieuk.tunnel.core.LogLine
import com.luwaklieuk.tunnel.core.LogSanitizer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Perapian log WARN Hysteria2 (v0.3.14). Semua baris
 * dummy meniru bentuk output client, tanpa host/auth
 * asli.
 */
class HysteriaLogCollapserTest {

    private fun noIpv4Line(port: Int): String =
        "2026-12-28T15:49:49Z WARN SOCKS5 TCP error " +
            "{\"addr\": \"127.0.0.1:$port\", " +
            "\"error\": \"dial error: no IPv4 address " +
            "available\"}"

    private fun resetLine(port: Int): String =
        "2026-12-28T15:49:50Z WARN SOCKS5 TCP error " +
            "{\"addr\": \"127.0.0.1:$port\", " +
            "\"error\": \"read tcp4: read: connection " +
            "reset by peer\"}"

    @Test
    fun `ulangan no IPv4 diringkas hitungan baris pertama tampil`() {
        val collapser = HysteriaLogCollapser()
        val first = collapser.offer(noIpv4Line(37902), 1_000L)
        assertEquals(1, first.size)
        assertTrue(first[0].text.startsWith("Hysteria: "))
        assertTrue(
            first[0].text.contains("no IPv4 address available")
        )
        // 19 ulangan berikutnya ditahan, belum ringkasan.
        repeat(19) { i ->
            assertTrue(
                collapser.offer(noIpv4Line(38000 + i), 2_000L)
                    .isEmpty()
            )
        }
        // Ulangan ke-20 memicu satu baris ringkasan.
        val summary = collapser.offer(noIpv4Line(38100), 3_000L)
        assertEquals(1, summary.size)
        assertTrue(summary[0].text.contains("20 koneksi"))
        assertTrue(summary[0].text.contains("IPv6"))
        assertTrue(summary[0].text.contains("(diringkas)"))
    }

    @Test
    fun `ringkasan keluar sesudah 30 detik walau belum 20`() {
        val collapser = HysteriaLogCollapser()
        collapser.offer(resetLine(37908), 0L)
        assertTrue(collapser.offer(resetLine(37910), 5_000L).isEmpty())
        assertTrue(collapser.offer(resetLine(37912), 10_000L).isEmpty())
        val summary = collapser.offer(resetLine(37914), 31_000L)
        assertEquals(1, summary.size)
        assertTrue(summary[0].text.contains("3 koneksi"))
        assertTrue(summary[0].text.contains("connection reset"))
    }

    @Test
    fun `flush akhir mengeluarkan hitungan tertahan`() {
        val collapser = HysteriaLogCollapser()
        collapser.offer(noIpv4Line(37902), 0L)
        collapser.offer(noIpv4Line(37904), 1_000L)
        collapser.offer(noIpv4Line(37906), 2_000L)
        collapser.offer(resetLine(37908), 2_000L)
        collapser.offer(resetLine(37910), 3_000L)
        val flushed = collapser.flush()
        assertEquals(2, flushed.size)
        assertTrue(flushed.any { it.text.contains("2 koneksi") })
        assertTrue(flushed.any { it.text.contains("1 koneksi") })
        // Flush kedua kosong: tidak ada hitungan ganda.
        assertTrue(collapser.flush().isEmpty())
    }

    @Test
    fun `fatal dan connected lolos segera tidak diringkas`() {
        val collapser = HysteriaLogCollapser()
        collapser.offer(noIpv4Line(37902), 0L)
        collapser.offer(noIpv4Line(37904), 1_000L)
        val connected = collapser.offer(
            "2026-12-28T15:49:46Z INFO connected to server " +
                "{\"udpEnabled\": true}",
            2_000L
        )
        // Ringkasan tertahan dulu, lalu baris connected.
        assertEquals(2, connected.size)
        assertTrue(connected[0].text.contains("(diringkas)"))
        assertTrue(
            connected[1].text.contains("connected to server")
        )
        val fatal = collapser.offer(
            "2026-12-28T15:49:47Z FATAL failed to " +
                "initialize client {\"error\": " +
                "\"authentication error, HTTP status " +
                "code: 404\"}",
            3_000L
        )
        assertEquals(1, fatal.size)
        assertTrue(fatal[0].text.contains("FATAL"))
        assertTrue(
            fatal[0].text.contains("authentication error")
        )
        assertEquals(LogKind.PINK, fatal[0].kind)
    }

    @Test
    fun `error SOCKS5 lain diringkas jenis sendiri`() {
        val collapser = HysteriaLogCollapser()
        val line = "2026-12-28T15:49:51Z WARN SOCKS5 " +
            "TCP error {\"error\": \"dial error: i/o " +
            "timeout\"}"
        assertEquals(1, collapser.offer(line, 0L).size)
        assertTrue(collapser.offer(line, 1_000L).isEmpty())
        val flushed = collapser.flush()
        assertEquals(1, flushed.size)
        assertTrue(
            flushed[0].text.contains("error SOCKS5 TCP lain")
        )
    }

    @Test
    fun `diagnostik ada tanpa terbaca sesudah sanitasi`() {
        val withAll = HysteriaLogCollapser.diagnosticText(
            authLength = 67,
            authTwoPart = true,
            hasObfs = true,
            hasSni = true,
            insecure = true,
            hasAlpn = false
        )
        val without = HysteriaLogCollapser.diagnosticText(
            authLength = 24,
            authTwoPart = false,
            hasObfs = false,
            hasSni = false,
            insecure = false,
            hasAlpn = true
        )
        for (raw in listOf(withAll, without)) {
            for (clean in listOf(
                LogSanitizer.sanitize(raw),
                LogSanitizer.sanitizeForDisplay(raw)
            )) {
                assertTrue(
                    "kata penentu hilang di: $clean",
                    !clean.contains("tersamar")
                )
            }
        }
        val cleanWith = LogSanitizer.sanitize(withAll)
        assertTrue(cleanWith.contains("auth 67 karakter"))
        assertTrue(cleanWith.contains("bentuk dua bagian"))
        assertTrue(cleanWith.contains("ada obfs"))
        assertTrue(cleanWith.contains("ada SNI"))
        assertTrue(cleanWith.contains("insecure ya"))
        assertTrue(cleanWith.contains("tanpa ALPN"))
        val cleanWithout = LogSanitizer.sanitize(without)
        assertTrue(cleanWithout.contains("auth 24 karakter"))
        assertTrue(cleanWithout.contains("bentuk satu bagian"))
        assertTrue(cleanWithout.contains("tanpa obfs"))
        assertTrue(cleanWithout.contains("tanpa SNI"))
        assertTrue(cleanWithout.contains("insecure tidak"))
        assertTrue(cleanWithout.contains("ada ALPN"))
    }

    @Test
    fun `ringkasan WARN tidak masuk log mini`() {
        val lines = listOf(
            LogLine(
                "Connecting • Hysteria2", LogKind.CYAN, 1L
            ),
            LogLine(
                "Hysteria: WARN SOCKS5 TCP error " +
                    "no IPv4 address available",
                LogKind.PINK, 2L
            ),
            LogLine(
                "Hysteria2: 20 koneksi tujuan IPv6 " +
                    "ditolak server (tanpa IPv4) — " +
                    "aplikasi jatuh ke IPv4 (diringkas)",
                LogKind.NORMAL, 3L
            ),
            LogLine(
                HysteriaLogCollapser.diagnosticText(
                    24, false, false, true, false, false
                ),
                LogKind.NORMAL, 4L
            ),
            LogLine("TERHUBUNG", LogKind.GREEN, 5L),
            LogLine("Ping: 314 ms", LogKind.NORMAL, 6L)
        )
        val mini = LogCompactor.miniDisplay(lines)
        assertEquals(
            listOf(
                "Menghubungkan • Hysteria2",
                "TERHUBUNG",
                "Ping: 314 ms"
            ),
            mini.map { it.text }
        )
    }
}
