package com.luwaklieuk.tunnel.core.mode

import com.luwaklieuk.tunnel.core.SlowDnsRecord
import com.luwaklieuk.tunnel.core.SlowDnsType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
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
        assertEquals("TXT langsung NS (compat)", attempts[0].label)
    }

    @org.junit.Test
    fun otomatisResolverDefaultRotasiDoHKedua() {
        val attempts = SlowDnsEngine.Attempts.forRecord(
            SlowDnsRecord.AUTO, defaultResolver = true
        )
        assertEquals(
            listOf(
                "TXT langsung NS (compat)",
                "NULL langsung NS",
                "CNAME langsung NS",
                "A langsung NS",
                "TXT langsung NS (compat) langsung NS TCP",
                "NULL langsung NS TCP",
                "CNAME langsung NS TCP",
                "AAAA langsung NS",
                "MX langsung NS",
                "NS langsung NS",
                "SRV langsung NS",
                "CAA langsung NS",
                "TXT qname pendek (compat)",
                "TXT referensi (compat)",
                "TXT klasik (compat)",
                "TXT klasik DoH (compat)",
                "TXT hemat (compat)",
                "TXT (alternatif)"
            ),
            attempts.map { it.label }
        )
        assertEquals(
            SlowDnsType.DOH,
            attempts[15].resolverTypeOverride
        )
        assertTrue(attempts[4].dnsTcp)
        assertTrue(attempts.take(12).all {
            it.directNameserver
        })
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
            "TXT langsung NS (compat)", attempts[0].label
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
    fun parseRecordNsDanA() {
        // 0.2.92: domain delegasi isinya record NS bukan
        // A; parser harus membaca target NS (kompresi
        // pointer) dan record A targetnya.
        fun nameBytes(name: String): ByteArray {
            val out = mutableListOf<Byte>()
            for (label in name.split(".")) {
                out.add(label.length.toByte())
                label.toByteArray().forEach { out.add(it) }
            }
            out.add(0)
            return out.toByteArray()
        }
        fun u16(v: Int) =
            byteArrayOf((v shr 8).toByte(), v.toByte())
        val question = nameBytes("ns.example.test") +
            u16(2) + u16(1)
        val nsRdata = nameBytes("auth.example.test")
        val answerNs = byteArrayOf(0xC0.toByte(), 0x0C) +
            u16(2) + u16(1) + byteArrayOf(0, 0, 0, 60) +
            u16(nsRdata.size) + nsRdata
        val answerA = byteArrayOf(0xC0.toByte(), 0x0C) +
            u16(1) + u16(1) + byteArrayOf(0, 0, 0, 60) +
            u16(4) + byteArrayOf(192.toByte(), 0, 2, 7)
        val packet = u16(0x1234) + u16(0x8180) + u16(1) +
            u16(2) + u16(0) + u16(0) +
            question + answerNs + answerA
        val result = SlowDnsEngine.DnsWire.parse(packet, 0x1234)
        assertEquals(listOf("auth.example.test"), result.nsTargets)
        assertEquals(listOf("192.0.2.7"), result.aRecords)
    }

    @Test
    fun parseCnameTarget() {
        // 0.2.93: target authoritative bisa CNAME;
        // parser harus membaca targetnya untuk diikuti.
        fun nameBytes(name: String): ByteArray {
            val out = mutableListOf<Byte>()
            for (label in name.split(".")) {
                out.add(label.length.toByte())
                label.toByteArray().forEach { out.add(it) }
            }
            out.add(0)
            return out.toByteArray()
        }
        fun u16(v: Int) =
            byteArrayOf((v shr 8).toByte(), v.toByte())
        val question = nameBytes("auth.example.test") +
            u16(5) + u16(1)
        val cnameRdata = nameBytes("vps.example.test")
        val answer = byteArrayOf(0xC0.toByte(), 0x0C) +
            u16(5) + u16(1) + byteArrayOf(0, 0, 0, 60) +
            u16(cnameRdata.size) + cnameRdata
        val packet = u16(0x4321) + u16(0x8180) + u16(1) +
            u16(1) + u16(0) + u16(0) + question + answer
        val result = SlowDnsEngine.DnsWire.parse(packet, 0x4321)
        assertEquals(
            listOf("vps.example.test"), result.cnameTargets)
    }

    @Test
    fun domainIndukNameserver() {
        assertEquals(
            listOf("induk.example.test", "example.test"),
            SlowDnsEngine.parentDomains(
                "ns1.induk.example.test")
        )
        assertEquals(
            emptyList<String>(),
            SlowDnsEngine.parentDomains("example.test")
        )
    }

    @Test
    fun otomatisDoTTxtDuluTanpaLangsungNs() {
        // 0.2.98: NULL via Google DoT dijawab
        // NXDOMAIN; langsung NS menimpa DoT jadi UDP.
        val attempts = SlowDnsEngine.Attempts.forRecord(
            SlowDnsRecord.AUTO, defaultResolver = false,
            encryptedResolver = true
        )
        assertEquals(
            listOf(
                "CNAME", "A", "AAAA", "MX", "NS", "SRV",
                "CAA", "TXT klasik (compat)",
                "TXT qname pendek (compat)",
                "TXT hemat (compat)",
                "NULL",
                "TXT (alternatif)"
            ),
            attempts.map { it.label }
        )
        assertFalse(attempts.any { it.directNameserver })
    }

    @Test
    fun otomatisResolverEksplisitTidakRotasi() {
        val attempts = SlowDnsEngine.Attempts.forRecord(
            SlowDnsRecord.AUTO, defaultResolver = false
        )
        assertEquals(17, attempts.size)
        assertEquals(
            "TXT langsung NS (compat)", attempts.first().label
        )
    }
}
