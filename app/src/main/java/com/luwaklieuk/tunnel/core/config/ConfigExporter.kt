package com.luwaklieuk.tunnel.core.config

import com.luwaklieuk.tunnel.core.V2RayProtocol
import com.luwaklieuk.tunnel.core.V2RayTransport
import org.json.JSONObject

/**
 * Ekspor config aktif menjadi file .lwk (JSON terbuka, format
 * asli Luwaklieuk) — kebalikan persis dari LuwakImporter,
 * supaya file hasil ekspor bisa diimpor balik apa adanya
 * (round-trip). Key yang ditulis sama dengan yang dibaca
 * LuwakImporter + V2RayImportKeys.
 *
 * PERINGATAN KREDENSIAL: file hasil ekspor berisi username +
 * password SSH / auth proxy / UUID / password V2Ray / private key
 * WireGuard / auth + obfs password Hysteria2 / profil
 * .ovpn utuh (termasuk kunci inline bila ada) apa adanya
 * (itu tujuan backup/share config,
 * sama seperti app tunneling sejenis). UI WAJIB memberi
 * peringatan jelas sebelum file dibuat — lihat
 * HomeViewModel.exportConfig. Jangan pernah mengekspor
 * tanpa sepengetahuan user.
 */
object ConfigExporter {

    /** Nama file usulan untuk dialog simpan: "<nama>.lwk". */
    fun suggestedFileName(config: LuwakConfig): String {
        val base = config.name
            .trim()
            .removeSuffix(".lwk")
            .removeSuffix(".LWK")
            .replace(Regex("[^A-Za-z0-9._-]+"), "_")
            .trim('_', '.')
            .ifBlank { "luwaklieuk-config" }
        return "$base.lwk"
    }

    /**
     * Sanitasi nama file .lwk isian manual user (0.1.76
     * A3): buang bagian path ("/" dan "\\"), karakter
     * ilegal nama file dan karakter kontrol, ekstensi
     * .lwk berulang dilipat jadi satu, titik/spasi di
     * ujung dibuang. Kosong sesudah sanitasi = nama
     * usulan dari konfig. Hasil SELALU berakhiran tepat
     * satu ".lwk".
     */
    fun sanitizeFileName(
        input: String?,
        config: LuwakConfig
    ): String {
        var base = (input ?: "")
            .substringAfterLast('/')
            .substringAfterLast('\\')
            .filter { it.code >= 32 && it !in "\\/:*?\"<>|" }
            .trim()
        while (base.endsWith(".lwk", ignoreCase = true)) {
            base = base.dropLast(4).trim()
        }
        base = base.trim('.', ' ').take(80).trim('.', ' ')
        if (base.isBlank()) return suggestedFileName(config)
        return "$base.lwk"
    }

    /** Isi file .lwk (JSON terindentasi) untuk [config]. */
    fun toLwkJson(config: LuwakConfig): String =
        toJsonObject(config).toString(2)

    /** Objek JSON .lwk utuh (dipakai ekspor terkunci). */
    fun toJsonObject(config: LuwakConfig): JSONObject {
        val json = JSONObject()
        json.put("name", config.name)
        json.put("mode", config.mode.name)
        json.put("server_host", config.serverHost)
        json.put("server_port", config.serverPort)
        json.put("ssh_username", config.sshUsername)
        json.put("ssh_password", config.sshPassword)
        json.put("payload", config.payload)
        json.put("sni", config.sni)
        json.put("proxy_host", config.proxyHost)
        json.put("proxy_port", config.proxyPort)
        json.put("custom_ip", config.customIp)
        json.put("dns_server", config.dnsServer)
        json.put("dns_server_2", config.dnsServer2)
        json.put("proxy_username", config.proxyUsername)
        json.put("proxy_password", config.proxyPassword)
        json.put("ws_use_framing", config.wsUseFraming)
        json.put("socks_port", config.socksPort)
        config.expiredInDays?.let { json.put("expired_in_days", it) }

        // Field V2Ray — string ditulis dalam bentuk yang dikenali
        // V2RayImportKeys.parse (mis. transport "httpupgrade",
        // BUKAN nama enum "HTTP_UPGRADE" yang tidak cocok dengan
        // pola parser-nya).
        json.put("v2ray_protocol", protocolText(config.v2rayProtocol))
        json.put("v2ray_transport", transportText(config.v2rayTransport))
        json.put("v2ray_tls", config.v2rayTls)
        json.put("v2ray_reality", config.v2rayReality)
        json.put("v2ray_uuid", config.v2rayUuid)
        json.put("v2ray_alter_id", config.v2rayAlterId)
        json.put("v2ray_security", config.v2raySecurity)
        json.put("v2ray_flow", config.v2rayFlow)
        json.put("v2ray_password", config.v2rayPassword)
        json.put("v2ray_method", config.v2rayMethod)
        json.put("v2ray_path", config.v2rayPath)
        json.put("v2ray_host", config.v2rayHost)
        json.put("v2ray_service_name", config.v2rayServiceName)
        json.put("v2ray_reality_public_key", config.v2rayRealityPublicKey)
        json.put("v2ray_reality_short_id", config.v2rayRealityShortId)
        json.put("v2ray_reality_fingerprint", config.v2rayRealityFingerprint)
        json.put("v2ray_wireguard_private_key", config.v2rayWireguardPrivateKey)
        json.put("v2ray_wireguard_public_key", config.v2rayWireguardPublicKey)
        json.put("v2ray_wireguard_preshared_key", config.v2rayWireguardPresharedKey)
        json.put("ss_plugin", config.ssPlugin)
        json.put("wireguard_address", config.wireguardAddress)
        json.put("wireguard_allowed_ips", config.wireguardAllowedIps)
        json.put("wireguard_mtu", config.wireguardMtu)
        json.put("hysteria_auth", config.hysteriaAuth)
        json.put("hysteria_obfs_type", config.hysteriaObfsType)
        json.put("hysteria_obfs_password", config.hysteriaObfsPassword)
        json.put("hysteria_insecure", config.hysteriaInsecure)
        json.put("hysteria_up_mbps", config.hysteriaUpMbps)
        json.put("hysteria_down_mbps", config.hysteriaDownMbps)
        json.put("hysteria_port_range", config.hysteriaPortRange)
        json.put("hysteria_pin_sha256", config.hysteriaPinSha256)
        // UDP Custom: range port UDP akun (engine belum ada,
        // lihat UdpCustom.kt) — ikut ekspor supaya tidak hilang.
        json.put("udp_port_range", config.udpPortRange)
        // OpenVPN: teks profil .ovpn utuh (engine native 0.1.20,
        // lihat OpenVpn.kt) — ikut ekspor supaya tidak hilang.
        json.put("raw_ovpn_config", config.rawOvpnConfig)
        json.put("psiphon_region", config.psiphonRegion)
        json.put("psiphon_server_entry", config.psiphonServerEntry)
        json.put("psiphon_server_entry_json", config.psiphonServerEntryJson)
        json.put("psiphon_use_payload", config.psiphonUsePayload)
        json.put("psiphon_use_tls", config.psiphonUseTls)
        json.put("psiphon_use_slowdns", config.psiphonUseSlowDns)
        // Metode gabungan 0.1.23.
        json.put("use_payload", config.usePayload)
        json.put("use_enhanced", config.useEnhanced)
        json.put("use_tls", config.useTls)
        json.put("use_slowdns", config.useSlowDns)
        json.put("ssh_mode", config.sshMode.name)
        json.put("sni_version", config.sniVersion)
        json.put("allow_insecure", config.allowInsecure)
        json.put("slowdns_type", config.slowDnsType.name)
        json.put("slowdns_resolver", config.slowDnsResolver)
        json.put("slowdns_record", config.slowDnsRecord.name)
        json.put("proxy_scheme", config.proxyScheme)
        json.put("v2ray_alpn", config.v2rayAlpn)

        // Field 0.1.5 — key sama dengan yang dibaca LuwakImporter.
        json.put("dnstt_server_name", config.dnsttServerName)
        json.put("dnstt_public_key", config.dnsttPublicKey)
        json.put("dnstt_udp_dns_host", config.dnsttUdpDnsHost)
        json.put("dnstt_udp_dns_port", config.dnsttUdpDnsPort)
        json.put("config_message", config.configMessage)
        json.put("config_connected_message", config.configConnectedMessage)
        json.put("raw_v2ray_json", config.rawV2rayJson)
        json.put("udp_gw_port", config.udpGwPort)
        json.put("udp_gw_host", config.udpGwHost)
        json.put("local_http_port", config.localHttpPort)
        json.put("payload_enhanced", config.payloadEnhanced || config.useEnhanced)
        json.put("v2ray_mux", config.v2rayMux)
        json.put("import_note", config.importNote)
        json.put("promo_html", config.promoHtml)
        if (config.expiresAtEpochMs > 0L) {
            json.put("expires_at_epoch_ms", config.expiresAtEpochMs)
        }

        return json
    }

    private fun protocolText(protocol: V2RayProtocol): String = when (protocol) {
        V2RayProtocol.VMESS -> "vmess"
        V2RayProtocol.VLESS -> "vless"
        V2RayProtocol.TROJAN -> "trojan"
        V2RayProtocol.SHADOWSOCKS -> "shadowsocks"
        V2RayProtocol.WIREGUARD -> "wireguard"
        V2RayProtocol.HYSTERIA2 -> "hysteria2"
        V2RayProtocol.SOCKS5 -> "socks5"
        V2RayProtocol.HTTP -> "http"
    }

    private fun transportText(transport: V2RayTransport): String = when (transport) {
        V2RayTransport.RAW -> "raw"
        V2RayTransport.WEBSOCKET -> "websocket"
        V2RayTransport.GRPC -> "grpc"
        V2RayTransport.HTTP_UPGRADE -> "httpupgrade"
        V2RayTransport.XHTTP -> "xhttp"
        V2RayTransport.MKCP -> "mkcp"
    }
}
