package com.luwaklieuk.tunnel.core.feedback

import com.luwaklieuk.tunnel.core.LogSanitizer
import java.net.URLEncoder

/**
 * Kritik & Saran (0.1.33): penyusun teks laporan + penyaring
 * log. Murni Kotlin tanpa Android supaya aturan privasinya
 * jelas dan bisa diperiksa terpisah dari UI.
 *
 * Aturan privasi (wajib):
 * - Info teknis (versi aplikasi, mode aktif, log terakhir)
 *   HANYA disertakan bila user mencentang persetujuan
 *   eksplisit di form (default OFF). Tanpa centang, teks
 *   hanya berisi kategori + judul + isi tulisan user.
 * - Log yang disertakan SELALU disaring dulu: nilai
 *   kredensial/host akun config aktif (username, password,
 *   host server, host proxy, SNI, UUID, kunci, auth) yang
 *   dikenal aplikasi diganti "[disembunyikan]", ditambah
 *   pola umum (password=..., user:pass@host, Authorization
 *   Basic/Bearer, UUID) untuk jaga-jaga bila ada nilai lain
 *   yang ikut tertulis di log.
 * - Penyaringan ini pengaman, bukan jaminan mutlak: form
 *   menampilkan pratinjau persis teks info teknis sebelum
 *   dikirim, supaya user bisa memeriksa sendiri.
 */
enum class FeedbackCategory(val label: String) {
    KRITIK("Kritik"),
    SARAN("Saran"),
    LAPORAN_BUG("Laporan Bug")
}

/** Alamat tujuan Kritik & Saran (email pengembang). */
const val FEEDBACK_EMAIL = "zephyrzep404@gmail.com"

/** Maksimal baris log terakhir yang boleh disertakan. */
const val FEEDBACK_MAX_LOG_LINES = 50

private const val REDACTED = "[disembunyikan]"

// Pola umum nilai sensitif di teks log. Urutan penting:
// userinfo URL dan Authorization dulu, baru pasangan
// kunci=nilai dan UUID.
private val URL_USERINFO = Regex("""://[^\s/:@]+:[^\s/@]+@""")
private val BARE_USERINFO = Regex("""\b[^\s:@/]+:[^\s:@/]+@""")
private val AUTHORIZATION = Regex(
    """(?i)(authorization\s*:\s*(?:basic|bearer)\s+)\S+"""
)
private val KEY_VALUE_SECRET = Regex(
    """(?i)\b(password|passwd|pass|pwd|username|user|auth|token|""" +
        """uuid|secret|private[_ ]?key|preshared[_ ]?key)\s*[:=]\s*\S+"""
)
private val UUID_PATTERN = Regex(
    """(?i)\b[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-""" +
        """[0-9a-f]{4}-[0-9a-f]{12}\b"""
)

/**
 * Saring satu teks (biasanya gabungan baris log) dari nilai
 * sensitif. [sensitiveValues] = nilai persis dari config
 * aktif (username/password/host/dll); nilai kosong atau
 * terlalu pendek (< 3 karakter, rawan menabrak kata umum)
 * dilewati untuk penggantian persis, tetapi pola umum di
 * bawah tetap berjalan.
 */
fun sanitizeFeedbackText(
    text: String,
    sensitiveValues: List<String>
): String {
    var result = text
    // Nilai persis dulu, terpanjang lebih dulu supaya nilai
    // yang mengandung nilai lain (mis. host di dalam URL)
    // tidak tertinggal sebagian. Tidak peka huruf besar/kecil
    // karena log bisa menulis host/username dengan kapital
    // berbeda.
    sensitiveValues
        .map { it.trim() }
        .filter { it.length >= 3 }
        .distinct()
        .sortedByDescending { it.length }
        .forEach { value ->
            result = result.replace(
                Regex(Regex.escape(value), RegexOption.IGNORE_CASE),
                REDACTED
            )
        }
    result = URL_USERINFO.replace(result, "://$REDACTED@")
    result = AUTHORIZATION.replace(result) { match ->
        match.groupValues[1] + REDACTED
    }
    result = KEY_VALUE_SECRET.replace(result) { match ->
        match.groupValues[1] + "=" + REDACTED
    }
    result = BARE_USERINFO.replace(result, "$REDACTED@")
    result = UUID_PATTERN.replace(result, REDACTED)
    // Antrean 3: sanitasi feedback dulu lebih lemah
    // dari Copy/Export log — IP, hostname, email,
    // link konfig, dan token panjang bisa lolos ke
    // email. Jalankan LogSanitizer yang sama sebagai
    // lapis terakhir.
    result = LogSanitizer.sanitize(result)
    return result
}

/**
 * Blok info teknis persis seperti yang akan dikirim (juga
 * dipakai sebagai pratinjau di form). [recentLogLines] =
 * baris log tampilan ("HH:mm:ss teks"); hanya
 * [FEEDBACK_MAX_LOG_LINES] terakhir yang diambil, lalu
 * disaring. Log kosong ditulis jujur sebagai kosong.
 */
fun feedbackTechnicalInfo(
    appVersionName: String,
    appVersionCode: Int,
    activeModeLabel: String,
    recentLogLines: List<String>,
    sensitiveValues: List<String>
): String {
    val logLines = recentLogLines.takeLast(FEEDBACK_MAX_LOG_LINES)
    val logText = if (logLines.isEmpty()) {
        "(belum ada log)"
    } else {
        sanitizeFeedbackText(logLines.joinToString("\n"), sensitiveValues)
    }
    return buildString {
        appendLine("--- Info teknis (disertakan atas persetujuan pengirim) ---")
        appendLine("Versi aplikasi: Luwaklieuk $appVersionName ($appVersionCode)")
        appendLine("Mode aktif: $activeModeLabel")
        appendLine(
            "Log terakhir (maks $FEEDBACK_MAX_LOG_LINES baris, " +
                "username/password/host akun disembunyikan):"
        )
        append(logText)
    }
}

/** Subjek email: "[Luwaklieuk][Kategori] Judul". */
fun feedbackSubject(category: FeedbackCategory, title: String): String =
    "[Luwaklieuk][${category.label}] ${title.trim()}"

/**
 * Isi email/teks salinan lengkap. [technicalInfo] null =
 * user TIDAK mencentang persetujuan, jadi tidak ada info
 * teknis apa pun yang ikut.
 */
fun feedbackBody(
    category: FeedbackCategory,
    title: String,
    message: String,
    technicalInfo: String?
): String = buildString {
    appendLine("Kategori: ${category.label}")
    appendLine("Judul: ${title.trim()}")
    appendLine()
    appendLine("Isi:")
    append(message.trim())
    if (technicalInfo != null) {
        appendLine()
        appendLine()
        append(technicalInfo)
    }
}


/**
 * 0.2.20 (perintah conk 2026-12-22): pilihan kedua
 * Kritik & Saran — Issue repo publik, supaya laporan
 * yang sama bisa dicek pengembang berdua. Aplikasi
 * TIDAK mengirim apa pun dan TIDAK menanam token:
 * hanya membuka halaman "issue baru" GitHub yang
 * judul/isinya sudah terisi; pengguna sendiri yang
 * menekan Submit di sana (perlu akun GitHub).
 * Issue repo bersifat PUBLIK — form memperingatkan
 * jangan menulis password/kredensial/konfig.
 * Info teknis tetap hanya ikut bila checkbox
 * persetujuan dicentang (default OFF), sama seperti
 * jalur email.
 */
const val FEEDBACK_ISSUE_URL =
    "https://github.com/zephyrzep404-droid/" +
        "luwaklieuk/issues/new"

/** Batas aman panjang URL issue terisi. */
const val FEEDBACK_ISSUE_MAX_BODY_CHARS = 4000

fun feedbackIssueUrl(
    category: FeedbackCategory,
    title: String,
    body: String
): String {
    val fullTitle = feedbackSubject(category, title)
        .take(200)
    val cappedBody =
        if (body.length > FEEDBACK_ISSUE_MAX_BODY_CHARS) {
            body.take(FEEDBACK_ISSUE_MAX_BODY_CHARS) +
                "\n\n[Isi dipotong karena batas panjang " +
                "tautan Issue; kirim sisanya lewat " +
                "email bila perlu.]"
        } else {
            body
        }
    fun enc(value: String): String =
        URLEncoder.encode(value, "UTF-8")
            .replace("+", "%20")
    return FEEDBACK_ISSUE_URL +
        "?title=" + enc(fullTitle) +
        "&body=" + enc(cappedBody)
}
