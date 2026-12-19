package com.luwaklieuk.tunnel.core.net

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Cek IP akurat 0.1.110 — nilai dummy saja. */
class PublicIpInfoTest {

    @Test
    fun `trace cloudflare diparse ip saja`() {
        val info = PublicIpInfo.parseCloudflareTrace(
            "fl=1\nip=203.0.113.7\nts=1\nloc=ID\n"
        )
        assertEquals("203.0.113.7", info?.ip)
        assertEquals("", info?.provider)
    }

    @Test
    fun `trace tanpa ip valid gagal jujur`() {
        assertNull(PublicIpInfo.parseCloudflareTrace("fl=1\n"))
        assertNull(
            PublicIpInfo.parseCloudflareTrace("ip=bukan-ip\n")
        )
    }

    @Test
    fun `literal ipv4 ipv6 diterima hostname ditolak`() {
        assertTrue(PublicIpInfo.isIpLiteral("203.0.113.7"))
        assertTrue(PublicIpInfo.isIpLiteral("2001:db8::1"))
        assertEquals(false, PublicIpInfo.isIpLiteral("example.com"))
        assertEquals(false, PublicIpInfo.isIpLiteral("999.1.1.1"))
    }
}
