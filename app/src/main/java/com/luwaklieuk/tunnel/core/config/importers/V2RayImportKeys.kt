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
 *  v2ray_transport / transport / network / net: ws/websocket/
 *    grpc/httpupgrade/xhttp/kcp/tcp/raw
 *  v2ray_tls / tls, v2ray_reality / reality
 *  v2ray_uuid / uuid / id, v2ray_alter_id / alter_id
 *  v2ray_security / security / encryption (VMess)
 *  v2ray_flow / flow
 *  v2ray_password / password (Trojan/Shadowsocks/SOCKS5/HTTP)
 *  v2ray_method / method / cipher (Shadowsocks)
 *  v2ray_path / path, v2ray_host / host,
 *  v2ray_service_name / service_name (gRPC)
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
    val wireguardPresharedKey: String = ""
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
        val transportRaw = firstString(json, "v2ray_transport", "transport", "network", "net").lowercase()
        val transport = when {
            transportRaw == "ws" || "websocket" in transportRaw -> V2RayTransport.WEBSOCKET
            "grpc" in transportRaw -> V2RayTransport.GRPC
            "httpupgrade" in transportRaw || "http-upgrade" in transportRaw -> V2RayTransport.HTTP_UPGRADE
            "xhttp" in transportRaw -> V2RayTransport.XHTTP
            transportRaw == "kcp" || "mkcp" in transportRaw -> V2RayTransport.MKCP
            transportRaw == "tcp" || transportRaw == "raw" -> V2RayTransport.RAW
            else -> V2RayTransport.WEBSOCKET
        }
        return V2RayImportFields(
            protocol = protocol,
            transport = transport,
            tls = firstBoolean(json, "v2ray_tls", "tls", default = true),
            reality = firstBoolean(json, "v2ray_reality", "reality", default = false),
            uuid = firstString(json, "v2ray_uuid", "uuid", "id"),
            alterId = json.optInt("v2ray_alter_id", json.optInt("alter_id", 0)),
            security = firstString(json, "v2ray_security", "security", "encryption").ifBlank { "auto" },
            flow = firstString(json, "v2ray_flow", "flow"),
            password = firstString(json, "v2ray_password", "password"),
            method = firstString(json, "v2ray_method", "method", "cipher").ifBlank { "aes-128-gcm" },
            path = firstString(json, "v2ray_path", "path"),
            host = firstString(json, "v2ray_host", "host"),
            serviceName = firstString(json, "v2ray_service_name", "service_name"),
            realityPublicKey = firstString(json, "v2ray_reality_public_key", "reality_public_key", "pbk"),
            realityShortId = firstString(json, "v2ray_reality_short_id", "reality_short_id", "short_id", "sid"),
            realityFingerprint = firstString(json, "v2ray_reality_fingerprint", "reality_fingerprint", "fingerprint", "fp").ifBlank { "chrome" },
            wireguardPrivateKey = firstString(json, "v2ray_wireguard_private_key", "wg_private_key", "private_key"),
            wireguardPublicKey = firstString(json, "v2ray_wireguard_public_key", "wg_public_key", "public_key"),
            wireguardPresharedKey = firstString(json, "v2ray_wireguard_preshared_key", "wg_preshared_key", "preshared_key")
        )
    }

    private fun firstString(json: JSONObject, vararg keys: String): String {
        for (key in keys) {
            val value = json.optString(key)
            if (value.isNotBlank()) return value
        }
        return ""
    }

    private fun firstBoolean(json: JSONObject, vararg keys: String, default: Boolean): Boolean {
        for (key in keys) {
            if (json.has(key)) return json.optBoolean(key, default)
        }
        return default
    }
}
