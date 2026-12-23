package com.luwaklieuk.tunnel.core.config

import com.luwaklieuk.tunnel.core.SshMode
import com.luwaklieuk.tunnel.core.TunnelMode
import com.luwaklieuk.tunnel.core.V2RayProtocol
import com.luwaklieuk.tunnel.core.V2RayTransport
import com.luwaklieuk.tunnel.core.config.importers.LuwakImporter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.util.Base64

/**
 * Unit test round-trip ekspor-impor .lwk
 * (ConfigExporter <-> LuwakImporter) + routing
 * ConfigDetector. Semua nilai DUMMY (example.com).
 */
class LuwakRoundTripTest {

    private fun importLwk(json: String): ImportResult =
        LuwakImporter().import("dummy.lwk", json.encodeToByteArray())

    private fun success(result: ImportResult): LuwakConfig =
        when (result) {
            is ImportResult.Success -> result.config
            is ImportResult.Failure ->
                fail("harusnya sukses, gagal: ${result.reason}")
                    .let { throw AssertionError(it) }
        }

    @Test
    fun roundTripSshTlsMetodeGabungan() {
        val original = LuwakConfig(
            name = "SSH Dummy",
            mode = TunnelMode.SSH_SSL_TLS,
            serverHost = "ssh.example.com",
            serverPort = 443,
            sshUsername = "userdummy",
            sshPassword = "passdummy",
            payload = "GET / HTTP/1.1[crlf]Host: bug.example.com[crlf][crlf]",
            sni = "bug.example.com",
            dnsServer = "1.1.1.1",
            dnsServer2 = "1.0.0.1",
            sourceFormat = ConfigFormat.LUWAK,
            sourceFileName = "ssh-dummy.lwk",
            usePayload = true,
            useEnhanced = true,
            useTls = true,
            sshMode = SshMode.HCR,
            sniVersion = "TLSv1.3",
            allowInsecure = true,
            promoHtml = "<b>promo dummy</b>",
            expiresAtEpochMs = 4_102_444_800_000L,
            slowDnsMtu = 180
        )
        val restored = success(importLwk(ConfigExporter.toLwkJson(original)))
        assertEquals(original.name, restored.name)
        assertEquals(original.mode, restored.mode)
        assertEquals(original.serverHost, restored.serverHost)
        assertEquals(original.serverPort, restored.serverPort)
        assertEquals(original.sshUsername, restored.sshUsername)
        assertEquals(original.sshPassword, restored.sshPassword)
        assertEquals(original.payload, restored.payload)
        assertEquals(original.sni, restored.sni)
        assertEquals(original.dnsServer2, restored.dnsServer2)
        assertTrue(restored.usePayload)
        assertTrue(restored.useEnhanced)
        assertTrue(restored.useTls)
        assertEquals(SshMode.HCR, restored.sshMode)
        assertEquals("TLSv1.3", restored.sniVersion)
        assertTrue(restored.allowInsecure)
        assertEquals(original.promoHtml, restored.promoHtml)
        assertEquals(original.expiresAtEpochMs, restored.expiresAtEpochMs)
        assertEquals(180, restored.slowDnsMtu)
        assertFalse(restored.isExpired)
    }

    @Test
    fun roundTripV2Ray() {
        val original = LuwakConfig(
            name = "V2Ray Dummy",
            mode = TunnelMode.V2RAY,
            serverHost = "vless.example.com",
            serverPort = 443,
            sni = "bug.example.com",
            v2rayProtocol = V2RayProtocol.VLESS,
            v2rayTransport = V2RayTransport.HTTP_UPGRADE,
            v2rayTls = true,
            v2rayUuid = "11111111-2222-3333-4444-555555555555",
            v2rayPath = "/upgrade",
            v2rayHost = "cdn.example.com",
            sourceFormat = ConfigFormat.LUWAK,
            sourceFileName = "v2ray-dummy.lwk"
        )
        val restored = success(importLwk(ConfigExporter.toLwkJson(original)))
        assertEquals(TunnelMode.V2RAY, restored.mode)
        assertEquals(V2RayProtocol.VLESS, restored.v2rayProtocol)
        // Transport ditulis "httpupgrade" oleh exporter dan
        // harus terbaca balik sebagai HTTP_UPGRADE.
        assertEquals(V2RayTransport.HTTP_UPGRADE, restored.v2rayTransport)
        assertTrue(restored.v2rayTls)
        assertEquals(original.v2rayUuid, restored.v2rayUuid)
        assertEquals("/upgrade", restored.v2rayPath)
        assertEquals("cdn.example.com", restored.v2rayHost)
    }

    @Test
    fun lwkLamaTanpaKeyMetodeMemakaiDefaultMode() {
        val restored = success(
            importLwk(
                """{"name":"Lama","mode":"SSH_SSL_TLS",""" +
                    """"server_host":"ssh.example.com","server_port":443,""" +
                    """"ssh_username":"userdummy","ssh_password":"passdummy",""" +
                    """"sni":"bug.example.com"}"""
            )
        )
        assertTrue("mode TLS lama -> useTls", restored.useTls)
        assertFalse(restored.usePayload)
    }

    @Test
    fun lwkTidakValidGagalJujur() {
        assertTrue(importLwk("ini bukan json") is ImportResult.Failure)
        // server_host kosong + tanpa raw -> tidak valid.
        assertTrue(
            importLwk(
                """{"name":"Kosong","mode":"SSH_DIRECT","server_port":22}"""
            ) is ImportResult.Failure
        )
        // Port di luar 1-65535 -> tidak valid.
        assertTrue(
            importLwk(
                """{"name":"Port","mode":"SSH_DIRECT",""" +
                    """"server_host":"ssh.example.com","server_port":70000}"""
            ) is ImportResult.Failure
        )
    }

    @Test
    fun namaFileEksporDibersihkan() {
        val config = LuwakConfig(
            name = "Server Saya! (SG)",
            mode = TunnelMode.SSH_DIRECT,
            serverHost = "ssh.example.com",
            serverPort = 22,
            sourceFormat = ConfigFormat.LUWAK,
            sourceFileName = "x.lwk"
        )
        assertEquals(
            "Server_Saya_SG.lwk", ConfigExporter.suggestedFileName(config)
        )
        assertEquals(
            "luwaklieuk-config.lwk",
            ConfigExporter.suggestedFileName(config.copy(name = "!!!"))
        )
    }

    @Test
    fun detectorRoutingLwkDanSubscription() {
        val original = LuwakConfig(
            name = "Detector Dummy",
            mode = TunnelMode.SSH_DIRECT,
            serverHost = "ssh.example.com",
            serverPort = 22,
            sshUsername = "userdummy",
            sshPassword = "passdummy",
            sourceFormat = ConfigFormat.LUWAK,
            sourceFileName = "detector.lwk"
        )
        val viaDetector = success(
            ConfigDetector.import(
                "detector.lwk",
                ConfigExporter.toLwkJson(original).encodeToByteArray()
            )
        )
        assertEquals("ssh.example.com", viaDetector.serverHost)

        // Subscription Base64 berisi dua link -> multi-impor.
        val subscription = Base64.getEncoder().encodeToString(
            (
                "ssh://userdummy:passdummy@ssh.example.com:22#A\n" +
                    "trojan://passdummy@trojan.example.com:443#B"
                ).encodeToByteArray()
        )
        val result = ConfigDetector.import(
            "subscription.txt", subscription.encodeToByteArray()
        )
        assertTrue(result is ImportResult.Success)
        result as ImportResult.Success
        assertEquals("ssh.example.com", result.config.serverHost)
        assertEquals(1, result.extraConfigs.size)
        assertTrue(result.note.contains("subscription"))
    }

    @Test
    fun detectorEksporSendiriWalauEkstensiJson() {
        // 0.1.74: dialog simpan bisa mengubah nama jadi
        // .lwk.json — isi .lwk sendiri tetap harus terimpor.
        val original = LuwakConfig(
            name = "Ekspor Sendiri",
            mode = TunnelMode.SSH_SSL_TLS,
            serverHost = "ssh.example.com",
            serverPort = 443,
            sshUsername = "userdummy",
            sshPassword = "passdummy",
            sni = "bug.example.com",
            sourceFormat = ConfigFormat.LUWAK,
            sourceFileName = "ekspor-sendiri.lwk"
        )
        val json = ConfigExporter.toLwkJson(original)
        listOf("ekspor-sendiri.lwk.json", "ekspor-sendiri.json")
            .forEach { name ->
                val restored = success(
                    ConfigDetector.import(
                        name, json.encodeToByteArray()
                    )
                )
                assertEquals("ssh.example.com", restored.serverHost)
                assertEquals(TunnelMode.SSH_SSL_TLS, restored.mode)
            }
    }

    @Test
    fun detectorJsonFlatTerbuka() {
        // Skema flat terbuka: host + sniHostname.
        val result = ConfigDetector.import(
            "flat.json",
            (
                """{"host":"ssh.example.com","port":443,""" +
                    """"user":"userdummy","password":"passdummy",""" +
                    """"sniHostname":"bug.example.com"}"""
                ).encodeToByteArray()
        )
        val config = success(result)
        assertEquals("ssh.example.com", config.serverHost)
        assertEquals(443, config.serverPort)
    }

    @Test
    fun detectorSampahGagalDenganJalanKeluar() {
        val result = ConfigDetector.import(
            "sampah.xyz", byteArrayOf(0x00, 0x01, 0x02, 0x03)
        )
        assertTrue(result is ImportResult.Failure)
        val reason = (result as ImportResult.Failure).reason
        assertTrue(reason.contains(".lwk"))
        assertTrue(reason.contains("tersegel"))
    }

    @Test
    fun sepuluhModeTanpaSkeletonUdpCustomPsiphon() {
        // Mode skeleton UDP Custom & Psiphon sudah dihapus:
        // tepat 10 mode, semuanya ber-engine nyata, dan
        // kedua nama lama tidak ada lagi di enum.
        assertEquals(10, TunnelMode.entries.size)
        assertEquals(
            setOf(
                "SSH_DIRECT", "SSH_WEBSOCKET", "SSH_SSL_TLS",
                "SSH_PAYLOAD", "V2RAY", "SLOW_DNS", "OPEN_VPN",
                "SHADOWSOCKS", "WIREGUARD", "HYSTERIA2"
            ),
            TunnelMode.entries.map { it.name }.toSet()
        )
    }

    @Test
    fun imporLwkModeLamaUdpCustomPsiphonDitolakJujur() {
        // Config lama bermode yang sudah dihapus tidak
        // boleh diam-diam berubah jadi mode lain (mis.
        // SSH_WEBSOCKET): impor harus gagal jujur.
        for (modeLama in listOf("UDP_CUSTOM", "PSIPHON")) {
            val result = importLwk(
                "{\"name\":\"Dummy Lama\",\"mode\":\"$modeLama\"," +
                    "\"server_host\":\"server.example.com\"," +
                    "\"server_port\":443}"
            )
            assertTrue(
                "mode $modeLama harus ditolak, bukan dipetakan",
                result is ImportResult.Failure
            )
            assertTrue(
                (result as ImportResult.Failure).reason.isNotBlank()
            )
        }
    }
}
