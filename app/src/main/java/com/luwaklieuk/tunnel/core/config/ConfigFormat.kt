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
    DARK_TUNNEL("DarkTunnel (.dtunnel, .dt)", listOf("dtunnel", "dt"));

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
