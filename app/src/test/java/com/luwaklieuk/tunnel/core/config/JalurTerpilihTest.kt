package com.luwaklieuk.tunnel.core.config

import com.luwaklieuk.tunnel.core.SlowDnsType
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
        v2rayTls: Boolean = true,
        useSlowDns: Boolean = false,
        slowDnsType: SlowDnsType = SlowDnsType.AUTO,
        ssPlugin: String = "",
        rawOvpnConfig: String = ""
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
        useSlowDns = useSlowDns,
        slowDnsType = slowDnsType,
        ssPlugin = ssPlugin,
        rawOvpnConfig = rawOvpnConfig,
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
        // 0.2.40 point 7: badge jujur, bukan UDP.
        assertEquals("belum tersedia", jalur.protocolBadge)
        assertFalse(jalur.engineReady)
    }

    @Test
    fun psiphonBadgeBelumTersediaBukanTcp() {
        val jalur = config(TunnelMode.PSIPHON).jalurTerpilih()
        assertEquals("mesin belum tersedia", jalur.layersText)
        assertEquals("belum tersedia", jalur.protocolBadge)
        assertFalse(jalur.engineReady)
    }

    @Test
    fun v2rayHysteria2BadgeBelumTersedia() {
        // H1 point 4: selalu ditolak core, badge jujur.
        val jalur = config(
            TunnelMode.V2RAY,
            v2rayProtocol = V2RayProtocol.HYSTERIA2
        ).jalurTerpilih()
        assertEquals("belum tersedia", jalur.protocolBadge)
        assertFalse(jalur.engineReady)
    }

    @Test
    fun v2rayMkcpBadgeUdpTransportLainTcp() {
        val mkcp = config(
            TunnelMode.V2RAY,
            v2rayTransport = V2RayTransport.MKCP
        ).jalurTerpilih()
        assertEquals("UDP", mkcp.protocolBadge)
        val ws = config(TunnelMode.V2RAY).jalurTerpilih()
        assertEquals("TCP", ws.protocolBadge)
    }

    @Test
    fun v2rayWireguardUdpShadowsocksTcp() {
        val wg = config(
            TunnelMode.V2RAY,
            v2rayProtocol = V2RayProtocol.WIREGUARD
        ).jalurTerpilih()
        assertEquals("UDP", wg.protocolBadge)
        // Shadowsocks: TCP di kabel, UDP lewat UoT.
        val ss = config(
            TunnelMode.V2RAY,
            v2rayProtocol = V2RayProtocol.SHADOWSOCKS
        ).jalurTerpilih()
        assertEquals("TCP", ss.protocolBadge)
    }

    @Test
    fun slowDnsBadgeIkutJenisResolver() {
        val udp = config(
            TunnelMode.SLOW_DNS,
            useSlowDns = true,
            slowDnsType = SlowDnsType.UDP
        ).jalurTerpilih()
        assertEquals("UDP", udp.protocolBadge)
        val tcp = config(
            TunnelMode.SLOW_DNS,
            useSlowDns = true,
            slowDnsType = SlowDnsType.TCP
        ).jalurTerpilih()
        assertEquals("TCP", tcp.protocolBadge)
        val doh = config(
            TunnelMode.SLOW_DNS,
            useSlowDns = true,
            slowDnsType = SlowDnsType.DOH
        ).jalurTerpilih()
        assertEquals("TCP", doh.protocolBadge)
    }

    @Test
    fun wireguardDanHysteria2StandaloneUdp() {
        assertEquals(
            "UDP",
            config(TunnelMode.WIREGUARD)
                .jalurTerpilih().protocolBadge
        )
        assertEquals(
            "UDP",
            config(TunnelMode.HYSTERIA2)
                .jalurTerpilih().protocolBadge
        )
    }

    @Test
    fun shadowsocksPluginBadgeBelumTersedia() {
        val polos = config(TunnelMode.SHADOWSOCKS)
            .jalurTerpilih()
        assertEquals("TCP", polos.protocolBadge)
        val plugin = config(
            TunnelMode.SHADOWSOCKS,
            ssPlugin = "obfs-local;obfs=http"
        ).jalurTerpilih()
        assertEquals("belum tersedia", plugin.protocolBadge)
        assertFalse(plugin.engineReady)
    }

    @Test
    fun openVpnBadgeIkutProtoEfektif() {
        fun badge(ovpn: String) = config(
            TunnelMode.OPEN_VPN,
            rawOvpnConfig = ovpn
        ).jalurTerpilih().protocolBadge
        // Proto tidak ditulis = bawaan udp.
        assertEquals(
            "UDP",
            badge("remote server.example.com 1194\n")
        )
        assertEquals(
            "TCP",
            badge(
                "proto tcp-client\n" +
                    "remote server.example.com 443\n"
            )
        )
        // Token proto di baris remote juga nyata.
        assertEquals(
            "TCP",
            badge("remote server.example.com 443 tcp\n")
        )
        assertEquals(
            "UDP",
            badge(
                "proto udp\n" +
                    "remote server.example.com 1194\n"
            )
        )
    }
}
