package com.luwaklieuk.tunnel.core.v2ray

import org.json.JSONArray
import org.json.JSONObject

/**
 * JSON Xray mentah (semi-terbaca V2Ray Custom Config, skema C
 * `V2RayConfig.EncryptedConfig` bernilai polos, paste/file JSON
 * Xray terbuka) -> config yang aman diumpankan ke libv2ray.
 *
 * Pilihan desain (0.1.17): config mentah diumpankan UTUH ke
 * core Xray (startLoop menerima string JSON config utuh —
 * API yang sama dengan jalur field V2RayConfigBuilder, sudah
 * terverifikasi dari AAR), BUKAN diurai jadi field model.
 * Mengurai outbound -> field akan membuang hal yang tidak
 * punya field di model (routing multi-outbound, chaining
 * dialerProxy, streamSettings eksotis) dan berisiko mengubah
 * perilaku config diam-diam. Yang diganti hanya bagian yang
 * memang milik Luwaklieuk:
 *
 * - `inbounds` DIGANTI total dengan satu inbound SOCKS
 *   127.0.0.1:{socksPort} (pintu hev TUN -> core). Inbound
 *   asli config (dokodemo-door, API, SOCKS/HTTP terbuka ke
 *   LAN, TUN core) tidak pernah dijalankan — itu permukaan
 *   serangan + bentrok arsitektur TUN Luwaklieuk.
 * - `api`/`stats`/`policy`/`reverse`/`observatory`/
 *   `burstObservatory` dibuang (butuh inbound API / tidak
 *   dipakai; policy user-level bisa mengubah timeout).
 * - `log` dipaksa loglevel warning tanpa access log
 *   (privasi tujuan trafik + kredensial tidak masuk log).
 * - `sockopt.mark`/`interface`/`tproxy` di outbound dibuang
 *   (fwmark/interface binding bisa membelokkan trafik keluar
 *   VPN); `dialerProxy` (chaining) dipertahankan.
 * - Rule routing yang menunjuk outboundTag/balancerTag yang
 *   tidak ada dibuang + dicatat (core menolak config utuh
 *   kalau tag tidak dikenal); `inboundTag` rule dibuang
 *   karena inbound asli sudah diganti.
 * - `dns` asli dipertahankan; kalau tidak ada, diisi
 *   dnsServer config (default 1.1.1.1).
 *
 * Validasi JUJUR sebelum core jalan: JSON harus object,
 * `outbounds` array tidak kosong, minimal satu outbound
 * tunnel berprotokol yang dikenal core (vmess/vless/trojan/
 * shadowsocks/socks/http/wireguard), host/port + kredensial
 * inti outbound utama terbaca. Di luar itu -> gagal presisi
 * menyebut sebabnya, bukan config setengah jalan. Protokol
 * outbound lain (mis. hysteria) ditolak eksplisit karena
 * dukungan core ter-bundle untuknya belum terverifikasi —
 * jangan mengklaim bisa.
 *
 * Kredensial di dalam JSON tidak pernah ditulis ke log /
 * pesan error oleh file ini (hanya protokol + host:port).
 */
object RawV2rayJson {

    /** Protokol outbound tunnel yang dikenal core Xray. */
    private val TUNNEL_PROTOCOLS = setOf(
        "vmess", "vless", "trojan", "shadowsocks",
        "socks", "http", "wireguard"
    )

    /** Outbound non-tunnel yang sah sebagai pendamping routing. */
    private val AUX_PROTOCOLS = setOf("freedom", "blackhole", "dns", "loopback")

    /** Ringkasan outbound utama untuk daftar server/editor. */
    data class Summary(
        val protocol: String,
        val host: String,
        val port: Int
    )

    /** Hasil prepare: JSON siap startLoop, atau alasan gagal. */
    sealed interface Result {
        data class Ready(
            val json: String,
            val summary: Summary,
            /** Catatan jujur (bagian dibuang/diganti) untuk log. */
            val notes: List<String>
        ) : Result

        data class Invalid(val reason: String) : Result
    }

    /** True kalau teks terlihat JSON Xray utuh (object + outbounds). */
    fun looksLikeRawXray(text: String): Boolean {
        val trimmed = text.trim()
        if (!trimmed.startsWith("{")) return false
        return try {
            JSONObject(trimmed).optJSONArray("outbounds") != null
        } catch (e: Exception) {
            false
        }
    }

    /**
     * Ringkasan outbound tunnel pertama, atau null kalau JSON
     * tidak terbaca / tidak ada outbound tunnel. Untuk impor:
     * host/port tampilan + dedup daftar server.
     */
    fun summarize(raw: String): Summary? {
        val root = try {
            JSONObject(raw.trim())
        } catch (e: Exception) {
            return null
        }
        val outbounds = root.optJSONArray("outbounds") ?: return null
        val main = mainOutbound(outbounds) ?: return null
        val (host, port) = outboundHostPort(main)
        return Summary(
            protocol = main.optString("protocol").trim().lowercase(),
            host = host,
            port = port
        )
    }

    /**
     * Validasi + sanitasi JSON mentah jadi config core.
     * [socksPort] = port SOCKS lokal Luwaklieuk (hev),
     * [dnsServer] = DNS config untuk mengisi `dns` kosong.
     */
    fun prepare(
        raw: String,
        socksPort: Int,
        dnsServer: String,
        dnsServer2: String = "",
        socksUser: String = "",
        socksPass: String = ""
    ): Result {
        val root = try {
            JSONObject(raw.trim())
        } catch (e: Exception) {
            return Result.Invalid(
                "JSON V2Ray mentah tidak valid (bukan JSON object yang " +
                    "utuh) — periksa di editor, atau kosongkan kolom Raw " +
                    "V2Ray JSON untuk memakai field biasa."
            )
        }
        val outbounds = root.optJSONArray("outbounds")
            ?: return Result.Invalid(
                "JSON V2Ray mentah tidak punya array \"outbounds\" — " +
                    "bukan konfig Xray utuh. Kosongkan kolom Raw V2Ray " +
                    "JSON untuk memakai field biasa, atau paste konfig " +
                    "Xray yang lengkap."
            )
        if (outbounds.length() == 0) {
            return Result.Invalid(
                "JSON V2Ray mentah: \"outbounds\" kosong — tidak ada " +
                    "server tunnel yang bisa dijalankan."
            )
        }
        // Protokol semua outbound diperiksa: yang tidak dikenal
        // disebut namanya, bukan dibiarkan core menolak tanpa
        // konteks.
        val protocols = mutableListOf<String>()
        for (i in 0 until outbounds.length()) {
            val outbound = outbounds.optJSONObject(i)
                ?: return Result.Invalid(
                    "JSON V2Ray mentah: outbounds[$i] bukan object JSON."
                )
            val protocol = outbound.optString("protocol").trim().lowercase()
            if (protocol.isBlank()) {
                return Result.Invalid(
                    "JSON V2Ray mentah: outbounds[$i] tidak punya field " +
                        "\"protocol\"."
                )
            }
            protocols.add(protocol)
            if (protocol !in TUNNEL_PROTOCOLS && protocol !in AUX_PROTOCOLS) {
                return Result.Invalid(
                    "JSON V2Ray mentah memakai outbound \"$protocol\" yang " +
                        "belum terverifikasi didukung core Xray " +
                        "Luwaklieuk (yang dikenal: " +
                        TUNNEL_PROTOCOLS.joinToString(", ") +
                        "). Konfig tidak dijalankan apa adanya."
                )
            }
        }
        val main = mainOutbound(outbounds)
            ?: return Result.Invalid(
                "JSON V2Ray mentah hanya berisi outbound " +
                    protocols.joinToString(", ") +
                    " — tidak ada outbound tunnel (vmess/vless/trojan/" +
                    "shadowsocks/socks/http/wireguard), jadi tidak ada " +
                    "server yang dituju."
            )
        val protocol = main.optString("protocol").trim().lowercase()
        val (host, port) = outboundHostPort(main)
        if (host.isBlank() || port !in 1..65535) {
            return Result.Invalid(
                "JSON V2Ray mentah: host/port outbound $protocol utama " +
                    "tidak terbaca (host kosong atau port di luar " +
                    "1-65535) — periksa settings outbound-nya di editor."
            )
        }
        credentialProblem(main, protocol)?.let { return Result.Invalid(it) }

        val notes = mutableListOf<String>()

        // Inbound diganti total: satu SOCKS lokal kita.
        val originalInbounds = root.optJSONArray("inbounds")
        if (originalInbounds != null && originalInbounds.length() > 0) {
            notes.add(
                "${originalInbounds.length()} inbound asli JSON diganti " +
                    "SOCKS lokal 127.0.0.1:$socksPort (inbound konfig " +
                    "tidak dijalankan)"
            )
        }
        val socksInbound = JSONObject()
        socksInbound.put("tag", "socks-in")
        socksInbound.put("port", socksPort)
        socksInbound.put("listen", "127.0.0.1")
        socksInbound.put("protocol", "socks")
        socksInbound.put(
            "settings",
            JSONObject()
                .put(
                    "auth",
                    if (socksUser.isNotEmpty()) "password" else "noauth"
                )
                .put("udp", true)
                .apply {
                    if (socksUser.isNotEmpty()) {
                        put(
                            "accounts",
                            JSONArray().put(
                                JSONObject()
                                    .put("user", socksUser)
                                    .put("pass", socksPass)
                            )
                        )
                    }
                }
        )
        root.put("inbounds", JSONArray().put(socksInbound))

        // Bagian yang butuh inbound API / mengubah perilaku
        // global dibuang eksplisit.
        val removed = listOf(
            "api", "stats", "policy", "reverse",
            "observatory", "burstObservatory"
        ).filter { root.has(it) }
        removed.forEach { root.remove(it) }
        if (removed.isNotEmpty()) {
            notes.add(
                "Bagian ${removed.joinToString(", ")} dibuang " +
                    "(tidak dipakai Luwaklieuk)"
            )
        }

        // Log dipaksa ringkas tanpa access log.
        root.put("log", JSONObject().put("loglevel", "warning"))

        // DNS asli dipertahankan; kosong -> DNS config.
        if (!root.has("dns")) {
            root.put(
                "dns",
                JSONObject().put(
                    "servers",
                    JSONArray().put(dnsServer.ifBlank { "1.1.1.1" })
                        .apply {
                            val dns2 = dnsServer2.trim()
                            if (dns2.isNotBlank() &&
                                dns2 != dnsServer.trim()
                            ) {
                                put(dns2)
                            }
                        }
                )
            )
        }

        // sockopt berbahaya dibuang per outbound; dialerProxy
        // (chaining antar-outbound) dipertahankan.
        var sockoptStripped = false
        for (i in 0 until outbounds.length()) {
            val stream = outbounds.optJSONObject(i)
                ?.optJSONObject("streamSettings") ?: continue
            val sockopt = stream.optJSONObject("sockopt") ?: continue
            for (key in listOf("mark", "interface", "tproxy")) {
                if (sockopt.has(key)) {
                    sockopt.remove(key)
                    sockoptStripped = true
                }
            }
        }
        if (sockoptStripped) {
            notes.add(
                "sockopt mark/interface/tproxy dibuang (bisa " +
                    "membelokkan trafik keluar VPN)"
            )
        }

        // Routing: buang rule ber-tag tak dikenal + inboundTag
        // basi. Balancer dipertahankan apa adanya.
        root.optJSONObject("routing")?.let { routing ->
            val outboundTags = mutableSetOf<String>()
            for (i in 0 until outbounds.length()) {
                outbounds.optJSONObject(i)?.optString("tag")
                    ?.trim()?.takeIf { it.isNotBlank() }
                    ?.let { outboundTags.add(it) }
            }
            val balancerTags = mutableSetOf<String>()
            val balancers = routing.optJSONArray("balancers")
            if (balancers != null) {
                for (i in 0 until balancers.length()) {
                    balancers.optJSONObject(i)?.optString("tag")
                        ?.trim()?.takeIf { it.isNotBlank() }
                        ?.let { balancerTags.add(it) }
                }
            }
            val rules = routing.optJSONArray("rules")
            if (rules != null) {
                val kept = JSONArray()
                var dropped = 0
                for (i in 0 until rules.length()) {
                    val rule = rules.optJSONObject(i)
                    if (rule == null) {
                        dropped++
                        continue
                    }
                    val outboundTag = rule.optString("outboundTag").trim()
                    val balancerTag = rule.optString("balancerTag").trim()
                    val tagOk = when {
                        outboundTag.isNotBlank() -> outboundTag in outboundTags
                        balancerTag.isNotBlank() -> balancerTag in balancerTags
                        else -> true
                    }
                    if (!tagOk) {
                        dropped++
                        continue
                    }
                    rule.remove("inboundTag")
                    kept.put(rule)
                }
                routing.put("rules", kept)
                if (dropped > 0) {
                    notes.add(
                        "$dropped rule routing dibuang (menunjuk " +
                            "outbound/balancer yang tidak ada di JSON)"
                    )
                }
            }
        }

        return Result.Ready(
            json = root.toString(),
            summary = Summary(protocol, host, port),
            notes = notes
        )
    }

    /** Outbound tunnel pertama (urutan = prioritas Xray). */
    private fun mainOutbound(outbounds: JSONArray): JSONObject? {
        for (i in 0 until outbounds.length()) {
            val outbound = outbounds.optJSONObject(i) ?: continue
            val protocol = outbound.optString("protocol").trim().lowercase()
            if (protocol in TUNNEL_PROTOCOLS) return outbound
        }
        return null
    }

    /**
     * Host/port outbound: vnext[0] (vmess/vless), servers[0]
     * (trojan/shadowsocks/socks/http), peers[0].endpoint
     * (wireguard, bentuk "host:port").
     */
    private fun outboundHostPort(outbound: JSONObject): Pair<String, Int> {
        val settings = outbound.optJSONObject("settings")
            ?: return "" to 0
        val node = settings.optJSONArray("vnext")?.optJSONObject(0)
            ?: settings.optJSONArray("servers")?.optJSONObject(0)
        if (node != null) {
            val host = node.optString("address").trim()
            val port = when (val rawPort = node.opt("port")) {
                is Number -> rawPort.toInt()
                is String -> rawPort.trim().toIntOrNull() ?: 0
                else -> 0
            }
            return host to port
        }
        val endpoint = settings.optJSONArray("peers")
            ?.optJSONObject(0)?.optString("endpoint")?.trim() ?: ""
        if (endpoint.isBlank()) return "" to 0
        val colon = endpoint.lastIndexOf(':')
        if (colon <= 0) return endpoint to 0
        return endpoint.substring(0, colon).removeSurrounding("[", "]") to
            (endpoint.substring(colon + 1).toIntOrNull() ?: 0)
    }

    /**
     * Kredensial inti outbound utama. SOCKS/HTTP tanpa auth
     * sah (noauth), jadi tidak diperiksa. Pesan tidak pernah
     * memuat nilai kredensial.
     */
    private fun credentialProblem(
        main: JSONObject,
        protocol: String
    ): String? {
        val settings = main.optJSONObject("settings")
            ?: return "JSON V2Ray mentah: outbound $protocol tidak " +
                "punya \"settings\"."
        return when (protocol) {
            "vmess", "vless" -> {
                val user = settings.optJSONArray("vnext")
                    ?.optJSONObject(0)?.optJSONArray("users")
                    ?.optJSONObject(0)
                if (user == null || user.optString("id").isBlank()) {
                    "JSON V2Ray mentah: UUID (users[0].id) outbound " +
                        "$protocol kosong — lengkapi di editor."
                } else {
                    null
                }
            }
            "trojan", "shadowsocks" -> {
                val server = settings.optJSONArray("servers")
                    ?.optJSONObject(0)
                when {
                    server == null ->
                        "JSON V2Ray mentah: servers[0] outbound " +
                            "$protocol tidak ada."
                    server.optString("password").isBlank() ->
                        "JSON V2Ray mentah: password outbound " +
                            "$protocol kosong — lengkapi di editor."
                    protocol == "shadowsocks" &&
                        server.optString("method").isBlank() ->
                        "JSON V2Ray mentah: method Shadowsocks kosong " +
                            "— lengkapi di editor."
                    else -> null
                }
            }
            "wireguard" -> {
                val peer = settings.optJSONArray("peers")
                    ?.optJSONObject(0)
                when {
                    settings.optString("secretKey").isBlank() ->
                        "JSON V2Ray mentah: secretKey WireGuard kosong."
                    peer == null ||
                        peer.optString("publicKey").isBlank() ->
                        "JSON V2Ray mentah: publicKey peer WireGuard " +
                            "kosong."
                    else -> null
                }
            }
            else -> null
        }
    }
}
