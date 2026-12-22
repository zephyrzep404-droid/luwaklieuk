package com.luwaklieuk.tunnel.core

/**
 * Sanitasi log untuk Copy/Export (0.1.83, diperkeras
 * antrean keamanan A): log mentah memuat host/SNI/IP/
 * username konfig. Yang disalin atau diekspor ke file
 * disamarkan dulu — status, mode, sebab gagal, ping, dan
 * kecepatan tetap terbaca untuk diagnosa, identitas
 * server + kredensial tidak ikut tersebar. Panel Log
 * Mini di layar memakai [sanitizeForDisplay] supaya
 * alamat server tidak ikut ke screenshot yang dibagikan;
 * port tetap boleh tampil.
 *
 * Yang disamarkan: link konfig utuh (vmess/vless/trojan/
 * ss/hysteria2/dll), userinfo URL, Authorization Bearer/
 * Basic, nilai password/token/secret/api-key/cookie/
 * private-key (bentuk key=value, key: value, dan JSON
 * "key": "value"), UUID, IPv6, IPv4, email, hostname
 * (TLD apa pun, bukan daftar tetap), username, dan token
 * panjang mirip kunci (hex/base64 >= 32 karakter
 * bercampur huruf+angka, mis. pin SHA256 / public key).
 */
object LogSanitizer {
    // Link konfig membawa host + kredensial sekaligus:
    // samarkan seluruh token URI-nya.
    private val configUri = Regex(
        """(?i)\b(?:vmess|vless|trojan|ssr?|hysteria2?|hy2|tuic|wireguard|wg|ssh|socks5?|openvpn)://\S+"""
    )
    // scheme://user:pass@host -> scheme://tersamar@host
    // (host-nya sendiri disamarkan aturan hostname/IP).
    private val urlUserinfo = Regex(
        """(?i)\b([a-z][a-z0-9+.-]*://)[^/\s@]+@"""
    )
    private val authorization = Regex(
        """(?i)\b(authorization\s*[:=]\s*(?:bearer|basic|token)\s+)\S+"""
    )
    private val bearer = Regex(
        """(?i)\b(bearer|basic)\s+[A-Za-z0-9._~+/=-]{8,}"""
    )
    // "password": "nilai" / 'token': 'nilai' (JSON/log core).
    private val secretJson = Regex(
        """(?i)(["'](?:password|passwd|pass|pwd|token|secret|api[-_]?key|access[-_]?token|refresh[-_]?token|auth|cookie|private[-_]?key|preshared[-_]?key|psk|short[-_]?id|uuid)["']\s*:\s*["'])[^"']*(["'])"""
    )
    // password=nilai / token: nilai / api-key nilai.
    private val secretKv = Regex(
        """(?i)\b(password|passwd|pass|pwd|token|secret|api[-_]?key|access[-_]?token|refresh[-_]?token|cookie|private[-_]?key|preshared[-_]?key|psk)\b(\s*[:=]\s*|\s+)\S+"""
    )
    private val uuid = Regex(
        """(?i)\b[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}\b"""
    )
    // IPv6: bentuk kompres :: atau minimal 4 grup heksa,
    // supaya jam (12:34:56) tidak ikut tersamar. MAC
    // 6 grup ikut tersamar, itu aman.
    private val ipv6 = Regex(
        """(?i)(?:\[[0-9a-f:]+\]|\b[0-9a-f]{1,4}(?::[0-9a-f]{1,4}){3,7}\b|\b[0-9a-f]{1,4}(?::[0-9a-f]{1,4})*::[0-9a-f:]*|::[0-9a-f]{1,4}(?::[0-9a-f]{1,4})*\b)"""
    )
    private val ipv4 = Regex("""\b\d{1,3}(?:\.\d{1,3}){3}\b""")
    private val email = Regex(
        """(?i)\b[^\s@]+@[a-z0-9-]+(?:\.[a-z0-9-]+)+\b"""
    )
    // Hostname TLD apa pun (dulu daftar TLD tetap: host
    // .example/.internal/.local dan TLD baru lolos).
    // Label pertama minimal 2 karakter supaya "e.g." dan
    // singkatan satu huruf tidak ikut; angka desimal dan
    // versi (0.1.112) tidak cocok karena TLD harus huruf.
    private val hostname = Regex(
        """(?i)\b[a-z0-9][a-z0-9-]{1,}(?:\.[a-z0-9-]+)*\.[a-z]{2,}\b"""
    )
    private val username = Regex(
        """(?i)\b(user(?:name)?|akun)\s*[:=]\s*\S+"""
    )
    // Token mirip kunci: >= 32 karakter hex/base64 yang
    // bercampur huruf dan angka (pin SHA256, public key
    // REALITY/WireGuard, hash). Kata biasa tidak sepanjang
    // itu tanpa spasi.
    private val longToken = Regex(
        """\b(?=[A-Za-z0-9+/=_-]{32,}\b)(?=[A-Za-z0-9+/=_-]*\d)(?=[A-Za-z0-9+/=_-]*[A-Za-z])[A-Za-z0-9+/=_-]{32,}\b"""
    )

    // Nama file konfig .lwk bukan alamat server: mock
    // audit v0.2.31 mempertahankannya di log layar
    // ("Konfig aktif: contoh.lwk"), jadi dilindungi
    // sebelum aturan hostname menyamarkannya.
    private val configFileName = Regex(
        """(?i)\b[\w-]+(?:\.[\w-]+)*\.lwk\b"""
    )
    // Host satu label tanpa titik + port ("serverku:443",
    // "x.x.x.x:443" sesudah sanitasi IP): aturan hostname
    // utama butuh titik, jadi bentuk ini disamarkan di
    // sini. Port dipertahankan untuk diagnosa.
    // Lookahead huruf wajib: tanpa itu jam log
    // "12:34:56" ikut tersamar jadi host.
    private val hostPort = Regex(
        """(?i)\b(?:x\.x\.x\.x|(?=[a-z0-9-]*[a-z])[a-z0-9][a-z0-9-]{1,}):(\d{2,5})\b"""
    )
    // Host satu label sesudah kata penanda ("SNI: bugku",
    // "connect to serverku (443)", "endpoint serverku").
    private val keywordHost = Regex(
        """(?i)\b(connect to|connect ke|menghubungkan ke|sni|host|server|endpoint|resolver)(\s*[:=]?\s+["']?)([a-z0-9][a-z0-9.-]*[a-z0-9])"""
    )
    private val notHostWords = setOf(
        "ssh", "di", "ke", "dari", "belum", "tidak",
        "otomatis", "lokal", "konfig", "aktif", "mode",
        "untuk", "yang", "ini", "itu", "baru", "lama",
        "tersamar", "host-tersamar", "x", "port", "server"
    )

    /**
     * Sanitasi khusus TAMPILAN Panel Log Mini: sama ketat
     * dengan salin/ekspor ([sanitize]) ditambah host satu
     * label, tetapi nama file .lwk tetap terbaca dan port
     * server tetap tampil. Log mentah di state tidak
     * diubah, jadi salin/ekspor tetap lewat [sanitize]
     * seperti sebelumnya.
     */
    fun sanitizeForDisplay(text: String): String {
        val fileNames = mutableListOf<String>()
        var out = configFileName.replace(text) { m ->
            fileNames += m.value
            "\uE000${fileNames.lastIndex}\uE001"
        }
        out = sanitize(out)
        out = hostPort.replace(out) { m ->
            "host-tersamar:${m.groupValues[1]}"
        }
        out = keywordHost.replace(out) { m ->
            val token = m.groupValues[3]
            if (token.lowercase() in notHostWords) {
                m.value
            } else {
                m.groupValues[1] + m.groupValues[2] +
                    "host-tersamar"
            }
        }
        fileNames.forEachIndexed { index, name ->
            out = out.replace("\uE000$index\uE001", name)
        }
        return out
    }

    fun sanitize(text: String): String {
        var out = configUri.replace(text, "link-tersamar")
        out = urlUserinfo.replace(out) { m ->
            "${m.groupValues[1]}tersamar@"
        }
        out = authorization.replace(out) { m ->
            "${m.groupValues[1]}tersamar"
        }
        out = bearer.replace(out) { m ->
            "${m.groupValues[1]} tersamar"
        }
        out = secretJson.replace(out) { m ->
            "${m.groupValues[1]}tersamar${m.groupValues[2]}"
        }
        out = secretKv.replace(out) { m ->
            "${m.groupValues[1]}${m.groupValues[2]}tersamar"
        }
        out = uuid.replace(out, "uuid-tersamar")
        out = ipv6.replace(out, "ipv6-tersamar")
        out = ipv4.replace(out, "x.x.x.x")
        out = email.replace(out, "email-tersamar")
        out = hostname.replace(out, "host-tersamar")
        out = username.replace(out) { m ->
            "${m.groupValues[1]}: tersamar"
        }
        out = longToken.replace(out, "token-tersamar")
        return out
    }
}
