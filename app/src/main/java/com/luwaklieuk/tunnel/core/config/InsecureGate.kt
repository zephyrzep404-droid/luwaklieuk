package com.luwaklieuk.tunnel.core.config

import com.luwaklieuk.tunnel.core.TunnelMode
import com.luwaklieuk.tunnel.core.V2RayProtocol
import org.json.JSONArray
import org.json.JSONObject

/**
 * Gerbang insecure TUNGGAL (0.1.100). Satu predikat untuk
 * semua jalur CONNECT — Home (dialog), widget (fail-closed:
 * buka app), dan service (lapis terakhir menolak tanpa
 * konfirmasi). Sebelumnya dialog hanya mengecek field
 * allowInsecure dari Home: Hysteria2 insecure, raw Xray
 * JSON allowInsecure/routing direct, dan widget semuanya
 * bisa connect tanpa peringatan.
 *
 * Hanya flag yang EFEKTIF yang digerbang: allowInsecure
 * tersimpan-saja (TLS mati / REALITY / protokol non-stream)
 * tidak memicu dialog, supaya peringatan tetap bermakna.
 * Raw JSON diparse beneran (bukan regex): allowInsecure
 * efektif di outbound mana pun, outbound default freedom,
 * dan rule/balancer direct yang luas. Split-tunnel sempit
 * (geoip:private, domain/port spesifik) tidak digerbang.
 */
object InsecureGate {

    /** Alasan gerbang; kosong = aman connect tanpa dialog. */
    fun assess(config: LuwakConfig): List<String> {
        val reasons = mutableListOf<String>()
        val rawV2ray = config.mode == TunnelMode.V2RAY &&
            config.rawV2rayJson.isNotBlank()
        if (rawV2ray) {
            reasons += rawRisks(config.rawV2rayJson)
        } else if (config.allowInsecure && allowInsecureEffective(config)) {
            reasons += "allowInsecure ON: sertifikat TLS server " +
                "tidak diverifikasi, koneksi bisa disadap di " +
                "tengah jalan (MITM)."
        }
        if (config.mode == TunnelMode.HYSTERIA2 &&
            config.hysteriaInsecure
        ) {
            reasons += if (config.hysteriaPinSha256.isNotBlank()) {
                "Hysteria2 insecure ON (pin SHA256 terisi): " +
                    "verifikasi sertifikat TLS dilewati, pin " +
                    "hash yang menjaga — pastikan pin itu dari " +
                    "server yang benar."
            } else {
                "Hysteria2 insecure ON: sertifikat TLS server " +
                    "tidak diverifikasi, koneksi bisa disadap " +
                    "di tengah jalan (MITM)."
            }
        }
        return reasons
    }

    private fun allowInsecureEffective(config: LuwakConfig): Boolean =
        when (config.mode) {
            TunnelMode.SSH_DIRECT, TunnelMode.SSH_WEBSOCKET,
            TunnelMode.SSH_SSL_TLS, TunnelMode.SSH_PAYLOAD,
            TunnelMode.SLOW_DNS -> config.useTls
            TunnelMode.V2RAY ->
                config.v2rayProtocol in setOf(
                    V2RayProtocol.VMESS,
                    V2RayProtocol.VLESS,
                    V2RayProtocol.TROJAN
                ) && config.v2rayTls && !config.v2rayReality
            else -> false
        }

    /** Risiko raw Xray JSON: allowInsecure efektif + direct luas. */
    fun rawRisks(raw: String): List<String> {
        val root = runCatching { JSONObject(raw) }.getOrNull()
            ?: return emptyList()
        val reasons = mutableListOf<String>()
        val outbounds = root.optJSONArray("outbounds")
            ?: return emptyList()
        val freedomTags = mutableSetOf<String>()
        var insecureOutbound = false
        for (i in 0 until outbounds.length()) {
            val outbound = outbounds.optJSONObject(i) ?: continue
            val protocol = outbound.optString("protocol")
            val tag = outbound.optString("tag")
            if (protocol == "freedom" && tag.isNotBlank()) {
                freedomTags += tag
            }
            if (i == 0 && protocol == "freedom") {
                reasons += "Raw JSON: outbound pertama adalah " +
                    "freedom (direct) — trafik yang tidak kena " +
                    "rule keluar langsung TANPA tunnel."
            }
            val stream = outbound.optJSONObject("streamSettings")
            if (stream?.optString("security") == "tls") {
                val tls = stream.optJSONObject("tlsSettings")
                if (tls?.optBoolean("allowInsecure", false) == true) {
                    insecureOutbound = true
                }
            }
        }
        if (insecureOutbound) {
            reasons += "Raw JSON allowInsecure ON: sertifikat " +
                "TLS server tidak diverifikasi, koneksi bisa " +
                "disadap di tengah jalan (MITM)."
        }
        if (freedomTags.isEmpty()) return reasons
        val routing = root.optJSONObject("routing") ?: return reasons
        // Balancer yang selector-nya mencakup tag freedom.
        val freedomBalancers = mutableSetOf<String>()
        val balancers = routing.optJSONArray("balancers")
        if (balancers != null) {
            for (i in 0 until balancers.length()) {
                val balancer = balancers.optJSONObject(i) ?: continue
                val selector = balancer.optJSONArray("selector")
                    ?: continue
                var covers = false
                for (j in 0 until selector.length()) {
                    val prefix = selector.optString(j)
                    if (freedomTags.any { it.startsWith(prefix) }) {
                        covers = true
                    }
                }
                if (covers) {
                    freedomBalancers += balancer.optString("tag")
                }
            }
        }
        val rules = routing.optJSONArray("rules") ?: return reasons
        for (i in 0 until rules.length()) {
            val rule = rules.optJSONObject(i) ?: continue
            val toFreedom =
                rule.optString("outboundTag") in freedomTags ||
                    rule.optString("balancerTag") in freedomBalancers
            if (toFreedom && ruleIsBroad(rule)) {
                reasons += "Raw JSON: rule routing direct yang " +
                    "luas — sebagian/semua trafik bisa keluar " +
                    "langsung TANPA tunnel."
                break
            }
        }
        return reasons
    }

    /**
     * Rule direct luas = tanpa matcher pembatas, atau matcher
     * yang mencakup semuanya. Matcher sempit (geoip:private,
     * CIDR privat, domain/port spesifik) = split-tunnel sah.
     */
    private fun ruleIsBroad(rule: JSONObject): Boolean {
        val ips = rule.optJSONArray("ip")
        val domains = rule.optJSONArray("domain")
        val port = rule.optString("port")
        val hasMatcher = (ips != null && ips.length() > 0) ||
            (domains != null && domains.length() > 0) ||
            port.isNotBlank() ||
            rule.has("source") || rule.has("user") ||
            rule.has("inboundTag") || rule.has("protocol") ||
            rule.has("network")
        if (!hasMatcher) return true
        if (ips != null && allBroad(ips) { it == "0.0.0.0/0" || it == "::/0" }) {
            return true
        }
        if (domains != null &&
            allBroad(domains) { it == "regexp:.*" || it.isBlank() }
        ) {
            return true
        }
        if (port.replace(" ", "") in setOf("0-65535", "1-65535")) {
            return true
        }
        return false
    }

    private fun allBroad(
        array: JSONArray,
        isBroad: (String) -> Boolean
    ): Boolean {
        if (array.length() == 0) return false
        for (i in 0 until array.length()) {
            if (!isBroad(array.optString(i))) return false
        }
        return true
    }
}
