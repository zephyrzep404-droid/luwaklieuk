package com.luwaklieuk.tunnel.core

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ReconnectPolicyTest {

    @Test
    fun `auth failed tidak di reconnect otomatis`() {
        assertFalse(
            ReconnectPolicy.allowAutoReconnect(
                "Status: Idle \u2022 OpenVPN: AUTH_FAILED"
            )
        )
    }

    @Test
    fun `putus jaringan biasa boleh reconnect`() {
        assertTrue(
            ReconnectPolicy.allowAutoReconnect(
                "Tunnel terputus: jaringan berubah"
            )
        )
    }
}
