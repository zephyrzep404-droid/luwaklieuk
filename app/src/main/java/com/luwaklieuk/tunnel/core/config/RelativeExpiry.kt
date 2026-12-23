package com.luwaklieuk.tunnel.core.config

/**
 * Jangkar expiry relatif saat impor (point 10 audit
 * v0.2.44): keterangan "sisa X hari" dari file impor
 * diubah sekali menjadi tanggal akhir absolut
 * (waktu impor + X hari), supaya sisa hari benar-benar
 * berkurang dan CONNECT sesudah tanggal itu ditolak
 * jujur seperti expiry absolut lain.
 *
 * Hanya jalur IMPOR yang memanggil ini. Konfig lama yang
 * sudah tersimpan tidak dijangkar ulang (tanggal impornya
 * tidak diketahui) dan restore cadangan tidak menggeser
 * tanggal yang sudah tersimpan.
 */
object RelativeExpiry {

    private const val DAY_MS = 86_400_000L

    fun anchor(config: LuwakConfig, nowMs: Long): LuwakConfig {
        val days = config.expiredInDays ?: return config
        if (config.expiresAtEpochMs > 0L) {
            // Tanggal absolut sudah ada: itu yang menang,
            // keterangan relatif tidak dipakai lagi.
            return config.copy(expiredInDays = null)
        }
        if (days < 0) return config.copy(expiredInDays = null)
        val note = "Masa aktif dihitung dari keterangan " +
            "sisa $days hari saat konfig diimpor."
        return config.copy(
            expiredInDays = null,
            expiresAtEpochMs = nowMs + days * DAY_MS,
            importNote = listOf(config.importNote, note)
                .filter { it.isNotBlank() }
                .joinToString("\n")
        )
    }
}
