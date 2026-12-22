package com.luwaklieuk.tunnel.core.config

import com.luwaklieuk.tunnel.core.SlowDnsRecord
import com.luwaklieuk.tunnel.core.SlowDnsType
import com.luwaklieuk.tunnel.core.SshMode
import com.luwaklieuk.tunnel.core.TunnelMode
import com.luwaklieuk.tunnel.core.V2RayProtocol
import com.luwaklieuk.tunnel.core.V2RayTransport

/**
 * Model internal Luwaklieuk — SATU format untuk semua sumber.
 *
 * Gaya Luwaklieuk (UI + nama file .lwk) tetap, tapi cara kerja
 * mode-nya mengikuti pola Luwaklieuk: satu config masuk,
 * satu engine jalan, log mengalir dengan langkah yang sama.
 *
 * Semua importer (app lain, app lain, semi-terbaca, .lwk)
 * HARUS menghasilkan LuwakConfig ini. Tidak ada mode yang
 * membaca format aslinya langsung saat connect.
 */
data class LuwakConfig(
    val name: String,
    val mode: TunnelMode,
    val serverHost: String,
    val serverPort: Int,
    val sshUsername: String = "",
    val sshPassword: String = "",
    val payload: String = "",
    val sni: String = "",
    val proxyHost: String = "",
    val proxyPort: Int = 0,
    val customIp: String = "",
    val dnsServer: String = "1.1.1.1",
    val wsUseFraming: Boolean = true,
    val socksPort: Int = 1080,
    // Kredensial SOCKS lokal per sesi (0.1.83): diisi
    // LuwakVpnService saat CONNECT (port acak + user/pass
    // acak), TIDAK disimpan/diekspor — ServerListStore dan
    // ConfigExporter menulis field eksplisit tanpa ini.
    val localSocksUser: String = "",
    val localSocksPass: String = "",
    val expiredInDays: Int? = null,
    // --- V2Ray (dipakai V2RayEngine; default kosong/aman supaya
    // config SSH lama tetap valid dan tetap bisa diimpor) ---
    // Pilihan UI Home — HomeViewModel menyalin pilihan chip/toggle
    // ke sini saat CONNECT (lihat toggleConnection). Config impor
    // yang membawa field ini juga mengisi UI (setActiveConfig).
    val v2rayProtocol: V2RayProtocol = V2RayProtocol.VMESS,
    val v2rayTransport: V2RayTransport = V2RayTransport.WEBSOCKET,
    val v2rayTls: Boolean = true,
    val v2rayReality: Boolean = false,
    // Kredensial + parameter per protokol (diisi importer .lwk/.hc/
    // .dtunnel; kosong = engine gagal jujur, lihat
    // V2RayConfigBuilder.validate).
    val v2rayUuid: String = "",
    val v2rayAlterId: Int = 0,
    val v2raySecurity: String = "auto",
    val v2rayFlow: String = "",
    val v2rayPassword: String = "",
    val v2rayMethod: String = "aes-128-gcm",
    val v2rayPath: String = "",
    val v2rayHost: String = "",
    val v2rayServiceName: String = "",
    val v2rayRealityPublicKey: String = "",
    val v2rayRealityShortId: String = "",
    val v2rayRealityFingerprint: String = "chrome",
    val v2rayWireguardPrivateKey: String = "",
    val v2rayWireguardPublicKey: String = "",
    val v2rayWireguardPresharedKey: String = "",
    val sourceFormat: ConfigFormat,
    val sourceFileName: String,
    // --- Field tambahan 0.1.5 (semua ber-default di EKOR supaya
    // konstruksi lama di UI/service tetap kompatibel) ---
    // DNSTT/SlowDNS (semi-terbaca SSH_DNSTT): nama server DNSTT
    // (nameserver), public key hex64, dan resolver UDP DNS.
    // Engine SlowDNS nyata (0.1.13, SSH over DNSTT, UDP saja);
    // resolver kosong memakai default 8.8.8.8:53 dengan log
    // eksplisit, port 0 berarti 53.
    val dnsttServerName: String = "",
    val dnsttPublicKey: String = "",
    val dnsttUdpDnsHost: String = "",
    val dnsttUdpDnsPort: Int = 0,
    // Pesan dari pembuat config (semi-terbaca configMessage /
    // configConnectedMessage) — ditampilkan apa adanya.
    val configMessage: String = "",
    val configConnectedMessage: String = "",
    // JSON Xray mentah (semi-terbaca V2Ray Custom Config,
    // skema C V2RayConfig, paste/file JSON Xray). Sejak
    // 0.1.17 engine V2Ray MEMBACA raw ini: diumpan utuh ke
    // core Xray dengan inbound SOCKS lokal kita mengganti
    // inbound asli (RawV2rayJson). Raw terisi = raw yang
    // dipakai CONNECT, field V2Ray biasa diabaikan (editor
    // + log mengatakannya); kosongkan raw untuk memakai
    // field.
    val rawV2rayJson: String = "",
    // Port UDPGW (UDP lewat SSH, badvpn udpgw di server)
    // dari config impor/editor. 0 = tidak diatur, engine
    // memakai default 7300 (effectiveUdpGwPort). Host-nya
    // di ekor (udpGwHost, 0.1.32). HTTP proxy lokal di
    // bawahnya. (socks5Port semi-terbaca dipetakan ke
    // socksPort di atas.)
    val udpGwPort: Int = 0,
    val localHttpPort: Int = 0,
    // Payload "enhanced" semi-terbaca (toggle) + mux V2Ray.
    val payloadEnhanced: Boolean = false,
    val v2rayMux: Boolean = false,
    /**
     * Catatan jujur hasil import (mis. "proxy tersimpan untuk HTTP CONNECT mode SSH", "sebagian config terkunci").
     * Ikut tersimpan di daftar server; UI menampilkannya.
     */
    val importNote: String = "",
    // --- Shadowsocks/WireGuard standalone 0.1.7 (ekor) ---
    // Plugin SIP003 (obfs/v2ray-plugin) dari ss:// / JSON:
    // disimpan supaya engine bisa GAGAL JUJUR, bukan diam-diam
    // connect tanpa plugin.
    val ssPlugin: String = "",
    // Address lokal WireGuard (CIDR), allowed IPs peer
    // (koma-terpisah), MTU (0 = default 1420 builder).
    val wireguardAddress: String = "",
    val wireguardAllowedIps: String = "",
    val wireguardMtu: Int = 0,
    // --- Hysteria2 standalone (ekor, semua ber-default) ---
    // Auth password Hysteria2; kosong -> engine memakai
    // v2rayPassword sebagai fallback (config impor lama yang
    // menyimpan password di field itu), lalu gagal jujur
    // kalau keduanya kosong.
    val hysteriaAuth: String = "",
    // Obfs: "" (tanpa obfs), "salamander", atau "gecko".
    val hysteriaObfsType: String = "",
    val hysteriaObfsPassword: String = "",
    // TLS: insecure = lewati verifikasi sertifikat (berbahaya,
    // hanya kalau config memang memintanya); pin SHA256
    // sertifikat server (hex, dengan/tanpa titik dua).
    val hysteriaInsecure: Boolean = false,
    // Bandwidth lokal untuk congestion control brutal, Mbps.
    // 0 = tidak diatur (client memakai default-nya sendiri).
    val hysteriaUpMbps: Int = 0,
    val hysteriaDownMbps: Int = 0,
    // Port hopping, mis. "20000-50000"; kosong = serverPort.
    val hysteriaPortRange: String = "",
    val hysteriaPinSha256: String = "",
    // --- UDP Custom (ekor, persiapan jujur 0.1.14) ---
    // Range port UDP akun, mis. "1-65535" (format akun
    // host:1-65535@username:password; username/password
    // memakai sshUsername/sshPassword). Kosong = bentuk
    // host:port tunggal. Engine UDP Custom BELUM ada —
    // client resminya tertutup (lihat UdpCustom.kt) — field
    // ini hanya menyimpan config apa adanya, bukan tanda
    // mode bisa connect. serverPort = awal range / port
    // tunggal supaya daftar server + dedup tetap masuk akal.
    val udpPortRange: String = "",
    // --- OpenVPN (ekor, fondasi config 0.1.15) ---
    // Teks profil .ovpn utuh (remote/proto/CA inline/dll).
    // Username/password auth-user-pass memakai
    // sshUsername/sshPassword. Engine native OpenVPN3
    // (MPL-2.0) jalan sejak 0.1.20 membaca field ini
    // (lihat OpenVpn.kt + core/openvpn/);
    // serverHost/serverPort = remote pertama hasil parse.
    val rawOvpnConfig: String = "",
    // --- Parser JSON diperluas 0.1.19 (ekor) ---
    // DNS kedua (customDns2/dns2/secondaryDns): dipakai
    // VpnService sebagai addDnsServer kedua dan array DNS
    // Xray bila IP literal valid + berbeda dari dnsServer.
    val dnsServer2: String = "",
    // Auth HTTP CONNECT remote proxy mode SSH. Terpisah dari
    // akun SSH dan password outbound SOCKS5/HTTP V2Ray.
    val proxyUsername: String = "",
    val proxyPassword: String = "",
    // --- OpenVPN native 0.1.20 (ekor, runtime saja) ---
    // Toggle DNS Cloudflare drawer saat CONNECT: HomeViewModel
    // mengisinya ke salinan config yang dikirim ke service.
    // OpenVPN memakainya untuk memutuskan DNS push server
    // vs Cloudflare 1.1.1.1/1.0.0.1. TIDAK disimpan daftar
    // server dan TIDAK diekspor .lwk (pengaturan app, bukan
    // bagian config).
    val customDnsEnabled: Boolean = false,
    // --- Psiphon fondasi 0.1.21 (ekor) ---
    // Region egress pilihan user (kode ISO alpha-2, kosong =
    // otomatis). Region nyata nanti = lokasi VPS server
    // Psiphon sendiri — lihat docs/PSIPHON.md; field ini
    // TIDAK menjamin region tersedia.
    val psiphonRegion: String = "",
    // Server entry kustom milik user: isi server-entry.dat
    // (hex) dan/atau JSON Server Entry dari server Psiphon
    // sendiri. Tidak ada entry/channel pihak lain di app.
    val psiphonServerEntry: String = "",
    val psiphonServerEntryJson: String = "",
    // Metode gabungan khas Luwaklieuk (Payload/TLS/SlowDNS).
    // Payload/SNI/proxy memakai field payload/sni/proxyHost;
    // SlowDNS memakai field dnstt*. Engine Psiphon BELUM
    // jalan (menunggu server sendiri/VPS siap, core GPL
    // proses terpisah, docs/PSIPHON.md) — field tersimpan
    // apa adanya, CONNECT gagal presisi.
    val psiphonUsePayload: Boolean = false,
    val psiphonUseTls: Boolean = false,
    val psiphonUseSlowDns: Boolean = false,
    // --- Metode gabungan 0.1.23 (ekor) ---
    // Metode bisa DIGABUNG per config (pola Luwaklieuk,
    // tampilan gaya Luwaklieuk): Payload/Enhanced/TLS/SlowDNS
    // bukan lagi mode yang saling meniadakan. Default DITURUNKAN
    // dari mode lama + field lama, jadi config lama (daftar
    // server/.lwk tanpa key ini) berperilaku persis seperti
    // sebelumnya: SSH_SSL_TLS -> useTls, SSH_PAYLOAD/
    // SSH_WEBSOCKET -> usePayload, SLOW_DNS -> useSlowDns,
    // payloadEnhanced -> useEnhanced, psiphonUse* -> metode
    // Psiphon, V2Ray v2rayTls -> useTls. Nilai eksplisit dari
    // editor/importer selalu menang atas default ini.
    val usePayload: Boolean = mode == TunnelMode.SSH_PAYLOAD ||
        mode == TunnelMode.SSH_WEBSOCKET || psiphonUsePayload,
    // Enhanced (nyata sejak 0.1.32): sesudah payload,
    // banner SSH server dibaca & dilepas sebelum handshake
    // JSch (EnhancedBanner.kt) — dicentang bila server
    // macet di banner SSH-2.0-dropbear/OpenSSH.
    val useEnhanced: Boolean = payloadEnhanced,
    val useTls: Boolean = mode == TunnelMode.SSH_SSL_TLS ||
        psiphonUseTls ||
        (mode == TunnelMode.V2RAY && v2rayTls),
    val useSlowDns: Boolean = mode == TunnelMode.SLOW_DNS ||
        psiphonUseSlowDns,
    // SSH Standard vs HCR (HTTP CONNECT ke host:port akun).
    val sshMode: SshMode = SshMode.STANDARD,
    // Versi TLS untuk SNI: "" = otomatis (negosiasi sistem),
    // "TLSv1.2" / "TLSv1.3" = paksa protokol itu saja.
    val sniVersion: String = "",
    // Lewati verifikasi sertifikat TLS (SSH TLS + V2Ray TLS).
    // Berbahaya (MITM) — hanya bila config/user memintanya;
    // engine me-log peringatan setiap CONNECT.
    val allowInsecure: Boolean = false,
    // Transien (0.1.100): true hanya pada config efektif
    // sesudah user menyetujui dialog InsecureGate di Home.
    // TIDAK disimpan/diekspor/diimpor — config dari daftar/
    // widget selalu false, service menolak insecure tanpa ini.
    val insecureConfirmed: Boolean = false,
    // Resolver SlowDNS: jenis + nilai bentuknya (UDP/DoT =
    // host:port, DoH = URL https://.../dns-query). Kosong =
    // fallback field lama dnsttUdpDnsHost:dnsttUdpDnsPort,
    // lalu default UDP 8.8.8.8:53.
    val slowDnsType: SlowDnsType = SlowDnsType.AUTO,
    val slowDnsResolver: String = "",
    // Skema remote proxy: "" (= http), http, https, socks4,
    // socks4a, socks5. Lihat RemoteProxy.
    val proxyScheme: String = "",
    // --- Parser contoh nyata 0.1.24 (ekor) ---
    // ALPN TLS V2Ray dari config impor (vmess JSON alpn,
    // xray+slowdns xray.alpn, query alpn=): koma-terpisah,
    // diteruskan ke tlsSettings.alpn Xray apa adanya.
    // Kosong = default core.
    val v2rayAlpn: String = "",
    // --- UDPGW 0.1.32 (ekor) ---
    // Host badvpn-udpgw di sisi server SSH, dijangkau lewat
    // channel direct-tcpip. Kosong = default 127.0.0.1
    // (udpgw yang listen di localhost server). Ini BUKAN
    // protokol UDP Custom; akun UDP Custom tidak kompatibel.
    val udpGwHost: String = "",
    // --- Ekspor penjual 0.1.48 (ekor) ---
    // Teks promo HTML pembuat konfig (kosong = tidak ada);
    // dirender tersanitasi, tanpa script.
    val promoHtml: String = "",
    // Masa berlaku absolut (epoch ms, zona Asia/Jakarta saat
    // diisi); 0 = tanpa masa berlaku. Lewat waktu ini CONNECT
    // ditolak jujur (bergantung jam HP).
    val expiresAtEpochMs: Long = 0L,
    // Tipe record SlowDNS (0.2.25, ekor): AUTO = bawaan
    // client DNSTT; NULL/TXT eksplisit tersimpan dan
    // CONNECT gagal jujur sampai biner mendukungnya.
    val slowDnsRecord: SlowDnsRecord = SlowDnsRecord.AUTO
) {
    val isExpired: Boolean
        get() = expiresAtEpochMs > 0L &&
            System.currentTimeMillis() > expiresAtEpochMs

    /** Host UDPGW efektif: terisi, else 127.0.0.1. */
    val effectiveUdpGwHost: String
        get() = udpGwHost.trim().ifBlank { "127.0.0.1" }

    /** Port UDPGW efektif: terisi valid, else 7300. */
    val effectiveUdpGwPort: Int
        get() = if (udpGwPort in 1..65535) udpGwPort else 7300
    /** Port proxy efektif: terisi, else default skema/TLS. */
    val effectiveProxyPort: Int
        get() = if (proxyPort in 1..65535) {
            proxyPort
        } else {
            RemoteProxy.defaultPort(proxyScheme, useTls)
        }

    /** Label metode aktif untuk ringkasan/log, mis. "Payload+TLS/SNI". */
    val methodText: String
        get() = listOfNotNull(
            if (usePayload) "Payload" else null,
            if (useEnhanced) "Enhanced" else null,
            if (useTls) "TLS/SNI" else null,
            if (useSlowDns) "SlowDNS" else null
        ).joinToString("+").ifBlank { "Standar" }

    /** Jenis resolver SlowDNS efektif (AUTO ditebak dari bentuk). */
    val effectiveSlowDnsType: SlowDnsType
        get() = if (slowDnsType != SlowDnsType.AUTO) {
            slowDnsType
        } else {
            val resolver = slowDnsResolver.trim().lowercase()
            when {
                resolver.startsWith("https://") -> SlowDnsType.DOH
                resolver.startsWith("tcp://") -> SlowDnsType.TCP
                resolver.endsWith(":853") -> SlowDnsType.DOT
                else -> SlowDnsType.UDP
            }
        }

    /** Resolver SlowDNS efektif: field baru, else field lama. */
    val effectiveSlowDnsResolver: String
        get() = slowDnsResolver.trim()
            .removePrefix("tcp://").removePrefix("udp://")
            .ifBlank {
            val host = dnsttUdpDnsHost.trim()
            when {
                host.isBlank() -> ""
                dnsttUdpDnsPort in 1..65535 -> "$host:$dnsttUdpDnsPort"
                else -> host
            }
        }

    /** Nama file tampilan di Home, misal config-saya.lwk */
    val displayName: String
        get() = sourceFileName

    /**
     * Valid untuk disimpan/dipakai. Config V2Ray Custom JSON
     * boleh tanpa host terbaca asal JSON mentahnya ada —
     * engine akan gagal jujur saat CONNECT kalau raw JSON
     * belum didukung, tapi config-nya tidak hilang.
     */
    val isValid: Boolean
        get() = name.isNotBlank() && serverPort in 1..65535 &&
            (serverHost.isNotBlank() || rawV2rayJson.isNotBlank() ||
                rawOvpnConfig.isNotBlank() ||
                psiphonServerEntry.isNotBlank() ||
                psiphonServerEntryJson.isNotBlank())
}
