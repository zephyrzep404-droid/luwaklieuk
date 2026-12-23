package com.luwaklieuk.tunnel.ui.config

import androidx.compose.ui.graphics.Color
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Unit test sanitizer promo HTML (point 20): warna
 * #RRGGBB/#RGB/nama/rgb diterima hanya dari nilai color;
 * gambar/script/tautan/ukuran font/warna latar dibuang;
 * promo tag-saja terdeteksi tidak punya teks tampil.
 * Semua nilai DUMMY.
 */
class PromoHtmlTest {

    private fun colorsOf(html: String): List<Color> =
        renderPromoHtml(html).spanStyles
            .map { it.item.color }
            .filter { it != Color.Unspecified }

    @Test
    fun hexEnamDigitTetapJalan() {
        val out = renderPromoHtml(
            "<b><font color=\"#f472b6\">PROMO</font></b>"
        )
        assertEquals("PROMO", out.text)
        assertEquals(listOf(Color(0xFFF472B6)), colorsOf(
            "<font color=\"#f472b6\">PROMO</font>"
        ))
    }

    @Test
    fun hexTigaDigitDigandakan() {
        assertEquals(
            listOf(Color(0xFFFF00AA)),
            colorsOf("<span style=\"color:#f0a\">x</span>")
        )
    }

    @Test
    fun warnaBernamaDiterima() {
        assertEquals(
            listOf(Color(0xFFFF0000)),
            colorsOf("<font color=\"red\">x</font>")
        )
        assertEquals(
            listOf(Color(0xFFFFD700)),
            colorsOf("<span style=\"color: gold\">x</span>")
        )
        // Nama tak dikenal ditolak, bukan ditebak.
        assertTrue(
            colorsOf("<font color=\"warnabohong\">x</font>")
                .isEmpty()
        )
    }

    @Test
    fun rgbDanRgbaDiterima() {
        assertEquals(
            listOf(Color(0xFFFF8000)),
            colorsOf(
                "<span style=\"color:rgb(255, 128, 0)\">x</span>"
            )
        )
        assertEquals(
            listOf(Color(red = 255, green = 0, blue = 0, alpha = 127)),
            colorsOf(
                "<span style=\"color:rgba(255,0,0,0.5)\">x</span>"
            )
        )
        // Di luar rentang / persen komponen ditolak jujur.
        assertTrue(
            colorsOf(
                "<span style=\"color:rgb(999,0,0)\">x</span>"
            ).isEmpty()
        )
        assertTrue(
            colorsOf(
                "<span style=\"color:rgb(100%,0%,0%)\">x</span>"
            ).isEmpty()
        )
    }

    @Test
    fun warnaLatarDanClassTidakTerbaca() {
        assertTrue(
            colorsOf(
                "<span style=\"background-color:#ff0000\">x</span>"
            ).isEmpty()
        )
        assertTrue(
            colorsOf("<span class=\"red\">x</span>").isEmpty()
        )
    }

    @Test
    fun gambarScriptTautanDibuangTeksTetap() {
        val out = renderPromoHtml(
            "<img src=\"x.png\" alt=\"gambar\">" +
                "<script>alert(1)</script>" +
                "<style>.a{color:red}</style>" +
                "<a href=\"https://example.com\">klik</a> " +
                "<font size=\"7\">besar</font>"
        )
        assertEquals("klik besar", out.text)
        assertTrue(colorsOf(
            "<a href=\"https://example.com\">klik</a>"
        ).isEmpty())
    }

    @Test
    fun promoTagSajaTidakPunyaTeksTampil() {
        assertFalse(promoHtmlHasVisibleText("<img src=\"x.png\">"))
        assertFalse(
            promoHtmlHasVisibleText("<script>alert(1)</script>")
        )
        assertFalse(promoHtmlHasVisibleText("<b></b><br>"))
        assertTrue(promoHtmlHasVisibleText("<b>halo</b>"))
        assertTrue(promoHtmlHasVisibleText("teks polos"))
    }

    @Test
    fun barisMenempelLimaBelasHurufSatuBaris() {
        // Contoh mock conk: spasi ikut dihitung huruf.
        assertEquals(
            "PROMO SSH MURAH",
            promoHtmlStickyLine(
                "PROMO SSH MURAH BANGET HARI INI"
            ).text
        )
        // Lebih pendek dari 15 huruf tampil apa adanya.
        assertEquals(
            "PROMO",
            promoHtmlStickyLine("<b>PROMO</b>").text
        )
        // Baris baru dipadatkan jadi satu spasi, tetap
        // satu baris dan tetap dibatasi 15 huruf.
        assertEquals(
            "satu dua tiga e",
            promoHtmlStickyLine("satu<br>dua   tiga empat").text
        )
        // Kosong/tag-saja tidak menghasilkan baris.
        assertEquals("", promoHtmlStickyLine("").text)
        assertEquals(
            "",
            promoHtmlStickyLine("<img src=\"x.png\">").text
        )
    }

    @Test
    fun barisMenempelWarnaDipertahankan() {
        val out = promoHtmlStickyLine(
            "<font color=\"red\">PROMO SSH MURAH BANGET</font>"
        )
        assertEquals("PROMO SSH MURAH", out.text)
        assertTrue(
            out.spanStyles.any {
                it.item.color == Color(0xFFFF0000)
            }
        )
    }

    @Test
    fun tagDasarDanEntitasTetapJalan() {
        val out = renderPromoHtml(
            "<p>satu</p><li>dua &amp; tiga</li>"
        )
        assertEquals("satu\n\n• dua & tiga", out.text)
    }
}
