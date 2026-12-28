package com.luwaklieuk.tunnel.core.config

import com.luwaklieuk.tunnel.core.TunnelMode
import com.luwaklieuk.tunnel.core.config.importers.LuwakImporter
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Unit test kripto ekspor .lwk terkunci kata sandi
 * (LockedExport: PBKDF2-HMAC-SHA256 + AES-256-GCM) dan
 * penanda ConfigCrypto. Semua nilai DUMMY.
 *
 * Catatan jujur: enkripsi daftar server tersimpan
 * (ConfigCrypto) memakai Android Keystore, yang tidak ada
 * di JVM — yang dites di sini hanya format/penandanya,
 * bukan round-trip Keystore (itu butuh perangkat).
 */
class LockedExportTest {

    private val config = LuwakConfig(
        name = "Server Dummy",
        mode = TunnelMode.SSH_SSL_TLS,
        serverHost = "ssh.example.com",
        serverPort = 443,
        sshUsername = "userdummy",
        sshPassword = "passdummy-rahasia",
        sni = "bug.example.com",
        sourceFormat = ConfigFormat.LUWAK,
        sourceFileName = "server-dummy.lwk"
    )

    @Test
    fun roundTripKataSandiBenar() {
        val locked = LockedExport.toLockedJson(
            config,
            password = "kata-sandi-dummy",
            visibleFields = setOf(
                ExportField.NAME, ExportField.MODE, ExportField.HOST
            )
        )
        val bytes = locked.encodeToByteArray()
        assertTrue(LockedExport.isLocked(bytes))

        // Field Private tidak terbaca di file.
        assertFalse(locked.contains("passdummy-rahasia"))
        assertFalse(locked.contains("userdummy"))
        // Field Tampil memang terbaca.
        val visible = LockedExport.visibleInfo(bytes)
        assertNotNull(visible)
        assertEquals("Server Dummy", visible!!.optString("name"))
        assertEquals("ssh.example.com", visible.optString("server_host"))
        assertFalse(visible.has("ssh_password"))

        val unlocked = LockedExport.unlock(bytes, "kata-sandi-dummy")
        assertNotNull(unlocked)
        val result = LuwakImporter().import("server-dummy.lwk", unlocked!!)
        assertTrue(result is ImportResult.Success)
        val restored = (result as ImportResult.Success).config
        assertEquals(TunnelMode.SSH_SSL_TLS, restored.mode)
        assertEquals("ssh.example.com", restored.serverHost)
        assertEquals(443, restored.serverPort)
        assertEquals("userdummy", restored.sshUsername)
        assertEquals("passdummy-rahasia", restored.sshPassword)
        assertEquals("bug.example.com", restored.sni)
    }

    @Test
    fun kataSandiSpasiUjungKeyboardTetapTerbuka() {
        val bytes = LockedExport.toLockedJson(
            config, "kata-sandi-dummy", setOf(ExportField.NAME)
        ).encodeToByteArray()
        assertNotNull(LockedExport.unlock(bytes, "kata-sandi-dummy "))
        assertNull(LockedExport.unlock(bytes, "kata-sandi-salah "))
    }

    @Test
    fun kataSandiSalahGagal() {
        val bytes = LockedExport.toLockedJson(
            config, "kata-sandi-dummy", setOf(ExportField.NAME)
        ).encodeToByteArray()
        assertNull(LockedExport.unlock(bytes, "kata-sandi-salah"))
        assertNull(LockedExport.unlock(bytes, ""))
    }

    @Test
    fun ciphertextDiutakAtikGagal() {
        val locked = LockedExport.toLockedJson(
            config, "kata-sandi-dummy", setOf(ExportField.NAME)
        )
        val root = JSONObject(locked)
        val cipherText = root.getString("private")
        // Balik satu karakter Base64 di tengah ciphertext:
        // tag GCM harus menolaknya.
        val mid = cipherText.length / 2
        val flipped = if (cipherText[mid] == 'A') 'B' else 'A'
        root.put(
            "private",
            cipherText.substring(0, mid) + flipped +
                cipherText.substring(mid + 1)
        )
        assertNull(
            LockedExport.unlock(
                root.toString().encodeToByteArray(), "kata-sandi-dummy"
            )
        )
    }

    @Test
    fun saltDiutakAtikGagal() {
        val root = JSONObject(
            LockedExport.toLockedJson(
                config, "kata-sandi-dummy", setOf(ExportField.NAME)
            )
        )
        root.put("salt", "AAAAAAAAAAAAAAAAAAAAAA==")
        assertNull(
            LockedExport.unlock(
                root.toString().encodeToByteArray(), "kata-sandi-dummy"
            )
        )
    }

    @Test
    fun tanpaFieldTampilSemuaPrivate() {
        val locked = LockedExport.toLockedJson(
            config, "kata-sandi-dummy", emptySet()
        )
        assertFalse(locked.contains("Server Dummy"))
        assertFalse(locked.contains("ssh.example.com"))
        val unlocked = LockedExport.unlock(
            locked.encodeToByteArray(), "kata-sandi-dummy"
        )
        assertNotNull(unlocked)
        assertTrue(
            JSONObject(unlocked!!.decodeToString())
                .optString("ssh_password") == "passdummy-rahasia"
        )
    }

    @Test
    fun duaEksporBerbedaKarenaSaltIvAcak() {
        val first = LockedExport.toLockedJson(
            config, "kata-sandi-dummy", setOf(ExportField.NAME)
        )
        val second = LockedExport.toLockedJson(
            config, "kata-sandi-dummy", setOf(ExportField.NAME)
        )
        assertNotEquals(first, second)
        assertNotNull(
            LockedExport.unlock(first.encodeToByteArray(), "kata-sandi-dummy")
        )
        assertNotNull(
            LockedExport.unlock(second.encodeToByteArray(), "kata-sandi-dummy")
        )
    }

    @Test
    fun lwkPolosBukanTerkunci() {
        val plain = ConfigExporter.toLwkJson(config).encodeToByteArray()
        assertFalse(LockedExport.isLocked(plain))
        assertNull(LockedExport.visibleInfo(plain))
        assertNull(LockedExport.unlock(plain, "kata-sandi-dummy"))
        assertFalse(LockedExport.isLocked("bukan json".encodeToByteArray()))
        assertNull(LockedExport.unlock(ByteArray(0), "x"))
    }

    @Test
    fun configCryptoHanyaPenandaFormatDiJvm() {
        assertTrue(ConfigCrypto.isEncrypted("enc1:ivdummy:cipherdummy"))
        assertFalse(ConfigCrypto.isEncrypted("{\"plain\":true}"))
        // Format rusak / bukan terenkripsi -> null, bukan crash.
        assertNull(ConfigCrypto.decrypt("bukan-terenkripsi"))
        assertNull(ConfigCrypto.decrypt("enc1:@@@:@@@"))
        assertNull(ConfigCrypto.decrypt("enc1:hanya-satu-bagian"))
    }

    @Test
    fun v2VisibleDiutakAtikGagalUnlock() {
        val withExpiry = config.copy(
            expiresAtEpochMs = 1893456000000L,
            promoHtml = "<b>promo dummy</b>"
        )
        val locked = LockedExport.toLockedJson(
            withExpiry, "kata-sandi-dummy",
            setOf(ExportField.NAME, ExportField.EXPIRY, ExportField.PROMO)
        )
        val root = JSONObject(locked)
        assertEquals(2, root.optInt("luwaklieuk_locked"))
        assertEquals(600_000, root.optInt("iterations"))
        // Perpanjang expiry di visible tanpa kata sandi: AAD
        // membuat unlock gagal, bukan expiry palsu diterima.
        root.getJSONObject("visible")
            .put("expires_at_epoch_ms", 4102444800000L)
        assertNull(
            LockedExport.unlock(
                root.toString().encodeToByteArray(),
                "kata-sandi-dummy"
            )
        )
        // Suntik key alias ke visible juga gagal.
        val root2 = JSONObject(locked)
        root2.getJSONObject("visible").put("rawOvpnConfig", "suntikan")
        assertNull(
            LockedExport.unlock(
                root2.toString().encodeToByteArray(),
                "kata-sandi-dummy"
            )
        )
        // Asli tetap terbuka dan expiry dari blob yang menang.
        val unlocked = LockedExport.unlock(
            locked.encodeToByteArray(), "kata-sandi-dummy"
        )
        assertNotNull(unlocked)
        assertEquals(
            1893456000000L,
            JSONObject(unlocked!!.decodeToString())
                .optLong("expires_at_epoch_ms")
        )
    }

    @Test
    fun v2IterasiDiLuarRentangDitolak() {
        val locked = LockedExport.toLockedJson(
            config, "kata-sandi-dummy", setOf(ExportField.NAME)
        )
        val huge = JSONObject(locked).put("iterations", 2_000_000_000)
        assertNull(
            LockedExport.unlock(
                huge.toString().encodeToByteArray(),
                "kata-sandi-dummy"
            )
        )
        val downgrade = JSONObject(locked).put("iterations", 120_000)
        assertNull(
            LockedExport.unlock(
                downgrade.toString().encodeToByteArray(),
                "kata-sandi-dummy"
            )
        )
    }

    @Test
    fun kataSandiDiBawahDelapanDitolakCore() {
        var rejected = false
        try {
            LockedExport.toLockedJson(
                config, "tujuh77", setOf(ExportField.NAME)
            )
        } catch (e: IllegalArgumentException) {
            rejected = true
        }
        assertTrue(rejected)
    }

    @Test
    fun v3ServerKeyRoundTripDanSalahGagal() {
        val serverKey = ByteArray(32) { it.toByte() }
        val wrongKey = ByteArray(32) { (it + 1).toByte() }
        val id = LockedExport.newConfigId()
        val locked = LockedExport.toLockedJsonV3(
            config, "kata-sandi-dummy",
            setOf(ExportField.NAME), id,
            LockedExport.DEFAULT_KEY_SERVER, serverKey
        )
        val bytes = locked.encodeToByteArray()
        assertEquals(3, LockedExport.version(bytes))
        assertEquals(id to LockedExport.DEFAULT_KEY_SERVER,
            LockedExport.serverInfo(bytes))
        assertFalse(locked.contains("passdummy-rahasia"))
        // Tanpa kunci server benar / kata sandi benar: gagal.
        assertNull(LockedExport.unlockV3(bytes, "kata-sandi-dummy", wrongKey))
        assertNull(LockedExport.unlockV3(bytes, "kata-sandi-salah", serverKey))
        // Jalur lama tidak membuka v3.
        assertNull(LockedExport.unlock(bytes, "kata-sandi-dummy"))
        val unlocked = LockedExport.unlockV3(
            bytes, "kata-sandi-dummy", serverKey
        )
        assertNotNull(unlocked)
        assertTrue(unlocked!!.decodeToString().contains("passdummy-rahasia"))
    }
}
