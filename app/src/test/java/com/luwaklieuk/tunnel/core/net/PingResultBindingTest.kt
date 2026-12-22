package com.luwaklieuk.tunnel.core.net

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PingResultBindingTest {
    @Test
    fun `host sama hasil ping dipakai`() {
        assertTrue(PingResultBinding.shouldApply("a.example", "a.example"))
    }

    @Test
    fun `host diedit tengah jalan hasil lama tidak menempel`() {
        assertFalse(PingResultBinding.shouldApply("a.example", "b.example"))
    }

    @Test
    fun `host dikosongkan hasil lama tidak dipakai`() {
        assertFalse(PingResultBinding.shouldApply("a.example", ""))
    }
}
