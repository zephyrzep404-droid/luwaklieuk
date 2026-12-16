package com.luwaklieuk.tunnel.core.config.importers

import com.luwaklieuk.tunnel.core.TunnelMode
import com.luwaklieuk.tunnel.core.V2RayProtocol
import com.luwaklieuk.tunnel.core.V2RayTransport
import com.luwaklieuk.tunnel.core.config.ImportResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.util.Base64

/**
 * Unit test parser link URI / akun teks (UriImporter).
 * Semua host/kredensial DUMMY (example.com) — jangan pernah
 * taruh config asli di test.
 */
class UriImporterTest {

    private fun importText(text: String): ImportResult =
        UriImporter().import("tempel.txt", text.encodeToByteArray())

    private fun success(text: String): ImportResult.Success =
        when (val result = importText(text)) {
            is ImportResult.Success -> result
            is ImportResult.Failure ->
                fail("harusnya sukses, gagal: ${result.reason}")
                    .let { throw AssertionError(it) }
        }

    private fun failure(text: String): ImportResult.Failure =
        when (val result = importText(text)) {
            is ImportResult.Failure -> result
            is ImportResult.Success ->
                fail("harusnya gagal, malah sukses: ${result.config}")
                    .let { throw AssertionError(it) }
        }

    @Test
    fun vlessRealityWebsocketTerbaca() {
        val result = success(
            "vless://11111111-2222-3333-4444-555555555555" +
                "@vless.example.com:443?security=reality&type=ws" +
                "&host=cdn.example.com&path=%2Fws&sni=bug.example.com" +
                "&pbk=PUBKEYDUMMY&sid=ab12&fp=firefox#Server%20Satu"
        )
        val config = result.config
        assertEquals(TunnelMode.V2RAY, config.mode)
        assertEquals(V2RayProtocol.VLESS, config.v2rayProtocol)
        assertEquals(V2RayTransport.WEBSOCKET, config.v2rayTransport)
        assertEquals("vless.example.com", config.serverHost)
        assertEquals(443, config.serverPort)
        assertEquals(
            "11111111-2222-3333-4444-555555555555", config.v2rayUuid
        )
        assertTrue(config.v2rayTls)
        assertTrue(config.v2rayReality)
        assertEquals("/ws", config.v2rayPath)
        assertEquals("cdn.example.com", config.v2rayHost)
        assertEquals("bug.example.com", config.sni)
        assertEquals("PUBKEYDUMMY", config.v2rayRealityPublicKey)
        assertEquals("ab12", config.v2rayRealityShortId)
        assertEquals("Server Satu", config.name)
    }

    @Test
    fun trojanDefaultTlsDanPlusDiPasswordUtuh() {
        // '+' di password URI bukan spasi (bukan form-encoding).
        val config = success(
            "trojan://pass+dummy@trojan.example.com:8443" +
                "?type=grpc&serviceName=svc#Trojan"
        ).config
        assertEquals(V2RayProtocol.TROJAN, config.v2rayProtocol)
        assertEquals(V2RayTransport.GRPC, config.v2rayTransport)
        assertEquals("pass+dummy", config.v2rayPassword)
        assertTrue("trojan default TLS", config.v2rayTls)
        assertFalse(config.v2rayReality)
        assertEquals("svc", config.v2rayServiceName)
    }

    @Test
    fun sshTanpaPortMemakai22() {
        val config = success(
            "ssh://userdummy:passdummy@ssh.example.com#SSH%20Saya"
        ).config
        assertEquals(TunnelMode.SSH_DIRECT, config.mode)
        assertEquals("ssh.example.com", config.serverHost)
        assertEquals(22, config.serverPort)
        assertEquals("userdummy", config.sshUsername)
        assertEquals("passdummy", config.sshPassword)
        assertEquals("SSH Saya", config.name)
    }

    @Test
    fun vmessBase64JsonTerbaca() {
        val json = """{"v":"2","ps":"VMess Dummy","add":"vmess.example.com",""" +
            """"port":"443","id":"11111111-2222-3333-4444-555555555555",""" +
            """"aid":"0","scy":"auto","net":"ws","host":"cdn.example.com",""" +
            """"path":"/vmess","tls":"tls","sni":"bug.example.com"}"""
        val link = "vmess://" + Base64.getEncoder()
            .encodeToString(json.encodeToByteArray())
        val config = success(link).config
        assertEquals(TunnelMode.V2RAY, config.mode)
        assertEquals(V2RayProtocol.VMESS, config.v2rayProtocol)
        assertEquals("vmess.example.com", config.serverHost)
        assertEquals(443, config.serverPort)
        assertTrue(config.v2rayTls)
        assertEquals("/vmess", config.v2rayPath)
        assertEquals("VMess Dummy", config.name)
    }

    @Test
    fun vmessBase64RusakGagalJujur() {
        val result = failure("vmess://!!!bukan-base64!!!")
        assertTrue(result.reason.contains("vmess://"))
    }

    @Test
    fun shadowsocksSip002DanPluginDicatat() {
        val userInfo = Base64.getUrlEncoder().withoutPadding()
            .encodeToString("aes-256-gcm:passdummy".encodeToByteArray())
        val config = success(
            "ss://$userInfo@ss.example.com:8388" +
                "?plugin=obfs-local%3Bobfs%3Dhttp#SS"
        ).config
        assertEquals(TunnelMode.SHADOWSOCKS, config.mode)
        assertEquals("aes-256-gcm", config.v2rayMethod)
        assertEquals("passdummy", config.v2rayPassword)
        assertEquals("ss.example.com", config.serverHost)
        assertTrue(config.ssPlugin.contains("obfs-local"))
        assertTrue(config.importNote.contains("plugin"))
    }

    @Test
    fun shadowsocksLegacyBase64Utuh() {
        val authority = Base64.getEncoder().encodeToString(
            "chacha20-ietf-poly1305:passdummy@ss.example.com:443"
                .encodeToByteArray()
        )
        val config = success("ss://$authority#Legacy").config
        assertEquals("chacha20-ietf-poly1305", config.v2rayMethod)
        assertEquals("ss.example.com", config.serverHost)
        assertEquals(443, config.serverPort)
    }

    @Test
    fun hysteria2RangeObfsInsecureTerbaca() {
        val config = success(
            "hysteria2://authdummy@hy.example.com:20000-30000" +
                "/?sni=bug.example.com&insecure=1&obfs=salamander" +
                "&obfs-password=obfsdummy&upmbps=10&downmbps=50#HY2"
        ).config
        assertEquals(TunnelMode.HYSTERIA2, config.mode)
        assertEquals("hy.example.com", config.serverHost)
        assertEquals(20000, config.serverPort)
        assertEquals("20000-30000", config.hysteriaPortRange)
        assertEquals("authdummy", config.hysteriaAuth)
        assertEquals("salamander", config.hysteriaObfsType)
        assertEquals("obfsdummy", config.hysteriaObfsPassword)
        assertTrue(config.hysteriaInsecure)
        assertEquals(10, config.hysteriaUpMbps)
        assertEquals(50, config.hysteriaDownMbps)
    }

    @Test
    fun hysteria2RangeTerbalikGagal() {
        val result = failure(
            "hy2://authdummy@hy.example.com:30000-20000#HY2"
        )
        assertTrue(result.reason.contains("range port"))
    }

    @Test
    fun akunUdpCustomRangeTersimpanDenganCatatanSkeleton() {
        val config = success(
            "udp.example.com:1-65535@userdummy:passdummy"
        ).config
        assertEquals(TunnelMode.UDP_CUSTOM, config.mode)
        assertFalse("UDP Custom masih skeleton", config.mode.engineReady)
        assertEquals("udp.example.com", config.serverHost)
        assertEquals(1, config.serverPort)
        assertEquals("1-65535", config.udpPortRange)
        assertEquals("userdummy", config.sshUsername)
        assertTrue(config.importNote.contains("belum jalan"))
    }

    @Test
    fun multiBarisDedupDanHitungGagal() {
        val ssh = "ssh://userdummy:passdummy@ssh.example.com:22#A"
        val result = success(
            """
            # daftar server dummy
            Label bebas bukan kandidat
            $ssh
            $ssh
            trojan://passdummy@trojan.example.com:443#B
            vmess://!!!rusak!!!
            """.trimIndent()
        )
        assertEquals("ssh.example.com", result.config.serverHost)
        assertEquals(1, result.extraConfigs.size)
        assertEquals(
            "trojan.example.com", result.extraConfigs[0].serverHost
        )
        assertEquals(1, result.failedCount)
        assertTrue(result.note.contains("duplikat"))
    }

    @Test
    fun teksTanpaKandidatGagal() {
        val result = failure("halo ini bukan config sama sekali")
        assertTrue(result.reason.contains("Tidak ada link"))
    }

    @Test
    fun portDiLuarRangeGagal() {
        val result = failure(
            "vless://11111111-2222-3333-4444-555555555555" +
                "@vless.example.com:70000#X"
        )
        assertTrue(result.reason.contains("70000"))
    }

    @Test
    fun helperKandidatDanPctDecode() {
        assertTrue(UriImporter.looksLikeUri("  vmess://abc"))
        assertFalse(UriImporter.looksLikeUri("bukan link"))
        assertEquals(
            "ssh://userdummy:passdummy@ssh.example.com:22",
            UriImporter.findUri(
                "baris bebas\n" +
                    "ssh://userdummy:passdummy@ssh.example.com:22 sisa"
            )
        )
        // %XX ter-decode, '+' dibiarkan.
        assertEquals("a+b/c", UriImporter.pctDecode("a+b%2Fc"))
        assertEquals(
            listOf(
                "ssh://userdummy:passdummy@ssh.example.com:22"
            ),
            UriImporter.candidateLines(
                "# komentar\n" +
                    "SSH: ssh://userdummy:passdummy@ssh.example.com:22"
            )
        )
    }
}
