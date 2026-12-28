package com.luwaklieuk.tunnel.core.config

import com.luwaklieuk.tunnel.core.TunnelMode
import com.luwaklieuk.tunnel.core.V2RayProtocol
import com.luwaklieuk.tunnel.core.V2RayTransport
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

/**
 * Unit test JSON langganan gaya sing-box (0.3.10):
 * outbounds[] ber-"type" dipetakan per entri, tipe tak
 * didukung dilewati terhitung, JSON Xray mentah lama
 * ber-"protocol" tetap jalur lama. Semua host/kredensial
 * DUMMY — jangan pernah taruh isi langganan asli di test.
 */
class SingBoxJsonTest {

    private fun success(json: String): ImportResult.Success =
        when (val result = ConfigDetector.import(
            "link-langganan.txt", json.encodeToByteArray()
        )) {
            is ImportResult.Success -> result
            is ImportResult.Failure ->
                fail("harusnya sukses, gagal: ${result.reason}")
                    .let { throw AssertionError(it) }
        }

    @Test
    fun singBoxHysteria2VlessShadowsocksTerimpor() {
        val result = success(
            """
            {"outbounds":[
              {"type":"hysteria2","tag":"HY Dummy",
               "server":"hy.example.com","server_port":443,
               "password":"authdummy",
               "obfs":{"type":"salamander",
                       "password":"obfsdummy"},
               "up_mbps":50,"down_mbps":100,
               "tls":{"enabled":true,
                      "server_name":"hy.example.com",
                      "insecure":false,
                      "alpn":["h3"]}},
              {"type":"vless","tag":"VLESS Dummy",
               "server":"vless.example.com","server_port":8443,
               "uuid":"11111111-2222-3333-4444-555555555555",
               "flow":"xtls-rprx-vision",
               "tls":{"enabled":true,
                      "server_name":"vless.example.com"},
               "transport":{"type":"ws","path":"/wsdummy",
                            "headers":{"Host":"cdn.example.com"}}},
              {"type":"shadowsocks","tag":"SS Dummy",
               "server":"ss.example.com","server_port":8388,
               "method":"aes-256-gcm","password":"ssdummy"}
            ]}
            """.trimIndent()
        )
        val configs = listOf(result.config) + result.extraConfigs
        assertEquals(3, configs.size)
        assertEquals(0, result.failedCount)

        val hy = configs[0]
        assertEquals(TunnelMode.HYSTERIA2, hy.mode)
        assertEquals("HY Dummy", hy.name)
        assertEquals("hy.example.com", hy.serverHost)
        assertEquals(443, hy.serverPort)
        assertEquals("authdummy", hy.hysteriaAuth)
        assertEquals("salamander", hy.hysteriaObfsType)
        assertEquals("obfsdummy", hy.hysteriaObfsPassword)
        assertEquals(50, hy.hysteriaUpMbps)
        assertEquals(100, hy.hysteriaDownMbps)
        assertEquals("hy.example.com", hy.sni)
        assertEquals("h3", hy.v2rayAlpn)

        val vless = configs[1]
        assertEquals(TunnelMode.V2RAY, vless.mode)
        assertEquals(V2RayProtocol.VLESS, vless.v2rayProtocol)
        assertEquals(V2RayTransport.WEBSOCKET, vless.v2rayTransport)
        assertEquals(
            "11111111-2222-3333-4444-555555555555",
            vless.v2rayUuid
        )
        assertEquals("xtls-rprx-vision", vless.v2rayFlow)
        assertEquals("/wsdummy", vless.v2rayPath)
        assertEquals("cdn.example.com", vless.v2rayHost)
        assertTrue(vless.v2rayTls)

        val ss = configs[2]
        assertEquals(TunnelMode.SHADOWSOCKS, ss.mode)
        assertEquals("aes-256-gcm", ss.v2rayMethod)
        assertEquals("ssdummy", ss.v2rayPassword)
    }

    @Test
    fun tipeTidakDidukungDilewatiTerhitung() {
        val result = success(
            """
            {"outbounds":[
              {"type":"selector","tag":"Pilih",
               "outbounds":["HY Dummy"]},
              {"type":"direct","tag":"direct"},
              {"type":"hysteria2","tag":"HY Dummy",
               "server":"hy.example.com","server_port":443,
               "password":"authdummy",
               "tls":{"enabled":true,
                      "server_name":"hy.example.com"}}
            ]}
            """.trimIndent()
        )
        assertEquals(TunnelMode.HYSTERIA2, result.config.mode)
        assertEquals(0, result.extraConfigs.size)
        assertEquals(2, result.failedCount)
        assertTrue(result.note.contains("selector"))
        assertTrue(result.note.contains("direct"))
    }

    @Test
    fun semuaTidakDidukungGagalJujur() {
        val result = ConfigDetector.import(
            "link-langganan.txt",
            """
            {"outbounds":[
              {"type":"selector","tag":"Pilih",
               "outbounds":["x"]},
              {"type":"tuic","tag":"TUIC Dummy",
               "server":"tuic.example.com","server_port":443}
            ]}
            """.trimIndent().encodeToByteArray()
        )
        assertTrue(result is ImportResult.Failure)
        val reason = (result as ImportResult.Failure).reason
        assertTrue(reason.contains("tidak ada yang bisa diimpor"))
        assertTrue(reason.contains("tuic"))
    }

    @Test
    fun wireguardEndpointsDanRootArray() {
        val endpoints = success(
            """
            {"endpoints":[
              {"type":"wireguard","tag":"WG Dummy",
               "server":"wg.example.com","server_port":51820,
               "local_address":["10.0.0.2/32"],
               "private_key":"privdummy",
               "peer_public_key":"pubdummy",
               "pre_shared_key":"pskdummy","mtu":1280}
            ]}
            """.trimIndent()
        )
        assertEquals(TunnelMode.WIREGUARD, endpoints.config.mode)
        assertEquals(
            "privdummy",
            endpoints.config.v2rayWireguardPrivateKey
        )
        assertEquals(
            "pubdummy",
            endpoints.config.v2rayWireguardPublicKey
        )
        assertEquals("10.0.0.2/32", endpoints.config.wireguardAddress)
        assertEquals(1280, endpoints.config.wireguardMtu)

        val rootArray = success(
            """
            [{"type":"trojan","tag":"Trojan Dummy",
              "server":"trojan.example.com","server_port":443,
              "password":"trojandummy",
              "tls":{"enabled":true,
                     "server_name":"trojan.example.com"}}]
            """.trimIndent()
        )
        assertEquals(TunnelMode.V2RAY, rootArray.config.mode)
        assertEquals(
            V2RayProtocol.TROJAN,
            rootArray.config.v2rayProtocol
        )
        assertEquals("trojandummy", rootArray.config.v2rayPassword)
    }

    @Test
    fun jsonXrayLamaTetapJalurRaw() {
        val result = success(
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
                 "tlsSettings":
                   {"serverName":"vless.example.com"}}},
              {"protocol":"freedom","tag":"direct"}
            ]}
            """.trimIndent()
        )
        assertEquals(TunnelMode.V2RAY, result.config.mode)
        assertTrue(result.config.rawV2rayJson.isNotBlank())
        assertEquals("vless.example.com", result.config.serverHost)
    }
}
