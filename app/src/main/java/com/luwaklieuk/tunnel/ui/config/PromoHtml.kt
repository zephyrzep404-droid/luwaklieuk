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
 * i/em, u, br, akhir p/div + li (baris baru), font color,
 * span style color. Warna yang diterima persis: #RRGGBB,
 * #RGB, nama warna CSS umum (red/gold/cyan dst, lihat
 * [NAMED_COLORS]), rgb(r,g,b) dan rgba(r,g,b,a) bilangan
 * bulat 0-255 — hanya dari nilai color, bukan
 * background-color/class. Tag lain dibuang (teks di
 * dalamnya tetap tampil), gambar/tautan/ukuran font
 * dibuang, script/style dibuang beserta isinya dan tidak
 * pernah dijalankan. Teks helper editor Ekspor menyebut
 * daftar yang sama persis; ubah keduanya bersamaan.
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

/**
 * Promo punya teks yang benar-benar tampil sesudah
 * sanitasi? Promo yang hanya berisi tag/gambar/script
 * menghasilkan teks kosong — pemanggil menampilkan
 * penjelasan jujur, bukan bingkai kosong (point 20).
 */
fun promoHtmlHasVisibleText(html: String): Boolean =
    renderPromoHtml(html).text.isNotBlank()

/**
 * Baris promo menempel di atas Panel Log Mini
 * (pilihan conk v0.2.57): hanya [maxChars] huruf
 * pertama teks promo yang tampil, tepat satu baris.
 * Spasi dihitung huruf (contoh mock "PROMO SSH
 * MURAH" = 15 huruf), baris baru/rangkaian spasi
 * dipadatkan jadi satu spasi supaya tetap satu
 * baris, spasi di awal dibuang. Warna/tebal/miring
 * dari HTML dipertahankan per huruf. Teks lengkap
 * di kartu Banner Promosi tidak berubah; fungsi ini
 * hanya memotong salinan tampil di log mini.
 * Promo kosong/tag-saja menghasilkan teks kosong,
 * pemanggil tidak menampilkan baris apa pun.
 */
fun promoHtmlStickyLine(
    html: String,
    maxChars: Int = 15
): AnnotatedString {
    if (maxChars <= 0) return AnnotatedString("")
    val rendered = renderPromoHtml(html)
    val text = rendered.text
    val builder = AnnotatedString.Builder()
    var count = 0
    var started = false
    var pendingSpaceIndex = -1

    fun appendStyled(char: Char, sourceIndex: Int) {
        val styles = rendered.spanStyles.filter {
            sourceIndex >= it.start && sourceIndex < it.end
        }
        styles.forEach { builder.pushStyle(it.item) }
        builder.append(char)
        repeat(styles.size) { builder.pop() }
    }

    for (index in text.indices) {
        val char = text[index]
        if (char.isWhitespace() || char == '\u00A0') {
            if (started && pendingSpaceIndex < 0) {
                pendingSpaceIndex = index
            }
            continue
        }
        if (pendingSpaceIndex >= 0) {
            if (count >= maxChars) break
            appendStyled(' ', pendingSpaceIndex)
            count++
            pendingSpaceIndex = -1
            if (count >= maxChars) break
        }
        appendStyled(char, index)
        count++
        started = true
        if (count >= maxChars) break
    }
    return builder.toAnnotatedString()
}

/**
 * Nama warna CSS umum yang diterima (point 20). Nilai
 * heksa standar CSS; nama di luar daftar ini ditolak
 * (warna bawaan), tidak ditebak.
 */
private val NAMED_COLORS = mapOf(
    "black" to 0x000000L, "silver" to 0xC0C0C0L,
    "gray" to 0x808080L, "grey" to 0x808080L,
    "white" to 0xFFFFFFL, "maroon" to 0x800000L,
    "red" to 0xFF0000L, "purple" to 0x800080L,
    "fuchsia" to 0xFF00FFL, "magenta" to 0xFF00FFL,
    "green" to 0x008000L, "lime" to 0x00FF00L,
    "olive" to 0x808000L, "yellow" to 0xFFFF00L,
    "navy" to 0x000080L, "blue" to 0x0000FFL,
    "teal" to 0x008080L, "aqua" to 0x00FFFFL,
    "cyan" to 0x00FFFFL, "orange" to 0xFFA500L,
    "pink" to 0xFFC0CBL, "brown" to 0xA52A2AL,
    "gold" to 0xFFD700L, "violet" to 0xEE82EEL,
    "indigo" to 0x4B0082L, "coral" to 0xFF7F50L,
    "salmon" to 0xFA8072L, "khaki" to 0xF0E68CL,
    "beige" to 0xF5F5DCL, "ivory" to 0xFFFFF0L,
    "turquoise" to 0x40E0D0L, "skyblue" to 0x87CEEBL,
    "limegreen" to 0x32CD32L, "darkred" to 0x8B0000L,
    "darkgreen" to 0x006400L, "darkblue" to 0x00008BL,
    "lightgray" to 0xD3D3D3L, "lightgrey" to 0xD3D3D3L,
    "hotpink" to 0xFF69B4L, "deeppink" to 0xFF1493L,
    "crimson" to 0xDC143CL, "tomato" to 0xFF6347L,
    "orchid" to 0xDA70D6L, "plum" to 0xDDA0DDL,
    "slateblue" to 0x6A5ACDL, "seagreen" to 0x2E8B57L,
    "royalblue" to 0x4169E1L, "firebrick" to 0xB22222L
)

// Nilai warna HANYA sesudah "color:" / "color=" —
// "background-color:" dan class="red" tidak ikut terbaca
// (lookbehind menolak huruf/tanda hubung di depan).
// Tag sudah di-lowercase pemanggil.
private val COLOR_VALUE = Regex(
    """(?<![-\w])color\s*[:=]\s*["']?\s*""" +
        """(#[0-9a-f]{3,6}\b|rgba?\([^)]*\)|[a-z]+)"""
)

private fun parseHtmlColor(tag: String): Color? {
    val value = COLOR_VALUE.find(tag)?.groupValues?.get(1)
        ?: return null
    return when {
        value.startsWith("#") -> parseHexColor(value)
        value.startsWith("rgb") -> parseRgbColor(value)
        else -> NAMED_COLORS[value]?.let {
            Color(0xFF000000L or it)
        }
    }
}

private fun parseHexColor(value: String): Color? {
    val hex = value.drop(1)
    val expanded = when (hex.length) {
        6 -> hex
        // #RGB -> tiap digit digandakan (#f0a = #ff00aa).
        3 -> hex.map { "$it$it" }.joinToString("")
        // #RGBA/#RRGGBBAA tidak didukung: tolak jujur.
        else -> return null
    }
    return runCatching {
        Color(0xFF000000L or expanded.toLong(16))
    }.getOrNull()
}

private fun parseRgbColor(value: String): Color? {
    val inner = value.substringAfter('(')
        .substringBeforeLast(')')
    val parts = inner.split(',').map { it.trim() }
    val expected = if (value.startsWith("rgba")) 4 else 3
    if (parts.size != expected) return null
    // Komponen bilangan bulat 0-255 saja; persen/desimal/
    // di luar rentang ditolak (warna bawaan), tidak
    // di-clamp diam-diam.
    val rgb = parts.take(3).map { part ->
        part.toIntOrNull()?.takeIf { it in 0..255 }
            ?: return null
    }
    val alpha = if (expected == 4) {
        val raw = parts[3]
        val parsed = if (raw.endsWith("%")) {
            raw.dropLast(1).toFloatOrNull()?.div(100f)
        } else {
            raw.toFloatOrNull()
        } ?: return null
        if (parsed !in 0f..1f) return null
        (parsed * 255f).toInt()
    } else {
        255
    }
    return Color(
        red = rgb[0], green = rgb[1], blue = rgb[2],
        alpha = alpha
    )
}
