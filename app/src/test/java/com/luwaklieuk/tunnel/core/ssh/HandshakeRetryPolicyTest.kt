package com.luwaklieuk.tunnel.core.ssh

import org.junit.Assert.assertEquals
import org.junit.Test

class HandshakeRetryPolicyTest {
    @Test
    fun jedaTetapTigaDetik() {
        assertEquals(
            listOf(3, 3, 3, 3, 3, 3),
            (1..6).map {
                HandshakeRetryPolicy.delayAfterAttemptSec(it)
            }
        )
    }

    @Test
    fun urutanMetodeBergantian() {
        assertEquals(
            HandshakeRetryPolicy.Method.TLS_DIRECT,
            HandshakeRetryPolicy.methodOrder(null, 7)[0]
        )
        assertEquals(
            HandshakeRetryPolicy.Method.PAYLOAD_ENHANCED,
            HandshakeRetryPolicy.methodOrder(null, 7)[1]
        )
        assertEquals(
            HandshakeRetryPolicy.Method.PAYLOAD_ENHANCED,
            HandshakeRetryPolicy.methodOrder(
                HandshakeRetryPolicy.Method.PAYLOAD_ENHANCED,
                7
            )[0]
        )
    }
}
