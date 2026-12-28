package com.luwaklieuk.tunnel.core.config

import com.luwaklieuk.tunnel.core.TunnelMode
import com.luwaklieuk.tunnel.core.V2RayProtocol
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

/**
 * Unit test impor WireGuard (0.3.15): file .conf standar
 * [Interface]/[Peer] dan JSON endpoint gaya sing-box.
 * Bukti HP 0.3.14: keduanya gagal "terbaca sebagai
 * JSON, field server tidak ditemukan". Semua kunci/host
 * DUMMY karangan (huruf berulang) — jangan pernah taruh
 * config asli siapa pun di test.
 */
class WireGuardImportTest {

    private val priv = "A".repeat(43) + "="
    private val pub = "B".repeat(43) + "="
    private val preshared = "C".repeat(43) + "="

    private fun success(
        fileName: String,
        text: String
    ): ImportResult.Success =
        when (val r = ConfigDetector.import(
            fileName, text.encodeToByteArray()
        )) {
            is ImportResult.Success -> r
            is ImportResult.Failure ->
                fail("harusnya sukses, gagal: ${r.reason}")
                    .let { throw AssertionError(it) }
        }

    @Test
    fun confLengkapTerimpor() {
        val result = success(
            "wg-dummy.conf",
            """
            [Interface]
            PrivateKey = $priv
            Address = 10.9.8.2/32, fd00::2/128
            DNS = 10.9.8.1, 1.1.1.1
            MTU = 1280

            [Peer]
            PublicKey = $pub
            PresharedKey = $preshared
            Endpoint = wg.example.com:51820
            AllowedIPs = 0.0.0.0/0, ::/0
            PersistentKeepalive = 25
            """.trimIndent()
        )
        val c = result.config
        assertEquals(TunnelMode.WIREGUARD, c.mode)
        assertEquals(V2RayProtocol.WIREGUARD, c.v2rayProtocol)
        assertEquals("wg-dummy", c.name)
        assertEquals("wg.example.com", c.serverHost)
        assertEquals(51820, c.serverPort)
        assertEquals(priv, c.v2rayWireguardPrivateKey)
        assertEquals(pub, c.v2rayWireguardPublicKey)
        assertEquals(preshared, c.v2rayWireguardPresharedKey)
        assertEquals("10.9.8.2/32", c.wireguardAddress)
        assertEquals("0.0.0.0/0,::/0", c.wireguardAllowedIps)
        assertEquals(1280, c.wireguardMtu)
        assertEquals("10.9.8.1", c.dnsServer)
        assertEquals("1.1.1.1", c.dnsServer2)
        // Keepalive + address kedua disebut jujur.
        assertTrue(result.note.contains("PersistentKeepalive"))
        assertTrue(result.note.contains("Address ada 2"))
    }

    @Test
    fun confMinimalTanpaPresharedMtuDns() {
        val result = success(
            "tempel-teks.txt",
            """
            [Interface]
            PrivateKey = $priv
            Address = 10.9.8.2/32
            [Peer]
            PublicKey = $pub
            Endpoint = 192.0.2.10:51820
            AllowedIPs = 0.0.0.0/0
            """.trimIndent()
        )
        val c = result.config
        assertEquals("", c.v2rayWireguardPresharedKey)
        assertEquals(0, c.wireguardMtu)
        assertEquals("1.1.1.1", c.dnsServer)
        assertEquals("192.0.2.10", c.serverHost)
    }

    @Test
    fun confEndpointIpv6() {
        val result = success(
            "wg6.conf",
            """
            [Interface]
            PrivateKey = $priv
            Address = fd00::2/128
            [Peer]
            PublicKey = $pub
            Endpoint = [2001:db8::1]:51820
            AllowedIPs = ::/0
            """.trimIndent()
        )
        assertEquals("2001:db8::1", result.config.serverHost)
        assertEquals(51820, result.config.serverPort)
    }

    @Test
    fun confKunciRusakDitolakJujur() {
        val result = ConfigDetector.import(
            "wg-rusak.conf",
            """
            [Interface]
            PrivateKey = bukan-kunci
            Address = 10.9.8.2/32
            [Peer]
            PublicKey = $pub
            Endpoint = wg.example.com:51820
            """.trimIndent().encodeToByteArray()
        )
        assertTrue(result is ImportResult.Failure)
        val reason = (result as ImportResult.Failure).reason
        assertTrue(reason.contains("PrivateKey"))
        assertTrue(!reason.contains("bukan-kunci"))
    }

    @Test
    fun jsonEndpointWireGuardSingBoxTerimpor() {
        val result = success(
            "link-langganan.txt",
            """
            {"endpoints":[
              {"type":"wireguard","tag":"WG Dummy",
               "mtu":1280,
               "address":["10.9.8.2/32"],
               "private_key":"$priv",
               "peers":[
                 {"address":"wg.example.com","port":51820,
                  "public_key":"$pub",
                  "pre_shared_key":"$preshared",
                  "allowed_ips":["0.0.0.0/0","::/0"],
                  "persistent_keepalive":25}
               ]}
            ],
             "outbounds":[{"type":"direct","tag":"direct"}]}
            """.trimIndent()
        )
        val c = result.config
        assertEquals(TunnelMode.WIREGUARD, c.mode)
        assertEquals("WG Dummy", c.name)
        assertEquals("wg.example.com", c.serverHost)
        assertEquals(51820, c.serverPort)
        assertEquals(priv, c.v2rayWireguardPrivateKey)
        assertEquals(pub, c.v2rayWireguardPublicKey)
        assertEquals(preshared, c.v2rayWireguardPresharedKey)
        assertEquals("10.9.8.2/32", c.wireguardAddress)
        assertEquals("0.0.0.0/0,::/0", c.wireguardAllowedIps)
        assertEquals(1280, c.wireguardMtu)
    }

    @Test
    fun regresiSingBoxHysteria2TetapJalan() {
        val result = success(
            "link-langganan.txt",
            """
            {"outbounds":[
              {"type":"hysteria2","tag":"HY Dummy",
               "server":"hy.example.com","server_port":443,
               "password":"authdummy",
               "tls":{"enabled":true,
                      "server_name":"hy.example.com"}}
            ]}
            """.trimIndent()
        )
        assertEquals(TunnelMode.HYSTERIA2, result.config.mode)
        assertEquals("hy.example.com", result.config.serverHost)
    }

    @Test
    fun regresiXrayJsonTetapJalurLama() {
        val result = ConfigDetector.import(
            "xray.json",
            """
            {"outbounds":[
              {"protocol":"vless","tag":"proxy",
               "settings":{"vnext":[
                 {"address":"vless.example.com","port":443,
                  "users":[{"id":
                    "11111111-2222-3333-4444-555555555555",
                    "encryption":"none"}]}]},
               "streamSettings":{"network":"tcp",
                 "security":"tls",
                 "tlsSettings":{"serverName":
                   "vless.example.com"}}}
            ]}
            """.trimIndent().encodeToByteArray()
        )
        assertTrue(
            "Xray JSON harus tetap terimpor: $result",
            result is ImportResult.Success
        )
    }
}
