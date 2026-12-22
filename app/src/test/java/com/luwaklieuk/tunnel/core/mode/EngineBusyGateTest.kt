package com.luwaklieuk.tunnel.core.mode

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Gerbang sibuk engine (0.2.35): CONNECT sesudah batal
 * menunggu start/stop/teardown sesi sebelumnya selesai,
 * tidak ada dua start() di singleton yang sama.
 */
class EngineBusyGateTest {

    @Test
    fun `gerbang bebas saat tidak ada operasi`() {
        val gate = EngineBusyGate()
        assertFalse(gate.isBusy)
    }

    @Test
    fun `sibuk selama operasi berjalan dan bebas sesudahnya`() {
        val gate = EngineBusyGate()
        gate.run {
            assertTrue(gate.isBusy)
        }
        assertFalse(gate.isBusy)
    }

    @Test
    fun `teardown bersarang tetap sibuk sampai semua selesai`() {
        val gate = EngineBusyGate()
        gate.begin()
        gate.begin()
        gate.end()
        assertTrue(gate.isBusy)
        gate.end()
        assertFalse(gate.isBusy)
    }

    @Test
    fun `gerbang bebas lagi walau operasi melempar`() {
        val gate = EngineBusyGate()
        try {
            gate.run { throw IllegalStateException("gagal") }
        } catch (_: IllegalStateException) {
        }
        assertFalse(gate.isBusy)
    }
}
