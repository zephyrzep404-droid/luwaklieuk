package com.luwaklieuk.tunnel.core.v2ray

import org.junit.Assert.assertEquals
import org.junit.Test

/** Point 12 audit v0.2.44 — nilai dummy semua. */
class WireGuardAllowedIpsTest {

    @Test
    fun allowedIpsMultiBarisDanPemisahCampur() {
        assertEquals(
            listOf(
                "0.0.0.0/0", "::/0", "10.0.0.0/8",
                "192.168.0.0/16"
            ),
            V2RayConfigBuilder.parseAllowedIps(
                "0.0.0.0/0, ::/0\n10.0.0.0/8; " +
                    "192.168.0.0/16 0.0.0.0/0"
            )
        )
    }

    @Test
    fun endpointIpv6DiberiBracket() {
        assertEquals(
            "[2001:db8::1]:51820",
            V2RayConfigBuilder.wireGuardEndpoint(
                "2001:db8::1", 51820
            )
        )
        assertEquals(
            "[2001:db8::1]:51820",
            V2RayConfigBuilder.wireGuardEndpoint(
                "[2001:db8::1]", 51820
            )
        )
        assertEquals(
            "server.example.com:51820",
            V2RayConfigBuilder.wireGuardEndpoint(
                "server.example.com", 51820
            )
        )
    }
}
