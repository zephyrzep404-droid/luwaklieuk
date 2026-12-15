package com.luwaklieuk.tunnel.ui.i18n

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.util.Locale

/** Pilihan bahasa UI (0.1.51). SYSTEM = ikut bahasa HP. */
enum class AppLanguage { SYSTEM, INDONESIA, ENGLISH }

/**
 * Terjemahan teks UI utama (0.1.51): kunci = teks Indonesia
 * persis seperti tertulis di UI, nilai = bahasa Inggris.
 * Teks yang belum ada di kamus tampil apa adanya (Indonesia)
 * — log teknis dan notice rinci memang dibiarkan begitu.
 * State Compose supaya ganti bahasa langsung menggambar ulang
 * tanpa restart dan tanpa mengubah tampilan/cara kerja.
 */
object LuwakI18n {
    var language by mutableStateOf(AppLanguage.SYSTEM)

    val isEnglish: Boolean
        get() = when (language) {
            AppLanguage.ENGLISH -> true
            AppLanguage.INDONESIA -> false
            AppLanguage.SYSTEM ->
                Locale.getDefault().language == "en"
        }

    fun tr(text: String): String =
        if (isEnglish) EN[text] ?: text else text

    private val EN: Map<String, String> = mapOf(
        "Daftar Server" to "Server List",
        "Buat Konfig Baru" to "New Config",
        "Tempel Link/Akun" to "Paste Link/Account",
        "Impor Konfig" to "Import Config",
        "Ekspor Konfig" to "Export Config",
        "PENGATURAN" to "SETTINGS",
        "Keamanan & Koneksi" to "Security & Connection",
        "Riwayat Koneksi" to "Connection History",
        "Pengaturan Log" to "Log Settings",
        "Panel Log Mini" to "Mini Log Panel",
        "UTILITAS" to "UTILITIES",
        "Ping Semua Server" to "Ping All Servers",
        "Cek IP Publik" to "Check Public IP",
        "Tes DNS" to "DNS Test",
        "Hotspot Lokal" to "Local Hotspot",
        "Bersihkan Cache Aplikasi" to "Clear App Cache",
        "TENTANG" to "ABOUT",
        "Panduan Token & Proxy" to "Token & Proxy Guide",
        "Kritik & Saran" to "Feedback",
        "Lisensi & Tentang" to "Licenses & About",
        "Buat Manual" to "Create Manually",
        "Tempel Link / Akun / JSON" to "Paste Link / Account / JSON",
        "Tempel link/akun/JSON di sini" to "Paste link/account/JSON here",
        "Impor" to "Import",
        "Batal" to "Cancel",
        "Hapus" to "Delete",
        "Hapus konfig?" to "Delete config?",
        "Ke Home — CONNECT" to "Go Home — CONNECT",
        "Aktif" to "Active",
        "Tercepat" to "Fastest",
        "Ping host (ICMP) ke tiap server — bukan kecepatan tunnel." to "Host ping (ICMP) to each server — not tunnel speed.",
        ".lwk • JSON terbuka • link URI • .ovpn" to ".lwk • open JSON • URI link • .ovpn",
        "Belum ada konfig — impor file atau buat manual di atas." to "No config yet — import a file or create one manually above.",
        "Ekspor Log (.txt)" to "Export Log (.txt)",
        "Belum ada log" to "No log yet",
        "Belum ada notifikasi" to "No notifications yet",
        "Notifikasi" to "Notifications",
        "Bagikan konfig (tanpa password)" to "Share config (no password)",
        "Salin ringkasan" to "Copy summary",
        "Hapus log aktivitas" to "Clear activity log",
        "Memuat aplikasi…" to "Loading app…",
        "Ringkasan Konfig Aktif" to "Active Config Summary",
        "Belum ada konfig aktif — impor atau buat konfig dulu." to "No active config — import or create a config first.",
        "Engine mode ini menyusul — CONNECT akan gagal jujur." to "This mode's engine is coming — CONNECT will fail honestly.",
        "MODE TUNNELING" to "TUNNELING MODE",
        "Cari aplikasi" to "Search apps",
        "Pilih Aplikasi (Per-app VPN)" to "Choose Apps (Per-app VPN)",
        "Pilih Aplikasi" to "Choose Apps",
        "dipilih" to "selected",
        "⚠ Belum ada aplikasi dipilih — semua aplikasi lewat VPN. Ketuk Pilih Aplikasi." to "⚠ No app selected yet — all apps use the VPN. Tap Choose Apps.",
        "Perangkat lain bisa terhubung ke SSID ini — internet TIDAK dibagikan." to "Other devices can join this SSID — internet is NOT shared.",
        "ketuk untuk cek" to "tap to check",
        "Tidak ada aplikasi yang cocok." to "No matching apps.",
        "Kalau OFF, daftar aplikasi di bawah diabaikan — semua aplikasi lewat VPN." to "If OFF, the app list below is ignored — all apps use the VPN.",
        "KEAMANAN & KONEKSI" to "SECURITY & CONNECTION",
        "Sambung ulang otomatis" to "Auto reconnect",
        "RIWAYAT KONEKSI" to "CONNECTION HISTORY",
        "Hapus Riwayat" to "Clear History",
        "PENGATURAN LOG" to "LOG SETTINGS",
        "Hapus log otomatis" to "Auto-delete log",
        "Simpan maksimal (baris)" to "Keep at most (lines)",
        "Hapus lebih tua dari (jam)" to "Delete older than (hours)",
        "Simpan" to "Save",
        "MODE AUTO PING" to "AUTO PING MODE",
        "METODE PING" to "PING METHOD",
        "TARGET" to "TARGET",
        "WAKTU & AMBANG" to "TIMING & THRESHOLD",
        "Interval (detik)" to "Interval (seconds)",
        "Batas waktu (detik)" to "Timeout (seconds)",
        "Ambang kegagalan (kali)" to "Failure threshold (times)",
        "Jeda coba ulang (detik)" to "Retry delay (seconds)",
        "Target STUN" to "STUN Target",
        "Port STUN" to "STUN Port",
        "LAPORAN DI LOG" to "LOG REPORT",
        "Tampilkan laporan Auto Ping di log" to "Show Auto Ping report in log",
        "Simpan Pengaturan Auto Ping" to "Save Auto Ping Settings",
        "Kembalikan Bawaan" to "Restore Defaults",
        "Ekspor Terkunci" to "Locked Export",
        "Ekspor Polos (tanpa kunci, kredensial terbaca)" to "Plain Export (no lock, credentials readable)",
        "Kata sandi" to "Password",
        "Ulangi kata sandi" to "Repeat password",
        "Kosong — isi & edit sendiri…" to "Empty — fill in & edit yourself…",
        "Pratinjau:" to "Preview:",
        "Salin Teks Saja" to "Copy Text Only",
        "KATEGORI" to "CATEGORY",
        "Judul" to "Title",
        "Isi" to "Message",
        "Sertakan info teknis" to "Include technical info",
        "Kirim via Email" to "Send via Email",
        "Kritik & Saran Luwaklieuk" to "Luwaklieuk Feedback",
        "Pratinjau info teknis yang akan ikut terkirim:" to "Preview of technical info that will be sent:",
        "Bahasa" to "Language",
        "Sistem (ikut HP)" to "System (follow phone)",
        "Bahasa: Sistem (ikut HP)" to "Language: System",
        "Bahasa: Indonesia" to "Language: Indonesian",
        "Bahasa: English" to "Language: English",
        "Ping semua server berjalan..." to "Pinging all servers...",
        "Pakai yang tercepat" to "Use the fastest",
    )
}

/** Pintasan terjemahan untuk teks UI utama. */
fun tr(text: String): String = LuwakI18n.tr(text)
