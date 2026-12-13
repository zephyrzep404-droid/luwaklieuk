package com.luwaklieuk.tunnel.core.config.importers

import com.luwaklieuk.tunnel.core.config.ConfigFormat
import com.luwaklieuk.tunnel.core.config.ConfigImporter
import com.luwaklieuk.tunnel.core.config.ImportResult

/**
 * HTTP Injector (.ehi / .enc / .bin / .ehil) — JUJUR soal
 * batasnya.
 *
 * Format ini proprietary/terkunci milik HTTP Injector
 * (bedah 6.5.0 §6: dex ter-pack, penanganan .ehi diduga
 * native, lock granular per bagian + HWID/expiry). Isinya
 * tidak bisa dibaca di luar app aslinya, dan Luwaklieuk
 * TIDAK membobol / menebak enkripsinya / mengekstrak kunci.
 *
 * Yang dilakukan importer ini:
 * 1. Kalau isi file ternyata link URI standar (hasil export
 *    URI HTTP Injector) -> parse lenient via UriImporter.
 * 2. Kalau isi file ternyata JSON/Base64-JSON/YAML terbuka
 *    dengan field server (hasil export JSON) -> parse
 *    lenient via pemetaan HttpCustomImporter.
 * 3. Selain itu -> gagal spesifik per ekstensi + jalan
 *    keluar resmi: export JSON/URI dari HTTP Injector,
 *    minta versi unlock ke pembuat config, atau isi manual.
 *
 * Jangan pernah menampilkan "berhasil" palsu untuk file
 * terkunci yang tidak terbaca.
 */
class HttpInjectorImporter : ConfigImporter {
    override val format = ConfigFormat.HTTP_INJECTOR

    override fun import(fileName: String, bytes: ByteArray): ImportResult {
        val ext = fileName.substringAfterLast('.', "ehi").lowercase()
            .ifBlank { "ehi" }
        val text = bytes.decodeToString().trim()

        // Export URI resmi: link standar di dalam file.
        UriImporter.findUri(text)?.let { uri ->
            return when (val result = UriImporter.parseUri(fileName, uri)) {
                is ImportResult.Success -> ImportResult.Success(
                    result.config.copy(sourceFormat = ConfigFormat.HTTP_INJECTOR),
                    result.note
                )
                is ImportResult.Failure -> result
            }
        }

        // Export JSON terbuka: hanya diterima kalau pemetaan
        // lenient benar-benar menemukan server. Kalau gagal,
        // pesan .ehi spesifik di bawah yang dipakai, bukan
        // pesan .hc dari importer sebelah.
        val looksOpen = text.startsWith("{") ||
            JsonLenient.decodeBase64Text(text)?.trimStart()?.startsWith("{") == true
        if (looksOpen) {
            val result = HttpCustomImporter().import(fileName, bytes)
            if (result is ImportResult.Success) {
                val note = listOf(
                    "Isi file .$ext ternyata JSON terbuka (export), jadi bisa diimpor.",
                    result.note
                ).filter { it.isNotBlank() }.joinToString(" ")
                return ImportResult.Success(
                    result.config.copy(
                        sourceFormat = ConfigFormat.HTTP_INJECTOR,
                        importNote = note
                    ),
                    note,
                    result.extraConfigs.map {
                        it.copy(sourceFormat = ConfigFormat.HTTP_INJECTOR)
                    }
                )
            }
        }

        val specific = when (ext) {
            "ehil" -> "File .ehil adalah config HTTP Injector Lite yang " +
                "proprietary/terkunci — isinya tidak bisa dibaca di luar " +
                "HTTP Injector Lite."
            "enc", "bin" -> "File .$ext dari HTTP Injector adalah config " +
                "proprietary/terkunci — isinya tidak bisa dibaca di luar " +
                "HTTP Injector."
            else -> "File .ehi adalah config HTTP Injector yang " +
                "proprietary/terkunci — server, akun, payload, dan SNI " +
                "di dalamnya tidak bisa dibaca di luar HTTP Injector."
        }
        return ImportResult.Failure(
            fileName,
            "$specific Jalan keluar: buka config-nya di HTTP Injector lalu " +
                "export sebagai JSON/URI (vmess/vless/trojan/ss/ssh) bila " +
                "tersedia, minta versi unlock ke pembuat config, atau salin " +
                "server/username/password/payload-nya dan isi manual di Config Luwaklieuk."
        )
    }
}
