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
    fun `fail fast dan timeout final tidak di reconnect`() {
        assertFalse(
            ReconnectPolicy.allowAutoReconnect(
                "OpenVPN: DECRYPT_ERROR berulang \u2014 berhenti"
            )
        )
        assertFalse(
            ReconnectPolicy.allowAutoReconnect(
                "OpenVPN: KEEPALIVE_TIMEOUT berulang"
            )
        )
        assertTrue(
            ReconnectPolicy.isFinalFailure(
                "OpenVPN: timeout 90 detik menunggu CONNECTED"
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
