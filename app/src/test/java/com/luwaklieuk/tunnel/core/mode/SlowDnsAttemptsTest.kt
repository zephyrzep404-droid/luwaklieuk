package com.luwaklieuk.tunnel.core.mode

import com.luwaklieuk.tunnel.core.SlowDnsRecord
import com.luwaklieuk.tunnel.core.SlowDnsType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * Urutan percobaan SlowDNS 0.2.88: profil klasik persis
 * (queue turbotunnel 512, window KCP 256) dan rotasi
 * transport DoH khusus resolver default.
 */
class SlowDnsAttemptsTest {

    @Test
    fun klasikMemakaiQueue512Window256() {
        val klasik = SlowDnsEngine.Attempts.TXT_KLASIK
        assertEquals(512, klasik.queueSize)
        assertEquals(256, klasik.kcpWindowSize)
        assertNull(klasik.rps)
        assertNull(klasik.resolverTypeOverride)
    }

    @Test
    fun profilReferensiPertamaResolverDefault() {
        // 0.2.91 profil referensi struktur saja:
        // direct UDP 1.1.1.1, queue/KCP 512, qname
        // 253, EDNS 0, satu sesi.
        val ref = SlowDnsEngine.Attempts.TXT_REFERENSI
        assertEquals(512, ref.queueSize)
        assertEquals(512, ref.kcpWindowSize)
        assertEquals(253, ref.maxQnameLenOverride)
        assertEquals(0, ref.ednsLimit)
        assertEquals(SlowDnsType.UDP, ref.resolverTypeOverride)
        assertEquals("1.1.1.1:53", ref.resolverOverride)
        val attempts = SlowDnsEngine.Attempts.forRecord(
            SlowDnsRecord.AUTO, defaultResolver = true
        )
        assertEquals("TXT referensi (compat)", attempts[0].label)
    }

    @org.junit.Test
    fun otomatisResolverDefaultRotasiDoHKedua() {
        val attempts = SlowDnsEngine.Attempts.forRecord(
            SlowDnsRecord.AUTO, defaultResolver = true
        )
        assertEquals(
            listOf(
                "TXT referensi (compat)",
                "TXT klasik (compat)",
                "TXT langsung NS (compat)",
                "TXT klasik DoH (compat)",
                "TXT hemat (compat)",
                "TXT (alternatif)",
                "NULL"
            ),
            attempts.map { it.label }
        )
        assertEquals(
            SlowDnsType.DOH,
            attempts[3].resolverTypeOverride
        )
    }

    @Test
    fun langsungNsKeduaProfilKlasik() {
        // 0.2.90: UDP rekursif + DoH sama-sama timeout
        // SERVFAIL di HP; percobaan kedua query langsung
        // ke IP nameserver, profil klasik persis.
        val langsung = SlowDnsEngine.Attempts.TXT_LANGSUNG_NS
        assertEquals(true, langsung.directNameserver)
        assertEquals(512, langsung.queueSize)
        assertEquals(256, langsung.kcpWindowSize)
        val attempts = SlowDnsEngine.Attempts.forRecord(
            SlowDnsRecord.AUTO, defaultResolver = false
        )
        assertEquals(
            "TXT langsung NS (compat)", attempts[1].label
        )
    }

    @Test
    fun distribusiUtlsTanpaRandom() {
        // 0.2.89: fingerprint "random" bisa mengiklankan
        // X25519MLKEM768 tanpa keyshare -> DoH mati di
        // HelloRetryRequest ("CurvePreferences includes
        // unsupported curve", tes HP 0.2.88).
        val labels = SlowDnsEngine.UTLS_DISTRIBUTION
            .split(",")
            .map { it.substringAfter("*") }
        assertFalse(labels.contains("random"))
        assertEquals(
            listOf(
                "Firefox_120", "Firefox_105", "Chrome_120",
                "Chrome_102", "iOS_14", "iOS_13"
            ),
            labels
        )
    }

    @Test
    fun otomatisResolverEksplisitTidakRotasi() {
        val attempts = SlowDnsEngine.Attempts.forRecord(
            SlowDnsRecord.AUTO, defaultResolver = false
        )
        assertEquals(5, attempts.size)
        assertEquals(
            "TXT klasik (compat)", attempts.first().label
        )
    }
}
