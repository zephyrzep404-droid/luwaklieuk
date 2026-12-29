package com.luwaklieuk.tunnel.core.config

import com.luwaklieuk.tunnel.core.TunnelMode
import com.luwaklieuk.tunnel.core.V2RayProtocol
import com.luwaklieuk.tunnel.core.v2ray.V2RayConfigBuilder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.util.Base64

/**
 * Normalisasi alias method Shadowsocks (0.3.16): nama
 * penyedia chacha20-ietf-poly1305 adalah cipher yang sama
 * dengan chacha20-poly1305 di core Xray. Semua dummy.
 */
class ShadowsocksMethodTest {

    @Test
    fun aliasIetfDinormalisasi() {
        assertEquals(
            "chacha20-poly1305",
            ShadowsocksMethod.normalize("chacha20-ietf-poly1305")
        )
        assertEquals(
            "xchacha20-poly1305",
            ShadowsocksMethod.normalize("xchacha20-ietf-poly1305")
        )
        assertEquals(
            "chacha20-poly1305",
            ShadowsocksMethod.normalize(" CHACHA20-IETF-POLY1305 ")
        )
        assertEquals(
            "aes-256-gcm",
            ShadowsocksMethod.normalize("AES-256-GCM")
        )
        // Tak dikenal: apa adanya, validator yang menolak.
        assertEquals(
            "cipher-aneh",
            ShadowsocksMethod.normalize(" cipher-aneh ")
        )
    }

    private fun success(text: String): ImportResult.Success =
        when (val result = ConfigDetector.import(
            "tempel-teks.txt", text.encodeToByteArray()
        )) {
            is ImportResult.Success -> result
            is ImportResult.Failure ->
                fail("harusnya sukses, gagal: ${result.reason}")
                    .let { throw AssertionError(it) }
        }

    @Test
    fun imporSsUriAliasTernormalisasi() {
        val userInfo = Base64.getUrlEncoder().withoutPadding()
            .encodeToString(
                "chacha20-ietf-poly1305:passdummy"
                    .encodeToByteArray()
            )
        val config = success(
            "ss://$userInfo@ss.example.com:8388#SSDummy"
        ).config
        assertEquals(TunnelMode.SHADOWSOCKS, config.mode)
        assertEquals("chacha20-poly1305", config.v2rayMethod)
    }

    @Test
    fun imporJsonSingBoxAliasTernormalisasi() {
        val config = success(
            """
            {"outbounds":[
              {"type":"shadowsocks","tag":"SS Dummy",
               "server":"ss.example.com","server_port":8388,
               "method":"xchacha20-ietf-poly1305",
               "password":"passdummy"}
            ]}
            """.trimIndent()
        ).config
        assertEquals(TunnelMode.SHADOWSOCKS, config.mode)
        assertEquals("xchacha20-poly1305", config.v2rayMethod)
    }

    @Test
    fun configLamaAliasLolosValidasiDanBuild() {
        // Config yang sudah terimpor sebelum 0.3.16 menyimpan
        // nama alias; CONNECT harus jalan tanpa edit manual.
        val lama = LuwakConfig(
            name = "SS Lama Dummy",
            mode = TunnelMode.SHADOWSOCKS,
            serverHost = "ss.example.com",
            serverPort = 8388,
            v2rayProtocol = V2RayProtocol.SHADOWSOCKS,
            v2rayMethod = "chacha20-ietf-poly1305",
            v2rayPassword = "passdummy",
            sourceFormat = ConfigFormat.LUWAK,
            sourceFileName = "dummy.txt"
        )
        assertNull(V2RayConfigBuilder.validate(lama))
        val json = V2RayConfigBuilder.build(lama)
        assertTrue(json.contains("\"chacha20-poly1305\""))
        assertTrue(!json.contains("ietf"))
    }

    @Test
    fun methodTakDikenalTetapDitolakJujur() {
        val aneh = LuwakConfig(
            name = "SS Aneh Dummy",
            mode = TunnelMode.SHADOWSOCKS,
            serverHost = "ss.example.com",
            serverPort = 8388,
            v2rayProtocol = V2RayProtocol.SHADOWSOCKS,
            v2rayMethod = "cipher-aneh",
            v2rayPassword = "passdummy",
            sourceFormat = ConfigFormat.LUWAK,
            sourceFileName = "dummy.txt"
        )
        val alasan = V2RayConfigBuilder.validate(aneh)
        assertNotNull(alasan)
        assertTrue(alasan!!.contains("cipher-aneh"))
    }
}
