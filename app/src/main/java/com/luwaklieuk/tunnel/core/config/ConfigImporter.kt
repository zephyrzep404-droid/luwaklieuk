package com.luwaklieuk.tunnel.core.config

/**
 * Kontrak semua importer. Satu fungsi, satu hasil.
 * Importer TIDAK boleh connect, TIDAK boleh menyimpan kredensial
 * ke tempat lain, dan TIDAK boleh mengubah UI.
 */
interface ConfigImporter {
    val format: ConfigFormat
    fun import(fileName: String, bytes: ByteArray): ImportResult
}
