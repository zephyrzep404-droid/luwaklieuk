package com.luwaklieuk.tunnel.ui.config

import com.luwaklieuk.tunnel.core.SlowDnsType
import com.luwaklieuk.tunnel.core.TunnelMode
import com.luwaklieuk.tunnel.core.V2RayProtocol
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Unit test validasi editor per-kolom (0.1.79): error
 * menunjuk fieldKey kolom yang salah, dan host/port SSH
 * SlowDNS benar-benar opsional (info akun, tidak di-dial).
 * Semua nilai DUMMY.
 */
class ConfigEditorValidationTest {

    @Test
    fun namaKosongMenunjukKolomNama() {
        val error = validateDraftDetailed(ConfigDraft(name = ""))
        assertEquals("name", error?.fieldKey)
    }

    @Test
    fun usernameSshKosongMenunjukKolomUsername() {
        val error = validateDraftDetailed(
            ConfigDraft(
                name = "Dummy",
                mode = TunnelMode.SSH_DIRECT,
                serverHost = "ssh.example.com",
                serverPort = "22",
                sshUsername = "",
                sshPassword = "dummy"
            )
        )
        assertEquals("username", error?.fieldKey)
    }

    @Test
    fun slowDnsHostPortInfoBolehKosong() {
        val error = validateDraftDetailed(
            ConfigDraft(
                name = "Dummy SlowDNS",
                mode = TunnelMode.SLOW_DNS,
                serverHost = "",
                serverPort = "",
                sshUsername = "dummy",
                sshPassword = "dummy",
                dnsttServerName = "t.example.com",
                dnsttPublicKey = "a".repeat(64)
            )
        )
        assertNull(error)
    }

    @Test
    fun slowDnsPortInfoTerisiHarusValid() {
        val error = validateDraftDetailed(
            ConfigDraft(
                name = "Dummy SlowDNS",
                mode = TunnelMode.SLOW_DNS,
                serverHost = "",
                serverPort = "bukan-angka",
                sshUsername = "dummy",
                sshPassword = "dummy",
                dnsttServerName = "t.example.com",
                dnsttPublicKey = "a".repeat(64)
            )
        )
        assertEquals("port", error?.fieldKey)
    }

    @Test
    fun sshPayloadToggleMatiDitolak() {
        val error = validateDraftDetailed(
            ConfigDraft(
                name = "Dummy Payload",
                mode = TunnelMode.SSH_PAYLOAD,
                serverHost = "ssh.example.com",
                serverPort = "80",
                sshUsername = "dummy",
                sshPassword = "dummy",
                usePayload = false
            )
        )
        assertEquals("payload", error?.fieldKey)
    }

    @Test
    fun dnsHostnameDitolak() {
        val error = validateDraftDetailed(
            ConfigDraft(
                name = "Dummy DNS",
                mode = TunnelMode.SSH_DIRECT,
                serverHost = "ssh.example.com",
                serverPort = "22",
                sshUsername = "dummy",
                sshPassword = "dummy",
                dnsServer = "dns.example.com"
            )
        )
        assertEquals("dns", error?.fieldKey)
    }

    @Test
    fun openVpnProfilKosongDitolak() {
        val error = validateDraftDetailed(
            ConfigDraft(
                name = "Dummy OpenVPN kosong",
                mode = TunnelMode.OPEN_VPN,
                serverHost = "vpn.example.com",
                serverPort = "1194",
                rawOvpnConfig = ""
            )
        )
        assertEquals("rawOvpn", error?.fieldKey)
    }

    @Test
    fun slowDnsMtuValidDanDitolakDiLuarRentang() {
        val base = ConfigDraft(
            name = "Dummy SlowDNS MTU",
            mode = TunnelMode.SLOW_DNS,
            serverHost = "ssh.example.com", serverPort = "22",
            sshUsername = "user", sshPassword = "pass",
            dnsttServerName = "ns.example.com",
            dnsttPublicKey = "a".repeat(64),
            slowDnsType = SlowDnsType.UDP,
            slowDnsResolver = "8.8.8.8"
        )
        assertNull(validateDraftDetailed(base.copy(slowDnsMtu = "")))
        assertNull(validateDraftDetailed(base.copy(slowDnsMtu = "0")))
        assertNull(validateDraftDetailed(base.copy(slowDnsMtu = "25")))
        assertNull(validateDraftDetailed(base.copy(slowDnsMtu = "255")))
        assertEquals(
            "slowDnsMtu",
            validateDraftDetailed(base.copy(slowDnsMtu = "24"))?.fieldKey
        )
        assertEquals(
            "slowDnsMtu",
            validateDraftDetailed(base.copy(slowDnsMtu = "256"))?.fieldKey
        )
        assertEquals(
            "slowDnsMtu",
            validateDraftDetailed(base.copy(slowDnsMtu = "abc"))?.fieldKey
        )
    }

    @Test
    fun slowDnsDotTanpa853Ditolak() {
        val error = validateDraftDetailed(
            ConfigDraft(
                name = "Dummy SlowDNS DoT",
                mode = TunnelMode.SLOW_DNS,
                sshUsername = "dummy",
                sshPassword = "dummy",
                dnsttServerName = "t.example.com",
                dnsttPublicKey = "a".repeat(64),
                slowDnsType = SlowDnsType.DOT,
                slowDnsResolver = "dns.example"
            )
        )
        assertEquals("slowDnsResolver", error?.fieldKey)
    }

    @Test
    fun uuidBentukSalahDitolak() {
        val error = validateDraftDetailed(
            ConfigDraft(
                name = "Dummy VLESS",
                mode = TunnelMode.V2RAY,
                serverHost = "vless.example.com",
                serverPort = "443",
                v2rayProtocol = V2RayProtocol.VLESS,
                v2rayUuid = "bukan-uuid"
            )
        )
        assertEquals("uuid", error?.fieldKey)
    }

    @Test
    fun pinHysteriaBentukSalahDitolak() {
        val error = validateDraftDetailed(
            ConfigDraft(
                name = "Dummy Hysteria2",
                mode = TunnelMode.HYSTERIA2,
                serverHost = "hy.example.com",
                serverPort = "443",
                hysteriaAuth = "dummy",
                hysteriaPinSha256 = "abc123"
            )
        )
        assertEquals("hysteriaPin", error?.fieldKey)
    }

    @Test
    fun openVpnAuthUserPassWajibAkun() {
        val error = validateDraftDetailed(
            ConfigDraft(
                name = "Dummy OpenVPN",
                mode = TunnelMode.OPEN_VPN,
                serverHost = "",
                serverPort = "",
                rawOvpnConfig = "client\ndev tun\nproto udp\n" +
                    "remote vpn.example.com 1194\n" +
                    "auth-user-pass\n<ca>dummy</ca>",
                sshUsername = "",
                sshPassword = ""
            )
        )
        assertEquals("username", error?.fieldKey)
    }

    @Test
    fun sshSslTlsDraftTlsOffDinormalisasiOn() {
        // 0.2.39 point 1: draft lama OFF dibuka dan
        // disimpan sebagai TLS ON, engine memang
        // selalu TLS di mode ini.
        val draft = ConfigDraft(
            name = "Dummy",
            mode = TunnelMode.SSH_SSL_TLS,
            serverHost = "ssh.example.com",
            serverPort = "443",
            sshUsername = "dummy",
            sshPassword = "dummy",
            useTls = false
        )
        assertTrue(draftToConfig(draft, null).useTls)
    }
}
