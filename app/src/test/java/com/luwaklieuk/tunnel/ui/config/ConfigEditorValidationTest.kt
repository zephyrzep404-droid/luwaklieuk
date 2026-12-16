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
}
