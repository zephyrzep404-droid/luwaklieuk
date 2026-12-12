package com.luwaklieuk.tunnel.core.config

import com.luwaklieuk.tunnel.core.config.importers.DarkTunnelImporter
import com.luwaklieuk.tunnel.core.config.importers.HttpCustomImporter
import com.luwaklieuk.tunnel.core.config.importers.HttpInjectorImporter
import com.luwaklieuk.tunnel.core.config.importers.LuwakImporter
import org.json.JSONObject

/**
 * Pilih importer berdasarkan nama file dulu, lalu isi file.
 * Urutan: ekstensi -> isi JSON -> gagal dengan pesan jelas.
 *
 * Sniffing isi (file tanpa ekstensi baku / ekstensi asing):
 * kalau isinya JSON object yang bisa di-parse, coba importer
 * lenient DarkTunnel lalu HTTP Custom, dan terima yang
 * menghasilkan config valid (host tidak kosong). Dulu sniffing
 * hanya mencari kunci literal "darktunnel"/"dtunnel" sehingga
 * file .dark asli user ditolak "Format tidak dikenali"
 * (tes perangkat 2026-12-12).
 *
 * .ehi tetap ditolak jujur oleh HttpInjectorImporter
 * (format terenkripsi, tidak bisa dibaca langsung).
 */
object ConfigDetector {

    private val importers: List<ConfigImporter> = listOf(
        LuwakImporter(),
        HttpCustomImporter(),
        HttpInjectorImporter(),
        DarkTunnelImporter()
    )

    fun import(fileName: String, bytes: ByteArray): ImportResult {
        // 1. Ekstensi dikenal -> importer-nya langsung
        //    (termasuk .dark -> DarkTunnel).
        ConfigFormat.fromFileName(fileName)?.let { format ->
            importers.firstOrNull { it.format == format }?.let { importer ->
                return importer.import(fileName, bytes)
            }
        }
        // 2. Sniffing isi: JSON object -> coba importer lenient.
        val text = bytes.decodeToString().trimStart()
        if (text.startsWith("{") && isJsonObject(text)) {
            val darkTunnel = importers.first { it.format == ConfigFormat.DARK_TUNNEL }
            val httpCustom = importers.first { it.format == ConfigFormat.HTTP_CUSTOM }
            val darkResult = darkTunnel.import(fileName, bytes)
            if (darkResult is ImportResult.Success) return darkResult
            val httpResult = httpCustom.import(fileName, bytes)
            if (httpResult is ImportResult.Success) return httpResult
            // JSON terbaca tapi tidak ada field server yang
            // ditemukan kedua importer — katakan itu, jangan
            // "format tidak dikenali".
            return ImportResult.Failure(
                fileName,
                "File terbaca sebagai JSON, tapi field server tidak ditemukan " +
                    "di dalamnya. Periksa isi file config-nya, atau isi manual di Config."
            )
        }
        // 3. Bukan ekstensi dikenal, bukan JSON -> tolak jelas.
        return ImportResult.Failure(
            fileName,
            "Format tidak dikenali. Luwaklieuk hanya menerima .lwk, .hc, .ehi, .dark/.dtunnel/.dt"
        )
    }

    private fun isJsonObject(text: String): Boolean = try {
        JSONObject(text)
        true
    } catch (e: Exception) {
        false
    }
}
