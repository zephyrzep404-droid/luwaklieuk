package com.luwaklieuk.tunnel.core.mode

import com.luwaklieuk.tunnel.core.SlowDnsRecord
import com.luwaklieuk.tunnel.core.SlowDnsType
import org.junit.Assert.assertEquals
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
    fun otomatisResolverDefaultRotasiDoHKedua() {
        val attempts = SlowDnsEngine.Attempts.forRecord(
            SlowDnsRecord.AUTO, defaultResolver = true
        )
        assertEquals(
            listOf(
                "TXT klasik (compat)",
                "TXT klasik DoH (compat)",
                "TXT hemat (compat)",
                "TXT (alternatif)",
                "NULL"
            ),
            attempts.map { it.label }
        )
        assertEquals(
            SlowDnsType.DOH,
            attempts[1].resolverTypeOverride
        )
    }

    @Test
    fun otomatisResolverEksplisitTidakRotasi() {
        val attempts = SlowDnsEngine.Attempts.forRecord(
            SlowDnsRecord.AUTO, defaultResolver = false
        )
        assertEquals(4, attempts.size)
        assertEquals(
            "TXT klasik (compat)", attempts.first().label
        )
    }
}
