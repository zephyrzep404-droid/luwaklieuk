package com.luwaklieuk.tunnel.ui.config

import com.luwaklieuk.tunnel.core.TunnelMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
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
    fun udpCustomUsernameKosongDitolak() {
        val error = validateDraftDetailed(
            ConfigDraft(
                name = "Dummy UDP",
                mode = TunnelMode.UDP_CUSTOM,
                serverHost = "udp.example.com",
                serverPort = "443",
                sshUsername = "",
                sshPassword = "dummy"
            )
        )
        assertEquals("username", error?.fieldKey)
    }

    @Test
    fun psiphonHostPortBolehKosong() {
        val error = validateDraftDetailed(
            ConfigDraft(
                name = "Dummy Psiphon",
                mode = TunnelMode.PSIPHON,
                serverHost = "",
                serverPort = ""
            )
        )
        assertNull(error)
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
}
