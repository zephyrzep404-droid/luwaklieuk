package com.luwaklieuk.tunnel.core.config

import com.luwaklieuk.tunnel.core.config.importers.OpenVpnImporter
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Ringkasan parse OpenVPN (0.2.40 point 8) — semua
 * nilai dummy. Bug lama: rangkaian `+ if-else +` di
 * editor menelan info CA/auth saat proto bawaan
 * (proto tidak ditulis di file).
 */
class OpenVpnParseSummaryTest {

    private val caBlock = "<ca>\nDUMMYCA\n</ca>\n"

    @Test
    fun protoBawaanTetapSebutCaDanAuth() {
        val parsed = OpenVpn.parse(
            "client\n" +
                "remote server.example.com 1194\n" +
                "auth-user-pass\n" +
                caBlock
        )
        val ringkasan = OpenVpn.parseSummary(parsed)
        assertTrue(
            ringkasan,
            ringkasan.contains(
                "Proto: UDP (bawaan, tidak ditulis di file)"
            )
        )
        assertTrue(
            ringkasan,
            ringkasan.contains("CA inline: terbaca")
        )
        assertTrue(
            ringkasan,
            ringkasan.contains("auth-user-pass: terbaca")
        )
    }

    @Test
    fun protoEksplisitTetapSebutCaDanAuth() {
        val parsed = OpenVpn.parse(
            "client\n" +
                "proto tcp-client\n" +
                "remote server.example.com 443\n" +
                "auth-user-pass\n" +
                caBlock
        )
        val ringkasan = OpenVpn.parseSummary(parsed)
        assertTrue(ringkasan, ringkasan.contains("Proto: TCP"))
        assertTrue(
            ringkasan,
            ringkasan.contains("CA inline: terbaca")
        )
        assertTrue(
            ringkasan,
            ringkasan.contains("auth-user-pass: terbaca")
        )
    }

    @Test
    fun tanpaAuthDisebutApaAdanya() {
        val parsed = OpenVpn.parse(
            "client\n" +
                "remote server.example.com 1194\n" +
                caBlock
        )
        val ringkasan = OpenVpn.parseSummary(parsed)
        assertTrue(
            ringkasan,
            ringkasan.contains("CA inline: terbaca")
        )
        assertTrue(
            ringkasan,
            ringkasan.contains("auth-user-pass: tidak ada")
        )
    }

    @Test
    fun catatanImporProtoBawaanSebutCaAuth() {
        val hasil = OpenVpnImporter().import(
            "dummy.ovpn",
            (
                "client\n" +
                    "remote server.example.com 1194\n" +
                    "auth-user-pass\n" +
                    caBlock
                ).encodeToByteArray()
        )
        assertTrue(hasil is ImportResult.Success)
        val note = (hasil as ImportResult.Success).note
        assertTrue(
            note,
            note.contains(
                "Proto: UDP (bawaan, tidak ditulis di file)"
            )
        )
        assertTrue(note, note.contains("CA inline: terbaca"))
        assertTrue(
            note,
            note.contains("auth-user-pass: terbaca")
        )
    }
}
