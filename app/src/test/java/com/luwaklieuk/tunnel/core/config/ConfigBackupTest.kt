package com.luwaklieuk.tunnel.core.config

import com.luwaklieuk.tunnel.core.TunnelMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Unit test cadangkan/pulihkan semua konfig (0.2.24).
 * Semua nilai DUMMY.
 */
class ConfigBackupTest {

    private fun server(
        id: String,
        name: String,
        host: String,
        favorite: Boolean = false
    ) = StoredServer(
        id = id,
        config = LuwakConfig(
            name = name,
            mode = TunnelMode.SSH_SSL_TLS,
            serverHost = host,
            serverPort = 443,
            sshUsername = "userdummy",
            sshPassword = "passdummy-rahasia",
            sni = "bug.example.com",
            sourceFormat = ConfigFormat.LUWAK,
            sourceFileName = "$name.lwk"
        ),
        favorite = favorite,
        addedAtMillis = 1_700_000_000_000L
    )

    private val servers = listOf(
        server("id-1", "Server Satu", "satu.example.com", true),
        server("id-2", "Server Dua", "dua.example.com")
    )

    @Test
    fun roundTripPolos() {
        val content = ConfigBackup.create(
            servers, "id-2", password = null,
            nowMillis = 1_700_000_100_000L
        )
        val bytes = content.encodeToByteArray()
        assertTrue(ConfigBackup.isBackup(bytes))
        val parsed = ConfigBackup.parse(bytes)
        assertTrue(parsed is ConfigBackup.ParseResult.Plain)
        val data = (parsed as ConfigBackup.ParseResult.Plain).data
        assertEquals(2, data.servers.size)
        assertEquals("id-2", data.activeId)
        assertEquals(1_700_000_100_000L, data.createdAtMillis)
        assertTrue(data.servers.first { it.id == "id-1" }.favorite)
        assertEquals(
            "passdummy-rahasia",
            data.servers.first { it.id == "id-1" }
                .config.sshPassword
        )
    }

    @Test
    fun roundTripTerkunciDanKataSandiSalah() {
        val content = ConfigBackup.create(
            servers, "id-1", password = "kata-sandi-dummy"
        )
        // Kredensial tidak terbaca di file terkunci.
        assertFalse(content.contains("passdummy-rahasia"))
        assertFalse(content.contains("satu.example.com"))
        val bytes = content.encodeToByteArray()
        assertTrue(ConfigBackup.isBackup(bytes))
        assertTrue(
            ConfigBackup.parse(bytes)
                is ConfigBackup.ParseResult.Locked
        )
        assertNull(ConfigBackup.unlock(bytes, "kata-sandi-salah"))
        val data = ConfigBackup.unlock(bytes, "kata-sandi-dummy")
        assertEquals(2, data?.servers?.size)
        assertEquals("id-1", data?.activeId)
    }

    @Test
    fun bukanCadanganDitolakJujur() {
        val bytes = "{\"name\":\"bukan cadangan\"}"
            .encodeToByteArray()
        assertFalse(ConfigBackup.isBackup(bytes))
        assertTrue(
            ConfigBackup.parse(bytes)
                is ConfigBackup.ParseResult.Invalid
        )
    }

    @Test
    fun gabungLewatiDuplikatDanPertahankanAktif() {
        val current = listOf(servers[0])
        val backup = ConfigBackup.BackupData(
            servers = servers,
            activeId = "id-2",
            createdAtMillis = 0L
        )
        val merged = ConfigBackup.merge(current, "id-1", backup)
        assertEquals(1, merged.added)
        assertEquals(1, merged.skippedDuplicates)
        assertEquals(2, merged.servers.size)
        assertEquals("id-1", merged.activeId)
    }

    @Test
    fun timpaGantiSeluruhDaftar() {
        val backup = ConfigBackup.BackupData(
            servers = servers,
            activeId = "id-2",
            createdAtMillis = 0L
        )
        val replaced = ConfigBackup.replace(backup)
        assertEquals(2, replaced.servers.size)
        assertEquals("id-2", replaced.activeId)
        assertEquals(0, replaced.skippedDuplicates)
    }
}
