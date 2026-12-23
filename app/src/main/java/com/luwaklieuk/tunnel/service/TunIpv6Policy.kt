package com.luwaklieuk.tunnel.service

import com.luwaklieuk.tunnel.core.TunnelMode

/**
 * Kebijakan IPv6 TUN per mode (point 2 audit v0.2.44).
 * Logika murni tanpa Android supaya bisa di-unit-test;
 * LuwakVpnService.establishTun yang menerapkannya ke
 * VpnService.Builder dan hev.
 *
 * - [DUAL_STACK]: core SOCKS sanggup IPv6 keluar
 *   (Xray/Hysteria2): alamat fd00::2 + route ::/0 masuk
 *   TUN dan diteruskan beneran.
 * - [BLACKHOLE]: jalur SSH 4 mode + SlowDNS. Server SSH
 *   akun tidak membuka channel direct-tcpip IPv6 (bukti
 *   log perangkat 0.1.39), jadi IPv6 tidak bisa diteruskan
 *   — tapi TANPA route ::/0, di jaringan dual-stack
 *   aplikasi bisa memakai IPv6 asli di luar VPN (bocor).
 *   Karena itu TUN tetap diberi fd00::2 + route ::/0 dan
 *   hev tetap diberi ipv6: paket IPv6 aplikasi masuk TUN,
 *   diteruskan hev ke SOCKS lokal, lalu ditolak CEPAT di
 *   SocksProxyServer (TCP connection refused, UDP
 *   dibuang, AAAA disaring kosong) sehingga aplikasi
 *   jatuh ke IPv4 — gagal jujur, bukan bocor diam-diam,
 *   dan bukan blackhole senyap yang menggantung.
 * - [NONE]: mode tanpa jalur TUN hev yang terbukti
 *   (OpenVPN memegang TUN sendiri; UDP Custom/Psiphon
 *   skeleton jujur yang tidak pernah Started) — perilaku
 *   lama dipertahankan, tidak ada route IPv6 dari sini.
 *
 * App sendiri selalu dikecualikan dari TUN (anti-loop),
 * jadi socket engine/proses anak (mis. resolver IPv6
 * dnstt) tidak ikut ter-blackhole oleh route ini.
 */
object TunIpv6Policy {

    enum class Ipv6Tun { DUAL_STACK, BLACKHOLE, NONE }

    fun forMode(mode: TunnelMode): Ipv6Tun = when (mode) {
        TunnelMode.V2RAY,
        TunnelMode.SHADOWSOCKS,
        TunnelMode.WIREGUARD,
        TunnelMode.HYSTERIA2 -> Ipv6Tun.DUAL_STACK

        TunnelMode.SSH_DIRECT,
        TunnelMode.SSH_WEBSOCKET,
        TunnelMode.SSH_SSL_TLS,
        TunnelMode.SSH_PAYLOAD,
        TunnelMode.SLOW_DNS -> Ipv6Tun.BLACKHOLE

        TunnelMode.UDP_CUSTOM,
        TunnelMode.OPEN_VPN,
        TunnelMode.PSIPHON -> Ipv6Tun.NONE
    }

    /**
     * TUN perlu alamat fd00::2 + route ::/0 dan hev perlu
     * tunnel.ipv6 (dual-stack diteruskan, blackhole
     * ditolak cepat di SOCKS).
     */
    fun hasIpv6Route(mode: TunnelMode): Boolean =
        forMode(mode) != Ipv6Tun.NONE
}
