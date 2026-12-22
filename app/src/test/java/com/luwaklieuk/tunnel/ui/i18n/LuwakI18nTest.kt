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
}
