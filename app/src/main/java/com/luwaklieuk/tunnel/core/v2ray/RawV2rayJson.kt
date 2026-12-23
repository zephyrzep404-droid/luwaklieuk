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
 * - Gerbang probe (batch 42 point 5): CONNECTED V2Ray hanya
 *   sesudah probe trafik (HTTP connectivitycheck.gstatic.com
 *   / example.com:80, cadangan DNS UDP ke 1.1.1.1 / DNS
 *   config:53) lolos lewat SOCKS lokal. Rule direct
 *   (freedom, termasuk lewat balancer / outbound default
 *   freedom) yang mengarahkan tujuan probe itu langsung
 *   tanpa tunnel membuat probe lolos palsu, jadi config
 *   seperti itu DITOLAK di sini sebelum core jalan, dengan
 *   sebab disebut. Split-tunnel direct untuk tujuan lain
 *   tidak disentuh.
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

        // Gerbang probe (batch 42 point 5) sesudah routing
        // dibersihkan, supaya yang dinilai persis config
        // yang akan dijalankan core (rule ber-tag tak dikenal
        // sudah dibuang, inboundTag sudah dicabut).
        probeDirectProblem(root, outbounds, dnsServer, socksUser)
            ?.let { return Result.Invalid(it) }

        return Result.Ready(
            json = root.toString(),
            summary = Summary(protocol, host, port),
            notes = notes
        )
    }

    // ---------------------------------------------------------------
    // Gerbang probe (batch 42 point 5)
    //
    // Tujuan probe HARUS sama dengan probe engine:
    // ConnectivityTest.httpViaSocks (connectivitycheck.
    // gstatic.com:80, cadangan example.com:80) dan probe DNS
    // UDP ModeEngines (dnsServer config bila literal IPv4,
    // selain itu 1.1.1.1; port 53). 1.1.1.1 selalu ikut
    // dinilai walau DNS config lain, sesuai point 5.
    //
    // Simulasi routing Xray per tujuan probe, urutan rule
    // dihormati (rule pertama yang cocok menang):
    // - rule cocok (pasti/mungkin) ke freedom — atau ke
    //   outbound dns khusus tujuan DNS, yang menjawab tanpa
    //   tunnel — = probe bisa lolos palsu -> tolak.
    // - rule pasti cocok ke outbound lain (tunnel/blackhole)
    //   = tujuan itu aman, rule direct sesudahnya tidak
    //   terjangkau untuk probe.
    // - tidak ada rule cocok = outbound pertama (default
    //   Xray); freedom di situ = probe direct -> tolak.
    // Balancer yang selector/fallback-nya bisa memilih
    // freedom dinilai sama seperti direct.
    //
    // Batasan jujur: isi database geosite/geoip tidak
    // diinspeksi (tidak ada di repo). Kategori yang dikenal
    // memuat tujuan probe (google/gstatic/cloudflare/
    // geolocation-!cn/all, geoip cloudflare/us/au untuk
    // 1.1.1.1) dinilai mungkin-cocok dan ditolak bila
    // direct; kategori lain (mis. geosite:cn, geoip:private)
    // dinilai tidak memuat tujuan probe. Entri ext: (daftar
    // eksternal tak dikenal isinya) dinilai mungkin-cocok.
    // Chaining dialerProxy/proxySettings ke freedom bukan
    // rule direct; itu sudah digerbang dialog InsecureGate.
    // ---------------------------------------------------------------

    private enum class ProbeMatch { NO, POSSIBLE, DEFINITE }

    private data class ProbeFlow(
        val label: String,
        val host: String?,
        val ip: String?,
        val port: Int,
        val network: String,
        val isDns: Boolean
    )

    private fun probeDirectProblem(
        root: JSONObject,
        outbounds: JSONArray,
        dnsServer: String,
        socksUser: String
    ): String? {
        val probeDnsIp = dnsServer.trim()
            .takeIf { parseIpv4(it) != null } ?: "1.1.1.1"
        val flows = mutableListOf(
            ProbeFlow(
                "connectivitycheck.gstatic.com:80",
                "connectivitycheck.gstatic.com", null, 80, "tcp", false
            ),
            ProbeFlow(
                "example.com:80", "example.com", null, 80, "tcp", false
            ),
            ProbeFlow(
                "$probeDnsIp:53 (DNS)", null, probeDnsIp, 53, "udp", true
            )
        )
        if (probeDnsIp != "1.1.1.1") {
            flows.add(
                ProbeFlow(
                    "1.1.1.1:53 (DNS)", null, "1.1.1.1", 53, "udp", true
                )
            )
        }
        val tagProtocol = mutableMapOf<String, String>()
        for (i in 0 until outbounds.length()) {
            val outbound = outbounds.optJSONObject(i) ?: continue
            val tag = outbound.optString("tag").trim()
            if (tag.isNotBlank()) {
                tagProtocol[tag] =
                    outbound.optString("protocol").trim().lowercase()
            }
        }
        val routing = root.optJSONObject("routing")
        val domainStrategy =
            routing?.optString("domainStrategy")?.trim().orEmpty()
        val balancers = mutableMapOf<String, JSONObject>()
        val balancerArray = routing?.optJSONArray("balancers")
        if (balancerArray != null) {
            for (i in 0 until balancerArray.length()) {
                val balancer = balancerArray.optJSONObject(i) ?: continue
                val tag = balancer.optString("tag").trim()
                if (tag.isNotBlank()) balancers[tag] = balancer
            }
        }
        val rules = routing?.optJSONArray("rules")
        for (flow in flows) {
            var intercepted = false
            if (rules != null) {
                for (i in 0 until rules.length()) {
                    val rule = rules.optJSONObject(i) ?: continue
                    val untrusted = ruleDestinationUntrusted(
                        rule, tagProtocol, balancers, flow
                    ) ?: continue
                    val match = ruleProbeMatch(
                        rule, flow, domainStrategy, socksUser
                    )
                    if (match == ProbeMatch.NO) continue
                    if (untrusted) {
                        return probeDirectMessage(
                            "rule routing direct mengarahkan " +
                                "${flow.label} langsung tanpa tunnel"
                        )
                    }
                    if (match == ProbeMatch.DEFINITE) {
                        intercepted = true
                        break
                    }
                    // Mungkin cocok ke outbound tunnel: belum
                    // tentu menghalangi rule direct sesudahnya,
                    // jadi penilaian lanjut (fail-closed).
                }
            }
            if (intercepted) continue
            val defaultProtocol = outbounds.optJSONObject(0)
                ?.optString("protocol")?.trim()?.lowercase().orEmpty()
            if (defaultProtocol == "freedom" ||
                (flow.isDns && defaultProtocol == "dns")
            ) {
                return probeDirectMessage(
                    "outbound pertamanya freedom (direct) dan " +
                        "tidak ada rule yang mengarahkan " +
                        "${flow.label} ke tunnel"
                )
            }
        }
        return null
    }

    private fun probeDirectMessage(sebab: String): String =
        "JSON mentah ini mengarahkan tes koneksi langsung " +
            "tanpa tunnel ($sebab), jadi status CONNECTED " +
            "tidak bisa dipercaya. CONNECT dibatalkan — " +
            "hapus/ubah rule direct itu supaya tes koneksi " +
            "lewat tunnel, atau kosongkan kolom Raw V2Ray " +
            "JSON untuk memakai field biasa."

    /**
     * True = tujuan rule bisa keluar tanpa tunnel untuk
     * [flow] (freedom; dns khusus flow DNS; loopback yang
     * masuk lagi ke inbound dan bisa ter-route ulang),
     * false = tujuan lain, null = rule tanpa tujuan yang
     * dikenal (core yang akan menolaknya, bukan gerbang ini).
     */
    private fun ruleDestinationUntrusted(
        rule: JSONObject,
        tagProtocol: Map<String, String>,
        balancers: Map<String, JSONObject>,
        flow: ProbeFlow
    ): Boolean? {
        fun untrustedProtocol(protocol: String?): Boolean =
            protocol == "freedom" || protocol == "loopback" ||
                (flow.isDns && protocol == "dns")
        val outboundTag = rule.optString("outboundTag").trim()
        if (outboundTag.isNotBlank()) {
            val protocol = tagProtocol[outboundTag] ?: return null
            return untrustedProtocol(protocol)
        }
        val balancerTag = rule.optString("balancerTag").trim()
        if (balancerTag.isNotBlank()) {
            val balancer = balancers[balancerTag] ?: return null
            val selector = balancer.optJSONArray("selector")
            if (selector != null) {
                for (i in 0 until selector.length()) {
                    val prefix = selector.optString(i)
                    for ((tag, protocol) in tagProtocol) {
                        if (tag.startsWith(prefix) &&
                            untrustedProtocol(protocol)
                        ) {
                            return true
                        }
                    }
                }
            }
            val fallbackTag =
                balancer.optString("fallbackTag").trim()
            if (fallbackTag.isNotBlank() &&
                untrustedProtocol(tagProtocol[fallbackTag])
            ) {
                return true
            }
            return false
        }
        return null
    }

    /** Cocok-tidaknya satu rule dengan satu tujuan probe. */
    private fun ruleProbeMatch(
        rule: JSONObject,
        flow: ProbeFlow,
        domainStrategy: String,
        socksUser: String
    ): ProbeMatch {
        val groups = mutableListOf<ProbeMatch>()
        val network = rule.optString("network").trim().lowercase()
        if (network.isNotBlank()) {
            val parts = network.split(',').map { it.trim() }
            groups.add(
                when {
                    flow.network in parts -> ProbeMatch.DEFINITE
                    parts.all { it == "tcp" || it == "udp" } ->
                        ProbeMatch.NO
                    else -> ProbeMatch.POSSIBLE
                }
            )
        }
        portMatch(rule.opt("port"), flow.port)?.let { groups.add(it) }
        // Port sumber probe = ephemeral, tidak diketahui:
        // pembatas sourcePort dinilai mungkin-cocok kecuali
        // rentangnya mencakup semua port.
        val sourcePort = rule.opt("sourcePort")
        if (sourcePort != null &&
            sourcePort.toString().isNotBlank()
        ) {
            groups.add(
                if (portRangesCoverAll(sourcePort)) {
                    ProbeMatch.DEFINITE
                } else {
                    ProbeMatch.POSSIBLE
                }
            )
        }
        val sources = stringList(rule.opt("source"))
        if (sources.isNotEmpty()) {
            // Sumber probe = SOCKS lokal kita sendiri.
            groups.add(
                orMatch(sources.map { ipEntryMatch(it, "127.0.0.1") })
            )
        }
        val users = stringList(rule.opt("user"))
        if (users.isNotEmpty()) {
            groups.add(
                if (socksUser.isNotBlank() && socksUser in users) {
                    ProbeMatch.DEFINITE
                } else {
                    ProbeMatch.NO
                }
            )
        }
        // protocol butuh sniffing; inbound SOCKS kita tidak
        // mengaktifkannya, jadi rule protocol tidak pernah
        // cocok untuk probe. process/attrs tidak bisa
        // dinilai di sini: mungkin-cocok (fail-closed).
        if (stringList(rule.opt("protocol")).isNotEmpty()) {
            groups.add(ProbeMatch.NO)
        }
        if (rule.has("process") || rule.has("attrs")) {
            groups.add(ProbeMatch.POSSIBLE)
        }
        val domains = stringList(rule.opt("domain"))
        val ips = stringList(rule.opt("ip"))
        if (domains.isNotEmpty() || ips.isNotEmpty()) {
            // domain + ip dalam satu rule Xray = ATAU
            // (salah satu cocok sudah cukup).
            val destination = mutableListOf<ProbeMatch>()
            if (domains.isNotEmpty()) {
                val host = flow.host
                destination.add(
                    if (host == null) {
                        ProbeMatch.NO
                    } else {
                        orMatch(
                            domains.map { domainEntryMatch(it, host) }
                        )
                    }
                )
            }
            if (ips.isNotEmpty()) {
                val flowIp = flow.ip
                destination.add(
                    if (flowIp != null) {
                        orMatch(ips.map { ipEntryMatch(it, flowIp) })
                    } else if (domainStrategy.isBlank() ||
                        domainStrategy.equals("AsIs", ignoreCase = true)
                    ) {
                        // AsIs: tujuan domain tidak diresolusi
                        // untuk matcher ip.
                        ProbeMatch.NO
                    } else {
                        // IPOnDemand/IPIfNonMatch: host probe
                        // diresolusi lalu matcher ip dinilai.
                        // Hanya entri seluas semua/kategori
                        // probe yang dinilai mungkin-cocok;
                        // CIDR spesifik dinilai bukan IP host
                        // probe (batasan dicatat di kepala
                        // gerbang ini).
                        orMatch(ips.map { ipEntryMatchForHost(it) })
                    }
                )
            }
            groups.add(orMatch(destination))
        }
        return andMatch(groups)
    }

    private fun andMatch(groups: List<ProbeMatch>): ProbeMatch =
        when {
            groups.any { it == ProbeMatch.NO } -> ProbeMatch.NO
            groups.all { it == ProbeMatch.DEFINITE } ->
                ProbeMatch.DEFINITE
            else -> ProbeMatch.POSSIBLE
        }

    private fun orMatch(parts: List<ProbeMatch>): ProbeMatch =
        when {
            parts.any { it == ProbeMatch.DEFINITE } ->
                ProbeMatch.DEFINITE
            parts.any { it == ProbeMatch.POSSIBLE } ->
                ProbeMatch.POSSIBLE
            else -> ProbeMatch.NO
        }

    private fun stringList(value: Any?): List<String> = when (value) {
        is JSONArray -> (0 until value.length())
            .map { value.optString(it) }
        is String -> if (value.isBlank()) emptyList() else listOf(value)
        else -> emptyList()
    }

    /** Null = tidak ada pembatas port. */
    private fun portMatch(value: Any?, port: Int): ProbeMatch? {
        if (value == null) return null
        val text = value.toString().trim()
        if (text.isBlank()) return null
        var sawValid = false
        for (part in text.split(',')) {
            val range = part.trim().split('-')
            val low = range.getOrNull(0)?.trim()?.toIntOrNull()
            val high = if (range.size > 1) {
                range[1].trim().toIntOrNull()
            } else {
                low
            }
            if (low == null || high == null) continue
            sawValid = true
            if (port in low..high) return ProbeMatch.DEFINITE
        }
        return if (sawValid) ProbeMatch.NO else ProbeMatch.POSSIBLE
    }

    private fun portRangesCoverAll(value: Any): Boolean {
        val text = value.toString().replace(" ", "")
        return text.split(',').any {
            it == "0-65535" || it == "1-65535"
        }
    }

    private fun domainEntryMatch(
        entry: String,
        host: String
    ): ProbeMatch {
        val e = entry.trim().lowercase()
        return when {
            e.isBlank() -> ProbeMatch.DEFINITE
            e.startsWith("geosite:") ->
                if (geositeMayContainProbe(e.removePrefix("geosite:"))) {
                    ProbeMatch.POSSIBLE
                } else {
                    ProbeMatch.NO
                }
            e.startsWith("ext:") -> ProbeMatch.POSSIBLE
            e.startsWith("full:") ->
                if (e.removePrefix("full:") == host) {
                    ProbeMatch.DEFINITE
                } else {
                    ProbeMatch.NO
                }
            e.startsWith("domain:") -> {
                val value = e.removePrefix("domain:")
                if (host == value || host.endsWith(".$value")) {
                    ProbeMatch.DEFINITE
                } else {
                    ProbeMatch.NO
                }
            }
            e.startsWith("keyword:") ->
                if (host.contains(e.removePrefix("keyword:"))) {
                    ProbeMatch.DEFINITE
                } else {
                    ProbeMatch.NO
                }
            e.startsWith("regexp:") -> try {
                if (Regex(e.removePrefix("regexp:"))
                        .containsMatchIn(host)
                ) {
                    ProbeMatch.DEFINITE
                } else {
                    ProbeMatch.NO
                }
            } catch (ex: Exception) {
                ProbeMatch.POSSIBLE
            }
            // Tanpa prefix = keyword (substring) di Xray.
            else -> if (host.contains(e)) {
                ProbeMatch.DEFINITE
            } else {
                ProbeMatch.NO
            }
        }
    }

    private fun geositeMayContainProbe(category: String): Boolean {
        val c = category.trim()
        return c == "all" || c == "geolocation-!cn" ||
            c.contains("google") || c.contains("gstatic") ||
            c.contains("cloudflare") || c.contains("example")
    }

    private fun ipEntryMatch(entry: String, ip: String): ProbeMatch {
        val e = entry.trim().lowercase()
        return when {
            e.isBlank() -> ProbeMatch.POSSIBLE
            e.startsWith("geoip:") ->
                geoipMatch(e.removePrefix("geoip:"), ip)
            e.startsWith("ext:") -> ProbeMatch.POSSIBLE
            else -> {
                val target = parseIpv4(ip) ?: return ProbeMatch.NO
                val slash = e.indexOf('/')
                val networkText =
                    if (slash >= 0) e.substring(0, slash) else e
                val prefix = if (slash >= 0) {
                    e.substring(slash + 1).toIntOrNull()
                } else {
                    32
                }
                val network = parseIpv4(networkText)
                when {
                    // Entri IPv6 tidak memuat tujuan IPv4 probe.
                    networkText.contains(':') -> ProbeMatch.NO
                    network == null || prefix == null ||
                        prefix !in 0..32 -> ProbeMatch.POSSIBLE
                    prefix == 0 -> ProbeMatch.DEFINITE
                    else -> {
                        val mask = (0xFFFFFFFFL shl (32 - prefix)) and
                            0xFFFFFFFFL
                        if ((target and mask) == (network and mask)) {
                            ProbeMatch.DEFINITE
                        } else {
                            ProbeMatch.NO
                        }
                    }
                }
            }
        }
    }

    /** Matcher ip untuk tujuan host sesudah resolusi. */
    private fun ipEntryMatchForHost(entry: String): ProbeMatch {
        val e = entry.trim().lowercase()
        return when {
            e == "0.0.0.0/0" || e == "::/0" ||
                e == "geoip:all" || e == "geoip:geolocation-!cn" ||
                e.startsWith("ext:") -> ProbeMatch.POSSIBLE
            else -> ProbeMatch.NO
        }
    }

    private fun geoipMatch(category: String, ip: String): ProbeMatch =
        when (category.trim()) {
            "all" -> ProbeMatch.DEFINITE
            "private" ->
                if (isPrivateIpv4(ip)) {
                    ProbeMatch.DEFINITE
                } else {
                    ProbeMatch.NO
                }
            "cloudflare" ->
                if (ip == "1.1.1.1" || ip == "1.0.0.1") {
                    ProbeMatch.DEFINITE
                } else {
                    ProbeMatch.NO
                }
            "geolocation-!cn" ->
                if (isPrivateIpv4(ip)) {
                    ProbeMatch.NO
                } else {
                    ProbeMatch.POSSIBLE
                }
            // 1.1.1.1 anycast terdaftar AU/US di basis data
            // geoip umum; kategori negara lain dinilai tidak
            // memuatnya (batasan di kepala gerbang).
            "us", "au" ->
                if (ip == "1.1.1.1") {
                    ProbeMatch.POSSIBLE
                } else {
                    ProbeMatch.NO
                }
            else -> ProbeMatch.NO
        }

    private fun isPrivateIpv4(ip: String): Boolean {
        val value = parseIpv4(ip) ?: return false
        val a = (value shr 24) and 0xFF
        val b = (value shr 16) and 0xFF
        return a == 10L || a == 127L ||
            (a == 172L && b in 16L..31L) ||
            (a == 192L && b == 168L) ||
            (a == 169L && b == 254L) ||
            (a == 100L && b in 64L..127L)
    }

    /** IPv4 literal -> nilai 32-bit, null bila bukan. */
    private fun parseIpv4(text: String): Long? {
        val parts = text.trim().split('.')
        if (parts.size != 4) return null
        var value = 0L
        for (part in parts) {
            if (part.isEmpty() || part.length > 3 ||
                !part.all { it.isDigit() }
            ) {
                return null
            }
            val octet = part.toLong()
            if (octet > 255) return null
            value = (value shl 8) or octet
        }
        return value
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
