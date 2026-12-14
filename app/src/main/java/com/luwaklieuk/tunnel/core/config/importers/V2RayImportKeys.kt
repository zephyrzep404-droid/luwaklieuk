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
 *    transportNetwork (DarkTunnel): ws/websocket/grpc/
 *    httpupgrade/xhttp/kcp/tcp/raw
 *  v2ray_tls / tls, v2ray_reality / reality
 *  v2ray_uuid / uuid / id, v2ray_alter_id / alter_id /
 *    alterId / aid (DarkTunnel), v2ray_security / security /
 *    encryption / scy (VMess; "tls"/"reality" di security
 *    dibaca sebagai flag TLS/REALITY ala Xray)
 *  v2ray_flow / flow
 *  v2ray_password / password (Trojan/Shadowsocks/SOCKS5/HTTP)
 *  v2ray_method / method / cipher (Shadowsocks)
 *  v2ray_path / path / wsPath, v2ray_host / wsHeaderHost /
 *    host, v2ray_service_name / service_name /
 *    grpcServiceName (gRPC), mux (DarkTunnel)
 *  v2ray_reality_public_key / reality_public_key / pbk
 *  v2ray_reality_short_id / reality_short_id / short_id / sid
 *  v2ray_reality_fingerprint / reality_fingerprint / fingerprint / fp
 *  v2ray_wireguard_private_key / wg_private_key / private_key
 *  v2ray_wireguard_public_key / wg_public_key / public_key
 *  v2ray_wireguard_preshared_key / wg_preshared_key / preshared_key
 *
 * parse() mengembalikan null kalau file TIDAK membawa field
 * V2Ray sama sekali (tidak ada key v2ray_* dan mode bukan
 * V2RAY) — importer lalu memakai default LuwakConfig. Ini
 * penting supaya file SSH lama yang kebetulan punya key
 * "password"/"protocol" tidak salah dibaca sebagai V2Ray.
 *
 * JUJUR: skema .hc V2Ray HTTP Custom yang sebenarnya belum
 * pernah diverifikasi dari file .hc V2Ray asli (belum ada
 * contoh file dari user) — pemetaan di sini lenient/alias
 * dan mungkin melewatkan key yang dipakai HTTP Custom.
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
    val mux: Boolean = false
)

object V2RayImportKeys {

    /** Key yang menandakan file membawa data V2Ray. */
    private val V2RAY_MARKER_KEYS = listOf(
        "v2ray_protocol", "v2ray_transport", "v2ray_tls", "v2ray_reality",
        "v2ray_uuid", "v2ray_password", "v2ray_path", "v2ray_host",
        "v2ray_service_name", "v2ray_reality_public_key",
        "v2ray_reality_short_id", "v2ray_wireguard_private_key",
        "v2ray_wireguard_public_key"
    )

    /**
     * @param isV2RayMode true kalau mode hasil pemetaan importer
     *   adalah V2RAY — field tetap diparse walau tidak ada key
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
        val hasMarker = V2RAY_MARKER_KEYS.any { json.has(it) }
        if (!isV2RayMode && !hasMarker) return null

        val protocolRaw = firstString(json, "v2ray_protocol", "protocol", "v2ray_type").lowercase()
        val protocol = when {
            protocolRaw.isBlank() && protocolHint != null -> protocolHint
            "vless" in protocolRaw -> V2RayProtocol.VLESS
            "trojan" in protocolRaw -> V2RayProtocol.TROJAN
            "shadowsocks" in protocolRaw || protocolRaw == "ss" -> V2RayProtocol.SHADOWSOCKS
            "wireguard" in protocolRaw || protocolRaw == "wg" -> V2RayProtocol.WIREGUARD
            "hysteria" in protocolRaw -> V2RayProtocol.HYSTERIA2
            "socks" in protocolRaw -> V2RayProtocol.SOCKS5
            protocolRaw == "http" -> V2RayProtocol.HTTP
            else -> V2RayProtocol.VMESS
        }
        val transportRaw = firstString(
            json, "v2ray_transport", "transport", "network", "net", "transportNetwork"
        ).lowercase()
        val transport = when {
            transportRaw == "ws" || "websocket" in transportRaw -> V2RayTransport.WEBSOCKET
            "grpc" in transportRaw -> V2RayTransport.GRPC
            "httpupgrade" in transportRaw || "http-upgrade" in transportRaw -> V2RayTransport.HTTP_UPGRADE
            "xhttp" in transportRaw -> V2RayTransport.XHTTP
            transportRaw == "kcp" || "mkcp" in transportRaw -> V2RayTransport.MKCP
            transportRaw == "tcp" || transportRaw == "raw" -> V2RayTransport.RAW
            // h2/http (transport HTTP/2 Xray) tidak punya chip
            // sendiri; HTTP Upgrade yang paling dekat.
            transportRaw == "h2" || transportRaw == "http" -> V2RayTransport.HTTP_UPGRADE
            else -> V2RayTransport.WEBSOCKET
        }
        // "security": "tls"/"reality"/"none" ala Xray adalah
        // flag transport security, BUKAN cipher VMess (scy).
        val securityRaw = firstString(json, "v2ray_security", "security", "encryption", "scy")
        val securityLower = securityRaw.lowercase()
        val reality = firstBoolean(json, "v2ray_reality", "reality", default = false) ||
            securityLower == "reality"
        // tls bisa boolean, atau string "tls"/"reality" (link
        // vmess / DarkTunnel). firstBoolean menangani boolean;
        // string non-boolean dicek manual di sini.
        val tlsText = firstString(json, "v2ray_tls", "tls").lowercase()
        val tls = when {
            reality || securityLower == "tls" -> true
            tlsText == "tls" || tlsText == "reality" -> true
            tlsText == "none" || tlsText == "false" || tlsText == "0" -> false
            else -> firstBoolean(json, "v2ray_tls", "tls", default = true)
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
            host = firstString(json, "v2ray_host", "wsHeaderHost", "host"),
            serviceName = firstString(json, "v2ray_service_name", "service_name", "grpcServiceName"),
            realityPublicKey = firstString(json, "v2ray_reality_public_key", "reality_public_key", "pbk"),
            realityShortId = firstString(json, "v2ray_reality_short_id", "reality_short_id", "short_id", "sid"),
            realityFingerprint = firstString(json, "v2ray_reality_fingerprint", "reality_fingerprint", "fingerprint", "fp").ifBlank { "chrome" },
            wireguardPrivateKey = firstString(json, "v2ray_wireguard_private_key", "wg_private_key", "private_key"),
            wireguardPublicKey = firstString(json, "v2ray_wireguard_public_key", "wg_public_key", "public_key"),
            wireguardPresharedKey = firstString(json, "v2ray_wireguard_preshared_key", "wg_preshared_key", "preshared_key"),
            ssPlugin = firstString(json, "ss_plugin", "plugin", "pluginOpts", "plugin_opts"),
            wireguardAddress = firstString(json, "wireguard_address", "wg_address", "local_address", "address"),
            wireguardAllowedIps = firstString(json, "wireguard_allowed_ips", "wg_allowed_ips", "allowed_ips", "allowedIPs"),
            wireguardMtu = firstInt(json, "wireguard_mtu", "wg_mtu", "mtu"),
            mux = firstBoolean(json, "v2ray_mux", "mux", default = false)
        )
    }

    private fun firstString(json: JSONObject, vararg keys: String): String {
        for (key in keys) {
            val value = json.optString(key)
            if (value.isNotBlank()) return value
        }
        return ""
    }

    /** Angka dari Number atau string angka (aid DarkTunnel bisa string). */
    private fun firstInt(json: JSONObject, vararg keys: String): Int {
        for (key in keys) {
            val value = json.opt(key) ?: continue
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
            val value = json.opt(key)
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
