package com.luwaklieuk.tunnel.core.mode

import com.luwaklieuk.tunnel.core.SlowDnsType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * MTU SlowDNS Batch B: field MTU diterjemahkan ke
 * -max-qname-len client terpin, bukan flag MTU langsung.
 * Semua nameserver dummy example.com.
 */
class SlowDnsMtuTest {

    @Test
    fun mtuOtomatisTidakMengirimFlag() {
        assertNull(
            SlowDnsEngine.maxQnameLenForMtu(
                "ns.example.com", 0, compat = true
            )
        )
        assertNull(
            SlowDnsEngine.maxQnameLenForMtu(
                "ns.example.com", 0, compat = false
            )
        )
    }

    @Test
    fun qnameTerpendekMencapaiMtuDiminta() {
        for (compat in listOf(true, false)) {
            for (mtu in listOf(25, 80, 120)) {
                val qname = SlowDnsEngine.maxQnameLenForMtu(
                    "ns.example.com", mtu, compat
                )!!
                assertTrue(
                    "compat=$compat mtu=$mtu qname=$qname",
                    SlowDnsEngine.effectiveMtu(
                        "ns.example.com", qname, compat
                    ) >= mtu
                )
                if (qname > 1) {
                    assertTrue(
                        "qname bukan terpendek compat=$compat mtu=$mtu",
                        SlowDnsEngine.effectiveMtu(
                            "ns.example.com", qname - 1, compat
                        ) < mtu
                    )
                }
            }
        }
    }

    @Test
    fun mtu255TakTerjangkauMentok253() {
        // QNAME maksimum 253 tidak cukup untuk MTU 255:
        // flag mentok 253 dan MTU efektif log client
        // lebih kecil dari yang diminta (jujur, bukan
        // diklaim tercapai).
        assertEquals(
            253,
            SlowDnsEngine.maxQnameLenForMtu(
                "ns.example.com", 255, compat = true
            )
        )
        assertTrue(
            SlowDnsEngine.effectiveMtu(
                "ns.example.com", 253, compat = true
            ) < 255
        )
    }

    @Test
    fun framingCompatButuhQnameLebihPanjang() {
        val compat = SlowDnsEngine.maxQnameLenForMtu(
            "ns.example.com", 100, compat = true
        )!!
        val vaydns = SlowDnsEngine.maxQnameLenForMtu(
            "ns.example.com", 100, compat = false
        )!!
        assertTrue(compat > vaydns)
    }

    @Test
    fun nameserverPanjangMentokDi253() {
        val longNs = "a".repeat(63) + "." + "b".repeat(63) +
            "." + "c".repeat(63) + ".example.com"
        assertEquals(
            253,
            SlowDnsEngine.maxQnameLenForMtu(
                longNs, 255, compat = true
            )
        )
        assertTrue(
            SlowDnsEngine.effectiveMtu(longNs, 253, true) < 255
        )
    }

    @Test
    fun petunjuk853HanyaUntukDoT() {
        assertTrue(
            SlowDnsEngine.dotPortHint(SlowDnsType.DOT)
                .contains("853")
        )
        assertEquals("", SlowDnsEngine.dotPortHint(SlowDnsType.UDP))
        assertEquals("", SlowDnsEngine.dotPortHint(SlowDnsType.DOH))
        assertEquals("", SlowDnsEngine.dotPortHint(SlowDnsType.AUTO))
    }
}
