package com.luwaklieuk.tunnel.core

/**
 * SEMUA mode tunneling HTTP Custom, dimasukkan ke Luwaklieuk.
 * Sumber: HTTP Custom Play Store — SSH direct / SSL-TLS / custom
 * HTTP payload; V2Ray (VLESS, Trojan, Shadowsocks, WireGuard,
 * Hysteria2, VMess, SOCKS5, HTTP proxy; transport RAW, WebSocket,
 * gRPC, HTTP Upgrade, XHTTP, mKCP; TLS, REALITY); OpenVPN (.ovpn);
 * UDP Custom; Psiphon; SlowDNS.
 *
 * Mode V2Ray di Home punya sub-pilihan protokol & transport
 * (lihat V2RayProtocol / V2RayTransport), bukan 8 chip terpisah,
 * supaya chip Home tetap bisa dibaca.
 */
enum class TunnelMode(
    val label: String,
    val engineName: String,
    val defaultPort: Int,
    val needsPayload: Boolean,
    /** Engine nyata sudah ada (10 mode) vs kerangka (2 mode):
     * chip Home memberi tanda, CONNECT kerangka gagal jujur. */
    val engineReady: Boolean = true
) {
    SSH_DIRECT("SSH Direct", "SSH Direct", 22, false),
    SSH_WEBSOCKET("SSH + Websocket", "SSH Over Websocket", 443, true),
    SSH_SSL_TLS("SSH + SSL/TLS", "SSH Over SSL/TLS", 443, true),
    SSH_PAYLOAD("SSH + Payload", "SSH Custom Payload", 80, true),
    V2RAY("V2Ray", "V2Ray", 443, false),
    UDP_CUSTOM("UDP Custom", "UDP Custom", 443, false, engineReady = false),
    // SlowDNS: SSH over DNSTT (engine nyata 0.1.13).
    // defaultPort tetap 53 sebagai fallback impor lama bila
    // port SSH akun tidak terbaca — engine TIDAK men-dial
    // serverHost:serverPort (tujuan SSH ditentukan server
    // DNSTT), field itu hanya info akun/kompatibilitas.
    SLOW_DNS("SlowDNS", "SlowDNS", 53, false),
    // OpenVPN: engine native OpenVPN3 MPL-2.0 (0.1.20),
    // jalur tersambung penuh di kode; belum terverifikasi
    // connect ke server asli di perangkat user.
    OPEN_VPN("OpenVPN", "OpenVPN", 1194, false),
    PSIPHON("Psiphon", "Psiphon", 443, false, engineReady = false),
    SHADOWSOCKS("Shadowsocks", "Shadowsocks", 8388, false),
    WIREGUARD("WireGuard", "WireGuard", 51820, false),
    HYSTERIA2("Hysteria2", "Hysteria2", 443, false)
}

enum class V2RayProtocol(val label: String) {
    VMESS("VMess"), VLESS("VLESS"), TROJAN("Trojan"),
    SHADOWSOCKS("Shadowsocks"), WIREGUARD("WireGuard"),
    HYSTERIA2("Hysteria2"), SOCKS5("SOCKS5"), HTTP("HTTP")
}

enum class V2RayTransport(val label: String) {
    RAW("RAW"), WEBSOCKET("WebSocket"), GRPC("gRPC"),
    HTTP_UPGRADE("HTTP Upgrade"), XHTTP("XHTTP"), MKCP("mKCP")
}
