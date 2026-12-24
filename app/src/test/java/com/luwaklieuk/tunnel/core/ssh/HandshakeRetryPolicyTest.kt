package com.luwaklieuk.tunnel.core.ssh

import com.luwaklieuk.tunnel.core.TunnelMode
import com.luwaklieuk.tunnel.core.config.LuwakConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class HandshakeRetryPolicyTest {

    @Test
    fun `jeda naik bertahap total 45 detik untuk 7 percobaan`() {
        assertEquals(
            listOf(2, 4, 6, 8, 11, 14),
            (1..6).map {
                HandshakeRetryPolicy.delayAfterAttemptSec(it)
            }
        )
    }

    @Test
    fun `tanpa ingatan mulai TLS langsung lalu bergantian`() {
        assertEquals(
            listOf(
                HandshakeRetryPolicy.Method.TLS_DIRECT,
                HandshakeRetryPolicy.Method.PAYLOAD_ENHANCED,
                HandshakeRetryPolicy.Method.TLS_DIRECT
            ),
            HandshakeRetryPolicy.methodOrder(null, 3)
        )
    }

    @Test
    fun `metode terakhir berhasil jadi percobaan pertama`() {
        assertEquals(
            HandshakeRetryPolicy.Method.PAYLOAD_ENHANCED,
            HandshakeRetryPolicy.methodOrder(
                HandshakeRetryPolicy.Method.PAYLOAD_ENHANCED
            ).first()
        )
    }

    @Test
    fun `sidik jari tidak berubah karena kredensial`() {
        val base = LuwakConfig(
            name = "dummy",
            mode = TunnelMode.SSH_SSL_TLS,
            serverHost = "server.contoh.com",
            serverPort = 443,
            sni = "sni.contoh.com",
            sshUsername = "dummyuser",
            sshPassword = "dummypass"
        )
        val otherCreds = base.copy(
            sshUsername = "lain",
            sshPassword = "lainjuga"
        )
        assertEquals(
            HandshakeRetryPolicy.configFingerprint(base),
            HandshakeRetryPolicy.configFingerprint(otherCreds)
        )
        assertFalse(
            HandshakeRetryPolicy.configFingerprint(base)
                .contains("dummy")
        )
    }
}
