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

    @Test
    fun `alamat utama raw cadangan cermin jsdelivr`() {
        assertEquals(
            UpdateChecker.MANIFEST_URL,
            UpdateChecker.MANIFEST_URLS.first()
        )
        assertEquals(2, UpdateChecker.MANIFEST_URLS.size)
        assertTrue(
            UpdateChecker.MANIFEST_URLS[1]
                .startsWith("https://cdn.jsdelivr.net/")
        )
    }

    @Test
    fun `cek otomatis paling sering sekali sehari`() {
        val day = UpdateChecker.AUTO_CHECK_INTERVAL_MS
        assertTrue(UpdateChecker.shouldAutoCheck(0L, 1000L))
        assertFalse(
            UpdateChecker.shouldAutoCheck(1000L, 1000L + day - 1)
        )
        assertTrue(
            UpdateChecker.shouldAutoCheck(1000L, 1000L + day)
        )
        // Jam mundur tidak mengunci cek selamanya.
        assertTrue(UpdateChecker.shouldAutoCheck(5000L, 1000L))
    }

    @Test
    fun `nanti menyembunyikan versi itu saja`() {
        val v218 = UpdateChecker.Latest(
            218, "0.2.18", "https://sfile.co/x", ""
        )
        val v219 = UpdateChecker.Latest(
            219, "0.2.19", "https://sfile.co/y", ""
        )
        assertTrue(UpdateChecker.shouldNotify(v218, 217, 0))
        assertFalse(UpdateChecker.shouldNotify(v218, 217, 218))
        assertTrue(UpdateChecker.shouldNotify(v219, 217, 218))
        assertFalse(UpdateChecker.shouldNotify(v218, 218, 0))
    }
}
