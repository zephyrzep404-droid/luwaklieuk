package com.luwaklieuk.tunnel.core.config.importers

import com.luwaklieuk.tunnel.core.TunnelMode
import com.luwaklieuk.tunnel.core.V2RayProtocol
import com.luwaklieuk.tunnel.core.V2RayTransport
import com.luwaklieuk.tunnel.core.config.ConfigFormat
import com.luwaklieuk.tunnel.core.config.ImportResult
import com.luwaklieuk.tunnel.core.config.LuwakConfig

/**
 * Parser file WireGuard standar (.conf gaya wg-quick,
 * 0.3.15): [Interface] PrivateKey/Address/DNS/MTU +
 * [Peer] PublicKey/PresharedKey/Endpoint/AllowedIPs/
 * PersistentKeepalive.
 *
 * Bukti HP 0.3.14: file .conf standar gagal impor
 * "terbaca sebagai JSON, field server tidak ditemukan"
 * karena teksnya diawali "[Interface]" sehingga masuk
 * sniffing JSON array. Parser ini dicek ConfigDetector
 * SEBELUM sniffing JSON; parser lama tidak dikurangi.
 * Jalur tempel teks, impor file, dan QR dari gambar
 * semuanya lewat ConfigDetector yang sama.
 *
 * Editor Luwaklieuk satu peer: peer pertama yang
 * dipakai, peer tambahan disebut jujur di catatan.
 * Address banyak: yang pertama (IPv4 didahulukan) yang
 * dipakai editor, sisanya disebut di catatan.
 * PersistentKeepalive belum ada field-nya di editor/
 * engine, jadi disebut jujur di catatan, tidak
 * diam-diam dianggap jalan.
 *
 * Kunci divalidasi murni (tanpa android.util.Base64
 * supaya bisa unit test): 44 karakter Base64 diakhiri
 * satu '=' = 32 byte. Kunci rusak = gagal jujur,
 * nilai kunci tidak pernah masuk pesan.
 */
object WireGuardConfImporter {

    private val SECTION = Regex(
        """^\s*\[\s*(interface|peer)\s*]\s*$""",
        RegexOption.IGNORE_CASE
    )

    fun looksLike(text: String): Boolean {
        var hasInterface = false
        var hasPrivateKey = false
        for (raw in text.lineSequence()) {
            val line = raw.trim()
            if (SECTION.matches(line) &&
                line.contains("interface", ignoreCase = true)
            ) {
                hasInterface = true
            }
            if (line.startsWith("privatekey", ignoreCase = true) &&
                line.contains('=')
            ) {
                hasPrivateKey = true
            }
        }
        return hasInterface && hasPrivateKey
    }

    /** Null = bukan format ini; Success/Failure = format ini. */
    fun parse(fileName: String, text: String): ImportResult? {
        if (!looksLike(text)) return null

        val iface = mutableMapOf<String, String>()
        val peers = mutableListOf<MutableMap<String, String>>()
        var current: MutableMap<String, String>? = null
        for (raw in text.lineSequence()) {
            var line = raw.trim()
            if (line.isEmpty() || line.startsWith("#") ||
                line.startsWith(";")
            ) {
                continue
            }
            val section = SECTION.matchEntire(line)
            if (section != null) {
                current = if (
                    section.groupValues[1]
                        .equals("peer", ignoreCase = true)
                ) {
                    mutableMapOf<String, String>()
                        .also { peers.add(it) }
                } else {
                    iface
                }
                continue
            }
            // Komentar sebaris sesudah nilai (wg-quick
            // mengizinkan #): buang, kecuali di dalam
            // kunci Base64 tidak ada '#'.
            val hash = line.indexOf(" #")
            if (hash > 0) line = line.substring(0, hash).trim()
            val eq = line.indexOf('=')
            if (eq <= 0 || current == null) continue
            val key = line.substring(0, eq).trim().lowercase()
            val value = line.substring(eq + 1).trim()
            if (key.isNotEmpty() && value.isNotEmpty()) {
                current[key] = value
            }
        }

        fun fail(reason: String) = ImportResult.Failure(
            fileName,
            "File WireGuard (.conf) terbaca tapi $reason. " +
                "Periksa isi file-nya atau isi manual di Konfig."
        )

        val privateKey = iface["privatekey"].orEmpty()
        if (!isWireGuardKey(privateKey)) {
            return fail(
                "PrivateKey tidak valid — harus Base64 " +
                    "44 karakter diakhiri '='"
            )
        }
        val peer = peers.firstOrNull()
            ?: return fail("bagian [Peer] tidak ditemukan")
        val publicKey = peer["publickey"].orEmpty()
        if (!isWireGuardKey(publicKey)) {
            return fail(
                "PublicKey peer tidak valid — harus Base64 " +
                    "44 karakter diakhiri '='"
            )
        }
        val presharedKey = peer["presharedkey"].orEmpty()
        if (presharedKey.isNotEmpty() &&
            !isWireGuardKey(presharedKey)
        ) {
            return fail(
                "PresharedKey tidak valid — harus Base64 " +
                    "44 karakter diakhiri '='"
            )
        }
        val endpoint = parseEndpoint(peer["endpoint"].orEmpty())
            ?: return fail(
                "Endpoint peer tidak ditemukan / tidak " +
                    "valid — harus bentuk host:port"
            )

        val notes = mutableListOf<String>()
        val addresses = splitList(iface["address"])
        val address = addresses.firstOrNull { ':' !in it }
            ?: addresses.firstOrNull().orEmpty()
        if (addresses.size > 1) {
            notes.add(
                "Address ada ${addresses.size}, editor " +
                    "memakai $address; sisanya tidak disimpan."
            )
        }
        val dnsList = splitList(iface["dns"])
            .filter { it.matches(Regex("""[0-9A-Za-z.:-]+""")) }
        val mtu = iface["mtu"]?.toIntOrNull() ?: 0
        if (iface["mtu"] != null && mtu !in 576..9000) {
            return fail("MTU tidak valid — harus angka 576-9000")
        }
        if (peers.size > 1) {
            notes.add(
                "Ada ${peers.size} [Peer], editor memakai " +
                    "peer pertama; sisanya tidak disimpan."
            )
        }
        val keepalive = peer["persistentkeepalive"]
        if (!keepalive.isNullOrBlank() && keepalive != "0") {
            notes.add(
                "PersistentKeepalive $keepalive belum ada " +
                    "field-nya di Luwaklieuk, jadi tidak " +
                    "dijalankan."
            )
        }
        val allowedIps = splitList(peer["allowedips"])
            .joinToString(",")

        val baseName = fileName.substringBeforeLast('.').trim()
        val name = if (
            baseName.isBlank() ||
            baseName in setOf(
                "tempel-teks", "link-langganan", "qr", "config"
            )
        ) {
            "WireGuard ${endpoint.first}"
        } else {
            baseName
        }
        val note = listOf(
            "Konfig WireGuard (.conf) diimpor ke mode WireGuard."
        ).plus(notes).joinToString(" ")
        val config = LuwakConfig(
            name = name,
            mode = TunnelMode.WIREGUARD,
            serverHost = endpoint.first,
            serverPort = endpoint.second,
            dnsServer = dnsList.getOrElse(0) { "1.1.1.1" },
            dnsServer2 = dnsList.getOrElse(1) { "" },
            v2rayProtocol = V2RayProtocol.WIREGUARD,
            v2rayTransport = V2RayTransport.RAW,
            v2rayTls = false,
            v2rayWireguardPrivateKey = privateKey,
            v2rayWireguardPublicKey = publicKey,
            v2rayWireguardPresharedKey = presharedKey,
            wireguardAddress = address,
            wireguardAllowedIps = allowedIps,
            wireguardMtu = mtu,
            sourceFormat = ConfigFormat.WIREGUARD_CONF,
            sourceFileName = fileName,
            importNote = note
        )
        return ImportResult.Success(config, note)
    }

    private fun splitList(raw: String?): List<String> =
        raw.orEmpty().split(',')
            .map { it.trim() }
            .filter { it.isNotEmpty() }

    /** "host:port" / "[ipv6]:port" -> (host, port). */
    fun parseEndpoint(raw: String): Pair<String, Int>? {
        val text = raw.trim()
        if (text.isEmpty()) return null
        val host: String
        val portText: String
        if (text.startsWith("[")) {
            val close = text.indexOf(']')
            if (close <= 1 || close + 1 >= text.length ||
                text[close + 1] != ':'
            ) {
                return null
            }
            host = text.substring(1, close)
            portText = text.substring(close + 2)
        } else {
            val colon = text.lastIndexOf(':')
            if (colon <= 0) return null
            host = text.substring(0, colon)
            portText = text.substring(colon + 1)
        }
        val port = portText.trim().toIntOrNull() ?: return null
        if (host.isBlank() || port !in 1..65535) return null
        return host.trim() to port
    }

    /** Base64 44 karakter, satu '=' di akhir = 32 byte. */
    fun isWireGuardKey(key: String): Boolean {
        val k = key.trim()
        if (k.length != 44 || !k.endsWith("=") ||
            k.endsWith("==")
        ) {
            return false
        }
        return k.dropLast(1).all {
            it in 'A'..'Z' || it in 'a'..'z' ||
                it in '0'..'9' || it == '+' || it == '/'
        }
    }
}
