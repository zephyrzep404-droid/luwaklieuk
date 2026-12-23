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
    fun `notes ringkas detail terbawa ke dialog`() {
        val latest = UpdateChecker.parse(
            """{"versionCode":220,"versionName":"0.2.20","downloadUrl":"https://sfile.co/x","notes":"Ringkas: a. Detail: b."}"""
        )
        assertEquals(
            "Ringkas: a. Detail: b.", latest?.notes
        )
    }

    @Test
    fun `dialog sekali per versi baru saja`() {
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

    // Batch 5 release point 31-33 (0.2.49).

    @Test
    fun `manifest per abi dipilih mengikuti hp`() {
        val body = """
            {"versionCode":249,"versionName":"0.2.49",
             "downloadUrl":"https://sfile.co/arm64file",
             "downloadUrlArm64":"https://sfile.co/arm64file",
             "downloadUrlArmeabiV7a":"https://sfile.co/arm32file",
             "sha256Arm64":"${"a".repeat(64)}",
             "sha256ArmeabiV7a":"${"b".repeat(64)}",
             "sizeArm64":33000000,"sizeArmeabiV7a":34000000,
             "notes":"Baru"}
        """.trimIndent()
        val arm64 = UpdateChecker.parse(
            body, listOf("arm64-v8a", "armeabi-v7a")
        )
        assertEquals(
            "https://sfile.co/arm64file", arm64?.downloadUrl
        )
        assertEquals("a".repeat(64), arm64?.sha256)
        assertEquals(33000000L, arm64?.sizeBytes)
        assertTrue(arm64?.downloadMatchesDevice == true)
        val arm32 = UpdateChecker.parse(
            body, listOf("armeabi-v7a")
        )
        assertEquals(
            "https://sfile.co/arm32file", arm32?.downloadUrl
        )
        assertEquals("b".repeat(64), arm32?.sha256)
        assertEquals(34000000L, arm32?.sizeBytes)
        assertTrue(arm32?.downloadMatchesDevice == true)
        assertTrue(arm32?.perAbi == true)
    }

    @Test
    fun `hp 32 bit manifest lama ditandai tidak cocok`() {
        val latest = UpdateChecker.parse(
            """{"versionCode":230,"versionName":"0.2.30","downloadUrl":"https://sfile.co/arm64file"}""",
            listOf("armeabi-v7a")
        )
        assertEquals(false, latest?.downloadMatchesDevice)
        assertEquals(
            "64-bit (arm64-v8a)", latest?.downloadAbiLabel
        )
    }

    @Test
    fun `host unduhan di luar allowlist ditolak`() {
        assertNull(
            UpdateChecker.parse(
                """{"versionCode":249,"versionName":"0.2.49","downloadUrl":"https://contoh.invalid/x"}"""
            )
        )
        assertNull(
            UpdateChecker.parse(
                """{"versionCode":249,"versionName":"0.2.49","downloadUrl":"https://sfile.co/x","downloadUrlArmeabiV7a":"https://contoh.invalid/y"}""",
                listOf("armeabi-v7a")
            )
        )
    }

    @Test
    fun `notes kepanjangan ditolak bukan dipotong`() {
        val notes = "x".repeat(501)
        assertNull(
            UpdateChecker.parse(
                "{\"versionCode\":249,\"versionName\":\"0.2.49\"," +
                    "\"downloadUrl\":\"https://sfile.co/x\"," +
                    "\"notes\":\"" + notes + "\"}"
            )
        )
        val pas = "x".repeat(500)
        assertEquals(
            500,
            UpdateChecker.parse(
                "{\"versionCode\":249,\"versionName\":\"0.2.49\"," +
                    "\"downloadUrl\":\"https://sfile.co/x\"," +
                    "\"notes\":\"" + pas + "\"}"
            )?.notes?.length
        )
    }

    @Test
    fun `sha dan ukuran rusak ditolak`() {
        assertNull(
            UpdateChecker.parse(
                """{"versionCode":249,"versionName":"0.2.49","downloadUrl":"https://sfile.co/x","sha256Arm64":"abc"}"""
            )
        )
        assertNull(
            UpdateChecker.parse(
                """{"versionCode":249,"versionName":"0.2.49","downloadUrl":"https://sfile.co/x","sizeArm64":0}"""
            )
        )
        assertNull(
            UpdateChecker.parse(
                """{"versionCode":0,"versionName":"0.2.49","downloadUrl":"https://sfile.co/x"}"""
            )
        )
    }
}
