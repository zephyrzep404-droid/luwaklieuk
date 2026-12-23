package com.luwaklieuk.tunnel.service

import com.luwaklieuk.tunnel.core.TunnelMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Blackhole IPv6 TUN (point 2 audit v0.2.44): jalur
 * SSH/SlowDNS wajib membawa route ::/0 supaya IPv6
 * aplikasi tidak bocor ke jaringan asli, mode dual-stack
 * tetap diteruskan, mode tanpa TUN hev tidak berubah.
 */
class TunIpv6PolicyTest {

    @Test
    fun `empat mode ssh dan slowdns blackhole ipv6`() {
        val blackhole = listOf(
            TunnelMode.SSH_DIRECT,
            TunnelMode.SSH_WEBSOCKET,
            TunnelMode.SSH_SSL_TLS,
            TunnelMode.SSH_PAYLOAD,
            TunnelMode.SLOW_DNS
        )
        for (mode in blackhole) {
            assertEquals(
                mode.name,
                TunIpv6Policy.Ipv6Tun.BLACKHOLE,
                TunIpv6Policy.forMode(mode)
            )
            assertTrue(mode.name, TunIpv6Policy.hasIpv6Route(mode))
        }
    }

    @Test
    fun `mode core ipv6 tetap dual stack`() {
        val dualStack = listOf(
            TunnelMode.V2RAY,
            TunnelMode.SHADOWSOCKS,
            TunnelMode.WIREGUARD,
            TunnelMode.HYSTERIA2
        )
        for (mode in dualStack) {
            assertEquals(
                mode.name,
                TunIpv6Policy.Ipv6Tun.DUAL_STACK,
                TunIpv6Policy.forMode(mode)
            )
            assertTrue(mode.name, TunIpv6Policy.hasIpv6Route(mode))
        }
    }

    @Test
    fun `openvpn dan skeleton tidak dapat route ipv6 dari jalur hev`() {
        val none = listOf(
            TunnelMode.OPEN_VPN,
            TunnelMode.UDP_CUSTOM,
            TunnelMode.PSIPHON
        )
        for (mode in none) {
            assertEquals(
                mode.name,
                TunIpv6Policy.Ipv6Tun.NONE,
                TunIpv6Policy.forMode(mode)
            )
            assertFalse(mode.name, TunIpv6Policy.hasIpv6Route(mode))
        }
    }

    @Test
    fun `semua mode terklasifikasi tidak ada yang lolos`() {
        // 12 mode: 5 blackhole + 4 dual-stack + 3 none.
        // Mode baru yang ditambah tanpa klasifikasi akan
        // membuat hitungan ini gagal dan memaksa keputusan
        // IPv6 eksplisit.
        assertEquals(12, TunnelMode.entries.size)
        assertEquals(
            5,
            TunnelMode.entries.count {
                TunIpv6Policy.forMode(it) ==
                    TunIpv6Policy.Ipv6Tun.BLACKHOLE
            }
        )
        assertEquals(
            4,
            TunnelMode.entries.count {
                TunIpv6Policy.forMode(it) ==
                    TunIpv6Policy.Ipv6Tun.DUAL_STACK
            }
        )
        assertEquals(
            3,
            TunnelMode.entries.count {
                TunIpv6Policy.forMode(it) ==
                    TunIpv6Policy.Ipv6Tun.NONE
            }
        )
    }
}
