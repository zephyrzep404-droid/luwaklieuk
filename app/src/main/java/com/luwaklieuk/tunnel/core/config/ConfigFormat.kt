package com.luwaklieuk.tunnel.core.config

/**
 * 4 format yang bisa masuk ke Luwaklieuk.
 * 3 format luar + 1 format asli Luwaklieuk.
 */
enum class ConfigFormat(
    val label: String,
    val extensions: List<String>
) {
    LUWAK("Luwaklieuk (.lwk)", listOf("lwk")),
    HTTP_CUSTOM("HTTP Custom (.hc)", listOf("hc")),
    HTTP_INJECTOR("HTTP Injector (.ehi)", listOf("ehi")),
    // .dark adalah ekstensi yang benar-benar dipakai file
    // DarkTunnel di HP user (tes 2026-12-12: "IFLIX
    // VIBEACON.dark" ditolak karena ekstensi ini belum
    // dipetakan) — jadi .dark disebut paling depan.
    DARK_TUNNEL("DarkTunnel (.dark, .dtunnel, .dt)", listOf("dark", "dtunnel", "dt"));

    companion object {
        fun fromFileName(fileName: String): ConfigFormat? {
            val ext = fileName.substringAfterLast('.', "").lowercase()
            return entries.firstOrNull { ext in it.extensions }
        }
    }
}

/** Hasil import: sukses dengan config, atau gagal dengan alasan yang jelas. */
sealed interface ImportResult {
    data class Success(val config: LuwakConfig) : ImportResult
    data class Failure(val fileName: String, val reason: String) : ImportResult
}
