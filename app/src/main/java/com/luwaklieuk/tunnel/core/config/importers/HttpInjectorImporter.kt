package com.luwaklieuk.tunnel.core.config.importers

import com.luwaklieuk.tunnel.core.config.ConfigFormat
import com.luwaklieuk.tunnel.core.config.ConfigImporter
import com.luwaklieuk.tunnel.core.config.ImportResult

/**
 * HTTP Injector (.ehi) — JUJUR soal batasannya.
 *
 * File .ehi adalah format proprietary / terenkripsi milik
 * HTTP Injector. Tidak ada spesifikasi terbuka yang bisa
 * dipakai untuk mendekripsinya dengan aman di Luwaklieuk,
 * dan Luwaklieuk TIDAK mencoba membobol / menebak enkripsinya.
 *
 * Yang dilakukan importer ini:
 * 1. Deteksi file .ehi.
 * 2. Kalau ternyata isinya JSON terbuka (ekspor lama / manual),
 *    serahkan ke pemetaan dasar — ini jarang terjadi.
 * 3. Kalau tidak, kembalikan Failure yang jelas + arahkan user
 *    ke cara yang benar: ekspor ulang dari HTTP Injector,
 *    atau isi manual (server, user, password, payload) di
 *    halaman Config Luwaklieuk, lalu simpan sebagai .lwk.
 *
 * Jangan pernah menampilkan pesan "berhasil" palsu untuk .ehi
 * yang tidak bisa dibaca.
 */
class HttpInjectorImporter : ConfigImporter {
    override val format = ConfigFormat.HTTP_INJECTOR

    override fun import(fileName: String, bytes: ByteArray): ImportResult {
        val text = bytes.decodeToString().trimStart()
        // Satu-satunya kasus yang didukung: JSON terbuka (bukan .ehi terenkripsi).
        if (text.startsWith("{") && "\"ssh_server\"" in text) {
            return ImportResult.Failure(
                fileName,
                "File ini terlihat seperti JSON, tapi berekstensi .ehi. " +
                    "Ganti ekstensi ke .hc / .lwk atau impor lewat pemetaan manual di Config."
            )
        }
        return ImportResult.Failure(
            fileName,
            "File .ehi terenkripsi / proprietary HTTP Injector, tidak bisa dibaca langsung oleh Luwaklieuk. " +
                "Solusi: buka config di HTTP Injector, salin server / username / password / payload-nya, " +
                "lalu isi manual di Config Luwaklieuk dan simpan sebagai .lwk."
        )
    }
}
