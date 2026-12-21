package com.luwaklieuk.tunnel.core.feedback

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FeedbackIssueUrlTest {

    @Test
    fun `url issue repo terisi judul dan isi terencode`() {
        val url = feedbackIssueUrl(
            FeedbackCategory.LAPORAN_BUG,
            "CONNECT gagal & macet",
            "Langkah: buka aplikasi\nHasil: gagal"
        )
        assertTrue(
            url.startsWith(
                "https://github.com/zephyrzep404-droid/" +
                    "luwaklieuk/issues/new?title="
            )
        )
        assertTrue(url.contains("%26"))
        assertTrue(url.contains("&body="))
        assertTrue(!url.contains(" "))
    }

    @Test
    fun `isi sangat panjang dipotong dengan catatan jujur`() {
        val url = feedbackIssueUrl(
            FeedbackCategory.SARAN,
            "Judul",
            "x".repeat(9000)
        )
        assertTrue(url.length < 6000)
        assertTrue(url.contains("dipotong"))
    }

    @Test
    fun `tanpa info teknis isi hanya tulisan user`() {
        val body = feedbackBody(
            FeedbackCategory.KRITIK, "Judul", "Isi", null
        )
        assertEquals(
            "Kategori: Kritik\nJudul: Judul\n\nIsi:\nIsi",
            body
        )
    }
}
