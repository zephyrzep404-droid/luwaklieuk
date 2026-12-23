package com.luwaklieuk.tunnel.core

/**
 * Mode tunneling Luwaklieuk (10 mode, semua ber-engine nyata):
 * SSH direct / SSL-TLS / custom HTTP payload; V2Ray (VLESS,
 * Trojan, Shadowsocks, WireGuard, Hysteria2, VMess, SOCKS5,
 * HTTP proxy; transport RAW, WebSocket, gRPC, HTTP Upgrade,
 * XHTTP, mKCP; TLS, REALITY); OpenVPN (.ovpn); SlowDNS.
 *
 * Mode kerangka lama UDP Custom & Psiphon SUDAH DIHAPUS:
 * konfig lama mode itu ditolak jelas saat impor/baca
 * (lihat [TunnelMode.removedLabel]), tidak crash dan tidak
 * diam-diam diubah jadi mode lain.
 *
 * Mode V2Ray di Home punya sub-pilihan protokol & transport
 * (lihat V2RayProtocol / V2RayTransport), bukan 8 chip terpisah,
 * supaya chip Home tetap bisa dibaca.
 */
enum class TunnelMode(
    val label: String,
    val engineName: String,
    val defaultPort: Int,
    val needsPayload: Boolean
) {
    SSH_DIRECT("SSH Direct", "SSH Direct", 22, false),
    SSH_WEBSOCKET("SSH + Websocket", "SSH Over Websocket", 443, true),
    SSH_SSL_TLS("SSH + SSL/TLS (SNI)", "SSH Over SSL/TLS (SNI)", 443, true),
    SSH_PAYLOAD("SSH + Payload", "SSH Custom Payload", 80, true),
    V2RAY("V2Ray", "V2Ray", 443, false),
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
    SHADOWSOCKS("Shadowsocks", "Shadowsocks", 8388, false),
    WIREGUARD("WireGuard", "WireGuard", 51820, false),
    HYSTERIA2("Hysteria2", "Hysteria2", 443, false);

    companion object {
        /** Penanda pesan penolakan mode terhapus. */
        const val REMOVED_MARKER: String =
            "sudah dihapus dari Luwaklieuk"

        /**
         * Label mode terhapus bila [raw] menyebut UDP Custom
         * atau Psiphon (nama enum lama "UDP_CUSTOM"/"PSIPHON",
         * label "UDP Custom", token importer "udpcustom"/
         * "udp"/"psiphon"), selain itu null. Dipakai semua
         * jalur baca/impor/service supaya konfig lama mode
         * itu ditolak jelas, bukan crash (valueOf) dan bukan
         * diam-diam jadi mode lain.
         */
        fun removedLabel(raw: String?): String? {
            val token = raw?.lowercase()
                ?.filter { it.isLetterOrDigit() } ?: return null
            return when {
                "udpcustom" in token || token == "udp" ->
                    "UDP Custom"
                "psiphon" in token -> "Psiphon"
                else -> null
            }
        }

        /** Pesan penolakan jujur untuk mode terhapus. */
        fun removedMessage(label: String): String =
            "Mode $label $REMOVED_MARKER dan tidak " +
                "didukung lagi — konfig ini ditolak dan " +
                "tidak diubah jadi mode lain. Hapus konfig " +
                "ini atau buat ulang dengan mode yang didukung."

        /** True bila [reason] adalah pesan mode terhapus. */
        fun isRemovedMessage(reason: String): Boolean =
            REMOVED_MARKER in reason
    }
}

/**
 * Sinyal internal importer: konfig yang sedang dipetakan
 * adalah mode terhapus (UDP Custom/Psiphon). Dilempar
 * pemeta bersama (FlatJsonMapper) supaya tidak jatuh ke
 * rute lain dan berubah jadi mode lain; batas importer
 * mengubahnya jadi ImportResult.Failure berpesan jelas,
 * parser multi-entri menghitungnya sebagai entri dilewati.
 */
class RemovedModeException(val label: String) :
    Exception(TunnelMode.removedMessage(label))

/** Cara SSH membuka jalur ke server (0.1.23, pola Luwaklieuk).
 * STANDARD: TCP langsung / lewat proxy HTTP CONNECT bila proxy
 * terisi. HCR: kirim HTTP CONNECT ke host:port akun itu sendiri,
 * lalu TLS opsional (useTls) + payload opsional di atasnya. */
enum class SshMode(val label: String) {
    STANDARD("Standard"), HCR("HCR")
}

/** Jenis resolver SlowDNS/DNSTT (0.1.23). AUTO ditebak dari
 * bentuk slowDnsResolver: URL https = DoH, akhiran :853 = DoT,
 * selain itu UDP (kosong = UDP default 8.8.8.8:53). */
enum class SlowDnsType(val label: String) {
    AUTO("Otomatis"), UDP("DNS (UDP)"), TCP("DNS (TCP)"),
    DOH("DoH"), DOT("DoT")
}

/** Tipe record query SlowDNS (0.2.25). AUTO = bawaan
 * client DNSTT terpin. NULL/TXT eksplisit tersimpan, tapi
 * biner terpin belum punya flag record — CONNECT gagal
 * jujur, tidak pura-pura memakai record pilihan. */
enum class SlowDnsRecord(val label: String) {
    AUTO("Otomatis"), NULL("NULL"), TXT("TXT")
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
