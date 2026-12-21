package com.luwaklieuk.tunnel.core.update

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdateCheckerTest {

    @Test
    fun `daftar versi resmi terbaca`() {
        val latest = UpdateChecker.parse(
            """
            {
              "versionCode": 216,
              "versionName": "0.2.16",
              "downloadUrl": "https://sfile.co/JpazRaUj3r3",
              "notes": "Catatan rilis"
            }
            """.trimIndent()
        )
        assertEquals(216, latest?.versionCode)
        assertEquals("0.2.16", latest?.versionName)
        assertEquals(
            "https://sfile.co/JpazRaUj3r3",
            latest?.downloadUrl
        )
        assertEquals("Catatan rilis", latest?.notes)
    }

    @Test
    fun `versi lebih baru terdeteksi dari versionCode`() {
        val latest = UpdateChecker.Latest(
            217, "0.2.17", "https://sfile.co/x", ""
        )
        assertTrue(UpdateChecker.isNewer(latest, 216))
        assertFalse(UpdateChecker.isNewer(latest, 217))
        assertFalse(UpdateChecker.isNewer(latest, 218))
    }

    @Test
    fun `url non https ditolak`() {
        assertNull(
            UpdateChecker.parse(
                """{"versionCode":217,"versionName":"0.2.17","downloadUrl":"http://contoh.invalid/x"}"""
            )
        )
    }

    @Test
    fun `daftar rusak gagal jujur bukan crash`() {
        assertNull(UpdateChecker.parse(""))
        assertNull(UpdateChecker.parse("bukan json"))
        assertNull(
            UpdateChecker.parse(
                """{"versionName":"0.2.17"}"""
            )
        )
    }

}
