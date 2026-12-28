package com.luwaklieuk.tunnel.core.config

import com.luwaklieuk.tunnel.core.TunnelMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Unit test antrean 5 (impor B): cap ukuran impor, versi
 * format terkunci untuk peringatan v1, dan kunci dedup
 * yang ikut membedakan field keamanan. Nilai DUMMY.
 */
class ImportBatchBTest {

    private val base = LuwakConfig(
        name = "Server Dummy",
        mode = TunnelMode.V2RAY,
        serverHost = "vless.example.com",
        serverPort = 443,
        v2rayUuid = "00000000-0000-4000-8000-000000000001",
        sourceFormat = ConfigFormat.LUWAK,
        sourceFileName = "server-dummy.lwk"
    )

    @Test
    fun dedupBedaNamaPromoExpiryTetapSama() {
        val renamed = base.copy(
            name = "Nama Lain",
            promoHtml = "<b>promo dummy</b>",
            expiresAtEpochMs = 4_102_444_800_000L
        )
        assertEquals(
            ServerListStore.dedupKey(base),
            ServerListStore.dedupKey(renamed)
        )
    }

    @Test
    fun dedupBedaFieldKeamananTidakSama() {
        val key = ServerListStore.dedupKey(base)
        assertNotNull(key)
        // allowInsecure: konfig longgar tidak boleh dianggap
        // duplikat konfig ketat (atau sebaliknya).
        assertNotEquals(
            key,
            ServerListStore.dedupKey(base.copy(allowInsecure = true))
        )
        assertNotEquals(
            key,
            ServerListStore.dedupKey(
                base.copy(v2rayRealityPublicKey = "kunci-dummy")
            )
        )
        assertNotEquals(
            key,
            ServerListStore.dedupKey(
                base.copy(v2rayWireguardPrivateKey = "kunci-dummy")
            )
        )
        assertNotEquals(
            key,
            ServerListStore.dedupKey(base.copy(ssPlugin = "obfs-local"))
        )
        assertNotEquals(
            key,
            ServerListStore.dedupKey(
                base.copy(proxyPassword = "proxy-dummy")
            )
        )
        assertNotEquals(
            key,
            ServerListStore.dedupKey(
                base.copy(
                    hysteriaInsecure = true,
                    hysteriaPinSha256 = "aa:bb"
                )
            )
        )
        assertNotEquals(
            key,
            ServerListStore.dedupKey(base.copy(v2rayFlow = "xtls-rprx-vision"))
        )
    }

    @Test
    fun dedupHostKosongTanpaRawNullRawJsonTidak() {
        val empty = base.copy(serverHost = "", v2rayUuid = "")
        assertNull(ServerListStore.dedupKey(empty))
        val rawJson = empty.copy(
            rawV2rayJson = "{\"outbounds\":[]}"
        )
        assertNotNull(ServerListStore.dedupKey(rawJson))
    }

    @Test
    fun imporMelewatiCapDitolakSebelumParse() {
        val oversized = ByteArray(ConfigDetector.MAX_IMPORT_BYTES + 1)
        val result = ConfigDetector.import("raksasa.txt", oversized)
        assertTrue(result is ImportResult.Failure)
        assertTrue(
            (result as ImportResult.Failure).reason
                .contains("terlalu besar")
        )
    }

    @Test
    fun versiTerkunciV1V2DanBukanTerkunci() {
        val v2 = LockedExport.toLockedJson(
            base,
            password = "kata-sandi-dummy",
            visibleFields = setOf(ExportField.NAME)
        ).encodeToByteArray()
        assertEquals(2, LockedExport.version(v2))
        assertEquals(
            1,
            LockedExport.version(
                """{"luwaklieuk_locked":1}""".encodeToByteArray()
            )
        )
        assertEquals(
            3,
            LockedExport.version(
                """{"luwaklieuk_locked":3}""".encodeToByteArray()
            )
        )
        assertNull(
            LockedExport.version(
                """{"luwaklieuk_locked":4}""".encodeToByteArray()
            )
        )
        assertNull(
            LockedExport.version("bukan json".encodeToByteArray())
        )
    }
}
