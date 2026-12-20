package com.luwaklieuk.tunnel.core.settings

import org.junit.Assert.assertEquals
import org.junit.Test

class HomeCardOrderTest {
    @Test
    fun `urutan tersimpan dipertahankan`() {
        assertEquals(
            listOf("BANNER", "JALUR", "LOG", "TRAFIK"),
            AppSettingsStore.parseHomeCardOrder(
                "BANNER,JALUR,LOG,TRAFIK"
            )
        )
    }

    @Test
    fun `id asing duplikat dibuang yang hilang ditambah`() {
        assertEquals(
            listOf("LOG", "JALUR", "TRAFIK", "BANNER"),
            AppSettingsStore.parseHomeCardOrder(
                "LOG,ASING,LOG,JALUR"
            )
        )
    }

    @Test
    fun `kosong jatuh ke urutan asal`() {
        assertEquals(
            AppSettingsStore.HOME_CARD_IDS,
            AppSettingsStore.parseHomeCardOrder(null)
        )
        assertEquals(
            AppSettingsStore.HOME_CARD_IDS,
            AppSettingsStore.parseHomeCardOrder("")
        )
    }
}
