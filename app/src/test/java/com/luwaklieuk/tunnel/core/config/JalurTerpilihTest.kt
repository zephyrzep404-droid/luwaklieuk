package com.luwaklieuk.tunnel.core.config

import com.luwaklieuk.tunnel.core.TunnelMode
import com.luwaklieuk.tunnel.core.V2RayProtocol
import com.luwaklieuk.tunnel.core.V2RayTransport
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

/** Ringkasan Jalur Terpilih 0.1.109 — semua nilai dummy. */
class JalurTerpilihTest {

    private fun config(
        mode: TunnelMode,
        usePayload: Boolean = false,
        useTls: Boolean = false,
        v2rayProtocol: V2RayProtocol = V2RayProtocol.VLESS,
        v2rayTransport: V2RayTransport =
            V2RayTransport.WEBSOCKET,
        v2rayTls: Boolean = true
    ) = LuwakConfig(
        name = "Dummy",
        mode = mode,
        serverHost = "server.example.com",
        serverPort = 443,
        usePayload = usePayload,
        useTls = useTls,
        v2rayProtocol = v2rayProtocol,
        v2rayTransport = v2rayTransport,
        v2rayTls = v2rayTls,
        sourceFormat = ConfigFormat.LUWAK,
        sourceFileName = "dummy.lwk"
    )

    @Test
    fun sshTlsPayloadLapisanAktifTcp() {
        val jalur = config(
            TunnelMode.SSH_SSL_TLS,
            usePayload = true, useTls = true
        ).jalurTerpilih()
        assertEquals(
            "TLS/SNI + Payload otomatis",
            jalur.layersText
        )
        assertEquals("TCP", jalur.protocolBadge)
    }

    @Test
    fun sshTlsChipOffTetapPayloadOtomatisJujur() {
        // Antrean 2 A: chip OFF pun engine mencoba
        // payload otomatis, Jalur tidak menulis stunnel.
        val jalur = config(
            TunnelMode.SSH_SSL_TLS, useTls = false
        ).jalurTerpilih()
        assertEquals(
            "TLS/SNI + Payload otomatis",
            jalur.layersText
        )
        assertEquals(
            "Sertifikat: rantai CA sistem + " +
                "hostname terverifikasi",
            jalur.certText
        )
    }

    @Test
    fun v2rayNonStreamTransportTlsTersimpanTidakDisebut() {
        val jalur = config(
            TunnelMode.V2RAY,
            v2rayProtocol = V2RayProtocol.SHADOWSOCKS
        ).jalurTerpilih()
        assertEquals("V2Ray · Shadowsocks", jalur.modeText)
        assertEquals("", jalur.layersText)
    }

    @Test
    fun udpCustomMesinBelumTersedia() {
        val jalur = config(TunnelMode.UDP_CUSTOM).jalurTerpilih()
        assertEquals("mesin belum tersedia", jalur.layersText)
        assertEquals("UDP", jalur.protocolBadge)
        assertFalse(jalur.engineReady)
    }
}
