package com.luwaklieuk.tunnel.ui.config

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withStyle

/**
 * Render promo HTML tersanitasi (0.1.48; dipindah ke file
 * sendiri 0.1.84 supaya pratinjau Ekspor dan kolom promo
 * Home memakai render yang sama persis): hanya b/strong,
 * i/em, u, br, p/div/li (baris baru), font color, span
 * style color. Tag lain dibuang, script tidak pernah
 * dijalankan.
 *
 * Batch 5 (audit ulang v0.2.33): entitas HTML di teks
 * promo diterjemahkan (&amp; -> &, &lt; -> <, &quot;,
 * &nbsp;, &#123; / &#x1F600;), dulu tampil mentah
 * "&amp;" di layar. Dekode HANYA pada token teks
 * sesudah pemisahan tag, jadi "&lt;b&gt;" tetap teks
 * literal "<b>", bukan berubah jadi tag tebal.
 * Entitas tak dikenal / kode tidak valid dibiarkan apa
 * adanya (jujur, tidak ditebak). Tag ber-atribut
 * (<b class="x">) sekarang dikenali dari nama tag-nya.
 */
fun renderPromoHtml(html: String): AnnotatedString {
    val clean = html
        .replace(Regex("(?is)<script.*?</script>"), "")
        .replace(Regex("(?is)<style.*?</style>"), "")
    return buildAnnotatedString {
        var bold = 0
        var italic = 0
        var underline = 0
        val colors = mutableListOf<Color?>()
        val tokenRegex = Regex("<[^>]+>|[^<]+")
        for (match in tokenRegex.findAll(clean)) {
            val token = match.value
            if (!token.startsWith("<")) {
                val style = SpanStyle(
                    fontWeight = if (bold > 0) FontWeight.Bold else null,
                    fontStyle = if (italic > 0) FontStyle.Italic else null,
                    textDecoration = if (underline > 0) {
                        TextDecoration.Underline
                    } else {
                        null
                    },
                    color = colors.lastOrNull { it != null }
                        ?: Color.Unspecified
                )
                withStyle(style) {
                    append(decodeHtmlEntities(token))
                }
                continue
            }
            val tag = token.lowercase()
            // Nama tag tanpa atribut: "<b class=x>" -> "b",
            // "</strong>" -> "/strong", "<br/>" -> "br".
            val name = tag.removePrefix("<")
                .takeWhile { it.isLetterOrDigit() || it == '/' }
                .trimEnd('/')
            when (name) {
                "br" -> append("\n")
                "b", "strong" -> bold++
                "/b", "/strong" ->
                    bold = (bold - 1).coerceAtLeast(0)
                "i", "em" -> italic++
                "/i", "/em" ->
                    italic = (italic - 1).coerceAtLeast(0)
                "u" -> underline++
                "/u" ->
                    underline = (underline - 1).coerceAtLeast(0)
                "font", "span" ->
                    colors.add(parseHtmlColor(tag))
                "/font", "/span" ->
                    if (colors.isNotEmpty()) {
                        colors.removeAt(colors.lastIndex)
                    }
                // Blok promo yang dulu menyatu jadi satu
                // baris: akhir paragraf/div = baris baru,
                // item daftar diawali penanda.
                "/p", "/div" -> append("\n")
                "li" -> append("\n• ")
            }
        }
    }
}

private val HTML_ENTITY = Regex(
    "&(#x[0-9a-fA-F]+|#[0-9]+|[a-zA-Z][a-zA-Z0-9]+);"
)

private val NAMED_ENTITIES = mapOf(
    "amp" to "&",
    "lt" to "<",
    "gt" to ">",
    "quot" to "\"",
    "apos" to "'",
    "nbsp" to "\u00A0",
    "copy" to "©",
    "reg" to "®",
    "trade" to "™",
    "hellip" to "…",
    "mdash" to "—",
    "ndash" to "–",
    "laquo" to "«",
    "raquo" to "»",
    "bull" to "•",
    "middot" to "·",
    "deg" to "°",
    "plusmn" to "±",
    "times" to "×",
    "divide" to "÷",
    "rarr" to "→",
    "larr" to "←",
    "check" to "✓",
    "cross" to "✗",
    "star" to "★",
    "heart" to "♥"
)

/**
 * Terjemahkan entitas HTML pada satu token teks.
 * Numerik desimal/heksa di luar rentang Unicode sah
 * (atau surrogate) dibiarkan mentah, sama seperti
 * entitas nama yang tidak dikenal.
 */
private fun decodeHtmlEntities(text: String): String {
    if ('&' !in text) return text
    return HTML_ENTITY.replace(text) { match ->
        val body = match.groupValues[1]
        when {
            body.startsWith("#x") || body.startsWith("#X") -> {
                val code = body.drop(2).toIntOrNull(16)
                codePointOrRaw(code, match.value)
            }
            body.startsWith("#") -> {
                val code = body.drop(1).toIntOrNull()
                codePointOrRaw(code, match.value)
            }
            else -> NAMED_ENTITIES[body.lowercase()]
                ?: match.value
        }
    }
}

private fun codePointOrRaw(code: Int?, raw: String): String {
    if (code == null || code <= 0 || code > 0x10FFFF ||
        code in 0xD800..0xDFFF
    ) {
        return raw
    }
    return String(Character.toChars(code))
}

private fun parseHtmlColor(tag: String): Color? {
    val hex = Regex("#([0-9a-fA-F]{6})").find(tag)?.groupValues?.get(1)
        ?: return null
    return runCatching {
        Color(0xFF000000 or hex.toLong(16))
    }.getOrNull()
}
