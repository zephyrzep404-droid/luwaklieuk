package com.luwaklieuk.tunnel.core.net

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class Ipv6TcpRejectPolicyTest {

    @Test
    fun `nyala hanya jalur SSH SlowDNS`() {
        assertTrue(
            Ipv6TcpRejectPolicy.shouldReject(true, true)
        )
        assertFalse(
            Ipv6TcpRejectPolicy.shouldReject(true, false)
        )
    }

    @Test
    fun `mati tidak pernah menolak`() {
        assertFalse(
            Ipv6TcpRejectPolicy.shouldReject(false, true)
        )
        assertFalse(
            Ipv6TcpRejectPolicy.shouldReject(false, false)
        )
    }
}
