package com.luwaklieuk.tunnel.ui.i18n

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test

class LuwakI18nTest {
    @Before fun english() { LuwakI18n.language = AppLanguage.ENGLISH }
    @After fun restore() { LuwakI18n.language = AppLanguage.SYSTEM }

    @Test fun `teks batch baru terjemah`() {
        assertEquals("Back Up All", tr("Cadangkan Semua"))
        assertEquals("Check for Updates", tr("Cek Update"))
        assertEquals("TEMPORARY V2RAY OPTIONS", tr("OPSI V2RAY SEMENTARA"))
        assertEquals("TRAFFIC", tr("TRAFIK"))
    }

    @Test fun `teks dinamis pola terjemah nilai dipertahankan`() {
        assertEquals("15 min", tr("15 menit"))
        assertEquals("Last result: OK", tr("Hasil terakhir: OK"))
        assertEquals(
            "Validity: config states 30 days (relative, no end date) — " +
                "real remaining time unknown; this number is not used " +
                "by the app to block CONNECT.",
            tr(
                "Masa aktif: konfig menyebut 30 hari (relatif, tanpa " +
                    "tanggal akhir) — sisa nyata tidak diketahui; angka " +
                    "ini tidak dipakai aplikasi untuk memblokir CONNECT."
            )
        )
    }

    @Test fun `indonesia tidak diubah`() {
        LuwakI18n.language = AppLanguage.INDONESIA
        assertEquals("Cadangkan Semua", tr("Cadangkan Semua"))
    }

    @Test fun `batch 4 dialog update dan pengingat 3 hari`() {
        assertEquals("ABOUT", tr("TENTANG"))
        assertEquals(
            "New version v0.2.48 available (installed v0.2.47).",
            tr("Versi baru v0.2.48 tersedia (terpasang v0.2.47).")
        )
        assertEquals(
            "New version v0.2.48 available (installed v0.2.47)." +
                "\n\nLater = reminded again in 3 days. " +
                "Manual Check for Updates still works anytime.",
            tr(
                "Versi baru v0.2.48 tersedia (terpasang v0.2.47)." +
                    "\n\nNanti = diingatkan lagi dalam 3 hari. " +
                    "Cek Update manual tetap bisa kapan saja."
            )
        )
        assertEquals(
            "Already on the latest version v0.2.48.",
            tr("Sudah versi terbaru v0.2.48.")
        )
    }

    @Test fun `batch 4 notice dan teks dinamis`() {
        assertEquals("Log exported (12 lines)", tr("Log diekspor (12 baris)"))
        assertEquals("WAIT", tr("TUNGGU"))
        assertEquals(
            "Connected — tap to open the app",
            tr("Terhubung — ketuk untuk buka app")
        )
        assertEquals("New SSH Direct Config", tr("Buat Konfig SSH Direct"))
        assertEquals(
            "Selected Mode: SSH Direct",
            tr("Mode Terpilih: SSH Direct")
        )
        assertEquals(
            " (last 07:16, checking…)",
            tr(" (terakhir 07:16, mengecek…)")
        )
        assertEquals("Mobile data", tr("Data seluler"))
    }

    @Test fun `batch 4 kamus tanpa kunci duplikat`() {
        val keys = LuwakI18n.EN_ALL_ENTRIES.map { it.first }
        assertEquals(keys.size, keys.distinct().size)
    }

    @Test fun `batch 4 resolver bahasa sistem jujur`() {
        assertEquals(true, resolveEnglish(AppLanguage.ENGLISH, "id"))
        assertEquals(false, resolveEnglish(AppLanguage.INDONESIA, "en"))
        assertEquals(true, resolveEnglish(AppLanguage.SYSTEM, "en"))
        assertEquals(false, resolveEnglish(AppLanguage.SYSTEM, "id"))
        assertEquals(false, resolveEnglish(AppLanguage.SYSTEM, "fr"))
    }
}
