package com.luwaklieuk.tunnel.core.ssh

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Probe forwarding SSH (point 1 audit v0.2.44): auth OK
 * tanpa forwarding terbukti tidak boleh CONNECTED.
 * Yang diuji logika murninya; socket probe-nya sendiri
 * (ConnectivityTest lewat SOCKS) butuh server/device.
 */
class SshForwardingProbeTest {

    @Test
    fun `timeout probe di atas timeout channel dan SlowDNS lebih longgar`() {
        // Channel direct-tcpip SocksProxyServer timeout
        // 10 detik: probe harus menunggu lebih lama dari
        // itu, kalau tidak channel sehat yang lambat
        // divonis mati.
        assertTrue(SshForwardingProbe.timeoutMs(slowDns = false) > 10_000)
        assertTrue(
            SshForwardingProbe.timeoutMs(slowDns = true) >
                SshForwardingProbe.timeoutMs(slowDns = false)
        )
    }

    @Test
    fun `dns probe memakai dns konfig bila ipv4 literal valid`() {
        assertEquals("8.8.8.8", SshForwardingProbe.dnsServerFor("8.8.8.8"))
        assertEquals(
            "1.1.1.1",
            SshForwardingProbe.dnsServerFor(" 1.1.1.1 ")
        )
    }

    @Test
    fun `dns probe jatuh ke 1-1-1-1 bila konfig bukan ipv4 literal`() {
        // Hostname tidak boleh dipakai: probe tidak boleh
        // bergantung resolusi DNS di luar tunnel.
        assertEquals(
            "1.1.1.1",
            SshForwardingProbe.dnsServerFor("dns.example.com")
        )
        assertEquals("1.1.1.1", SshForwardingProbe.dnsServerFor(""))
        assertEquals(
            "1.1.1.1",
            SshForwardingProbe.dnsServerFor("999.1.1.1")
        )
        assertEquals(
            "1.1.1.1",
            SshForwardingProbe.dnsServerFor("2001:4860:4860::8888")
        )
    }

    @Test
    fun `http lolos berarti forwarding terbukti`() {
        assertEquals(
            SshForwardingProbe.Verdict.HTTP_OK,
            SshForwardingProbe.verdict(httpOk = true, dnsOk = false)
        )
        assertEquals(
            SshForwardingProbe.Verdict.HTTP_OK,
            SshForwardingProbe.verdict(httpOk = true, dnsOk = true)
        )
    }

    @Test
    fun `http gagal tapi dns lolos tetap terbukti dengan catatan`() {
        assertEquals(
            SshForwardingProbe.Verdict.DNS_OK_HTTP_FAILED,
            SshForwardingProbe.verdict(httpOk = false, dnsOk = true)
        )
    }

    @Test
    fun `http dan dns gagal berarti forwarding tidak terbukti`() {
        assertEquals(
            SshForwardingProbe.Verdict.FAILED,
            SshForwardingProbe.verdict(httpOk = false, dnsOk = false)
        )
    }

    @Test
    fun `alasan gagal menyebut auth ok forwarding dan sebab dua kemungkinan`() {
        val reason = SshForwardingProbe.failureReason(
            "SSH Direct", "HTTP gagal: x", "DNS gagal: y"
        )
        assertTrue(reason.contains("Auth SSH OK"))
        assertTrue(reason.contains("forwarding tidak terbukti"))
        assertTrue(reason.contains("SSH Direct"))
        assertTrue(reason.contains("HTTP gagal: x"))
        assertTrue(reason.contains("DNS gagal: y"))
        assertTrue(reason.contains("CONNECTED palsu"))
    }
}
