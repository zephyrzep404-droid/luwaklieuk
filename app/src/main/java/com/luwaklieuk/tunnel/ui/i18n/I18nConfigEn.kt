package com.luwaklieuk.tunnel.ui.i18n


/**
 * Batch 4 English: terjemahan teks STATIS banner
 * lastMessage ConfigViewModel (literal/gabungan literal
 * tanpa interpolasi), alasan statis parser cadangan
 * (ConfigBackup.parse -> parsed.reason), dan teks statis
 * yang mengalir ke banner lewat reportImportFailure /
 * ServerListStore.SAVE_REJECTED_MESSAGE. Kunci = teks
 * Indonesia persis hasil gabungan literal di sumbernya;
 * teks dinamis ber-template tidak masuk kamus ini (pola
 * diterjemahkan terpisah di LuwakI18n.tr). Kunci yang
 * sudah ada di LuwakI18n.kt / I18nNoticeEn.kt /
 * I18nLongEn.kt tidak diulang (mis. "Ping Semua Server
 * dibatalkan." sudah ada di LuwakI18n.kt).
 */
internal val EN_CONFIG: Map<String, String> = mapOf(
    // ConfigViewModel: banner impor/tempel/terkunci.
    "Gagal menyimpan: enkripsi daftar server gagal di perangkat ini, jadi perubahan TIDAK disimpan dan tidak ditulis tanpa enkripsi. Daftar lama tetap seperti sebelumnya. Coba lagi; bila tetap gagal, cadangkan konfig dan laporkan ke pengembang." to "Failed to save: encrypting the server list failed on this device, so the change was NOT saved and was not written without encryption. The old list stays as it was. Try again; if it keeps failing, back up your configs and report it to the developer.",
    "QR Luwaklieuk rusak / tidak terbaca utuh — pindai ulang gambar yang lebih jelas, atau minta file .lwk-nya." to "The Luwaklieuk QR is damaged / not fully readable — rescan a clearer image, or ask for its .lwk file.",
    "Tempel teks kosong — tempel link/akun/JSON konfig dulu." to "Pasted text is empty — paste a config link/account/JSON first.",
    "Tempel teks terlalu besar (maksimum 2 MB) — impor ditolak sebelum dibaca. Tempel per bagian yang lebih kecil." to "Pasted text is too large (maximum 2 MB) — the import was rejected before reading it. Paste it in smaller parts.",
    "Membuka konfig terkunci…" to "Opening locked config…",
    "Impor file terkunci dibatalkan." to "Locked file import cancelled.",
    "Selesaikan dulu impor yang menunggu kata sandi/keputusan duplikat — konfig ini belum diimpor." to "Finish the import waiting for a password/duplicate decision first — this config has not been imported yet.",
    "Impor sebelumnya masih berjalan — tunggu selesai dulu, konfig ini belum diimpor." to "The previous import is still running — wait for it to finish first, this config has not been imported yet.",
    "Konfig terlalu besar (maksimum 2 MB) — impor ditolak sebelum dibaca. Kecilkan file/teks-nya atau impor per bagian." to "Config is too large (maximum 2 MB) — the import was rejected before reading it. Make the file/text smaller or import it in parts.",

    // ConfigViewModel: banner cadangan/pulihkan/simpan.
    "Belum ada konfig untuk dicadangkan — impor atau buat konfig dulu." to "No config to back up yet — import or create a config first.",
    "Selesaikan dulu proses yang sedang menunggu — cadangan ini belum dipulihkan." to "Finish the process that is waiting first — this backup has not been restored yet.",
    "File cadangan terlalu besar (maksimum 10 MB) — pulihkan ditolak sebelum dibaca." to "Backup file is too large (maximum 10 MB) — restore was rejected before reading it.",
    "Gagal menyimpan: konfig sudah tidak ada di daftar" to "Failed to save: the config is no longer in the list",

    // ConfigViewModel: banner Ping Semua Server.
    "Ping Semua Server: belum ada server di daftar" to "Ping All Servers: no servers in the list yet",
    "Ping Semua Server selesai • tidak ada server yang merespons ping host" to "Ping All Servers finished • no server responded to the host ping",

    // ConfigBackup.parse: alasan Invalid (parsed.reason)
    // yang tampil apa adanya di banner. Batas 500 =
    // MAX_SERVERS, nilai tetap.
    "File bukan cadangan Luwaklieuk yang terbaca." to "The file is not a readable Luwaklieuk backup.",
    "File bukan cadangan Luwaklieuk — pilih file hasil Cadangkan Semua." to "The file is not a Luwaklieuk backup — choose a file created by Back Up All.",
    "Cadangan tidak berisi daftar konfig." to "The backup does not contain a config list.",
    "Cadangan kosong — tidak ada konfig di dalamnya." to "The backup is empty — there are no configs in it.",
    "Cadangan berisi lebih dari 500 konfig — ditolak." to "The backup contains more than 500 configs — rejected.",
    "Tidak ada konfig terbaca di cadangan itu." to "No readable config in that backup.",

    // MainActivity -> reportImportFailure: teks statis
    // yang mengalir ke banner yang sama.
    "File cadangan terlalu besar (maksimum 10 MB) atau tidak terbaca — pulihkan ditolak." to "Backup file is too large (maximum 10 MB) or unreadable — restore rejected.",
    "Tidak ada QR terbaca di gambar itu — pilih gambar QR yang jelas, tidak terpotong, dan tidak terlalu kecil." to "No QR could be read in that image — choose a clear QR image that is not cropped and not too small.",
)
