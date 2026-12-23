package com.luwaklieuk.tunnel.core.config

import com.luwaklieuk.tunnel.core.TunnelMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Point 10 audit v0.2.44 — nilai dummy semua. */
class RelativeExpiryTest {

    private fun config(
        expiredInDays: Int?,
        expiresAtEpochMs: Long = 0L
    ) = LuwakConfig(
        name = "dummy",
        mode = TunnelMode.SSH_DIRECT,
        serverHost = "server.example.com",
        serverPort = 22,
        expiredInDays = expiredInDays,
        expiresAtEpochMs = expiresAtEpochMs,
        sourceFormat = ConfigFormat.LUWAK,
        sourceFileName = "dummy.lwk"
    )

    @Test
    fun sisaHariDijangkarJadiTanggalAbsolut() {
        val now = 1_700_000_000_000L
        val anchored = RelativeExpiry.anchor(config(7), now)
        assertNull(anchored.expiredInDays)
        assertEquals(now + 7L * 86_400_000L, anchored.expiresAtEpochMs)
        assertTrue(anchored.importNote.contains("sisa 7 hari"))
    }

    @Test
    fun tanggalAbsolutMenangAtasRelatif() {
        val absolute = 1_800_000_000_000L
        val anchored = RelativeExpiry.anchor(
            config(7, absolute), 1_700_000_000_000L
        )
        assertNull(anchored.expiredInDays)
        assertEquals(absolute, anchored.expiresAtEpochMs)
    }

    @Test
    fun tanpaKeteranganTidakBerubah() {
        val original = config(null)
        assertEquals(
            original,
            RelativeExpiry.anchor(original, 1_700_000_000_000L)
        )
    }
}
