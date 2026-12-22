package com.luwaklieuk.tunnel.core.tools

import org.junit.Assert.assertEquals
import org.junit.Test

class IpRenewLogicTest {

    @Test
    fun `interval dikenal dipertahankan`() {
        assertEquals(15, IpRenewLogic.normalizeInterval(15))
        assertEquals(28, IpRenewLogic.normalizeInterval(28))
        assertEquals(60, IpRenewLogic.normalizeInterval(60))
    }

    @Test
    fun `interval asing jatuh ke 28 menit`() {
        assertEquals(28, IpRenewLogic.normalizeInterval(0))
        assertEquals(28, IpRenewLogic.normalizeInterval(999))
    }

    @Test
    fun `jadwal berikutnya sesuai interval`() {
        val now = 1_000_000L
        assertEquals(
            now + 28 * 60_000L,
            IpRenewLogic.nextAt(now, 28)
        )
        assertEquals(
            now + 28 * 60_000L,
            IpRenewLogic.nextAt(now, 7)
        )
    }
}
