package com.luwaklieuk.tunnel.core

import com.luwaklieuk.tunnel.core.mode.SlowDnsEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Batch C SlowDNS (0.2.65): resolver jujur + pesan gagal. */
class SlowDnsBatchCTest {

    @Test
    fun `alamat terisi saat Otomatis dipakai sebagai UDP`() {
        assertEquals(
            SlowDnsType.UDP,
            SlowDnsResolverPresets.typeForAddress(
                SlowDnsType.AUTO, "8.8.8.8"
            )
        )
    }

    @Test
    fun `alamat https dan 853 saat Otomatis jadi DoH DoT`() {
        assertEquals(
            SlowDnsType.DOH,
            SlowDnsResolverPresets.typeForAddress(
                SlowDnsType.AUTO, "https://dns.example/dns-query"
            )
        )
        assertEquals(
            SlowDnsType.DOT,
            SlowDnsResolverPresets.typeForAddress(
                SlowDnsType.AUTO, "dns.example:853"
            )
        )
    }

    @Test
    fun `alamat dikosongkan balik Otomatis`() {
        assertEquals(
            SlowDnsType.AUTO,
            SlowDnsResolverPresets.typeForAddress(
                SlowDnsType.UDP, ""
            )
        )
        assertEquals(
            SlowDnsType.AUTO,
            SlowDnsResolverPresets.typeForAddress(
                SlowDnsType.DOH, "  "
            )
        )
    }

    @Test
    fun `pilihan manual DoH DoT dihormati`() {
        assertEquals(
            SlowDnsType.DOH,
            SlowDnsResolverPresets.typeForAddress(
                SlowDnsType.DOH, "https://dns.example/dns-query"
            )
        )
        assertEquals(
            SlowDnsType.DOT,
            SlowDnsResolverPresets.typeForAddress(
                SlowDnsType.DOT, "dns.example:853"
            )
        )
    }

    @Test
    fun `chip Otomatis dengan alamat terisi tidak menjebak`() {
        assertEquals(
            SlowDnsType.UDP,
            SlowDnsResolverPresets.typeForChip(
                SlowDnsType.AUTO, "8.8.8.8"
            )
        )
        assertEquals(
            SlowDnsType.AUTO,
            SlowDnsResolverPresets.typeForChip(
                SlowDnsType.AUTO, ""
            )
        )
    }

    @Test
    fun `pesan gagal tiga percobaan persis mock`() {
        val lines = SlowDnsEngine.failureLines(
            listOf("TXT (compat)", "NULL", "TXT (alternatif)"),
            SlowDnsType.UDP
        )
        assertEquals(
            "SlowDNS gagal: server tidak menjawab " +
                "sesudah 3 percobaan (TXT, NULL, " +
                "TXT alternatif).",
            lines[0]
        )
        assertEquals(
            "Handshake SlowDNS tidak dijawab — ini " +
                "belum membuktikan server custom atau " +
                "akun salah. Periksa: resolver, " +
                "nameserver + public key pasangan " +
                "provider, dan akun SSH masih aktif.",
            lines[1]
        )
        assertTrue(lines.drop(2).all {
            it.startsWith("SlowDNS detail:")
        })
    }

    @Test
    fun `pesan gagal record eksplisit satu percobaan jujur`() {
        val lines = SlowDnsEngine.failureLines(
            listOf("NULL"), SlowDnsType.UDP
        )
        assertTrue(lines[0].contains("1 percobaan (NULL)"))
    }

    @Test
    fun `log mini hanya dua baris pesan gagal`() {
        val lines = SlowDnsEngine.failureLines(
            listOf("TXT (compat)", "NULL", "TXT (alternatif)"),
            SlowDnsType.UDP
        ).map { LogLine(it, LogKind.PINK) }
        val mini = LogCompactor.miniDisplay(lines)
        assertEquals(2, mini.size)
        assertEquals(lines[0].text, mini[0].text)
        assertEquals(lines[1].text, mini[1].text)
    }
}
