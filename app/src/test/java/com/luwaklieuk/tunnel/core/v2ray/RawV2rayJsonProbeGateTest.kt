package com.luwaklieuk.tunnel.core.v2ray

import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Gerbang probe raw JSON (batch 42 point 5) — semua nilai
 * dummy. Rule direct yang mengarahkan tujuan probe
 * (connectivitycheck.gstatic.com / example.com:80, DNS
 * 1.1.1.1 / DNS config:53) tanpa tunnel harus ditolak
 * sebelum core jalan; split-tunnel direct tujuan lain dan
 * raw JSON normal harus tetap lolos.
 */
class RawV2rayJsonProbeGateTest {

    private val proxyOutbound = """
        {"tag":"proxy","protocol":"vless","settings":{"vnext":[
          {"address":"server.example.com","port":443,"users":[
            {"id":"11111111-2222-3333-4444-555555555555"}]}]}}
    """.trimIndent()

    private val directOutbound =
        """{"tag":"direct","protocol":"freedom"}"""

    private val dnsOutbound =
        """{"tag":"dns-out","protocol":"dns"}"""

    private fun raw(
        rules: String,
        outbounds: String = "$proxyOutbound,$directOutbound,$dnsOutbound",
        routingExtra: String = ""
    ): String =
        """{"outbounds":[$outbounds],"routing":{""" +
            """"domainStrategy":"AsIs"$routingExtra,""" +
            """"rules":[$rules]}}"""

    private fun prepare(
        json: String,
        dnsServer: String = "1.1.1.1",
        socksUser: String = ""
    ): RawV2rayJson.Result = RawV2rayJson.prepare(
        json, socksPort = 1080, dnsServer = dnsServer,
        socksUser = socksUser
    )

    private fun assertReady(result: RawV2rayJson.Result) {
        assertTrue(
            "harusnya Ready, dapat $result",
            result is RawV2rayJson.Result.Ready
        )
    }

    private fun assertProbeRejected(result: RawV2rayJson.Result) {
        assertTrue(
            "harusnya Invalid, dapat $result",
            result is RawV2rayJson.Result.Invalid
        )
        val reason = (result as RawV2rayJson.Result.Invalid).reason
        assertTrue(reason, reason.contains("tes koneksi"))
        assertTrue(reason, reason.contains("CONNECTED"))
    }

    @Test
    fun rawNormalSplitTunnelTetapLolos() {
        assertReady(
            prepare(
                raw(
                    """
                    {"type":"field","ip":["geoip:private"],
                     "outboundTag":"direct"},
                    {"type":"field","domain":["geosite:cn"],
                     "ip":["geoip:cn"],"outboundTag":"direct"},
                    {"type":"field","port":"0-65535",
                     "outboundTag":"proxy"}
                    """.trimIndent()
                )
            )
        )
    }

    @Test
    fun directHostProbeDitolak() {
        assertProbeRejected(
            prepare(
                raw(
                    """{"type":"field","domain":[""" +
                        """"full:connectivitycheck.gstatic.com"],""" +
                        """"outboundTag":"direct"}"""
                )
            )
        )
        assertProbeRejected(
            prepare(
                raw(
                    """{"type":"field","domain":["example.com"],""" +
                        """"outboundTag":"direct"}"""
                )
            )
        )
        assertProbeRejected(
            prepare(
                raw(
                    """{"type":"field","domain":["keyword:gstatic"],""" +
                        """"outboundTag":"direct"}"""
                )
            )
        )
        assertProbeRejected(
            prepare(
                raw(
                    """{"type":"field","domain":["geosite:google"],""" +
                        """"outboundTag":"direct"}"""
                )
            )
        )
    }

    @Test
    fun directDnsProbeDitolak() {
        assertProbeRejected(
            prepare(
                raw(
                    """{"type":"field","ip":["1.1.1.1/32"],""" +
                        """"port":"53","network":"udp",""" +
                        """"outboundTag":"direct"}"""
                )
            )
        )
        // DNS config efektif ikut dinilai, bukan hanya 1.1.1.1.
        assertProbeRejected(
            prepare(
                raw(
                    """{"type":"field","ip":["8.8.8.8"],""" +
                        """"outboundTag":"direct"}"""
                ),
                dnsServer = "8.8.8.8"
            )
        )
        // Outbound dns menjawab DNS tanpa tunnel: sama palsunya.
        assertProbeRejected(
            prepare(
                raw(
                    """{"type":"field","port":"53",""" +
                        """"outboundTag":"dns-out"}"""
                )
            )
        )
    }

    @Test
    fun directTujuanLainTetapLolos() {
        // Domain lain + port bukan probe.
        assertReady(
            prepare(
                raw(
                    """{"type":"field","domain":[""" +
                        """"domain:example.org"],"port":"443",""" +
                        """"outboundTag":"direct"}"""
                )
            )
        )
        // Host probe tapi port 443: probe HTTP port 80.
        assertReady(
            prepare(
                raw(
                    """{"type":"field","domain":["example.com"],""" +
                        """"port":"443","outboundTag":"direct"}"""
                )
            )
        )
        // 1.1.1.1 hanya TCP: probe DNS itu UDP, probe HTTP
        // tujuannya domain (AsIs tidak diresolusi ke ip).
        assertReady(
            prepare(
                raw(
                    """{"type":"field","ip":["1.1.1.1"],""" +
                        """"network":"tcp","outboundTag":"direct"}"""
                )
            )
        )
        // 8.8.8.8 direct saat DNS probe ke 1.1.1.1: bukan
        // tujuan probe.
        assertReady(
            prepare(
                raw(
                    """{"type":"field","ip":["8.8.8.8"],""" +
                        """"outboundTag":"direct"}"""
                )
            )
        )
    }

    @Test
    fun urutanRuleDihormati() {
        // Catch-all proxy lebih dulu: direct sesudahnya tidak
        // terjangkau probe.
        assertReady(
            prepare(
                raw(
                    """
                    {"type":"field","port":"0-65535",
                     "outboundTag":"proxy"},
                    {"type":"field","ip":["0.0.0.0/0"],
                     "outboundTag":"direct"}
                    """.trimIndent()
                )
            )
        )
        // Catch-all direct lebih dulu: probe direct.
        assertProbeRejected(
            prepare(
                raw(
                    """
                    {"type":"field","outboundTag":"direct"},
                    {"type":"field","port":"0-65535",
                     "outboundTag":"proxy"}
                    """.trimIndent()
                )
            )
        )
    }

    @Test
    fun outboundDefaultFreedomDigerbang() {
        assertProbeRejected(
            prepare(
                raw(
                    "",
                    outbounds = "$directOutbound,$proxyOutbound"
                )
            )
        )
        // Default freedom tapi rule catch-all proxy mengantar
        // probe ke tunnel: lolos.
        assertReady(
            prepare(
                raw(
                    """{"type":"field","port":"0-65535",""" +
                        """"outboundTag":"proxy"}""",
                    outbounds = "$directOutbound,$proxyOutbound"
                )
            )
        )
    }

    @Test
    fun balancerBisaPilihDirectDitolak() {
        assertProbeRejected(
            prepare(
                raw(
                    """{"type":"field","domain":["example.com"],""" +
                        """"balancerTag":"campur"}""",
                    routingExtra = ""","balancers":[{"tag":"campur",""" +
                        """"selector":["proxy","direct"]}]"""
                )
            )
        )
    }

    @Test
    fun pembatasSumberDanUserDihormati() {
        // Sumber LAN saja: probe dari SOCKS lokal tidak kena.
        assertReady(
            prepare(
                raw(
                    """{"type":"field","source":["192.168.0.0/16"],""" +
                        """"domain":["example.com"],""" +
                        """"outboundTag":"direct"}"""
                )
            )
        )
        // User lain saja: probe sesi ini tidak kena.
        assertReady(
            prepare(
                raw(
                    """{"type":"field","user":["orang-lain"],""" +
                        """"domain":["example.com"],""" +
                        """"outboundTag":"direct"}"""
                ),
                socksUser = "sesi-ini"
            )
        )
    }
}
