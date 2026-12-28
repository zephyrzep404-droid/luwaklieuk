package com.luwaklieuk.tunnel.core.config

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.util.Base64

/**
 * Unit test link langganan HTTPS (0.3.9): deteksi URL,
 * parse isi unduhan (daftar URI polos + varian Base64)
 * lewat ConfigDetector yang sama dengan impor tempel.
 * Semua host/kredensial DUMMY — jangan pernah taruh link
 * langganan asli di test.
 */
class SubscriptionLinkTest {

    private fun success(bytes: ByteArray): ImportResult.Success =
        when (val result = ConfigDetector.import(
            "link-langganan.txt", bytes
        )) {
            is ImportResult.Success -> result
            is ImportResult.Failure ->
                fail("harusnya sukses, gagal: ${result.reason}")
                    .let { throw AssertionError(it) }
        }

    @Test
    fun deteksiUrlHttpsTunggal() {
        assertEquals(
            "https://sub.example.com/token-dummy",
            SubscriptionLink.detect(
                "  https://sub.example.com/token-dummy\n"
            )
        )
    }

    @Test
    fun bukanLinkLanggananTidakTerdeteksi() {
        // http polos ditolak (token tidak boleh tanpa enkripsi).
        assertNull(
            SubscriptionLink.detect("http://sub.example.com/x")
        )
        // URI mode dikenal tetap jalur impor lama.
        assertNull(
            SubscriptionLink.detect(
                "hysteria2://authdummy@hy.example.com:443#HY"
            )
        )
        // Multi-baris bukan satu URL tunggal.
        assertNull(
            SubscriptionLink.detect(
                "https://sub.example.com/x\n" +
                    "ssh://userdummy:passdummy@ssh.example.com:22"
            )
        )
        assertNull(SubscriptionLink.detect("bukan link"))
        assertNull(SubscriptionLink.detect(""))
    }

    @Test
    fun isiDaftarUriPolosTerimporSemua() {
        val isi = """
            hysteria2://authdummy@hy.example.com:443/?sni=hy.example.com#HY-Dummy
            vless://11111111-2222-3333-4444-555555555555@vl.example.com:443?security=tls&type=ws&host=vl.example.com&path=%2Fws#VL-Dummy
            ss://YWVzLTI1Ni1nY206cGFzc2R1bW15@ss.example.com:8388#SS-Dummy
            baris-rusak-tanpa-skema
        """.trimIndent()
        val result = success(isi.encodeToByteArray())
        assertEquals("hy.example.com", result.config.serverHost)
        assertEquals(2, result.extraConfigs.size)
    }

    @Test
    fun isiBase64DaftarUriTerimpor() {
        val daftar =
            "hysteria2://authdummy@hy.example.com:443#HY-Dummy\n" +
                "trojan://passdummy@trojan.example.com:443#TR-Dummy\n"
        val base64 = Base64.getEncoder()
            .encodeToString(daftar.encodeToByteArray())
        val result = success(base64.encodeToByteArray())
        assertEquals("hy.example.com", result.config.serverHost)
        assertEquals(1, result.extraConfigs.size)
        assertTrue(result.note.contains("Base64"))
    }

    @Test
    fun isiHtmlDikenaliBukanDaftar() {
        assertTrue(
            SubscriptionLink.looksLikeHtml(
                "<!DOCTYPE html><html></html>"
                    .encodeToByteArray()
            )
        )
        assertFalse(
            SubscriptionLink.looksLikeHtml(
                "hysteria2://authdummy@hy.example.com:443"
                    .encodeToByteArray()
            )
        )
    }

    @Test
    fun strategiUaMemilihHasilValidPertama() {
        val dicoba = mutableListOf<String>()
        val result = SubscriptionLink.fetchWithStrategies(
            "https://sub.example.com/token-dummy",
            fetchOne = { _, ua ->
                dicoba.add(ua)
                when {
                    ua.startsWith("v2rayNG") ->
                        SubscriptionLink.Result.Ok(
                            "{\"outbounds\":[{\"type\":\"direct\"}]}"
                                .encodeToByteArray()
                        )
                    ua.startsWith("sing-box") ->
                        SubscriptionLink.Result.Ok(
                            ("hysteria2://authdummy@" +
                                "hy.example.com:443#HY-Dummy")
                                .encodeToByteArray()
                        )
                    else -> SubscriptionLink.Result.Fail(
                        "server menjawab 500"
                    )
                }
            },
            unusableReason = { bytes ->
                when (val parsed = ConfigDetector.import(
                    "link-langganan.txt", bytes
                )) {
                    is ImportResult.Success -> null
                    is ImportResult.Failure -> parsed.reason
                }
            }
        )
        assertTrue(result is SubscriptionLink.Result.Ok)
        val ok = result as SubscriptionLink.Result.Ok
        assertEquals("sing-box", ok.strategy)
        // Berhenti di hasil valid pertama: UA bawaan
        // tidak ikut dicoba.
        assertEquals(2, dicoba.size)
    }

    @Test
    fun semuaStrategiGagalMenyebutYangDicoba() {
        val result = SubscriptionLink.fetchWithStrategies(
            "https://sub.example.com/token-dummy",
            fetchOne = { _, _ ->
                SubscriptionLink.Result.Ok(
                    ("{\"outbounds\":[{\"type\":\"direct\"," +
                        "\"tag\":\"direct\"}]}")
                        .encodeToByteArray()
                )
            },
            unusableReason = { bytes ->
                when (val parsed = ConfigDetector.import(
                    "link-langganan.txt", bytes
                )) {
                    is ImportResult.Success -> null
                    is ImportResult.Failure -> parsed.reason
                }
            }
        )
        assertTrue(result is SubscriptionLink.Result.Fail)
        val reason = (result as SubscriptionLink.Result.Fail).reason
        assertTrue(reason.contains("daftar URI"))
        assertTrue(reason.contains("sing-box"))
        assertTrue(reason.contains("bawaan Luwaklieuk"))
        assertTrue(reason.contains("direct"))
    }
}
