package com.luwaklieuk.tunnel.core.config.importers

import com.luwaklieuk.tunnel.core.V2RayProtocol
import com.luwaklieuk.tunnel.core.V2RayTransport
import org.json.JSONObject

/**
 * Pemetaan field V2Ray dari file impor (.lwk/.hc/.dtunnel) —
 * SATU tempat, dipakai ketiga importer supaya key yang dibaca
 * konsisten.
 *
 * Key yang dibaca (lenient, semua opsional — yang tidak ada di
 * file dibiarkan default LuwakConfig; engine akan gagal jujur
 * kalau field wajib kosong, lihat V2RayConfigBuilder.validate):
 *  v2ray_protocol / protocol: vmess/vless/trojan/shadowsocks/
 *    wireguard/socks5/http/hysteria2
 *  v2ray_transport / transport / network / net /
 *    transportNetwork (semi-terbaca): ws/websocket/grpc/
 *    httpupgrade/xhttp/kcp/tcp/raw
 *  v2ray_tls / tls, v2ray_reality / reality
 *  v2ray_uuid / uuid / id, v2ray_alter_id / alter_id /
 *    alterId / aid (semi-terbaca), v2ray_security / security /
 *    encryption / scy (VMess; "tls"/"reality" di security
 *    dibaca sebagai flag TLS/REALITY ala Xray)
 *  v2ray_flow / flow
 *  v2ray_password / password (Trojan/Shadowsocks/SOCKS5/HTTP)
 *  v2ray_method / method / cipher (Shadowsocks)
 *  v2ray_path / path / wsPath, v2ray_host / wsHeaderHost /
 *    host, v2ray_service_name / service_name /
 *    grpcServiceName (gRPC), mux (semi-terbaca)
 *  v2ray_reality_public_key / reality_public_key / pbk
 *  v2ray_reality_short_id / reality_short_id / short_id / sid
 *  v2ray_reality_fingerprint / reality_fingerprint / fingerprint / fp
 *  v2ray_wireguard_private_key / wg_private_key / private_key
 *  v2ray_wireguard_public_key / wg_public_key / public_key
 *  v2ray_wireguard_preshared_key / wg_preshared_key / preshared_key
 *
 * Hysteria2 standalone (mode HYSTERIA2, BUKAN sub-protokol
 * V2Ray — Xray-core tidak punya outbound hysteria2; field
 * hysteria* di bawah hanya diisi kalau protokol terbaca
 * hysteria/hysteria2 atau ada key hysteria_*):
 *  hysteria_auth / hysteriaAuth / auth / password
 *    (username+password terpisah digabung "username:password",
 *    sama seperti userinfo URI hysteria2://)
 *  hysteria_obfs_type / hysteriaObfsType / obfs_type /
 *    obfsType / obfs (string, atau object {type, password}
 *    ala sing-box); "none" dibaca kosong
 *  hysteria_obfs_password / hysteriaObfsPassword /
 *    obfs-password / obfsPassword / obfs_password
 *  hysteria_insecure / hysteriaInsecure / insecure /
 *    allowInsecure / allow_insecure
 *  hysteria_up_mbps / hysteriaUpMbps / upmbps / upMbps /
 *    up_mbps / up, dan pasangan down-nya (angka, atau string
 *    "100 mbps" — diambil angka depannya; 0 = otomatis BBR)
 *  hysteria_port_range / hysteriaPortRange / portRange /
 *    port_range / ports / server_ports ("20000-30000";
 *    "20000:30000" ala sing-box dinormalkan ke tanda "-")
 *  hysteria_pin_sha256 / hysteriaPinSha256 / pinSHA256 /
 *    pin_sha256 / pinSha256
 * SNI tetap field sni LuwakConfig (key sni/serverName di
 * importer pemanggil).
 *
 * parse() mengembalikan null kalau file TIDAK membawa field
 * V2Ray sama sekali (tidak ada key v2ray_* dan mode bukan
 * V2RAY) — importer lalu memakai default LuwakConfig. Ini
 * penting supaya file SSH lama yang kebetulan punya key
 * "password"/"protocol" tidak salah dibaca sebagai V2Ray.
 *
 * JUJUR: skema .hc V2Ray app lain yang sebenarnya belum
 * pernah diverifikasi dari file .hc V2Ray asli (belum ada
 * contoh file dari user) — pemetaan di sini lenient/alias
 * dan mungkin melewatkan key yang dipakai app lain.
 * Kalau ada key yang tidak terpeta, config tetap terimpor
 * tapi engine akan gagal jujur ("UUID kosong...") dan user
 * bisa melengkapi lewat isi manual. Lihat docs/V2RAY_CORE.md.
 */
data class V2RayImportFields(
    val protocol: V2RayProtocol = V2RayProtocol.VMESS,
    val transport: V2RayTransport = V2RayTransport.WEBSOCKET,
    val tls: Boolean = true,
    val reality: Boolean = false,
    val uuid: String = "",
    val alterId: Int = 0,
    val security: String = "auto",
    val flow: String = "",
    val password: String = "",
    val method: String = "aes-128-gcm",
    val path: String = "",
    val host: String = "",
    val serviceName: String = "",
    val realityPublicKey: String = "",
    val realityShortId: String = "",
    val realityFingerprint: String = "chrome",
    val wireguardPrivateKey: String = "",
    val wireguardPublicKey: String = "",
    val wireguardPresharedKey: String = "",
    val ssPlugin: String = "",
    val wireguardAddress: String = "",
    val wireguardAllowedIps: String = "",
    val wireguardMtu: Int = 0,
    val mux: Boolean = false,
    // Hysteria2 standalone — nama field sama persis dengan
    // field ekor LuwakConfig supaya pemanggil tinggal menyalin.
    val hysteriaAuth: String = "",
    val hysteriaObfsType: String = "",
    val hysteriaObfsPassword: String = "",
    val hysteriaInsecure: Boolean = false,
    val hysteriaUpMbps: Int = 0,
    val hysteriaDownMbps: Int = 0,
    val hysteriaPortRange: String = "",
    val hysteriaPinSha256: String = "",
    val alpn: String = "",
    val allowInsecure: Boolean = false
)

object V2RayImportKeys {

    private val TRANSPORT_TYPE_VALUES = setOf(
        "ws", "websocket", "grpc", "tcp", "raw", "kcp", "mkcp",
        "xhttp", "splithttp", "httpupgrade", "http-upgrade", "h2"
    )

    /** Key yang menandakan file membawa data V2Ray. */
    private val V2RAY_MARKER_KEYS = listOf(
        "v2ray_protocol", "v2ray_transport", "v2ray_tls", "v2ray_reality",
        "v2ray_uuid", "v2ray_password", "v2ray_path", "v2ray_host",
        "v2ray_service_name", "v2ray_reality_public_key",
        "v2ray_reality_short_id", "v2ray_wireguard_private_key",
        "v2ray_wireguard_public_key"
    )

    /** Key spesifik Hysteria2 (.lwk snake_case + camelCase). */
    private val HYSTERIA_MARKER_KEYS = listOf(
        "hysteria_auth", "hysteriaAuth",
        "hysteria_obfs_type", "hysteriaObfsType",
        "hysteria_obfs_password", "hysteriaObfsPassword",
        "hysteria_insecure", "hysteriaInsecure",
        "hysteria_up_mbps", "hysteriaUpMbps",
        "hysteria_down_mbps", "hysteriaDownMbps",
        "hysteria_port_range", "hysteriaPortRange",
        "hysteria_pin_sha256", "hysteriaPinSha256"
    )

    /**
     * @param isV2RayMode true kalau mode hasil pemetaan importer
     *   adalah V2RAY / SHADOWSOCKS / WIREGUARD / HYSTERIA2
     *   standalone — field tetap diparse walau tidak ada key
     *   v2ray_* (default berlaku untuk key yang hilang).
     * @param protocolHint protokol yang disimpulkan importer dari
     *   string mode file (mis. mode "vmess" -> VMESS) — dipakai
     *   hanya kalau file tidak punya key protokol sendiri.
     */
    fun parse(
        json: JSONObject,
        isV2RayMode: Boolean,
        protocolHint: V2RayProtocol? = null
    ): V2RayImportFields? {
        val hasMarker = V2RAY_MARKER_KEYS.any { hasNormalized(json, it) } ||
            HYSTERIA_MARKER_KEYS.any { hasNormalized(json, it) }
        if (!isV2RayMode && !hasMarker) return null

        val protocolRaw = firstString(json, "v2ray_protocol", "protocol", "v2ray_type").lowercase()
        val protocol = when {
            protocolRaw.isBlank() && protocolHint != null -> protocolHint
            "vless" in protocolRaw -> V2RayProtocol.VLESS
            "trojan" in protocolRaw -> V2RayProtocol.TROJAN
            "shadowsocks" in protocolRaw || protocolRaw == "ss" -> V2RayProtocol.SHADOWSOCKS
            "wireguard" in protocolRaw || protocolRaw == "wg" -> V2RayProtocol.WIREGUARD
            "hysteria" in protocolRaw || protocolRaw == "hy2" -> V2RayProtocol.HYSTERIA2
            "socks" in protocolRaw -> V2RayProtocol.SOCKS5
            protocolRaw == "http" -> V2RayProtocol.HTTP
            else -> V2RayProtocol.VMESS
        }
        val transportRaw = firstString(
            json, "v2ray_transport", "transport", "network", "net",
            "transportNetwork"
        ).lowercase().ifBlank {
            // type:"ws"/"grpc" ala flat V2Ray = transport,
            // bukan mode SSH (routing importer menjaga ini).
            firstString(json, "type").lowercase().takeIf {
                it in TRANSPORT_TYPE_VALUES
            } ?: ""
        }
        val transport = when {
            transportRaw == "ws" || "websocket" in transportRaw -> V2RayTransport.WEBSOCKET
            "grpc" in transportRaw -> V2RayTransport.GRPC
            "httpupgrade" in transportRaw || "http-upgrade" in transportRaw -> V2RayTransport.HTTP_UPGRADE
            "xhttp" in transportRaw || "splithttp" in transportRaw -> V2RayTransport.XHTTP
            transportRaw == "kcp" || "mkcp" in transportRaw -> V2RayTransport.MKCP
            transportRaw == "tcp" || transportRaw == "raw" -> V2RayTransport.RAW
            // h2/http (transport HTTP/2 Xray) tidak punya chip
            // sendiri; HTTP Upgrade yang paling dekat.
            transportRaw == "h2" || transportRaw == "http" -> V2RayTransport.HTTP_UPGRADE
            transportRaw.isBlank() && protocol != V2RayProtocol.VMESS ->
                V2RayTransport.RAW
            else -> V2RayTransport.WEBSOCKET
        }
        // "security": "tls"/"reality"/"none" ala Xray adalah
        // flag transport security, BUKAN cipher VMess (scy).
        val securityRaw = firstString(json, "v2ray_security", "security", "encryption", "scy")
        val securityLower = securityRaw.lowercase()
        val reality = firstBoolean(json, "v2ray_reality", "reality", default = false) ||
            securityLower == "reality"
        // tls bisa boolean, atau string "tls"/"reality" (link
        // vmess / semi-terbaca). firstBoolean menangani boolean;
        // string non-boolean dicek manual di sini.
        val tlsText = firstString(json, "v2ray_tls", "tls").lowercase()
        val tls = when {
            reality || securityLower == "tls" -> true
            tlsText == "tls" || tlsText == "reality" -> true
            tlsText == "none" || tlsText == "false" || tlsText == "0" -> false
            else -> firstBoolean(json, "v2ray_tls", "tls", default = true)
        }
        // --- Hysteria2 standalone ---
        // Hanya diisi untuk config hysteria sungguhan, supaya
        // "password"/"obfs" milik Trojan/Shadowsocks tidak
        // bocor jadi field Hysteria2.
        val isHysteria = protocol == V2RayProtocol.HYSTERIA2 ||
            HYSTERIA_MARKER_KEYS.any { hasNormalized(json, it) }
        // obfs bisa string ("salamander") atau object
        // {type, password} ala sing-box — object hanya terbaca
        // kalau json di sini root-nya (mis. .lwk); hasil merge
        // JsonLenient sudah membuang object bersarang.
        val obfsObject = json.optJSONObject("obfs")
        val hysteriaAuth = if (!isHysteria) {
            ""
        } else {
            val explicit = firstString(
                json, "hysteria_auth", "hysteriaAuth", "auth",
                "hysteria_password", "hysteriaPassword"
            )
            val username = firstString(json, "username", "user")
            val password = firstString(json, "v2ray_password", "password")
            when {
                explicit.isNotBlank() -> explicit
                // Akun terpisah username+password digabung
                // "username:password", sama seperti userinfo
                // URI hysteria2://user:pass@host. Password yang
                // sudah mengandung ':' dianggap auth utuh
                // (tidak digabung lagi supaya tidak dobel).
                username.isNotBlank() && password.isNotBlank() &&
                    ':' !in password && username != password ->
                    "$username:$password"
                else -> password
            }
        }
        val hysteriaObfsType = if (!isHysteria) {
            ""
        } else {
            firstString(
                json, "hysteria_obfs_type", "hysteriaObfsType",
                "obfs_type", "obfsType"
            ).ifBlank {
                // "obfs" string saja — kalau object, optString
                // mengembalikan teks JSON-nya, bukan type-nya.
                (json.opt("obfs") as? String)?.trim()
                    ?: obfsObject?.optString("type")?.trim() ?: ""
            }.trim().lowercase().let { if (it == "none") "" else it }
        }
        val hysteriaObfsPassword = if (!isHysteria) {
            ""
        } else {
            firstString(
                json, "hysteria_obfs_password", "hysteriaObfsPassword",
                "obfs-password", "obfsPassword", "obfs_password"
            ).ifBlank {
                obfsObject?.optString("password")?.trim() ?: ""
            }
        }
        return V2RayImportFields(
            protocol = protocol,
            transport = transport,
            tls = tls,
            reality = reality,
            uuid = firstString(json, "v2ray_uuid", "uuid", "id"),
            alterId = firstInt(json, "v2ray_alter_id", "alter_id", "alterId", "aid"),
            security = if (securityLower in setOf("tls", "reality", "none", "")) {
                "auto"
            } else {
                securityRaw
            },
            flow = firstString(json, "v2ray_flow", "flow"),
            password = firstString(json, "v2ray_password", "password"),
            method = firstString(json, "v2ray_method", "method", "cipher").ifBlank { "aes-128-gcm" },
            path = firstString(json, "v2ray_path", "path", "wsPath"),
            host = firstString(
                json, "v2ray_host", "wsHeaderHost", "hostHeader",
                "host_header", "host"
            ),
            serviceName = firstString(json, "v2ray_service_name", "service_name", "serviceName", "grpcServiceName"),
            realityPublicKey = firstString(json, "v2ray_reality_public_key", "reality_public_key", "pbk", "peer"),
            realityShortId = firstString(json, "v2ray_reality_short_id", "reality_short_id", "short_id", "sid"),
            realityFingerprint = firstString(json, "v2ray_reality_fingerprint", "reality_fingerprint", "fingerprint", "fp").ifBlank { "chrome" },
            wireguardPrivateKey = firstString(json, "v2ray_wireguard_private_key", "wg_private_key", "private_key", "privateKey"),
            wireguardPublicKey = firstString(json, "v2ray_wireguard_public_key", "wg_public_key", "public_key", "publicKey", "peerPublicKey"),
            wireguardPresharedKey = firstString(json, "v2ray_wireguard_preshared_key", "wg_preshared_key", "preshared_key", "presharedKey"),
            ssPlugin = firstString(json, "ss_plugin", "plugin", "pluginOpts", "plugin_opts"),
            wireguardAddress = firstString(json, "wireguard_address", "wg_address", "local_address", "address"),
            wireguardAllowedIps = firstString(json, "wireguard_allowed_ips", "wg_allowed_ips", "allowed_ips", "allowedIPs"),
            wireguardMtu = firstInt(json, "wireguard_mtu", "wg_mtu", "mtu"),
            mux = firstBoolean(json, "v2ray_mux", "mux", default = false),
            hysteriaAuth = hysteriaAuth,
            hysteriaObfsType = hysteriaObfsType,
            hysteriaObfsPassword = hysteriaObfsPassword,
            hysteriaInsecure = isHysteria && firstBoolean(
                json,
                "hysteria_insecure", "hysteriaInsecure",
                "insecure", "allowInsecure", "allow_insecure",
                default = false
            ),
            hysteriaUpMbps = if (isHysteria) {
                firstMbps(
                    json, "hysteria_up_mbps", "hysteriaUpMbps",
                    "upmbps", "upMbps", "up_mbps", "up"
                )
            } else {
                0
            },
            hysteriaDownMbps = if (isHysteria) {
                firstMbps(
                    json, "hysteria_down_mbps", "hysteriaDownMbps",
                    "downmbps", "downMbps", "down_mbps", "down"
                )
            } else {
                0
            },
            hysteriaPortRange = if (isHysteria) {
                normalizePortRange(
                    firstString(
                        json, "hysteria_port_range", "hysteriaPortRange",
                        "portRange", "port_range", "ports", "server_ports", "mport"
                    ).ifBlank {
                        // server_ports ala sing-box bisa array
                        // ["20000:30000"] (hanya terbaca dari root).
                        json.optJSONArray("server_ports")
                            ?.optString(0)?.trim() ?: ""
                    }
                )
            } else {
                ""
            },
            hysteriaPinSha256 = if (isHysteria) {
                firstString(
                    json, "hysteria_pin_sha256", "hysteriaPinSha256",
                    "pinSHA256", "pin_sha256", "pinSha256"
                )
            } else {
                ""
            },
            alpn = firstString(json, "alpn"),
            allowInsecure = firstBoolean(
                json, "allowInsecure", "allow_insecure",
                "payloadSslBypass", "ignoreCertErrors",
                default = false
            )
        )
    }

    private fun optNormalized(json: JSONObject, key: String): Any? =
        JsonLenient.optNormalized(json, key)

    private fun hasNormalized(json: JSONObject, key: String): Boolean =
        optNormalized(json, key) != null

    /**
     * Bandwidth Mbps: Number, string angka, atau string
     * "100 mbps" / "100Mbps" (format config client Hysteria2)
     * — diambil angka depannya. Negatif/tidak terbaca -> 0
     * (otomatis BBR), bukan nilai karangan.
     */
    private fun firstMbps(json: JSONObject, vararg keys: String): Int {
        for (key in keys) {
            val value = optNormalized(json, key) ?: continue
            val parsed = when (value) {
                is Number -> value.toInt()
                is String -> value.trim().takeWhile { it.isDigit() }
                    .toIntOrNull()
                else -> null
            }
            if (parsed != null) return parsed.coerceAtLeast(0)
        }
        return 0
    }

    /**
     * Range port hopping dinormalkan ke "awal-akhir":
     * "20000:30000" (sing-box) -> "20000-30000", spasi
     * dibuang. Bentuk lain (port tunggal, teks bebas)
     * dikembalikan apa adanya setelah trim — validasi format
     * urusan editor/engine yang gagal jujur, importer tidak
     * membuang diam-diam. Kosong tetap kosong.
     */
    private fun normalizePortRange(raw: String): String {
        val compact = raw.trim().replace(" ", "")
        val match = Regex("""^(\d{1,5})[-:](\d{1,5})$""").matchEntire(compact)
            ?: return compact
        return "${match.groupValues[1]}-${match.groupValues[2]}"
    }

    private fun firstString(json: JSONObject, vararg keys: String): String {
        for (key in keys) {
            val raw = optNormalized(json, key) ?: continue
            if (raw is JSONObject || raw == JSONObject.NULL) continue
            val value = raw.toString()
            if (value.isNotBlank() && value != "null") return value
        }
        return ""
    }

    /** Angka dari Number atau string angka (aid semi-terbaca bisa string). */
    private fun firstInt(json: JSONObject, vararg keys: String): Int {
        for (key in keys) {
            val value = optNormalized(json, key) ?: continue
            val parsed = when (value) {
                is Number -> value.toInt()
                is String -> value.trim().toIntOrNull()
                else -> null
            }
            if (parsed != null) return parsed
        }
        return 0
    }

    private fun firstBoolean(json: JSONObject, vararg keys: String, default: Boolean): Boolean {
        for (key in keys) {
            if (!json.has(key)) continue
            val value = optNormalized(json, key)
            return when (value) {
                is Boolean -> value
                is Number -> value.toInt() != 0
                is String -> when (value.trim().lowercase()) {
                    "true", "1", "yes", "on" -> true
                    "false", "0", "no", "off", "" -> false
                    else -> default
                }
                else -> default
            }
        }
        return default
    }
}
