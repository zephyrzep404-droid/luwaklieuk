package com.luwaklieuk.tunnel.core.openvpn

import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Gerbang route nol OpenVPN (batch 42 point 6): route TUN
 * nol = gagal jujur, bukan CONNECTED kosong. Profil
 * split-tunnel dengan minimal satu route nyata lolos.
 */
class OpenVpnRouteGateTest {

    @Test
    fun routeNolGagalJujur() {
        val reason = OpenVpnRouteGate.failureReason(0)
        assertTrue(reason != null)
        assertTrue(reason!!, reason.contains("tidak memberi rute"))
        assertTrue(reason, reason.contains("CONNECTED palsu"))
    }

    @Test
    fun routeNegatifJugaGagal() {
        assertTrue(OpenVpnRouteGate.failureReason(-1) != null)
    }

    @Test
    fun routeAdaLolos() {
        assertNull(OpenVpnRouteGate.failureReason(1))
        assertNull(OpenVpnRouteGate.failureReason(24))
    }
}
