package com.luwaklieuk.tunnel.core.config

import com.luwaklieuk.tunnel.core.config.importers.DarkTunnelImporter
import com.luwaklieuk.tunnel.core.config.importers.HttpCustomImporter
import com.luwaklieuk.tunnel.core.config.importers.HttpInjectorImporter
import com.luwaklieuk.tunnel.core.config.importers.LuwakImporter

/**
 * Pilih importer berdasarkan nama file dulu, lalu isi file.
 * Urutan: ekstensi -> isi JSON (untuk .hc/.dtunnel yang kadang
 * tidak pakai ekstensi baku) -> gagal dengan pesan jelas.
 */
object ConfigDetector {

    private val importers: List<ConfigImporter> = listOf(
        LuwakImporter(),
        HttpCustomImporter(),
        HttpInjectorImporter(),
        DarkTunnelImporter()
    )

    fun importerFor(fileName: String, bytes: ByteArray): ConfigImporter? {
        ConfigFormat.fromFileName(fileName)?.let { format ->
            importers.firstOrNull { it.format == format }?.let { return it }
        }
        // Sniffing isi: JSON dengan kunci khas DarkTunnel / HTTP Custom.
        val text = bytes.decodeToString().trimStart()
        if (text.startsWith("{")) {
            if ("\"darktunnel\"" in text.lowercase() || "\"dtunnel\"" in text.lowercase()) {
                return importers.first { it.format == ConfigFormat.DARK_TUNNEL }
            }
            if ("\"ssh_server\"" in text || "\"payload\"" in text) {
                return importers.first { it.format == ConfigFormat.HTTP_CUSTOM }
            }
        }
        return null
    }

    fun import(fileName: String, bytes: ByteArray): ImportResult {
        val importer = importerFor(fileName, bytes)
            ?: return ImportResult.Failure(
                fileName,
                "Format tidak dikenali. Luwaklieuk hanya menerima .lwk, .hc, .ehi, .dtunnel/.dt"
            )
        return importer.import(fileName, bytes)
    }
}
