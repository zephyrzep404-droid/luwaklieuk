package com.luwaklieuk.tunnel.core.config

/**
 * Format yang bisa masuk ke Luwaklieuk: format asli .lwk,
 * format app lain (.hc/.oc, .ehi dkk, .dark dkk), dan link
 * URI standar publik (vmess://, vless://, trojan://, ss://,
 * ssh://) dari file teks / clipboard.
 */
enum class ConfigFormat(
    val label: String,
    val extensions: List<String>
) {
    LUWAK("Luwaklieuk (.lwk)", listOf("lwk")),
    // .oc = format config utama kedua app lain (bedah
    // 8.1.15); skema byte-nya tidak diketahui, importer
    // lenient yang sama dengan .hc.
    HTTP_CUSTOM("Ekspor terbuka", listOf("hc", "oc")),
    // .enc/.bin/.ehil = varian ekosistem app lain
    // (bedah 6.5.0 §6). Semuanya proprietary/terkunci —
    // importer memberi pesan spesifik per ekstensi, kecuali
    // isinya ternyata JSON/URI terbaca.
    HTTP_INJECTOR(
        "Ekspor terbuka",
        listOf("ehi", "enc", "bin", "ehil")
    ),
    // .dark adalah ekstensi yang benar-benar dipakai file
    // semi-terbaca di HP user (tes 2026-12-12: "IFLIX
    // VIBEACON.dark" ditolak karena ekstensi ini belum
    // dipetakan) — jadi .dark disebut paling depan.
    DARK_TUNNEL("Semi-terbaca", listOf("dark", "dtunnel", "dt")),
    // Profil OpenVPN (.ovpn) — fondasi config 0.1.15,
    // engine OpenVPN3 MPL-2.0 sejak 0.1.20 (lihat OpenVpn.kt).
    OPEN_VPN("OpenVPN (.ovpn)", listOf("ovpn")),
    // JSON flat terbuka generik lintas app (0.1.19) —
    // dikenali dari isi, bukan ekstensi.
    OPEN_JSON("JSON terbuka generik", emptyList()),
    // Link URI standar — dikenali dari awalan isi
    // (vmess:// dst), bukan ekstensi file.
    URI_LINK("Link URI (vmess/vless/trojan/ss/ssh)", emptyList()),
    // File WireGuard standar [Interface]/[Peer] (0.3.15) —
    // dikenali dari isi, bukan ekstensi (.conf bisa apa saja).
    WIREGUARD_CONF("WireGuard (.conf)", emptyList());

    companion object {
        fun fromFileName(fileName: String): ConfigFormat? {
            val ext = fileName.substringAfterLast('.', "").lowercase()
            return entries.firstOrNull { ext in it.extensions }
        }
    }
}

/**
 * Hasil import: sukses dengan config, atau gagal dengan
 * alasan yang jelas (format + sebab + jalan keluar).
 *
 * [Success.note] = catatan jujur yang WAJIB ditampilkan UI
 * bersama pesan berhasil (mis. proxy tersimpan untuk
 * HTTP CONNECT mode SSH; sebagian config terkunci; pesan dari
 * pembuat config). Kosong = tidak ada catatan. Catatan yang
 * sama juga disimpan di LuwakConfig.importNote.
 */
sealed interface ImportResult {
    /**
     * [extraConfigs] = config tambahan dari file yang sama
     * (export app lain berisi array config, teks multi-URI).
     * UI menyimpan semuanya ke daftar server; [config] yang
     * jadi aktif.
     *
     * [failedCount] = jumlah entri/baris kandidat di sumber
     * yang sama yang GAGAL dibaca (multi-URI sebagian rusak,
     * entri array tidak valid). Banner UI menyebut jumlah
     * berhasil + gagal apa adanya; 0 = tidak ada yang gagal.
     */
    data class Success(
        val config: LuwakConfig,
        val note: String = "",
        val extraConfigs: List<LuwakConfig> = emptyList(),
        val failedCount: Int = 0
    ) : ImportResult
    data class Failure(val fileName: String, val reason: String) : ImportResult
}
