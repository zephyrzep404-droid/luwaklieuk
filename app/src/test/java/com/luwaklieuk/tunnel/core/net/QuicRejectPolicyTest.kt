package com.luwaklieuk.tunnel.core.net

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class QuicRejectPolicyTest {

    @Test
    fun `otomatis hanya menyala sesudah UDPGW terbukti gagal`() {
        assertFalse(
            QuicRejectPolicy.shouldReject(
                QuicRejectPolicy.AUTO, true, null
            )
        )
        assertFalse(
            QuicRejectPolicy.shouldReject(
                QuicRejectPolicy.AUTO, true, true
            )
        )
        assertTrue(
            QuicRejectPolicy.shouldReject(
                QuicRejectPolicy.AUTO, true, false
            )
        )
    }

    @Test
    fun `selalu menyala di jalur SSH dan mati tidak pernah`() {
        assertTrue(
            QuicRejectPolicy.shouldReject(
                QuicRejectPolicy.ALWAYS, true, null
            )
        )
        assertTrue(
            QuicRejectPolicy.shouldReject(
                QuicRejectPolicy.ALWAYS, true, true
            )
        )
        assertFalse(
            QuicRejectPolicy.shouldReject(
                QuicRejectPolicy.OFF, true, false
            )
        )
    }

    @Test
    fun `mode non SSH tidak pernah ditolak`() {
        assertFalse(
            QuicRejectPolicy.shouldReject(
                QuicRejectPolicy.ALWAYS, false, false
            )
        )
        assertFalse(
            QuicRejectPolicy.shouldReject(
                QuicRejectPolicy.AUTO, false, false
            )
        )
    }

    @Test
    fun `nilai rusak jatuh ke otomatis`() {
        assertEquals(
            QuicRejectPolicy.AUTO,
            QuicRejectPolicy.sanitized("rusak")
        )
        assertEquals(
            QuicRejectPolicy.AUTO,
            QuicRejectPolicy.sanitized(null)
        )
    }
}
