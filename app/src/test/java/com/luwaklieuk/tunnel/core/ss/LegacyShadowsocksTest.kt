package com.luwaklieuk.tunnel.core.ss

import com.luwaklieuk.tunnel.core.TunnelMode
import com.luwaklieuk.tunnel.core.V2RayProtocol
import com.luwaklieuk.tunnel.core.config.ConfigFormat
import com.luwaklieuk.tunnel.core.config.ConfigValidator
import com.luwaklieuk.tunnel.core.config.LuwakConfig

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LegacyShadowsocksTest {

    @Test
    fun parsePluginObfsHttp() {
        val (plugin, problem) = LegacyShadowsocks.parsePlugin(
            "obfs-local;obfs=http;obfs-host=example.test"
        )
        assertNull(problem)
        assertEquals("http", plugin?.obfsType)
        assertEquals("example.test", plugin?.obfsHost)
    }

    @Test
    fun parsePluginObfsTls() {
        val (plugin, problem) = LegacyShadowsocks.parsePlugin(
            "obfs-local;obfs=tls;obfs-host=example.test"
        )
        assertNull(problem)
        assertEquals("tls", plugin?.obfsType)
    }

    @Test
    fun pluginLainDitolakJujur() {
        val (plugin, problem) = LegacyShadowsocks.parsePlugin(
            "v2ray-plugin;mode=websocket"
        )
        assertNull(plugin)
        assertNotNull(problem)
    }

    @Test
    fun evpBytesToKeyPanjangBenar() {
        val key = LegacyShadowsocks.evpBytesToKey(
            "dummy".toByteArray(), 32
        )
        assertEquals(32, key.size)
        // Deterministik untuk password sama.
        assertArrayEquals(
            key,
            LegacyShadowsocks.evpBytesToKey(
                "dummy".toByteArray(), 32
            )
        )
    }

    @Test
    fun cipherCfbRoundTrip() {
        val iv = ByteArray(16) { it.toByte() }
        val plain = "halo shadowsocks legacy".toByteArray()
        val enc = LegacyShadowsocks.newCipher(
            "aes-256-cfb", "dummy-password", iv, true
        ).doFinal(plain)
        val dec = LegacyShadowsocks.newCipher(
            "aes-256-cfb", "dummy-password", iv, false
        ).doFinal(enc)
        assertArrayEquals(plain, dec)
    }

    @Test
    fun headerAlamatDomain() {
        val header = LegacyShadowsocks.addressHeader(
            3, "example.test".toByteArray(), 443
        )
        assertEquals(3, header[0].toInt())
        assertEquals(12, header[1].toInt())
        assertTrue(header.size == 1 + 1 + 12 + 2)
    }

    private fun ssConfig(
        mode: TunnelMode,
        method: String,
        plugin: String
    ) = LuwakConfig(
        name = "Dummy",
        mode = mode,
        serverHost = "server.example.com",
        serverPort = 443,
        v2rayProtocol = V2RayProtocol.SHADOWSOCKS,
        v2rayPassword = "dummy-password",
        v2rayMethod = method,
        ssPlugin = plugin,
        sourceFormat = ConfigFormat.LUWAK,
        sourceFileName = "dummy.lwk"
    )

    @Test
    fun standaloneLegacyPluginLolosValidator() {
        // Regresi HP 0.3.1: validator membatalkan CONNECT
        // sebelum engine legacy sempat jalan.
        assertNull(
            ConfigValidator.validate(
                ssConfig(
                    TunnelMode.SHADOWSOCKS,
                    "aes-256-cfb",
                    "obfs-local;obfs=http;obfs-host=example.test"
                )
            )
        )
        assertTrue(
            LegacyShadowsocks.usesLegacyPath(
                ssConfig(
                    TunnelMode.SHADOWSOCKS,
                    "aes-256-cfb",
                    "obfs-local;obfs=http"
                )
            )
        )
    }

    @Test
    fun standaloneAeadTanpaPluginTetapXray() {
        val config = ssConfig(
            TunnelMode.SHADOWSOCKS, "aes-256-gcm", ""
        )
        assertNull(ConfigValidator.validate(config))
        assertTrue(!LegacyShadowsocks.usesLegacyPath(config))
    }

    @Test
    fun v2rayPluginTetapDitolakJujur() {
        assertNotNull(
            ConfigValidator.validate(
                ssConfig(
                    TunnelMode.V2RAY,
                    "aes-256-cfb",
                    "obfs-local;obfs=http"
                )
            )
        )
    }

    @Test
    fun standaloneAeadPluginDitolakJujur() {
        assertNotNull(
            ConfigValidator.validate(
                ssConfig(
                    TunnelMode.SHADOWSOCKS,
                    "aes-256-gcm",
                    "obfs-local;obfs=http"
                )
            )
        )
    }
}
