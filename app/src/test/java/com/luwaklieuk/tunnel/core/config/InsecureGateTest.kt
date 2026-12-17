package com.luwaklieuk.tunnel.core.config

import com.luwaklieuk.tunnel.core.TunnelMode
import com.luwaklieuk.tunnel.core.V2RayProtocol
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Gerbang insecure tunggal 0.1.100 — semua nilai dummy. */
class InsecureGateTest {

    private fun config(
        mode: TunnelMode,
        allowInsecure: Boolean = false,
        useTls: Boolean = false,
        hysteriaInsecure: Boolean = false,
        raw: String = ""
    ) = LuwakConfig(
        name = "Dummy",
        mode = mode,
        serverHost = "server.example.com",
        serverPort = 443,
        allowInsecure = allowInsecure,
        useTls = useTls,
        hysteriaInsecure = hysteriaInsecure,
        rawV2rayJson = raw
    )

    @Test
    fun sshTlsAllowInsecureEfektifDigerbang() {
        assertEquals(
            1,
            InsecureGate.assess(
                config(
                    TunnelMode.SSH_SSL_TLS,
                    allowInsecure = true, useTls = true
                )
            ).size
        )
        // Tersimpan-saja (TLS mati) tidak digerbang.
        assertTrue(
            InsecureGate.assess(
                config(
                    TunnelMode.SSH_DIRECT,
                    allowInsecure = true, useTls = false
                )
            ).isEmpty()
        )
    }

    @Test
    fun hysteriaInsecureDigerbang() {
        assertEquals(
            1,
            InsecureGate.assess(
                config(
                    TunnelMode.HYSTERIA2,
                    hysteriaInsecure = true
                )
            ).size
        )
    }

    @Test
    fun rawAllowInsecureDanDirectLuasDigerbang() {
        val raw = """
            {"outbounds":[
              {"tag":"proxy","protocol":"vless",
               "streamSettings":{"security":"tls",
                 "tlsSettings":{"allowInsecure":true}}},
              {"tag":"direct","protocol":"freedom"}],
             "routing":{"rules":[
               {"type":"field","ip":["0.0.0.0/0"],
                "outboundTag":"direct"}]}}
        """.trimIndent()
        assertEquals(
            2,
            InsecureGate.assess(
                config(TunnelMode.V2RAY, raw = raw)
            ).size
        )
    }

    @Test
    fun rawSplitTunnelSempitTidakDigerbang() {
        val raw = """
            {"outbounds":[
              {"tag":"proxy","protocol":"vless",
               "streamSettings":{"security":"reality",
                 "tlsSettings":{"allowInsecure":true}}},
              {"tag":"direct","protocol":"freedom"}],
             "routing":{"rules":[
               {"type":"field","ip":["geoip:private"],
                "outboundTag":"direct"}]}}
        """.trimIndent()
        assertTrue(
            InsecureGate.assess(
                config(TunnelMode.V2RAY, raw = raw)
            ).isEmpty()
        )
    }

    @Test
    fun v2rayRealityAllowInsecureTidakEfektif() {
        val cfg = config(
            TunnelMode.V2RAY, allowInsecure = true
        ).copy(
            v2rayProtocol = V2RayProtocol.VLESS,
            v2rayTls = true,
            v2rayReality = true
        )
        assertTrue(InsecureGate.assess(cfg).isEmpty())
    }
}
