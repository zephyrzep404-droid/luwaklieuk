package com.luwaklieuk.tunnel.core.config.importers

import com.luwaklieuk.tunnel.core.SlowDnsRecord
import com.luwaklieuk.tunnel.core.SlowDnsType
import com.luwaklieuk.tunnel.core.SshMode
import com.luwaklieuk.tunnel.core.TunnelMode
import com.luwaklieuk.tunnel.core.V2RayProtocol
import com.luwaklieuk.tunnel.core.V2RayTransport
import com.luwaklieuk.tunnel.core.config.ConfigFormat
import com.luwaklieuk.tunnel.core.config.ConfigImporter
import com.luwaklieuk.tunnel.core.config.ImportResult
import com.luwaklieuk.tunnel.core.config.LuwakConfig
import com.luwaklieuk.tunnel.core.config.OpenVpn
import com.luwaklieuk.tunnel.core.config.ShadowsocksMethod
import org.json.JSONObject

/**
 * Format asli Luwaklieuk (.lwk) — JSON terbuka, ini acuannya.
 * Contoh:
 * {
 *   "name": "Contoh Server", "mode": "SSH_WEBSOCKET",
 *   "server_host": "server.example.com", "server_port": 443,
 *   "ssh_username": "user", "ssh_password": "***",
 *   "payload": "GET / HTTP/1.1[crlf]Host: bug.example.com[crlf][crlf]",
 *   "sni": "bug.example.com", "expired_in_days": 12
 * }
 * Field V2Ray (semua opsional, lihat V2RayImportKeys):
 * "v2ray_protocol": "VMESS", "v2ray_transport": "WEBSOCKET",
 * "v2ray_tls": true, "v2ray_reality": false,
 * "v2ray_uuid": "...", "v2ray_path": "/", "v2ray_host": "...",
 * "v2ray_reality_public_key": "...", "v2ray_reality_short_id": "...",
 * "v2ray_wireguard_private_key": "...", "v2ray_wireguard_public_key": "..."
 * Field 0.1.5 (opsional): "dnstt_server_name", "dnstt_public_key",
 * "dnstt_udp_dns_host", "dnstt_udp_dns_port", "config_message",
 * "config_connected_message", "raw_v2ray_json", "udp_gw_port",
 * "local_http_port", "payload_enhanced", "v2ray_mux", "import_note".
 * Field Hysteria2 standalone (mode "HYSTERIA2", opsional;
 * kunci snake_case ini yang ditulis ConfigExporter supaya
 * ekspor->impor utuh): "hysteria_auth", "hysteria_obfs_type"
 * ("" / "salamander" / "gecko"), "hysteria_obfs_password",
 * "hysteria_insecure" (boolean), "hysteria_up_mbps",
 * "hysteria_down_mbps" (0 = otomatis BBR),
 * "hysteria_port_range" ("20000-30000", kosong = port
 * tunggal), "hysteria_pin_sha256". SNI tetap kunci "sni".
 * Mode terhapus: .lwk lama mode "UDP_CUSTOM"/"PSIPHON"
 * DITOLAK jelas (TunnelMode.removedMessage), tidak diubah
 * jadi mode lain; mode tak dikenal juga ditolak. Key lama
 * "udp_port_range"/"psiphon_*" pada konfig mode yang masih
 * didukung diabaikan + dicatat di catatan impor (key
 * psiphon_use_* tanpa key use_* tetap dibaca sebagai
 * metode gabungan, persis perilaku lama).
 * Field OpenVPN (mode "OPEN_VPN", fondasi 0.1.15 — engine
 * OpenVPN3 MPL-2.0 sejak 0.1.20): "raw_ovpn_config" (yang
 * ditulis ConfigExporter) atau alias "rawOvpnConfig" berisi
 * teks profil .ovpn utuh; username/password auth-user-pass
 * memakai "ssh_username"/"ssh_password".
 */
class LuwakImporter : ConfigImporter {
    override val format = ConfigFormat.LUWAK

    override fun import(fileName: String, bytes: ByteArray): ImportResult {
        return try {
            val json = JSONObject(bytes.decodeToString())
            // Mode terhapus/tak dikenal DITOLAK jelas —
            // dulu valueOf gagal lalu diam-diam jadi
            // SSH_WEBSOCKET. Key mode hilang sama sekali
            // tetap default lama SSH_WEBSOCKET.
            val rawMode = if (json.has("mode")) {
                json.optString("mode")
            } else {
                "SSH_WEBSOCKET"
            }
            TunnelMode.removedLabel(rawMode)?.let { label ->
                return ImportResult.Failure(
                    fileName,
                    TunnelMode.removedMessage(label)
                )
            }
            val mode = runCatching {
                TunnelMode.valueOf(rawMode)
            }.getOrNull() ?: return ImportResult.Failure(
                fileName,
                "Mode \"$rawMode\" tidak dikenal di file .lwk " +
                    "ini — impor ditolak dan tidak diubah jadi " +
                    "mode lain. Periksa field mode-nya atau " +
                    "buat ulang konfig di editor."
            )
            // Field V2Ray/Hysteria2 (.lwk membawa key v2ray_*
            // dan hysteria_* langsung).
            val v2 = V2RayImportKeys.parse(
                json,
                isV2RayMode = mode == TunnelMode.V2RAY ||
                    mode == TunnelMode.SHADOWSOCKS ||
                    mode == TunnelMode.WIREGUARD ||
                    mode == TunnelMode.HYSTERIA2,
                protocolHint = if (mode == TunnelMode.HYSTERIA2) {
                    V2RayProtocol.HYSTERIA2
                } else {
                    null
                }
            )
            // server_port hilang tapi ada range hopping:
            // serverPort = awal range (konvensi URI hysteria2://).
            val serverPort = if (json.has("server_port")) {
                json.optInt("server_port", 443)
            } else {
                v2?.hysteriaPortRange?.substringBefore('-')
                    ?.toIntOrNull()?.takeIf { it in 1..65535 } ?: 443
            }
            val baseConfig = LuwakConfig(
                name = json.optString("name", fileName.substringBeforeLast('.')),
                mode = mode,
                serverHost = json.optString("server_host"),
                serverPort = serverPort,
                sshUsername = json.optString("ssh_username"),
                sshPassword = json.optString("ssh_password"),
                payload = json.optString("payload"),
                sni = json.optString("sni"),
                proxyHost = json.optString("proxy_host"),
                proxyPort = json.optInt("proxy_port", 0),
                customIp = json.optString("custom_ip"),
                dnsServer = json.optString("dns_server", "1.1.1.1"),
                dnsServer2 = json.optString("dns_server_2"),
                proxyUsername = json.optString("proxy_username"),
                proxyPassword = json.optString("proxy_password"),
                // Ditulis ConfigExporter supaya ekspor->impor utuh.
                wsUseFraming = json.optBoolean("ws_use_framing", true),
                socksPort = json.optInt("socks_port", 1080),
                expiredInDays = json.optInt("expired_in_days", -1).takeIf { it >= 0 },
                v2rayProtocol = v2?.protocol ?: V2RayProtocol.VMESS,
                v2rayTransport = v2?.transport ?: V2RayTransport.WEBSOCKET,
                v2rayTls = v2?.tls ?: true,
                v2rayReality = v2?.reality ?: false,
                v2rayUuid = v2?.uuid ?: "",
                v2rayAlterId = v2?.alterId ?: 0,
                v2raySecurity = v2?.security ?: "auto",
                v2rayFlow = v2?.flow ?: "",
                // Hysteria2: auth juga ke v2rayPassword
                // (fallback engine + editor lama).
                v2rayPassword = (v2?.password ?: "")
                    .ifBlank { v2?.hysteriaAuth ?: "" },
                v2rayMethod = ShadowsocksMethod.normalize(
                v2?.method ?: "aes-128-gcm"
            ),
                v2rayPath = v2?.path ?: "",
                v2rayHost = v2?.host ?: "",
                v2rayServiceName = v2?.serviceName ?: "",
                v2rayRealityPublicKey = v2?.realityPublicKey ?: "",
                v2rayRealityShortId = v2?.realityShortId ?: "",
                v2rayRealityFingerprint = v2?.realityFingerprint ?: "chrome",
                v2rayWireguardPrivateKey = v2?.wireguardPrivateKey ?: "",
                v2rayWireguardPublicKey = v2?.wireguardPublicKey ?: "",
                v2rayWireguardPresharedKey = v2?.wireguardPresharedKey ?: "",
                ssPlugin = v2?.ssPlugin ?: "",
                wireguardAddress = v2?.wireguardAddress ?: "",
                wireguardAllowedIps = v2?.wireguardAllowedIps ?: "",
                wireguardMtu = v2?.wireguardMtu ?: 0,
                // Hysteria2 standalone — kunci hysteria_*
                // snake_case (lihat doc di atas), dibaca lewat
                // V2RayImportKeys.
                hysteriaAuth = v2?.hysteriaAuth ?: "",
                hysteriaObfsType = v2?.hysteriaObfsType ?: "",
                hysteriaObfsPassword = v2?.hysteriaObfsPassword ?: "",
                hysteriaInsecure = v2?.hysteriaInsecure ?: false,
                hysteriaUpMbps = v2?.hysteriaUpMbps ?: 0,
                hysteriaDownMbps = v2?.hysteriaDownMbps ?: 0,
                hysteriaPortRange = v2?.hysteriaPortRange ?: "",
                hysteriaPinSha256 = v2?.hysteriaPinSha256 ?: "",
                sourceFormat = ConfigFormat.LUWAK,
                sourceFileName = fileName,
                // Field 0.1.5 — ditulis ConfigExporter supaya
                // ekspor->impor utuh.
                dnsttServerName = json.optString("dnstt_server_name"),
                dnsttPublicKey = json.optString("dnstt_public_key"),
                dnsttUdpDnsHost = json.optString("dnstt_udp_dns_host"),
                dnsttUdpDnsPort = json.optInt("dnstt_udp_dns_port", 0),
                configMessage = json.optString("config_message"),
                configConnectedMessage = json.optString("config_connected_message"),
                rawV2rayJson = json.optString("raw_v2ray_json"),
                udpGwPort = json.optInt("udp_gw_port", 0),
                udpGwHost = json.optString("udp_gw_host"),
                localHttpPort = json.optInt("local_http_port", 0),
                payloadEnhanced = json.optBoolean("payload_enhanced", false),
                v2rayMux = json.optBoolean("v2ray_mux", v2?.mux ?: false),
                importNote = json.optString("import_note").ifBlank {
                    if (mode == TunnelMode.OPEN_VPN) {
                        OpenVpn.ENGINE_NOTE
                    } else {
                        ""
                    }
                },
                rawOvpnConfig = json.optString("raw_ovpn_config")
                    .ifBlank { json.optString("rawOvpnConfig") },
                promoHtml = json.optString("promo_html"),
                expiresAtEpochMs = json.optLong("expires_at_epoch_ms", 0L)
            )
            // .lwk lama tanpa key metode: default turunan mode
            // dipertahankan; key baru menang bila ada. Key
            // lama psiphon_use_* (tanpa key use_*) tetap
            // menyalakan metode gabungan persis perilaku
            // lama, walau mode Psiphon sudah dihapus.
            val legacyRemovedFields = listOf(
                "udp_port_range", "udpPortRange",
                "psiphon_region", "psiphonRegion",
                "psiphon_server_entry", "psiphonServerEntry",
                "psiphon_server_entry_json",
                "psiphonServerEntryJson"
            ).any { json.optString(it).isNotBlank() }
            val config = baseConfig.copy(
                importNote = listOf(
                    baseConfig.importNote,
                    if (legacyRemovedFields) {
                        "Field mode terhapus (UDP Custom/" +
                            "Psiphon) di file ini diabaikan " +
                            "karena mode itu sudah dihapus; " +
                            "konfig mode ${mode.label} tetap " +
                            "diimpor apa adanya."
                    } else {
                        ""
                    }
                ).filter { it.isNotBlank() }
                    .joinToString(" "),
                usePayload = if (json.has("use_payload")) {
                    json.optBoolean("use_payload")
                } else {
                    baseConfig.usePayload ||
                        json.optBoolean("psiphon_use_payload", false)
                },
                useEnhanced = if (json.has("use_enhanced")) {
                    json.optBoolean("use_enhanced")
                } else {
                    baseConfig.useEnhanced
                },
                useTls = if (json.has("use_tls")) {
                    json.optBoolean("use_tls")
                } else {
                    baseConfig.useTls ||
                        json.optBoolean("psiphon_use_tls", false)
                },
                useSlowDns = if (json.has("use_slowdns")) {
                    json.optBoolean("use_slowdns")
                } else {
                    baseConfig.useSlowDns ||
                        json.optBoolean("psiphon_use_slowdns", false)
                },
                sshMode = runCatching {
                    SshMode.valueOf(json.optString("ssh_mode", "STANDARD"))
                }.getOrDefault(SshMode.STANDARD),
                sniVersion = json.optString("sni_version"),
                allowInsecure = json.optBoolean("allow_insecure", false),
                slowDnsType = runCatching {
                    SlowDnsType.valueOf(json.optString("slowdns_type", "AUTO"))
                }.getOrDefault(SlowDnsType.AUTO),
                slowDnsResolver = json.optString("slowdns_resolver"),
                slowDnsRecord = runCatching {
                    SlowDnsRecord.valueOf(
                        json.optString("slowdns_record", "AUTO")
                    )
                }.getOrDefault(SlowDnsRecord.AUTO),
                slowDnsMtu = json.optInt("slowdns_mtu", 0),
                proxyScheme = json.optString("proxy_scheme"),
                v2rayAlpn = json.optString("v2ray_alpn")
            )
            if (!config.isValid) {
                ImportResult.Failure(
                    fileName,
                    "File .lwk tidak valid: server_host kosong (dan tidak ada " +
                        "raw_v2ray_json/raw_ovpn_config) atau server_port " +
                        "di luar 1-65535"
                )
            } else {
                ImportResult.Success(config, config.importNote)
            }
        } catch (e: Exception) {
            ImportResult.Failure(fileName, "File .lwk bukan JSON yang valid: ${e.message}")
        }
    }
}
