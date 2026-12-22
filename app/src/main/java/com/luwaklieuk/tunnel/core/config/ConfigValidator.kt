package com.luwaklieuk.tunnel.core.config

import com.luwaklieuk.tunnel.core.SlowDnsType
import com.luwaklieuk.tunnel.core.TunnelMode
import com.luwaklieuk.tunnel.core.V2RayProtocol
import com.luwaklieuk.tunnel.core.v2ray.V2RayConfigBuilder

/**
 * Validasi kredensial per mode SEBELUM engine start (0.1.28).
 *
 * Kenapa ada: tes perangkat 0.1.23 menunjukkan chip mode yang
 * beda dari config aktif bisa menjalankan mode chip di atas
 * config lain sampai tampil "Status: Connected" — config SSH
 * dijalankan sebagai V2Ray. Dua lapis perbaikan: CONNECT
 * selalu memakai mode config aktif (HomeViewModel menolak
 * chip beda), dan config itu sendiri divalidasi di sini
 * sebelum service/engine jalan, jadi UUID/host/akun kosong
 * gagal presisi di awal — bukan Connected, bukan gagal
 * misterius di tengah handshake.
 *
 * Dipanggil HomeViewModel (sebelum emit connect request) dan
 * LuwakVpnService (pengaman jalur lain: tile/intent lama).
 * Engine tetap memvalidasi lagi di dalamnya (pertahanan
 * berlapis); pesan di sini menyebut field yang kurang dalam
 * bahasa sederhana. Mengembalikan null = boleh jalan.
 *
 * Mode kerangka (UDP Custom, Psiphon) TIDAK ditolak di sini:
 * engine-nya gagal presisi dengan alasan lisensi/engine —
 * validator hanya memeriksa kelengkapan config.
 */
object ConfigValidator {

    fun validate(config: LuwakConfig): String? {
        // Host/port wajib untuk semua mode yang men-dial server,
        // kecuali yang tujuannya ada di dalam profil/entry/JSON.
        val hostOptional = when (config.mode) {
            TunnelMode.OPEN_VPN -> config.rawOvpnConfig.isNotBlank()
            TunnelMode.PSIPHON ->
                config.psiphonServerEntry.isNotBlank() ||
                    config.psiphonServerEntryJson.isNotBlank()
            TunnelMode.V2RAY -> config.rawV2rayJson.isNotBlank()
            TunnelMode.SLOW_DNS -> true
            else -> false
        }
        if (!hostOptional && config.serverHost.isBlank()) {
            return "Alamat server (host) kosong untuk mode " +
                "${config.mode.label} — isi Server Host di editor " +
                "atau impor konfig yang lengkap"
        }
        if (config.serverPort !in 1..65535 &&
            config.mode != TunnelMode.OPEN_VPN &&
            config.mode != TunnelMode.PSIPHON
        ) {
            return "Port server ${config.serverPort} tidak valid " +
                "untuk mode ${config.mode.label} — harus 1-65535"
        }
        // SlowDNS DoT wajib host:853 (23) — sama dengan
        // editor; konfig impor lama tanpa :853 gagal presisi
        // di sini, bukan diam-diam jadi UDP.
        val slowDnsActive = config.mode == TunnelMode.SLOW_DNS ||
            config.useSlowDns
        if (slowDnsActive &&
            config.slowDnsType == SlowDnsType.DOT
        ) {
            val resolver = config.slowDnsResolver.trim()
            if (!(resolver.endsWith(":853") &&
                    resolver.removeSuffix(":853").isNotBlank() &&
                    '/' !in resolver)
            ) {
                return "SlowDNS DoT: resolver wajib host:853 " +
                    "(mis. dns.example:853) — perbaiki di editor " +
                    "atau pilih Otomatis/UDP"
            }
        }
        // UUID bentuk 8-4-4-4-12 hex (34) untuk jalur field
        // VMess/VLESS; JSON mentah divalidasi engine sendiri.
        if (config.mode == TunnelMode.V2RAY &&
            config.rawV2rayJson.isBlank() &&
            config.v2rayProtocol in setOf(
                V2RayProtocol.VMESS, V2RayProtocol.VLESS
            ) && config.v2rayUuid.isNotBlank() &&
            !Regex(
                "[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-" +
                    "[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-" +
                    "[0-9a-fA-F]{12}"
            ).matches(config.v2rayUuid.trim())
        ) {
            return "UUID ${config.v2rayProtocol.label} bentuknya " +
                "salah — harus 8-4-4-4-12 hex, perbaiki di editor"
        }
        // Pin SHA256 Hysteria2 hex 64 (34).
        if (config.mode == TunnelMode.HYSTERIA2) {
            val pin = config.hysteriaPinSha256
                .replace(":", "").trim()
            if (pin.isNotEmpty() &&
                !(pin.length == 64 && pin.all {
                    it.isDigit() || it in 'a'..'f' ||
                        it in 'A'..'F'
                })
            ) {
                return "Pin SHA256 Hysteria2 harus hex 64 " +
                    "karakter (boleh dipisah ':') atau " +
                    "kosongkan di editor"
            }
        }
        return when (config.mode) {
            TunnelMode.SSH_DIRECT, TunnelMode.SSH_WEBSOCKET,
            TunnelMode.SSH_SSL_TLS, TunnelMode.SSH_PAYLOAD -> {
                if (config.sshUsername.isBlank() ||
                    config.sshPassword.isBlank()
                ) {
                    "Username/password SSH kosong — isi akun SSH " +
                        "di editor (bagian inti) atau impor konfig " +
                        "yang berisi akun"
                } else if (config.useSlowDns &&
                    (config.dnsttServerName.isBlank() ||
                        config.dnsttPublicKey.isBlank())
                ) {
                    "Metode SlowDNS aktif tapi nameserver/public " +
                        "key DNSTT kosong — isi di bagian Lanjutan " +
                        "editor atau matikan SlowDNS"
                } else {
                    null
                }
            }
            TunnelMode.SLOW_DNS -> when {
                config.sshUsername.isBlank() ||
                    config.sshPassword.isBlank() ->
                    "Username/password SSH kosong — SlowDNS tetap " +
                        "butuh akun SSH"
                config.dnsttServerName.isBlank() ->
                    "Nameserver DNSTT kosong — isi nameserver " +
                        "SlowDNS di editor"
                config.dnsttPublicKey.isBlank() ->
                    "Public key DNSTT kosong — isi public key " +
                        "SlowDNS (64 karakter hex) di editor"
                else -> null
            }
            TunnelMode.V2RAY ->
                // JSON mentah divalidasi RawV2rayJson di engine;
                // jalur field memakai validator builder yang sama
                // persis dengan engine (UUID/password/key).
                SlowDnsV2Ray.problem(config)
                    ?: if (config.useSlowDns &&
                        (config.dnsttServerName.isBlank() ||
                            config.dnsttPublicKey.isBlank())
                    ) {
                        "SlowDNS tempelan aktif tapi nameserver/" +
                            "public key DNSTT kosong — isi di " +
                            "Lanjutan > Metode Gabungan editor"
                    } else if (config.rawV2rayJson.isNotBlank()) {
                        null
                    } else {
                        V2RayConfigBuilder.validate(config)
                    }
            TunnelMode.SHADOWSOCKS -> V2RayConfigBuilder.validate(
                config.copy(
                    v2rayProtocol = V2RayProtocol.SHADOWSOCKS,
                    v2rayTls = false,
                    v2rayReality = false,
                    v2rayFlow = ""
                )
            )
            TunnelMode.WIREGUARD -> V2RayConfigBuilder.validate(
                config.copy(
                    v2rayProtocol = V2RayProtocol.WIREGUARD,
                    v2rayTls = false,
                    v2rayReality = false,
                    v2rayFlow = ""
                )
            )
            TunnelMode.HYSTERIA2 ->
                if (config.hysteriaAuth.isBlank() &&
                    config.v2rayPassword.isBlank()
                ) {
                    "Auth/password Hysteria2 kosong — isi di editor"
                } else {
                    null
                }
            TunnelMode.OPEN_VPN ->
                if (config.rawOvpnConfig.isBlank()) {
                    "Profil OpenVPN (.ovpn) kosong — tempel profil " +
                        "dari penyedia server di editor"
                } else {
                    null
                }
            TunnelMode.UDP_CUSTOM ->
                if (config.sshUsername.isBlank() ||
                    config.sshPassword.isBlank()
                ) {
                    "Username/password akun UDP Custom kosong — " +
                        "isi di editor"
                } else {
                    null
                }
            TunnelMode.PSIPHON -> null
        }
    }
}
