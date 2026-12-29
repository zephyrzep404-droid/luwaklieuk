package com.luwaklieuk.tunnel.core.openvpn

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class OpenVpnDiagnosticsTest {

    @Test
    fun `ping push terbaca dari baris OPTIONS dummy`() {
        assertEquals(
            10,
            OpenVpnDiagnostics.pingPushSec("0 [ping] 10")
        )
        assertEquals(
            60,
            OpenVpnDiagnostics.pingRestartPushSec(
                "1 [ping-restart] 60"
            )
        )
    }

    @Test
    fun `baris lain tidak menghasilkan nilai ping`() {
        assertNull(
            OpenVpnDiagnostics.pingPushSec(
                "2 [ifconfig] [10.0.0.2] [10.0.0.1]"
            )
        )
        assertNull(
            OpenVpnDiagnostics.pingRestartPushSec(
                "0 [ping] 10"
            )
        )
    }

    @Test
    fun `baris statistik menyebut TUN transport dan umur paket`() {
        val line = OpenVpnDiagnostics.statsLine(
            tunBytesIn = 0,
            tunBytesOut = 26489,
            transportBytesIn = 1200,
            transportBytesOut = 30000,
            // Core mengembalikan epoch detik.
            lastPacketReceivedMs = 1_700_000_000,
            nowMs = 1_700_000_010_000,
            tunErrorsIn = 7,
            tunErrorsOut = 2
        )
        assertTrue(line.contains("error TUN masuk 7 keluar 2"))
        assertTrue(line.contains("TUN masuk 0 B"))
        assertTrue(line.contains("transport masuk 1200 B"))
        assertTrue(line.contains("10 dtk lalu"))
    }

    @Test
    fun `epoch milidetik tetap terbaca benar`() {
        val line = OpenVpnDiagnostics.statsLine(
            0, 0, 0, 0,
            lastPacketReceivedMs = 1_700_000_000_000,
            nowMs = 1_700_000_005_000
        )
        assertTrue(line.contains("5 dtk lalu"))
    }

    @Test
    fun `alamat jaringan TUN IPv4 dummy`() {
        assertEquals(
            "10.8.0.0",
            OpenVpnDiagnostics.networkAddressV4("10.8.0.2", 30)
        )
        assertEquals(
            "10.8.0.0",
            OpenVpnDiagnostics.networkAddressV4("10.8.0.2", 24)
        )
        assertEquals(
            "0.0.0.0",
            OpenVpnDiagnostics.networkAddressV4("10.8.0.2", 0)
        )
        assertNull(
            OpenVpnDiagnostics.networkAddressV4("bukan-ip", 24)
        )
        assertNull(
            OpenVpnDiagnostics.networkAddressV4("10.8.0.2", 33)
        )
    }

    @Test
    fun `belum ada paket server disebut jujur`() {
        val line = OpenVpnDiagnostics.statsLine(
            0, 0, 0, 0,
            lastPacketReceivedMs = 0,
            nowMs = 5_000
        )
        assertTrue(line.contains("belum ada"))
    }
}
