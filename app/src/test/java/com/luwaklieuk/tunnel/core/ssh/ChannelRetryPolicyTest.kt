package com.luwaklieuk.tunnel.core.ssh

import com.luwaklieuk.tunnel.core.net.DohTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException
import java.net.SocketTimeoutException

/** Retry channel ditolak + klasifikasi DoH (0.2.68). */
class ChannelRetryPolicyTest {

    @Test
    fun `penolakan cepat dicoba ulang sampai batas`() {
        assertTrue(
            ChannelRetryPolicy.shouldRetry(1, 120, true)
        )
        assertTrue(
            ChannelRetryPolicy.shouldRetry(2, 900, true)
        )
        assertFalse(
            ChannelRetryPolicy.shouldRetry(3, 120, true)
        )
    }

    @Test
    fun `timeout lama tidak dicoba ulang`() {
        assertFalse(
            ChannelRetryPolicy.shouldRetry(
                1,
                ChannelRetryPolicy.FAST_FAIL_LIMIT_MS + 1,
                true
            )
        )
    }

    @Test
    fun `disconnect user selalu menang`() {
        assertFalse(
            ChannelRetryPolicy.shouldRetry(1, 10, false)
        )
    }

    @Test
    fun `jeda naik antar percobaan`() {
        assertEquals(300L, ChannelRetryPolicy.delayAfter(1))
        assertEquals(700L, ChannelRetryPolicy.delayAfter(2))
    }

    @Test
    fun `klasifikasi kegagalan doh jujur`() {
        assertEquals(
            "reset",
            DohTest.classifyFailure(
                IOException("Connection reset by peer")
            )
        )
        assertEquals(
            "timeout",
            DohTest.classifyFailure(
                SocketTimeoutException("timed out")
            )
        )
        assertEquals(
            "gagal: IOException",
            DohTest.classifyFailure(IOException("lainnya"))
        )
    }

    @Test
    fun `ringkasan doh menyebut kedua penyedia`() {
        val text = DohTest.summary(
            listOf(
                DohTest.ProviderResult(
                    "Google", true, "OK 210ms"
                ),
                DohTest.ProviderResult(
                    "Cloudflare", false, "reset • 90ms"
                )
            )
        )
        assertEquals(
            "Google OK 210ms · Cloudflare reset • 90ms",
            text
        )
    }
}
