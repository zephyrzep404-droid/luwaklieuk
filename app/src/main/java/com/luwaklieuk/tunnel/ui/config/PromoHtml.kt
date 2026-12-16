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
 * i/em, u, br, font color, span style color. Tag lain
 * dibuang, script tidak pernah dijalankan.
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
                withStyle(style) { append(token) }
                continue
            }
            val tag = token.lowercase()
            when {
                tag.startsWith("<br") -> append("\n")
                tag == "<b>" || tag == "<strong>" -> bold++
                tag == "</b>" || tag == "</strong>" ->
                    bold = (bold - 1).coerceAtLeast(0)
                tag == "<i>" || tag == "<em>" -> italic++
                tag == "</i>" || tag == "</em>" ->
                    italic = (italic - 1).coerceAtLeast(0)
                tag == "<u>" -> underline++
                tag == "</u>" ->
                    underline = (underline - 1).coerceAtLeast(0)
                tag.startsWith("<font") || tag.startsWith("<span") ->
                    colors.add(parseHtmlColor(tag))
                tag == "</font>" || tag == "</span>" ->
                    if (colors.isNotEmpty()) {
                        colors.removeAt(colors.lastIndex)
                    }
            }
        }
    }
}

private fun parseHtmlColor(tag: String): Color? {
    val hex = Regex("#([0-9a-fA-F]{6})").find(tag)?.groupValues?.get(1)
        ?: return null
    return runCatching {
        Color(0xFF000000 or hex.toLong(16))
    }.getOrNull()
}
