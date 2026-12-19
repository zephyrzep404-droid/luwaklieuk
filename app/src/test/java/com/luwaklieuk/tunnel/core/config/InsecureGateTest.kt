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
        raw: String = "",
        host: String = "server.example.com",
        sni: String = ""
    ) = LuwakConfig(
        name = "Dummy",
        mode = mode,
        serverHost = host,
        serverPort = 443,
        sni = sni,
        allowInsecure = allowInsecure,
        useTls = useTls,
        hysteriaInsecure = hysteriaInsecure,
        rawV2rayJson = raw,
        sourceFormat = ConfigFormat.LUWAK,
        sourceFileName = "dummy.lwk"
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
    fun sshSslTlsChipTlsOffTetapDigerbang() {
        // Antrean 2 A: engine memaksa TLS walau chip
        // OFF, gerbang menilai TLS yang dipakai.
        assertEquals(
            1,
            InsecureGate.assess(
                config(
                    TunnelMode.SSH_SSL_TLS,
                    useTls = false,
                    sni = "bug.example.com"
                )
            ).size
        )
        assertEquals(
            1,
            InsecureGate.assess(
                config(
                    TunnelMode.SSH_SSL_TLS,
                    allowInsecure = true, useTls = false
                )
            ).size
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

    // Antrean keamanan A: hostname TLS SSH.
    @Test
    fun sshTlsSniBedaHostDigerbangSniSamaHostTidak() {
        // Bug-host: hostname tidak terverifikasi.
        assertEquals(
            1,
            InsecureGate.assess(
                config(
                    TunnelMode.SSH_SSL_TLS, useTls = true,
                    sni = "bug.example.com"
                )
            ).size
        )
        // SNI kosong = host domain: wrapTls memverifikasi
        // hostname (HTTPS), tidak perlu dialog.
        assertTrue(
            InsecureGate.assess(
                config(TunnelMode.SSH_SSL_TLS, useTls = true)
            ).isEmpty()
        )
        // SNI eksplisit sama dengan host: terverifikasi.
        assertTrue(
            InsecureGate.assess(
                config(
                    TunnelMode.SSH_SSL_TLS, useTls = true,
                    sni = "server.example.com"
                )
            ).isEmpty()
        )
        // Host IP + SNI kosong: hostname tak terverifikasi.
        assertEquals(
            1,
            InsecureGate.assess(
                config(
                    TunnelMode.SSH_SSL_TLS, useTls = true,
                    host = "203.0.113.7"
                )
            ).size
        )
        // TLS mati: tidak ada yang digerbang.
        assertTrue(
            InsecureGate.assess(
                config(
                    TunnelMode.SSH_DIRECT, useTls = false,
                    sni = "bug.example.com"
                )
            ).isEmpty()
        )
    }

    @Test
    fun rawDirectMatcherSemuDigerbang() {
        // network/inboundTag saja bukan pembatas sungguhan.
        val raw = """
            {"outbounds":[
              {"tag":"proxy","protocol":"vless"},
              {"tag":"direct","protocol":"freedom"}],
             "routing":{"rules":[
               {"type":"field","network":"tcp,udp",
                "inboundTag":["socks-in"],
                "outboundTag":"direct"}]}}
        """.trimIndent()
        assertEquals(
            1,
            InsecureGate.assess(
                config(TunnelMode.V2RAY, raw = raw)
            ).size
        )
    }

    @Test
    fun rawChainingKeFreedomDanSecurityHurufBesarDigerbang() {
        val raw = """
            {"outbounds":[
              {"tag":"proxy","protocol":"vless",
               "streamSettings":{"security":"TLS",
                 "tlsSettings":{"allowInsecure":true},
                 "sockopt":{"dialerProxy":"direct"}}},
              {"tag":"direct","protocol":"freedom"}]}
        """.trimIndent()
        assertEquals(
            2,
            InsecureGate.assess(
                config(TunnelMode.V2RAY, raw = raw)
            ).size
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

    @Test
    fun sidikJariPersetujuanBerubahSaatHostAtauSniDiedit() {
        val base = config(
            TunnelMode.SSH_SSL_TLS, useTls = true,
            sni = "bug.example.net"
        )
        val same = config(
            TunnelMode.SSH_SSL_TLS, useTls = true,
            sni = "bug.example.net"
        )
        val otherSni = config(
            TunnelMode.SSH_SSL_TLS, useTls = true,
            sni = "lain.example.net"
        )
        val otherHost = config(
            TunnelMode.SSH_SSL_TLS, useTls = true,
            host = "server2.example.com",
            sni = "bug.example.net"
        )
        assertEquals(
            InsecureApprovalStore.fingerprint(base),
            InsecureApprovalStore.fingerprint(same)
        )
        assertTrue(
            InsecureApprovalStore.fingerprint(base) !=
                InsecureApprovalStore.fingerprint(otherSni)
        )
        assertTrue(
            InsecureApprovalStore.fingerprint(base) !=
                InsecureApprovalStore.fingerprint(otherHost)
        )
    }

    @Test
    fun teksSniPanjangJelasPilihanPengguna() {
        val reasons = InsecureGate.assess(
            config(
                TunnelMode.SSH_SSL_TLS, useTls = true,
                sni = "bug.example.net"
            )
        )
        assertEquals(1, reasons.size)
        assertTrue(reasons[0].contains("pilihan yang umum"))
        assertTrue(reasons[0].contains("tampil sekali"))
    }

    @Test
    fun v2rayTlsLewatUseTlsAllowInsecureDigerbang() {
        // Antrean 3: TLS efektif v2rayTls ATAU useTls;
        // dulu useTls saja lolos gerbang.
        val c = config(
            TunnelMode.V2RAY, allowInsecure = true,
            useTls = true
        ).copy(
            v2rayProtocol = V2RayProtocol.VLESS,
            v2rayTls = false, v2rayReality = false
        )
        assertTrue(InsecureGate.assess(c).isNotEmpty())
    }

    @Test
    fun v2rayTlsSniBedaHostDigerbangSamaHostTidak() {
        val beda = config(
            TunnelMode.V2RAY, sni = "bug.example.net"
        ).copy(
            v2rayProtocol = V2RayProtocol.VLESS,
            v2rayTls = true, v2rayReality = false
        )
        assertTrue(InsecureGate.assess(beda).isNotEmpty())
        val sama = config(
            TunnelMode.V2RAY, sni = "server.example.com"
        ).copy(
            v2rayProtocol = V2RayProtocol.VLESS,
            v2rayTls = true, v2rayReality = false
        )
        assertTrue(InsecureGate.assess(sama).isEmpty())
    }

    @Test
    fun rawCampuranSempitDanLebarTetapDigerbang() {
        val raw = """
            {"outbounds":[
              {"protocol":"vless","tag":"proxy"},
              {"protocol":"freedom","tag":"direct"}],
             "routing":{"rules":[
              {"type":"field","ip":["geoip:private","0.0.0.0/0"],
               "outboundTag":"direct"}]}}
        """.trimIndent()
        val c = config(TunnelMode.V2RAY, raw = raw)
        assertTrue(InsecureGate.assess(c).isNotEmpty())
    }
}
