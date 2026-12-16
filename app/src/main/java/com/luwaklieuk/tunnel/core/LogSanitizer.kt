package com.luwaklieuk.tunnel.core

/**
 * Sanitasi log untuk Copy/Export (0.1.83): log mentah
 * memuat host/SNI/IP/username konfig. Yang disalin atau
 * diekspor ke file disamarkan dulu — status, mode, sebab
 * gagal, ping, dan kecepatan tetap terbaca untuk
 * diagnosa, identitas server tidak ikut tersebar.
 * Log di layar tidak diubah.
 */
object LogSanitizer {
    private val ipv4 = Regex("""\b\d{1,3}(?:\.\d{1,3}){3}\b""")
    private val hostname = Regex(
        """\b(?:[a-zA-Z0-9-]+\.)+(?:com|net|org|id|io|xyz|top|site|online|cloud|me|info|biz|cc|tv|pro|vip|store|tech|app|dev|co|sg|my|th|vn|ph|jp|kr|hk|tw|cn|ru|de|nl|fr|gb|us|au|in|br|tr|ir|ae|sa|qa|kw|om|bh|eg|za|ng|ke|mx|ar|cl|pe|es|it|pl|se|no|fi|dk|cz|ro|hu|gr|pt|be|ch|at|ie|nz|ca|ua|by|kz|uz|pk|bd|lk|np|mm|kh|la|bn)\b""",
        RegexOption.IGNORE_CASE
    )
    private val username = Regex(
        """(?i)\b(user(?:name)?|akun)\s*[:=]\s*\S+"""
    )

    fun sanitize(text: String): String {
        var out = ipv4.replace(text, "x.x.x.x")
        out = hostname.replace(out, "host-tersamar")
        out = username.replace(out) { m ->
            "${m.groupValues[1]}: tersamar"
        }
        return out
    }
}
