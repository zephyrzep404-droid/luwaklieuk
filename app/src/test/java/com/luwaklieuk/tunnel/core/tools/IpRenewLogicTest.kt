package com.luwaklieuk.tunnel.core.tools

import com.luwaklieuk.tunnel.core.TunnelMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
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

    @Test
    fun `dropdown Mati dan interval dikenal dipertahankan`() {
        assertEquals(0, IpRenewLogic.normalizeSchedule(0))
        assertEquals(15, IpRenewLogic.normalizeSchedule(15))
        assertEquals(30, IpRenewLogic.normalizeSchedule(30))
        assertEquals(0, IpRenewLogic.normalizeSchedule(7))
        assertEquals(0, IpRenewLogic.normalizeSchedule(999))
    }

    @Test
    fun `migrasi switch lama ke dropdown jujur`() {
        // Switch ON lama jadi intervalnya.
        assertEquals(
            28,
            IpRenewLogic.migrateSchedule(null, true, 28)
        )
        // Switch OFF lama jadi Mati.
        assertEquals(
            0,
            IpRenewLogic.migrateSchedule(null, false, 28)
        )
        // Dropdown tersimpan menang atas kunci lama.
        assertEquals(
            0,
            IpRenewLogic.migrateSchedule(0, true, 28)
        )
        assertEquals(
            60,
            IpRenewLogic.migrateSchedule(60, false, 28)
        )
    }

    @Test
    fun `jeda coba ulang mati 1 2 3 5 detik`() {
        assertEquals(5, IpRenewLogic.OFF_ATTEMPTS)
        assertEquals(0L, IpRenewLogic.offDelayBeforeAttempt(1))
        assertEquals(
            1_000L, IpRenewLogic.offDelayBeforeAttempt(2)
        )
        assertEquals(
            2_000L, IpRenewLogic.offDelayBeforeAttempt(3)
        )
        assertEquals(
            3_000L, IpRenewLogic.offDelayBeforeAttempt(4)
        )
        assertEquals(
            5_000L, IpRenewLogic.offDelayBeforeAttempt(5)
        )
    }

    @Test
    fun `kelompok mode SlowDNS menang atas SSH dan Xray`() {
        assertEquals(
            IpRenewGroup.SLOW_DNS,
            IpRenewLogic.groupFor(TunnelMode.SLOW_DNS, true)
        )
        assertEquals(
            IpRenewGroup.SLOW_DNS,
            IpRenewLogic.groupFor(TunnelMode.V2RAY, true)
        )
        assertEquals(
            IpRenewGroup.XRAY,
            IpRenewLogic.groupFor(TunnelMode.V2RAY, false)
        )
        assertEquals(
            IpRenewGroup.SSH,
            IpRenewLogic.groupFor(
                TunnelMode.SSH_SSL_TLS, false
            )
        )
        assertEquals(
            IpRenewGroup.NONE,
            IpRenewLogic.groupFor(TunnelMode.OPEN_VPN, false)
        )
    }

    @Test
    fun `pemicu otomatis hanya kelompok ON dan cooldown lewat`() {
        val now = 10_000_000L
        val settings = IpRenewSettings(
            autoSlowDns = true,
            lastAutoAtMs = 0L
        )
        assertTrue(
            IpRenewLogic.shouldAutoTrigger(
                settings, IpRenewGroup.SLOW_DNS, true, now
            )
        )
        // Kelompok toggle OFF tidak memicu.
        assertFalse(
            IpRenewLogic.shouldAutoTrigger(
                settings, IpRenewGroup.SSH, true, now
            )
        )
        // Sambung Ulang Otomatis OFF tidak memicu.
        assertFalse(
            IpRenewLogic.shouldAutoTrigger(
                settings, IpRenewGroup.SLOW_DNS, false, now
            )
        )
        // Cooldown belum lewat tidak memicu berulang.
        assertFalse(
            IpRenewLogic.shouldAutoTrigger(
                settings.copy(lastAutoAtMs = now - 60_000L),
                IpRenewGroup.SLOW_DNS, true, now
            )
        )
        // Mode tanpa toggle tidak pernah memicu.
        assertFalse(
            IpRenewLogic.shouldAutoTrigger(
                settings.copy(autoSsh = true, autoXray = true),
                IpRenewGroup.NONE, true, now
            )
        )
    }
}
