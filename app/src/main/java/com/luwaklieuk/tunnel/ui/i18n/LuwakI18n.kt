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
 * — log teknis memang dibiarkan begitu; notice/snackbar/
 * dialog ikut bahasa sejak Batch 4 English (0.2.48).
 * State Compose supaya ganti bahasa langsung menggambar ulang
 * tanpa restart dan tanpa mengubah tampilan/cara kerja.
 */
object LuwakI18n {
    var language by mutableStateOf(AppLanguage.SYSTEM)

    val isEnglish: Boolean
        get() = resolveEnglish(
            language, Locale.getDefault().language
        )

    fun tr(text: String): String {
        if (!isEnglish) return text
        EN[text]?.let { return it }
        // v0.2.32 (audit UI item 41): teks dinamis "<angka> mnt"
        // / "<angka> menit" tidak bisa jadi kunci kamus persis,
        // jadi diterjemahkan polanya di sini ("15 mnt" -> "15
        // min" di Inggris; Indonesia tetap apa adanya di atas).
        if (text.endsWith(" mnt") || text.endsWith(" menit")) {
            val angka = text.substringBefore(' ')
            if (angka.isNotEmpty() && angka.all { it.isDigit() }) {
                return "$angka min"
            }
        }
        Regex("^Dicek (.+) — bisa basi$").matchEntire(text)?.let {
            return "Checked ${it.groupValues[1]} — may be stale"
        }
        Regex("^Berikutnya ±(.+)$").matchEntire(text)?.let {
            return "Next ±${it.groupValues[1]}"
        }
        Regex("^Langkah (\\d/4): (.+)$").matchEntire(text)?.let {
            return "Step ${it.groupValues[1]}: " +
                tr(it.groupValues[2])
        }
        Regex("^mematikan Mode Pesawat, sesi baru \\(percobaan (\\d/\\d)\\)…$")
            .matchEntire(text)?.let {
                return "turning Airplane Mode off, new " +
                    "session (attempt ${it.groupValues[1]})…"
            }
        Regex("^Memulihkan: mematikan Mode Pesawat \\(percobaan (\\d/\\d)\\)…$")
            .matchEntire(text)?.let {
                return "Recovering: turning Airplane Mode " +
                    "off (attempt ${it.groupValues[1]})…"
            }
        if (text.startsWith("Hasil terakhir: ")) {
            return "Last result: " + tr(text.removePrefix("Hasil terakhir: "))
        }
        // Teks dinamis dengan angka/label mode di tengah:
        // pola diterjemahkan, nilai aslinya dipertahankan.
        Regex("^Masa aktif: konfig menyebut (\\d+) hari \\(relatif, tanpa tanggal akhir\\) — sisa nyata tidak diketahui; angka ini tidak dipakai aplikasi untuk memblokir CONNECT\\.$")
            .matchEntire(text)?.let {
                return "Validity: config states ${it.groupValues[1]} days (relative, no end date) — real remaining time unknown; this number is not used by the app to block CONNECT."
            }
        Regex("^Mode dipilih (.+) beda dari konfig aktif \\((.+)\\). CONNECT ditolak — ketuk mode (.+) di drawer untuk buat konfig baru, atau mode (.+) untuk edit konfig aktif\\.$")
            .matchEntire(text)?.let {
                return "Selected mode ${it.groupValues[1]} differs from the active config (${it.groupValues[2]}). CONNECT rejected \u2014 tap mode ${it.groupValues[3]} in the drawer to create a new config, or mode ${it.groupValues[4]} to edit the active config."
            }
        Regex("^Efektif: (.+) — saklar utama Panel Log Mini \\(Beranda\\) yang menentukan\\.$")
            .matchEntire(text)?.let {
                return "Effective: ${tr(it.groupValues[1])} — the master switch in the Mini Log Panel (Home) decides."
            }
        Regex("^Hanya terpilih \\((\\d+)\\)$").matchEntire(text)?.let {
            return "Only selected (${it.groupValues[1]})"
        }
        Regex("^Kecualikan terpilih \\((\\d+)\\)$").matchEntire(text)?.let {
            return "Exclude selected (${it.groupValues[1]})"
        }
        Regex("^(\\d+) tampil$").matchEntire(text)?.let {
            return "${it.groupValues[1]} shown"
        }
        if (text.startsWith("Versi terpasang ")) {
            return "Installed version " + text.removePrefix("Versi terpasang ")
        }
        if (text.startsWith("Alamat proxy SOCKS5: ")) {
            return "SOCKS5 proxy address: " + text.removePrefix("Alamat proxy SOCKS5: ")
        }
        Regex("^Dicek pada (.+) — hasil di bawah keadaan saat itu, bisa basi sesudah jaringan/tunnel berubah\\. Ketuk Cek ulang untuk keadaan sekarang\\.$")
            .matchEntire(text)?.let {
                return "Checked at ${it.groupValues[1]} — results below are from that moment and may be stale after network/tunnel changes. Tap Check again for the current state."
            }
        Regex("^Percobaan berikutnya sekitar (.+) \\(boleh bergeser demi baterai\\)\\.$")
            .matchEntire(text)?.let {
                return "Next attempt around ${it.groupValues[1]} (may shift for battery)."
            }
        Regex("^Efektif: (.+)\\.$").matchEntire(text)?.let {
            return "Effective: ${tr(it.groupValues[1])}."
        }
        Regex("^Efektif: (.+) \\(bukan (.+)\\) — Sambung ulang otomatis ON memaksa Auto Ping Agresif\\.$")
            .matchEntire(text)?.let {
                return "Effective: ${tr(it.groupValues[1])} (not ${tr(it.groupValues[2])}) — Auto reconnect ON forces Aggressive Auto Ping."
            }
        Regex("^Efektif: (.+) \\(bukan (.+)\\) — saklar utama Panel Log Mini ON menimpa Nonaktif jadi Keep-alive\\.$")
            .matchEntire(text)?.let {
                return "Effective: ${tr(it.groupValues[1])} (not ${tr(it.groupValues[2])}) — the Mini Log Panel master switch ON overrides Off to Keep-alive."
            }
        Regex("^(.+) \\(tersimpan saja untuk (.+)\\)$").matchEntire(text)?.let {
            return "${it.groupValues[1]} (stored only for ${it.groupValues[2]})"
        }
        Regex("^Flow tersimpan tapi tidak dipakai di transport (.+) — hanya RAW yang memakainya\\.$")
            .matchEntire(text)?.let {
                return "Flow is stored but not used on ${it.groupValues[1]} transport — only RAW uses it."
            }
        Regex("^(.+): DNS saja$").matchEntire(text)?.let {
            return "${it.groupValues[1]}: DNS only"
        }
        if (text.contains(" + ")) {
            val parts = text.split(" + ").map { tr(it) }
            if (parts.joinToString(" + ") != text) {
                return parts.joinToString(" + ")
            }
        }
        if (text.startsWith("Ping Semua ")) {
            return text.replaceFirst("Ping Semua", "Ping All")
        }
        // ---- Batch 4 English (0.2.48) point 24-28 ----
        // Sufiks pengingat dialog update otomatis: kunci
        // statisnya sudah ada, sekarang terjangkau.
        val reminderSuffix =
            "\n\nNanti = diingatkan lagi dalam 3 hari. " +
                "Cek Update manual tetap bisa kapan saja."
        if (text.endsWith(reminderSuffix)) {
            return tr(text.removeSuffix(reminderSuffix)) +
                "\n\n" + tr(reminderSuffix.trim())
        }
        Regex("^Versi baru v(.+) tersedia \\(terpasang v(.+)\\)\\.(.*)$", RegexOption.DOT_MATCHES_ALL)
            .matchEntire(text)?.let {
                // Catatan rilis remote (group 3) konten
                // rilis, bukan teks APK: diteruskan apa
                // adanya, tidak diklaim terjemah.
                return "New version v${it.groupValues[1]} available " +
                    "(installed v${it.groupValues[2]})." +
                    it.groupValues[3]
            }
        Regex("^Sudah versi terbaru v(.+)\\.$").matchEntire(text)?.let {
            return "Already on the latest version v${it.groupValues[1]}."
        }
        Regex("^Gagal mengecek update: (.+)\\. Coba lagi saat ada koneksi\\.$")
            .matchEntire(text)?.let {
                return "Failed to check for updates: " +
                    tr(it.groupValues[1]) +
                    ". Try again when you have a connection."
            }
        Regex("^daftar versi tidak terjangkau \\((.+)\\)$")
            .matchEntire(text)?.let {
                return "version list unreachable (${it.groupValues[1]})"
            }
        Regex("^Log (diekspor|disalin) \\((\\d+) baris\\)$")
            .matchEntire(text)?.let {
                val verb = if (it.groupValues[1] == "diekspor") {
                    "exported"
                } else {
                    "copied"
                }
                return "Log $verb (${it.groupValues[2]} lines)"
            }
        if (text.startsWith("PNG QR tersimpan: ")) {
            return "QR PNG saved: " +
                text.removePrefix("PNG QR tersimpan: ")
        }
        if (text.startsWith("Konfig aktif: ")) {
            return "Active config: " +
                text.removePrefix("Konfig aktif: ")
        }
        Regex("^Konfig \"(.+)\" sudah lewat masa berlaku — CONNECT tidak dijalankan\\. Hubungi pembuat konfig untuk perpanjangan\\.$")
            .matchEntire(text)?.let {
                return "Config \"${it.groupValues[1]}\" has expired — CONNECT was not run. Contact the config creator to renew it."
            }
        Regex("^Menghubungkan (.+)\\.\\.\\.$").matchEntire(text)?.let {
            return "Connecting ${it.groupValues[1]}..."
        }
        Regex("^Editor konfig BARU (.+) — konfig aktif (.+) tidak diubah$")
            .matchEntire(text)?.let {
                return "NEW config editor ${it.groupValues[1]} — active config ${it.groupValues[2]} unchanged"
            }
        Regex("^Editor konfig aktif (.+)$").matchEntire(text)?.let {
            return "Active config editor ${it.groupValues[1]}"
        }
        Regex("^Editor konfig baru (.+)$").matchEntire(text)?.let {
            return "New config editor ${it.groupValues[1]}"
        }
        if (text.startsWith("Konfig diekspor: ")) {
            return "Config exported: " +
                text.removePrefix("Konfig diekspor: ")
        }
        Regex("^Mode dipilih (.+) beda dari konfig aktif \\((.+)\\) — CONNECT tidak dijalankan\\. Ketuk mode (.+) di drawer untuk buat konfig mode itu, atau ketuk mode (.+) untuk memakai konfig ini\\.$")
            .matchEntire(text)?.let {
                return "Selected mode ${it.groupValues[1]} differs from the active config (${it.groupValues[2]}) — CONNECT was not run. Tap mode ${it.groupValues[3]} in the drawer to create a config for that mode, or tap mode ${it.groupValues[4]} to use this config."
            }
        // Sufiks chip V2Ray sementara.
        for ((idSuffix, enSuffix) in listOf(
            " (diabaikan — konfig aktif Raw JSON)" to
                " (ignored — active config is Raw JSON)",
            " (sementara — belum ada konfig aktif)" to
                " (temporary — no active config yet)",
            " (sementara — konfig aktif bukan V2Ray)" to
                " (temporary — active config is not V2Ray)",
            " (sementara, diterapkan saat CONNECT)" to
                " (temporary, applied on CONNECT)"
        )) {
            if (text.endsWith(idSuffix)) {
                return tr(text.removeSuffix(idSuffix)) + enSuffix
            }
        }
        Regex("^(.+) \\(tersimpan saja untuk (.+), diabaikan\\)$")
            .matchEntire(text)?.let {
                return "${it.groupValues[1]} (stored only for ${it.groupValues[2]}, ignored)"
            }
        // Validator CONNECT dinamis.
        Regex("^Alamat server \\(host\\) kosong untuk mode (.+) — isi Server Host di editor atau impor konfig yang lengkap$")
            .matchEntire(text)?.let {
                return "Server address (host) is empty for ${it.groupValues[1]} mode — fill in Server Host in the editor or import a complete config"
            }
        Regex("^Port server (\\d+) tidak valid untuk mode (.+) — harus 1-65535$")
            .matchEntire(text)?.let {
                return "Server port ${it.groupValues[1]} is invalid for ${it.groupValues[2]} mode — must be 1-65535"
            }
        Regex("^UUID (.+) bentuknya salah — harus 8-4-4-4-12 hex, perbaiki di editor$")
            .matchEntire(text)?.let {
                return "${it.groupValues[1]} UUID has the wrong shape — must be 8-4-4-4-12 hex, fix it in the editor"
            }
        Regex("^Konfig Shadowsocks memakai plugin SIP003 \\((.+)\\) — plugin obfs/v2ray-plugin tidak didukung core Xray di Luwaklieuk\\. Hapus plugin dari konfig atau pakai server Shadowsocks tanpa plugin\\.$")
            .matchEntire(text)?.let {
                return "Shadowsocks config uses SIP003 plugin (${it.groupValues[1]}) — obfs/v2ray-plugin plugins are not supported by the Xray core in Luwaklieuk. Remove the plugin from the config or use a Shadowsocks server without a plugin."
            }
        Regex("^Metode Shadowsocks '(.+)' tidak didukung core Xray — pakai salah satu: (.+)$")
            .matchEntire(text)?.let {
                return "Shadowsocks method '${it.groupValues[1]}' is not supported by the Xray core — use one of: ${it.groupValues[2]}"
            }
        Regex("^Address WireGuard '(.+)' tidak valid — pakai format CIDR, mis\\. (.+)$")
            .matchEntire(text)?.let {
                return "WireGuard Address '${it.groupValues[1]}' is invalid — use CIDR format, e.g. ${it.groupValues[2]}"
            }
        Regex("^Allowed IPs WireGuard '(.+)' tidak valid — pakai CIDR dipisah koma/baris, mis\\. (.+)$")
            .matchEntire(text)?.let {
                return "WireGuard Allowed IPs '${it.groupValues[1]}' is invalid — use CIDR separated by commas/lines, e.g. ${it.groupValues[2]}"
            }
        Regex("^MTU WireGuard (\\d+) di luar 576-9000 — kosongkan untuk default 1420$")
            .matchEntire(text)?.let {
                return "WireGuard MTU ${it.groupValues[1]} is outside 576-9000 — clear it for the default 1420"
            }
        Regex("^Flow (.+) butuh TLS/REALITY — nyalakan TLS atau REALITY di Home$")
            .matchEntire(text)?.let {
                return "Flow ${it.groupValues[1]} needs TLS/REALITY — turn on TLS or REALITY on Home"
            }
        Regex("^SlowDNS tempelan V2Ray hanya untuk VMess/VLESS/Trojan — protokol (.+) tidak didukung\\.$")
            .matchEntire(text)?.let {
                return "Attached SlowDNS for V2Ray is only for VMess/VLESS/Trojan — ${it.groupValues[1]} protocol is not supported."
            }
        Regex("^SlowDNS tempelan V2Ray wajib transport WebSocket — transport sekarang (.+)\\.$")
            .matchEntire(text)?.let {
                return "Attached SlowDNS for V2Ray requires WebSocket transport — current transport is ${it.groupValues[1]}."
            }
        Regex("^SlowDNS tempelan V2Ray wajib flow kosong \\(flow sekarang (.+)\\)\\.$")
            .matchEntire(text)?.let {
                return "Attached SlowDNS for V2Ray requires an empty flow (current flow ${it.groupValues[1]})."
            }
        // Notice Tools dinamis.
        Regex("^Per-app VPN: hanya (\\d+) aplikasi terpilih lewat VPN \\(berlaku CONNECT berikutnya\\)$")
            .matchEntire(text)?.let {
                return "Per-app VPN: only ${it.groupValues[1]} selected apps go through the VPN (applies on next CONNECT)"
            }
        Regex("^Per-app VPN: (\\d+) aplikasi dikecualikan dari VPN \\(berlaku CONNECT berikutnya\\)$")
            .matchEntire(text)?.let {
                return "Per-app VPN: ${it.groupValues[1]} apps are excluded from the VPN (applies on next CONNECT)"
            }
        if (text.startsWith("Ping gagal: ")) {
            return "Ping failed: " +
                tr(text.removePrefix("Ping gagal: "))
        }
        Regex("^IP publik saat ini: (.+)$").matchEntire(text)?.let {
            return "Current public IP: " +
                it.groupValues[1].replace(
                    " (langsung, VPN tidak terhubung)",
                    " (direct, VPN not connected)"
                )
        }
        if (text.startsWith("Gagal cek IP: ")) {
            return "IP check failed: " +
                tr(text.removePrefix("Gagal cek IP: "))
        }
        if (text.startsWith("Tes DNS gagal: ")) {
            return "DNS test failed: " +
                tr(text.removePrefix("Tes DNS gagal: "))
        }
        Regex("^Cache dibersihkan • (\\d+) KB dibebaskan$")
            .matchEntire(text)?.let {
                return "Cache cleared • ${it.groupValues[1]} KB freed"
            }
        if (text.startsWith("Hotspot lokal aktif • SSID: ")) {
            return "Local hotspot active • SSID: " +
                text.removePrefix("Hotspot lokal aktif • SSID: ")
        }
        if (text.startsWith("Hotspot gagal: ")) {
            return "Hotspot failed: " +
                tr(text.removePrefix("Hotspot gagal: "))
        }
        Regex("^Profil yang sama tidak bisa jadi A dan B — konfig itu sudah Profil ([AB])$")
            .matchEntire(text)?.let {
                return "The same profile cannot be both A and B — that config is already Profile ${it.groupValues[1]}"
            }
        if (text.startsWith("Strategi Load Balance: ")) {
            return "Load Balance strategy: " +
                tr(text.removePrefix("Strategi Load Balance: "))
        }
        if (text.startsWith("Bagikan Tunnel gagal: ")) {
            return "Share Tunnel failed: " +
                text.removePrefix("Bagikan Tunnel gagal: ")
        }
        Regex("^Bagikan Tunnel aktif: (.+) — kode akses tampil di bawah$")
            .matchEntire(text)?.let {
                return "Share Tunnel active: " +
                    it.groupValues[1].replace(
                        "IP lokal tidak terbaca",
                        "local IP unreadable"
                    ) + " — access code shown below"
            }
        Regex("^Ganti IP terjadwal: percobaan tiap (\\d+) menit \\(jadwal boleh bergeser demi baterai\\)\\.$")
            .matchEntire(text)?.let {
                return "Scheduled IP change: attempt every ${it.groupValues[1]} minutes (schedule may shift for battery)."
            }
        if (text.startsWith("IP seluler: ")) {
            return "Mobile IP: " + text.removePrefix(
                "IP seluler: "
            ).replace("tidak terdeteksi", "not detected")
        }
        if (text.startsWith("Hasil terakhir: ")) {
            return "Last result: " + tr(
                text.removePrefix("Hasil terakhir: ")
            )
        }
        Regex("^Percobaan berikutnya sekitar (.+) \\(boleh bergeser demi baterai\\)\\.$")
            .matchEntire(text)?.let {
                return "Next attempt around " +
                    "${it.groupValues[1]} (may shift for battery)."
            }
        Regex("^(\\d+) menit$")
            .matchEntire(text)?.let {
                return "${it.groupValues[1]} minutes"
            }
        Regex("^Diagnostik selesai — (\\d+) baris hasil cek nyata$")
            .matchEntire(text)?.let {
                return "Diagnostics done — ${it.groupValues[1]} lines of real check results"
            }
        Regex("^binary ping tidak tersedia di perangkat \\((.+)\\)$")
            .matchEntire(text)?.let {
                return "ping binary not available on this device (${it.groupValues[1]})"
            }
        Regex("^timeout — tidak ada respons dari (.+) dalam 15 detik$")
            .matchEntire(text)?.let {
                return "timeout — no response from ${it.groupValues[1]} within 15 seconds"
            }
        Regex("^tidak ada respons dari (.+)$").matchEntire(text)?.let {
            return "no response from ${it.groupValues[1]}"
        }
        Regex("^DNS gagal: balasan terlalu pendek \\((\\d+)B\\)$")
            .matchEntire(text)?.let {
                return "DNS failed: reply too short (${it.groupValues[1]}B)"
            }
        Regex("^(\\d+) jawaban • (\\d+)ms$").matchEntire(text)?.let {
            return "${it.groupValues[1]} answers • ${it.groupValues[2]}ms"
        }
        Regex("^DNS gagal: rcode=(\\d+) jawaban=(\\d+) via (.+)$")
            .matchEntire(text)?.let {
                return "DNS failed: rcode=${it.groupValues[1]} answers=${it.groupValues[2]} via ${it.groupValues[3]}"
            }
        Regex("^Auto Ping tersimpan: (.+) • (.+) • tiap (\\d+) dtk$")
            .matchEntire(text)?.let {
                return "Auto Ping saved: ${tr(it.groupValues[1])} • ${tr(it.groupValues[2])} • every ${it.groupValues[3]}s"
            }
        Regex("^Gagal: HP menolak izin mengubah mode pesawat \\((.+)\\)\\. Ganti manual lewat pengaturan\\.$")
            .matchEntire(text)?.let {
                return "Failed: the phone refused permission to change airplane mode (${it.groupValues[1]}). Change it manually in settings."
            }
        Regex("^Gagal: (.+)\\. Mode pesawat tidak berubah\\.$")
            .matchEntire(text)?.let {
                return "Failed: ${it.groupValues[1]}. Airplane mode unchanged."
            }
        // Validasi editor dinamis.
        Regex("^Method '(.+)' tidak didukung core Xray — pilih salah satu chip method\\.$")
            .matchEntire(text)?.let {
                return "Method '${it.groupValues[1]}' is not supported by the Xray core — pick one of the method chips."
            }
        Regex("^Allowed IPs WireGuard '(.+)' tidak valid — pakai CIDR dipisah koma/baris.*$")
            .matchEntire(text)?.let {
                return "WireGuard Allowed IPs '${it.groupValues[1]}' is invalid — use CIDR separated by commas/lines, e.g. 0.0.0.0/0."
            }
        Regex("^Tipe obfs '(.+)' tidak dikenal — pilih Tanpa Obfs, salamander, atau gecko\\.$")
            .matchEntire(text)?.let {
                return "Obfs type '${it.groupValues[1]}' is unknown — pick No Obfs, salamander, or gecko."
            }
        Regex("^Obfs (.+) butuh kata sandi obfs.*$")
            .matchEntire(text)?.let {
                return "Obfs ${it.groupValues[1]} needs an obfs password — fill in the obfs password or pick No Obfs."
            }
        Regex("^Bandwidth (.+) harus angka Mbps 0 atau lebih \\(0/kosong = otomatis BBR\\)\\.$")
            .matchEntire(text)?.let {
                return "${it.groupValues[1]} bandwidth must be a Mbps number 0 or more (0/empty = automatic BBR)."
            }
        Regex("^UUID (.+) tidak boleh kosong\\.$")
            .matchEntire(text)?.let {
                return "${it.groupValues[1]} UUID must not be empty."
            }
        Regex("^UUID (.+) bentuknya salah — harus 8-4-4-4-12 hex.*$")
            .matchEntire(text)?.let {
                return "${it.groupValues[1]} UUID has the wrong shape — must be 8-4-4-4-12 hex."
            }
        Regex("^Flow (.+) butuh TLS/REALITY — nyalakan toggle TLS atau REALITY\\.$")
            .matchEntire(text)?.let {
                return "Flow ${it.groupValues[1]} needs TLS/REALITY — turn on the TLS or REALITY toggle."
            }
        // Raw JSON dinamis.
        Regex("^JSON V2Ray mentah: outbounds\\[(\\d+)\\] bukan object JSON\\.$")
            .matchEntire(text)?.let {
                return "Raw V2Ray JSON: outbounds[${it.groupValues[1]}] is not a JSON object."
            }
        Regex("^JSON V2Ray mentah: outbounds\\[(\\d+)\\] tidak punya field \"protocol\"\\.$")
            .matchEntire(text)?.let {
                return "Raw V2Ray JSON: outbounds[${it.groupValues[1]}] has no \"protocol\" field."
            }
        Regex("^JSON V2Ray mentah memakai outbound \"(.+)\" yang belum terverifikasi didukung core Xray Luwaklieuk.*$")
            .matchEntire(text)?.let {
                return "Raw V2Ray JSON uses outbound \"${it.groupValues[1]}\" which is not verified as supported by the Luwaklieuk Xray core — CONNECT rejected so it does not fail silently."
            }
        Regex("^JSON V2Ray mentah: host/port outbound (.+) utama tidak terbaca.*$")
            .matchEntire(text)?.let {
                return "Raw V2Ray JSON: host/port of the main ${it.groupValues[1]} outbound could not be read — complete it in the editor."
            }
        if (text.startsWith("JSON mentah ini mengarahkan tes koneksi langsung tanpa tunnel (")) {
            return "This raw JSON routes the connection test directly without the tunnel, so the CONNECTED status cannot be trusted — CONNECT rejected. Remove the direct routing for the test host."
        }
        // Peringatan/catatan editor dinamis.
        Regex("^⚠ Metode gabungan masih ON dari mode sebelumnya: (.+) — koneksi Direct ini tetap memakainya\\. Matikan di Lanjutan > Metode Gabungan untuk SSH polos\\.$")
            .matchEntire(text)?.let {
                return "⚠ Combined methods are still ON from the previous mode: ${it.groupValues[1]} — this Direct connection still uses them. Turn them off in Advanced > Combined Methods for plain SSH."
            }
        Regex("^Direktif berbahaya terdeteksi \\((.+)\\) — tidak dieksekusi; engine membuangnya sebelum profil dipakai\\.$")
            .matchEntire(text)?.let {
                return "Dangerous directives detected (${it.groupValues[1]}) — not executed; the engine removes them before the profile is used."
            }
        Regex("^Menunjuk file eksternal \\((.+)\\) yang tidak ikut — butuh versi inline\\.$")
            .matchEntire(text)?.let {
                return "Points to external files (${it.groupValues[1]}) that are not included — an inline version is needed."
            }
        Regex("^Proto '(.+)' tidak dikenal — OpenVPN hanya udp atau tcp\\.$")
            .matchEntire(text)?.let {
                return "Proto '${it.groupValues[1]}' is unknown — OpenVPN is only udp or tcp."
            }
        Regex("^Konfig aktif mode (.+) — opsi di bawah tidak mengubahnya dan CONNECT ditolak selama mode dipilih beda\\. Buat/pilih konfig V2Ray untuk memakainya\\.$")
            .matchEntire(text)?.let {
                return "Active config is ${it.groupValues[1]} mode — the options below do not change it and CONNECT is rejected while a different mode is selected. Create/pick a V2Ray config to use them."
            }
        Regex("^Transport \\(tersimpan saja untuk (.+)\\):$")
            .matchEntire(text)?.let {
                return "Transport (stored only for ${it.groupValues[1]}):"
            }
        Regex("^(Transport|Transport/TLS/REALITY) tersimpan saja untuk (.+) — hanya VMess/VLESS/Trojan yang memakainya, diabaikan saat connect\\.$")
            .matchEntire(text)?.let {
                return "${it.groupValues[1]} is stored only for ${it.groupValues[2]} — only VMess/VLESS/Trojan use it, ignored on connect."
            }
        Regex("^Buat Konfig (.+)$").matchEntire(text)?.let {
            return "New ${it.groupValues[1]} Config"
        }
        Regex("^Mode Terpilih: (.+)$").matchEntire(text)?.let {
            return "Selected Mode: ${it.groupValues[1]}"
        }
        Regex("^ \\(terakhir (.+), mengecek…\\)$")
            .matchEntire(text)?.let {
                return " (last ${it.groupValues[1]}, checking…)"
            }
        Regex("^Mengedit konfig aktif \\((.+)\\) — simpan memperbarui entri ini\\.$")
            .matchEntire(text)?.let {
                return "Editing the active config (${it.groupValues[1]}) — saving updates this entry."
            }
        Regex("^Konfig BARU mode (.+)\\. Konfig aktif \\((.+)\\) tidak diubah — simpan = entri baru, jadi aktif hanya bila toggle 'Jadikan konfig aktif' di bawah ON\\.$")
            .matchEntire(text)?.let {
                return "NEW ${it.groupValues[1]} config. Active config (${it.groupValues[2]}) unchanged — saving creates a new entry, active only if the 'Make active config' toggle below is ON."
            }
        Regex("^Konfig BARU mode (.+) — belum ada konfig aktif; konfig ini jadi aktif bila toggle 'Jadikan konfig aktif' ON\\.$")
            .matchEntire(text)?.let {
                return "NEW ${it.groupValues[1]} config — no active config yet; this config becomes active if the 'Make active config' toggle is ON."
            }
        Regex("^Custom IP hanya dipakai mode SSH; untuk mode (.+) nilainya tersimpan saja dan diabaikan saat connect\\.$")
            .matchEntire(text)?.let {
                return "Custom IP is only used by SSH modes; for ${it.groupValues[1]} mode the value is stored only and ignored on connect."
            }
        Regex("^Versi SNI/TLS di atas tersimpan saja untuk mode (.+) — hanya TLS SSH yang memakainya, diabaikan saat connect\\.$")
            .matchEntire(text)?.let {
                return "The SNI/TLS version above is stored only for ${it.groupValues[1]} mode — only SSH TLS uses it, ignored on connect."
            }
        Regex("^Protokol (.+) tidak memakai transport — pilihan di bawah tersimpan saja dan diabaikan saat connect\\.$")
            .matchEntire(text)?.let {
                return "${it.groupValues[1]} protocol does not use transport — the choice below is stored only and ignored on connect."
            }
        Regex("^Validasi lolos\\. Ping host berhasil: (\\d+) ms\\. Ini hanya host terjangkau — bukan bukti akun/tunnel/CONNECT jalan(.*)$")
            .matchEntire(text)?.let {
                val suffix = when (it.groupValues[2]) {
                    " (yang di-ping nameserver DNSTT, bukan tunnel DNS-nya)." ->
                        " (the DNSTT nameserver was pinged, not its DNS tunnel)."
                    " (ping ICMP, bukan UDP/QUIC mode ini)." ->
                        " (ICMP ping, not this mode's UDP/QUIC)."
                    else -> it.groupValues[2]
                }
                return "Validation passed. Host ping succeeded: ${it.groupValues[1]} ms. This only proves the host is reachable — not that the account/tunnel/CONNECT works$suffix"
            }
        // Ringkasan parse OpenVPN: fragmen diganti satu
        // per satu, nilai remote/proto dipertahankan.
        if (text.startsWith("Remote:") ||
            text.contains("CA inline:")
        ) {
            return text
                .replace("Remote: tidak terbaca (butuh baris remote host port)",
                    "Remote: unreadable (needs a remote host port line)")
                .replace(" (bawaan, tidak ditulis di file)",
                    " (default, not written in the file)")
                .replace("CA inline: terbaca", "Inline CA: read")
                .replace("CA inline: TIDAK ADA", "Inline CA: MISSING")
                .replace("auth-user-pass: terbaca",
                    "auth-user-pass: read")
                .replace("auth-user-pass: tidak ada",
                    "auth-user-pass: none")
                .replace(Regex(" \\(\\+(\\d+) remote lain\\)")) {
                    " (+${it.groupValues[1]} other remotes)"
                }
        }
        Regex("^JSON V2Ray mentah hanya berisi outbound (.+) — tidak ada outbound tunnel.*$")
            .matchEntire(text)?.let {
                return "Raw V2Ray JSON only contains outbound ${it.groupValues[1]} — there is no tunnel outbound (vmess/vless/trojan/shadowsocks/socks/http/wireguard), so there is no server to reach."
            }
        Regex("^kode (\\d+)$").matchEntire(text)?.let {
            return "code ${it.groupValues[1]}"
        }
        // v0.2.55 notifikasi ringkas satu baris.
        when (text) {
            "Menghubungkan…" -> return "Connecting…"
            "Menghubungkan ulang…" -> return "Reconnecting…"
            "Memutuskan…" -> return "Disconnecting…"
            "Terputus • internet ditahan kill switch" ->
                return "Disconnected • internet held by kill switch"
            "Sambung ulang gagal • menunggu" ->
                return "Reconnect failed • waiting"
            "Terhubung • internet belum terbukti" ->
                return "Connected • internet not proven yet"
            "Terhubung • internet lemah" ->
                return "Connected • weak internet"
        }
        Regex("^Terputus • menyambung ulang (\\d+)/(\\d+)$")
            .matchEntire(text)?.let {
                return "Disconnected • reconnecting " +
                    "${it.groupValues[1]}/${it.groupValues[2]}"
            }
        Regex("^Menyambung ulang (\\d+)/(\\d+)$")
            .matchEntire(text)?.let {
                return "Reconnecting " +
                    "${it.groupValues[1]}/${it.groupValues[2]}"
            }
        // Counter trafik Diagnostik.
        if (text == "Counter trafik sesi: belum tersedia " +
            "(tunnel tidak terhubung)"
        ) {
            return "Session traffic counter: not available " +
                "yet (tunnel not connected)"
        }
        Regex("^Counter upload sesi: (.+) • (.+)/s$")
            .matchEntire(text)?.let {
                return "Session upload counter: " +
                    "${it.groupValues[1]} • " +
                    "${it.groupValues[2]}/s"
            }
        Regex("^Counter download sesi: (.+) • (.+)/s$")
            .matchEntire(text)?.let {
                return "Session download counter: " +
                    "${it.groupValues[1]} • " +
                    "${it.groupValues[2]}/s"
            }
        Regex("^Terhubung • (.+)$").matchEntire(text)?.let {
            return "Connected • ${it.groupValues[1]}"
        }
        Regex("^Menghubungkan (.+)$").matchEntire(text)?.let {
            return "Connecting ${it.groupValues[1]}"
        }
        // Koreksi mock v0.2.51: notifikasi reconnect +
        // kill switch dengan nomor percobaan.
        Regex("^Tunnel terputus — kill switch menahan internet\\. Sambung ulang otomatis percobaan (\\d+)/(\\d+)\\. Ketuk DISCONNECT untuk melepas blokir dan memakai internet biasa\\.$")
            .matchEntire(text)?.let {
                return "Tunnel dropped — the kill switch is " +
                    "holding internet. Auto reconnect attempt " +
                    "${it.groupValues[1]}/${it.groupValues[2]}. " +
                    "Tap DISCONNECT to release the block and " +
                    "use normal internet."
            }
        Regex("^Tunnel terputus — sambung ulang otomatis percobaan (\\d+)/(\\d+)\\.\\.\\.$")
            .matchEntire(text)?.let {
                return "Tunnel dropped — auto reconnect " +
                    "attempt ${it.groupValues[1]}/" +
                    "${it.groupValues[2]}..."
            }
        // Banner Konfig dinamis (Batch 4 point 25 lanjutan).
        val legacySuffix = "\n⚠ Konfig terkunci format lama (v1): " +
            "field yang tampil (nama/mode/host/masa berlaku/promo) " +
            "tidak terikat kata sandi dan bisa diubah tanpa kata " +
            "sandi. Periksa masa berlaku dan isi konfig sesudah " +
            "impor; minta pembuatnya ekspor ulang dengan format " +
            "baru bila ragu."
        if (text.endsWith(legacySuffix)) {
            return tr(text.removeSuffix(legacySuffix)) +
                "\n⚠ Locked config in the old format (v1): the " +
                "visible fields (name/mode/host/validity/promo) " +
                "are not bound to the password and can be changed " +
                "without it. Check the validity and config " +
                "contents after import; ask its creator to " +
                "re-export with the new format if in doubt."
        }
        Regex("^Tunnel sedang aktif — putuskan dulu untuk (.+)\\. Konfig sesi yang jalan tidak diubah di tengah jalan\\.$")
            .matchEntire(text)?.let {
                val action = when (it.groupValues[1]) {
                    "mengimpor konfig" -> "importing a config"
                    "memulihkan cadangan" -> "restoring a backup"
                    "menjadikan konfig baru aktif" ->
                        "making a new config active"
                    "mengedit konfig aktif" ->
                        "editing the active config"
                    "menghapus konfig aktif" ->
                        "deleting the active config"
                    "mengganti konfig aktif" ->
                        "changing the active config"
                    else -> it.groupValues[1]
                }
                return "Tunnel is active — disconnect first before $action. The running session config is not changed mid-way."
            }
        Regex("^Kata sandi salah atau file \"(.+)\" rusak — konfig tidak diimpor\\.$")
            .matchEntire(text)?.let {
                return "Wrong password or file \"${it.groupValues[1]}\" is damaged — config not imported."
            }
        Regex("^Impor file terkunci \"(.+)\" dibatalkan — daftar tidak berubah\\.$")
            .matchEntire(text)?.let {
                return "Locked file import \"${it.groupValues[1]}\" cancelled — list unchanged."
            }
        Regex("^Impor \"(.+)\" dibatalkan — daftar tidak berubah\\.$")
            .matchEntire(text)?.let {
                return "Import \"${it.groupValues[1]}\" cancelled — list unchanged."
            }
        Regex("^Mengimpor (.+)…$").matchEntire(text)?.let {
            val label = when (it.groupValues[1]) {
                "teks tempelan" -> "pasted text"
                "QR konfig" -> "config QR"
                else -> it.groupValues[1]
            }
            return "Importing $label…"
        }
        Regex("^File \"(.+)\" terkunci — masukkan kata sandi untuk membuka\\.$")
            .matchEntire(text)?.let {
                return "File \"${it.groupValues[1]}\" is locked — enter the password to open it."
            }
        Regex("^Konfig \"(.+)\" sama akun/server-nya dengan \"(.+)\" yang sudah ada — pilih perbarui lama atau tambah sebagai konfig baru\\.$")
            .matchEntire(text)?.let {
                return "Config \"${it.groupValues[1]}\" has the same account/server as \"${it.groupValues[2]}\" already in the list — choose update old or add as a new config."
            }
        Regex("^Gagal impor (.+)\\. (.+)$", RegexOption.DOT_MATCHES_ALL)
            .matchEntire(text)?.let {
                return "Import failed ${it.groupValues[1]}. " +
                    tr(it.groupValues[2])
            }
        Regex("^Cadangan \"(.+)\" disiapkan — pilih lokasi simpan untuk menyelesaikan\\. Belum tersimpan sebelum dialog simpan selesai\\.$")
            .matchEntire(text)?.let {
                return "Backup \"${it.groupValues[1]}\" prepared — choose a save location to finish. Not saved until the save dialog completes."
            }
        if (text.startsWith("Cadangan gagal dibuat: ")) {
            return "Backup failed to create: " +
                tr(text.removePrefix("Cadangan gagal dibuat: "))
        }
        Regex("^Simpan cadangan \"(.+)\" dibatalkan — belum ada file cadangan yang tertulis\\.$")
            .matchEntire(text)?.let {
                return "Save backup \"${it.groupValues[1]}\" cancelled — no backup file was written."
            }
        Regex("^Cadangan tersimpan: \"(.+)\" \\((\\d+) konfig\\)\\.$")
            .matchEntire(text)?.let {
                return "Backup saved: \"${it.groupValues[1]}\" (${it.groupValues[2]} configs)."
            }
        Regex("^Simpan cadangan \"(.+)\" gagal — file tidak tertulis\\. Coba lokasi simpan lain\\.$")
            .matchEntire(text)?.let {
                return "Save backup \"${it.groupValues[1]}\" failed — file not written. Try another save location."
            }
        Regex("^Cadangan \"(.+)\" terkunci — masukkan kata sandi cadangan\\.$")
            .matchEntire(text)?.let {
                return "Backup \"${it.groupValues[1]}\" is locked — enter the backup password."
            }
        Regex("^Membuka cadangan \"(.+)\"…$").matchEntire(text)?.let {
            return "Opening backup \"${it.groupValues[1]}\"…"
        }
        Regex("^Kata sandi salah atau cadangan \"(.+)\" rusak — daftar tidak berubah\\.$")
            .matchEntire(text)?.let {
                return "Wrong password or backup \"${it.groupValues[1]}\" is damaged — list unchanged."
            }
        Regex("^Pulihkan cadangan( \"(.+)\")? dibatalkan — daftar tidak berubah\\.$")
            .matchEntire(text)?.let {
                val name = it.groupValues[2]
                return if (name.isEmpty()) {
                    "Restore backup cancelled — list unchanged."
                } else {
                    "Restore backup \"$name\" cancelled — list unchanged."
                }
            }
        Regex("^Cadangan \"(.+)\" berisi (\\d+) konfig — pilih Gabung atau Timpa Semua\\.$")
            .matchEntire(text)?.let {
                return "Backup \"${it.groupValues[1]}\" contains ${it.groupValues[2]} configs — choose Merge or Replace All."
            }
        Regex("^Cadangan( \"(.+)\")? dipulihkan: daftar diganti (\\d+) konfig(, aktif \"(.+)\")?\\.$")
            .matchEntire(text)?.let {
                val name = it.groupValues[2]
                val active = it.groupValues[4]
                return "Backup" +
                    (if (name.isEmpty()) "" else " \"$name\"") +
                    " restored: list replaced with ${it.groupValues[3]} configs" +
                    (if (active.isEmpty()) "" else ", active \"$active\"") +
                    "."
            }
        Regex("^Cadangan( \"(.+)\")? digabung: (\\d+) konfig ditambahkan, (\\d+) duplikat dilewati — daftar sekarang (\\d+) konfig\\.$")
            .matchEntire(text)?.let {
                val name = it.groupValues[2]
                return "Backup" +
                    (if (name.isEmpty()) "" else " \"$name\"") +
                    " merged: ${it.groupValues[3]} configs added, ${it.groupValues[4]} duplicates skipped — list now has ${it.groupValues[5]} configs."
            }
        Regex("^Konfig manual \"(.+)\" \\((.+)\\) ditambahkan ke daftar server( dan jadi aktif)?$")
            .matchEntire(text)?.let {
                return "Manual config \"${it.groupValues[1]}\" (${it.groupValues[2]}) added to the server list" +
                    if (it.groupValues[3].isEmpty()) "" else " and made active"
            }
        Regex("^Konfig \"(.+)\" \\((.+)\\) diperbarui( dan jadi aktif| dan berhenti jadi aktif — pilih konfig aktif di Daftar Server)?$")
            .matchEntire(text)?.let {
                val tail = when (it.groupValues[3]) {
                    " dan jadi aktif" -> " and made active"
                    "" -> ""
                    else -> " and stopped being active — pick an active config in the Server List"
                }
                return "Config \"${it.groupValues[1]}\" (${it.groupValues[2]}) updated$tail"
            }
        Regex("^Konfig \"(.+)\" dihapus(.*)$", RegexOption.DOT_MATCHES_ALL)
            .matchEntire(text)?.let {
                var tail = it.groupValues[2]
                tail = tail
                    .replace(
                        " — karena yang dihapus konfig aktif, konfig aktif sekarang \"",
                        " — because the deleted one was the active config, the active config is now \""
                    )
                    .replace("\" (entri pertama daftar)",
                        "\" (first entry in the list)")
                    .replace(
                        ". ⚠ Konfig itu sudah kedaluwarsa dan tidak bisa CONNECT",
                        ". ⚠ That config has expired and cannot CONNECT"
                    )
                    .replace(
                        " — belum ada konfig aktif, pilih di Daftar Server",
                        " — no active config yet, pick one in the Server List"
                    )
                return "Config \"${it.groupValues[1]}\" deleted$tail"
            }
        Regex("^Ping Semua Server: mengecek (\\d+) server \\(ping host\\)\\.\\.\\.$")
            .matchEntire(text)?.let {
                return "Ping All Servers: checking ${it.groupValues[1]} servers (host ping)..."
            }
        Regex("^Ping Semua Server selesai • tercepat: (.+) \\((\\d+)ms\\) — ping host, bukan kecepatan tunnel$")
            .matchEntire(text)?.let {
                return "Ping All Servers done • fastest: ${it.groupValues[1]} (${it.groupValues[2]}ms) — host ping, not tunnel speed"
            }
        if (text.startsWith("Berhasil: ")) {
            // Headline impor gabungan: fragmen diterjemahkan,
            // nama konfig/mode dipertahankan.
            return text
                .replace("Berhasil: ", "Success: ")
                .replace(Regex("(\\d+) konfig diimpor")) {
                    "${it.groupValues[1]} configs imported"
                }
                .replace(Regex(", (\\d+) gagal dibaca")) {
                    ", ${it.groupValues[1]} failed to read"
                }
                .replace(" — yang aktif \"", " — active \"")
                .replace("diperbarui — jumlah daftar tetap ",
                    "updated — list size unchanged ")
                .replace(", tidak ditambah baru",
                    ", not added as new")
                .replace(Regex("diperbarui \\(daftar sekarang (\\d+)\\)")) {
                    "updated (list now ${it.groupValues[1]})"
                }
                .replace(
                    Regex("ditambahkan sebagai konfig baru dan jadi aktif \\(daftar sekarang (\\d+)\\)")
                ) {
                    "added as a new config and made active (list now ${it.groupValues[1]})"
                }
                .replace("\nKonfig tambahan dari sumber yang sama: ",
                    "\nExtra configs from the same source: ")
                .replace(Regex("(\\d+) ditambahkan baru")) {
                    "${it.groupValues[1]} added as new"
                }
                .replace(Regex("(\\d+) memperbarui entri lama")) {
                    "${it.groupValues[1]} updated old entries"
                }
                .replace(
                    Regex("(\\d+) duplikat dalam impor yang sama dilewati")
                ) {
                    "${it.groupValues[1]} duplicates in the same import skipped"
                }
        }
        return text
    }

    internal val EN_BASE_ENTRIES: List<Pair<String, String>> = listOf(
        "Ping berkala lewat tunnel; hasil di log Home, perubahan langsung berlaku." to "Periodic ping through the tunnel; results in the Home log, changes apply immediately.",
        "Konfig sudah ada" to "Config already exists",
        "Akun/server konfig ini sama dengan yang sudah ada di daftar. Perbarui yang lama, atau tambah sebagai konfig baru?" to "This config's account/server matches one already in the list. Update the old one, or add it as a new config?",
        "Tambah Baru" to "Add as New",
        "Perbarui Lama" to "Update Old",
        "Baca detail ▾" to "Read detail ▾",
        "Tutup detail ▴" to "Close detail ▴",
        "Konfig terenkripsi: ON (Android Keystore)." to "Encrypted config: ON (Android Keystore).",
        "Rentang 10–10000 baris, 1–8760 jam." to "Range 10–10000 lines, 1–8760 hours.",
        "Daftar Server" to "Server List",
        "Ping Semua" to "Ping All",
        "Ping berjalan..." to "Pinging...",
        "Link konfig, link langganan https, akun, atau JSON." to "Config link, https subscription link, account, or JSON.",
        "⚠ File tersegel tidak terbaca — minta ekspor terbuka JSON/URI, atau isi manual." to "⚠ Sealed files cannot be read — ask for an open JSON/URI export, or enter it manually.",
        "Ketuk baris = jadikan aktif. Ping Semua = ping host tiap server, bukan kecepatan tunnel." to "Tap a row to make it active. Ping All pings each server host, not tunnel speed.",
        "Buat Konfig Baru" to "New Config",
        "Tempel Link/Akun" to "Paste Link/Account",
        "Impor Konfig" to "Import Config",
        "Buka menu" to "Open menu",
        "Pilih file .lwk / JSON / .ovpn" to "Pick a .lwk / JSON / .ovpn file",
        "Konfig aktif → file .lwk" to "Active config → .lwk file",
        "Tempel • Daftar • Ping" to "Paste • List • Ping",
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
        "Tes DNS Aman (DoH)" to "Secure DNS Test (DoH)",
        "Google · Cloudflare via tunnel" to
            "Google · Cloudflare via tunnel",
        "Channel ditolak sesi ini" to
            "Channels rejected this session",
        "UDP 443 / QUIC dibuang sesi ini" to
            "UDP 443 / QUIC dropped this session",
        "UDP 443 / QUIC ditolak cepat sesi ini" to
            "UDP 443 / QUIC fast-rejected this session",
        "TCP IPv6 ditolak cepat sesi ini" to
            "TCP IPv6 fast-rejected this session",
        "Jalur SSH memakai IPv4" to
            "SSH path uses IPv4",
        "Chrome memakai IPv4" to
            "Chrome uses IPv4",
        "Tolak TCP IPv6 cepat" to
            "Fast-reject TCP IPv6",
        "Tolak QUIC cepat bila UDP tidak tersedia" to
            "Fast-reject QUIC when UDP is unavailable",
        "Selalu" to "Always",
        "Server tanpa UDPGW: Chrome jatuh ke TCP" to
            "Server without UDPGW: Chrome falls " +
            "back to TCP",
        "Tes HTTPS via tunnel" to
            "HTTPS Test via tunnel",
        "TCP 443 beberapa host, OK/reset + ms" to
            "TCP 443 several hosts, OK/reset + ms",
        "Sejak CONNECTED" to "Since CONNECTED",
        "Chrome tidak bisa buka, app lain jalan" to
            "Chrome cannot load, other apps work",
        "Hotspot Lokal" to "Local Hotspot",
        "Bersihkan Cache Aplikasi" to "Clear App Cache",
        "Ping Host" to "Ping Host",
        "Tempel • Impor • Ekspor • Daftar Server" to "Paste • Import • Export • Server List",
        "Ping 1 host • hasil ms" to "Ping 1 host • result in ms",
        "IP publik + provider saat ini" to "Current public IP + provider",
        "Query DNS nyata • OK/gagal + ms" to "Real DNS query • OK/fail + ms",
        "SSID + password jaringan lokal" to "Local network SSID + password",
        "Mengukur ping ICMP ke host server konfig aktif (atau 1.1.1.1 bila belum ada konfig). Hasilnya waktu tempuh dalam ms." to "Measures ICMP ping to the active config's server host (or 1.1.1.1 if there is no config yet). The result is round-trip time in ms.",
        "Menampilkan IP publik + provider yang terlihat internet saat ini — lewat tunnel bila terhubung, jaringan asli bila tidak." to "Shows the public IP + provider the internet currently sees — via the tunnel when connected, the real network when not.",
        "Mengirim query DNS nyata ke server DNS. Hasilnya OK/gagal + waktu jawab dalam ms." to "Sends a real DNS query to the DNS server. The result is OK/fail + response time in ms.",
        "Hotspot lokal saja: perangkat lain bisa terhubung ke SSID ini, tapi internet & tunnel TIDAK dibagikan." to "Local hotspot only: other devices can join this SSID, but internet & tunnel are NOT shared.",
        "Menghapus cache aplikasi Luwaklieuk ini saja. Hasilnya berapa KB yang dibebaskan." to "Clears only this Luwaklieuk app's cache. The result is how many KB were freed.",
        "Belum dijalankan — ketuk tombol di bawah." to "Not run yet — tap the button below.",
        "Berjalan…" to "Running…",
        "Jalankan" to "Run",
        "Jalankan Lagi" to "Run Again",
        "Nyalakan Hotspot Lokal" to "Turn On Local Hotspot",
        "Matikan Hotspot Lokal" to "Turn Off Local Hotspot",
        "Lihat Semua Utilitas" to "See All Utilities",
        "TENTANG" to "ABOUT",
        "Panduan Token & Proxy" to "Token & Proxy Guide",
        "Kritik & Saran" to "Feedback",
        "Lisensi & Tentang" to "Licenses & About",
        "Buat Manual" to "Create Manually",
        "Tempel Link / Akun / JSON" to "Paste Link / Account / JSON",
        "Tempel link/akun/JSON di sini" to "Paste link/account/JSON here",
        "Impor" to "Import",
        "Impor File" to "Import File",
        "Hanya konfig aktif." to "Active config only.",
        "Format: .lwk · JSON · link URI · .ovpn · QR" to "Formats: .lwk · JSON · URI link · .ovpn · QR",
        "Batal" to "Cancel",
        "Hapus" to "Delete",
        "Hapus konfig?" to "Delete config?",
        "Ke Beranda — CONNECT" to "Go to Home — CONNECT",
        "Aktif" to "Active",
        "Tercepat" to "Fastest",
        "Ping host (ICMP) ke tiap server — bukan kecepatan tunnel." to "Host ping (ICMP) to each server — not tunnel speed.",
        ".lwk • JSON terbuka • link URI • .ovpn" to ".lwk • open JSON • URI link • .ovpn",
        "Belum ada konfig — impor file atau buat manual di atas." to "No config yet — import a file or create one manually above.",
        "Ekspor Log (.txt)" to "Export Log (.txt)",
        "Belum ada log" to "No log yet",
        "Belum ada notifikasi" to "No notifications yet",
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
        "Bawaan" to "Defaults",
        "Manual" to "Manual",
        "Tes Koneksi" to "Test Connection",
        "Validasi isian + ping host server." to "Validates fields + pings the server host.",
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
        // 0.1.97 selaras mock Pengaturan persis.
        "Interval (dtk)" to "Interval (sec)",
        "Batas waktu (dtk)" to "Timeout (sec)",
        "Ambang gagal (kali)" to "Failure threshold (times)",
        "Jeda coba ulang (dtk)" to "Retry delay (sec)",
        "Tampilkan laporan di log" to "Show report in log",
        "Simpan Auto Ping" to "Save Auto Ping",
        "Hapus lebih tua (jam)" to "Delete older than (hours)",
        "Ping berkala lewat tunnel, hasil tampil di log Home. Berlaku langsung walau terhubung." to "Periodic ping through the tunnel, results in the Home log. Applies immediately even while connected.",
        "Ping berkala, hasil di log. Koneksi tidak disentuh walau ping gagal." to "Periodic ping, results in the log. The connection is untouched even if ping fails.",
        "Gagal mencapai ambang berturut-turut \u2192 sambung ulang tunnel otomatis." to "Failing up to the threshold in a row \u2192 reconnects the tunnel automatically.",
        "Seperti Reset, plus coba ulang berkala bila sambung ulangnya gagal." to "Like Reset, plus periodic retries if the reconnect itself fails.",
        "Konfig terenkripsi: ON — daftar server tersimpan terenkripsi (Android Keystore), kata sandi/UUID tidak polos." to "Encrypted config: ON — server list is stored encrypted (Android Keystore), passwords/UUIDs are not plain.",
        "Widget: tekan lama layar utama > Widget > Luwaklieuk — tombol CONNECT/DISCONNECT cepat + status." to "Widget: long-press the home screen > Widget > Luwaklieuk — quick CONNECT/DISCONNECT button + status.",
        "tersimpan" to "stored",
        "Baris lama terhapus sendiri sesuai batas. Mati = maks 1000 baris." to "Old lines delete themselves per the limits. Off = max 1000 lines.",
        "Rentang 10–10000 baris · 1–8760 jam (24 = log kemarin terhapus)." to "Range 10–10000 lines · 1–8760 hours (24 = yesterday's log is deleted).",
        "Ekspor Terkunci" to "Locked Export",
        "Ekspor Polos (tanpa kunci, kredensial terbaca)" to "Plain Export (no lock, credentials readable)",
        "Kata sandi" to "Password",
        // Batch 3 point 19: label Indonesia baru
        // (dulu "Username"/"Obfs Password" tampil apa
        // adanya di English juga).
        "Nama pengguna" to "Username",
        "Kata sandi Obfs" to "Obfs Password",
        "KATA SANDI KUNCI (OPSIONAL)" to "LOCK PASSWORD (OPTIONAL)",
        "Nama file .lwk" to ".lwk file name",
        "File: " to "File: ",
        "Ketuk judul untuk membuka isi. Semua penjelasan lama tetap lengkap di dalam lipatan." to "Tap a title to open it. All previous explanations remain complete inside the folds.",
        "Kirim lewat aplikasi email perangkatmu; teks sudah terisi, kamu tetap menekan kirim di sana." to "Send via your device email app; the text is prefilled, you still press send there.",
        "Kosong = tanpa batas. Lewat waktu, konfig tidak bisa connect." to "Empty = no limit. After that time, the config cannot connect.",
        "⚠ Private hanya terkunci bila pakai kata sandi. Tanpa kata sandi, semua isi file terbaca." to "⚠ Private is only locked when a password is used. Without a password, the whole file is readable.",
        "Min. 8 karakter (12+ / frasa lebih aman). Ketuk mata untuk lihat isi. Kosong = tanpa kunci." to "Min. 8 characters (12+ / a phrase is safer). Tap the eye to see it. Empty = no lock.",
        "Ekspor .lwk (tanpa kata sandi)" to "Export .lwk (no password)",
        "File .lwk, bisa diimpor balik." to ".lwk file, can be imported back.",
        "Ekspor Terkunci (kata sandi)" to "Locked Export (password)",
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
        "Bahasa: English (parsial)" to "Language: English (partial)",
        "Indonesia" to "Indonesian",
        "English (parsial)" to "English (partial)",
        "Ping semua server berjalan..." to "Pinging all servers...",
        "Pakai yang tercepat" to "Use the fastest",
        // --- Perluasan bertahap: header/dialog/drawer ---
        "Konfig" to "Config",
        "Utilitas" to "Utilities",
        "Pengaturan Auto Ping" to "Auto Ping Settings",
        "Edit Konfig Aktif" to "Edit Active Config",
        "Edit Konfig" to "Edit Config",
        "Buat Konfig Manual" to "Create Config Manually",
        "Kembali ke Beranda" to "Back to Home",
        "Kembali" to "Back",
        "Ekspor konfig?" to "Export config?",
        "File .lwk hasil ekspor berisi kredensial (password/UUID/private key) apa adanya. Simpan dan bagikan hanya ke orang yang kamu percaya. Lanjut?" to "The exported .lwk file contains credentials (password/UUID/private key) as-is. Store and share it only with people you trust. Continue?",
        "Lanjut ekspor" to "Continue export",
        "Konfig terkunci" to "Locked config",
        "File ini terkunci kata sandi. Masukkan kata sandi dari pembuat konfig." to "This file is password-locked. Enter the password from the config creator.",
        "Buka" to "Open",
        "akan dihapus dari daftar server." to "will be deleted from the server list.",
        "Tutup pesan" to "Close message",
        "Hapus dari favorit" to "Remove from favorites",
        "Jadikan favorit" to "Add to favorites",
        "Edit konfig" to "Edit config",
        "Hapus konfig" to "Delete config",
        "Tempel satu atau banyak baris sekaligus: vmess://, vless://, trojan://, ss://, ssh://, hysteria2://, akun UDP host:1-65535@username:password, subscription Base64, JSON terbuka, atau JSON Xray mentah. Semua yang terbaca masuk Daftar Server, yang pertama jadi aktif. File native tersegel tidak terbaca isinya — minta ekspor terbuka JSON/URI atau isi manual." to "Paste one or many lines at once: vmess://, vless://, trojan://, ss://, ssh://, hysteria2://, UDP account host:1-65535@username:password, Base64 subscription, open JSON, or raw Xray JSON. Everything readable goes into the Server List, the first becomes active. Sealed native files cannot be read — ask for an open JSON/URI export or enter it manually.",
        "Buka daftar • pilih konfig aktif" to "Open list • choose active config",
        "Jalankan ping host • tandai tercepat" to "Run host ping • mark fastest",
        "Nonaktif" to "Off",
        "Agresif" to "Aggressive",
        // --- Home ---
        "PANEL LOG MINI" to "MINI LOG PANEL",
        "Panel log mini, tekan lama lalu geser untuk menyembunyikan" to "Mini log panel, long-press then swipe to hide",
        "TERAKHIR" to "LAST",
        "terakhir" to "last",
        "LOG LENGKAP" to "FULL LOG",
        "Ketuk area log untuk perbesar \u2922" to "Tap log area to enlarge \u2922",
        "Tutup log lengkap" to "Close full log",
        "Jumlah tampil:" to "Show count:",
        "Trafik" to "Traffic",
        "↓ Download (emas) · ↑ Upload (merah)" to "↓ Download (gold) · ↑ Upload (red)",
        "MENGHUBUNGKAN..." to "CONNECTING...",
        "MEMUTUS..." to "DISCONNECTING...",
        "Ketuk untuk putuskan" to "Tap to disconnect",
        "Ketuk untuk membatalkan" to "Tap to cancel",
        "Memutus koneksi..." to "Disconnecting...",
        "Ketuk untuk connect" to "Tap to connect",
        "Protokol V2Ray:" to "V2Ray Protocol:",
        "Transport:" to "Transport:",
        "Edit konfig aktif" to "Edit active config",
        "↻ Refresh IP" to "↻ Refresh IP",
        "↻ Mengecek…" to "↻ Checking…",
        // --- Panduan (judul; isi panjang menyusul) ---
        "Metode Gabungan" to "Combined Methods",
        "Token server" to "Server tokens",
        "Token per-protokol" to "Per-protocol tokens",
        "Token proxy & SNI" to "Proxy & SNI tokens",
        "Token request" to "Request tokens",
        "Token belum didukung" to "Unsupported tokens",
        "Pecah kiriman (split/delay)" to "Split sending (split/delay)",
        "Rotasi varian" to "Variant rotation",
        "Format remote proxy" to "Remote proxy format",
        "Engine proxy SSH" to "SSH proxy engine",
        "SlowDNS resolver" to "SlowDNS resolver",
        "Batas jujur metode" to "Honest method limits",
        " • didukung" to " • supported",
        " • belum" to " • not yet",
        // --- Kritik & Saran ---
        "Kritik" to "Criticism",
        "Saran" to "Suggestion",
        "Laporan Bug" to "Bug Report",
        "Buka Aplikasi Email" to "Open Email App",
        "Sampaikan kritik, saran, atau laporan bug ke pengembang lewat email. Form ini membuka aplikasi email perangkatmu dengan teks yang sudah terisi." to "Send criticism, suggestions, or bug reports to the developer by email. This form opens your device email app with the text pre-filled.",
        "Ringkasan singkat, mis. CONNECT gagal di mode SSH TLS" to "Short summary, e.g. CONNECT fails in SSH TLS mode",
        "Ceritakan kritik/saranmu, atau untuk bug: langkahnya, yang terjadi, dan yang diharapkan." to "Describe your feedback, or for a bug: the steps, what happened, and what you expected.",
        // --- Ekspor ---
        "TEKS PROMO (HTML)" to "PROMO TEXT (HTML)",
        "PESAN KONFIG" to "CONFIG MESSAGE",
        "BANNER PROMOSI" to "PROMOTION BANNER",
        "Ketuk logo untuk mengedit banner promosi" to "Tap the logo to edit the promotion banner",
        "Ketuk banner untuk mengedit banner promosi" to "Tap the banner to edit the promotion banner",
        "JALUR\nTERPILIH" to "SELECTED\nPATH",
        "JALUR TERPILIH" to "SELECTED PATH",
        "mesin belum tersedia" to "engine not available yet",
        "plugin belum didukung" to "plugin not supported yet",
        "Profil .ovpn" to ".ovpn profile",
        "MODE" to "MODE",
        "Pilih mode tunneling" to "Choose tunneling mode",
        "PILIH MODE TUNNELING" to "CHOOSE TUNNELING MODE",
        "⚠ Sudah kedaluwarsa" to "⚠ Expired",
        "Salin" to "Copy",
        "Ekspor" to "Export",
        "SSH langsung ke server" to "SSH straight to server",
        "SSH lewat WebSocket" to "SSH over WebSocket",
        "SSH + TLS, SNI bug host" to "SSH + TLS, SNI bug host",
        "SSH + payload HTTP" to "SSH + HTTP payload",
        "VMess/VLESS/Trojan dll" to "VMess/VLESS/Trojan etc",
        "Mesin belum tersedia" to "Engine not available yet",
        "SSH lewat DNS lambat" to "SSH over slow DNS",
        "Proxy Shadowsocks" to "Shadowsocks proxy",
        "VPN WireGuard cepat" to "Fast WireGuard VPN",
        "UDP cepat Hysteria2" to "Fast Hysteria2 UDP",
        "Belum ada konfig aktif — impor atau buat konfig dulu, pesan promonya tampil di sini." to "No active config yet — import or create one first, its promo message shows here.",
        "Konfig aktif tidak punya teks promo. Pembuat konfig bisa mengisinya di Ekspor Konfig." to "The active config has no promo text. The config maker can fill it in Export Config.",
        "Konfig kedaluwarsa — CONNECT ditolak, hubungi pembuat konfig." to "Config expired — CONNECT is rejected, contact the config maker.",
        "MASA BERLAKU (WIB)" to "EXPIRY (WIB)",
        "TAMPIL / PRIVATE" to "VISIBLE / PRIVATE",
        "KATA SANDI KUNCI" to "LOCK PASSWORD",
        "Tgl" to "Day",
        "Bln" to "Mon",
        "Tahun" to "Year",
        "Jam" to "Hour",
        "Mnt" to "Min",
        "Tampil" to "Visible",
        "Nama server" to "Server name",
        "Teks promo" to "Promo text",
        // Point 20: helper promo HTML persis sanitizer.
        "Didukung: <b>/<strong> tebal, <i>/<em> miring, <u> garis bawah, <br> baris baru, </p>/</div> akhir paragraf, <li> daftar, dan warna <font color=\"…\"> atau <span style=\"color:…\"> berupa #RRGGBB, #RGB, nama warna Inggris umum (mis. red, gold, cyan), atau rgb(255,0,0)." to "Supported: <b>/<strong> bold, <i>/<em> italic, <u> underline, <br> line break, </p>/</div> paragraph end, <li> list item, and color via <font color=\"…\"> or <span style=\"color:…\"> as #RRGGBB, #RGB, a common English color name (e.g. red, gold, cyan), or rgb(255,0,0).",
        "Dibuang demi keamanan: gambar (termasuk teks alt), <script>/<style> beserta isinya. Tautan tidak bisa diklik — teksnya tetap tampil, alamatnya dibuang. Ukuran/jenis font dan warna latar tidak dipakai. Tag lain dibuang, teks di dalamnya tetap tampil." to "Removed for safety: images (including alt text), <script>/<style> with their contents. Links are not clickable — their text still shows, the address is removed. Font size/family and background color are not used. Other tags are removed, the text inside them still shows.",
        "Di Beranda kartu banner membesar otomatis mengikuti isi teks ini dan teksnya bisa disalin dengan tekan lama." to "On Home, the banner card grows automatically to fit this text and the text can be copied with a long press.",
        "⚠ Pratinjau kosong — teks promo hanya berisi tag/gambar/script yang dibuang, jadi banner di Beranda tidak menampilkan teks promo. Tambahkan teks biasa di luar tag." to "⚠ Empty preview — the promo text only contains tags/images/scripts that are removed, so the Home banner shows no promo text. Add plain text outside the tags.",
        "Teks promo konfig ini tidak punya teks yang bisa ditampilkan — hanya tag/gambar/script yang dibuang demi keamanan." to "This config's promo text has no displayable text — only tags/images/scripts that are removed for safety.",
        "gulir" to "scroll",
        "Masa berlaku" to "Expiry",
        "Kosongkan semua = tanpa masa berlaku. Zona otomatis Asia/Jakarta (WIB); lewat waktu itu konfig tidak bisa connect." to "Leave all empty = no expiry. Zone is automatically Asia/Jakarta (WIB); after that time the config cannot connect.",
        "Private terkunci kata sandi di file; Tampil bisa dibaca pembeli. Field teknis lain selalu Private." to "Private is password-locked in the file; Visible can be read by the buyer. Other technical fields are always Private.",
        // --- Editor konfig: label & placeholder ---
        "Mode Tunneling" to "Tunneling Mode",
        "Akun SSH — bagian inti" to "SSH Account — core",
        "Protokol V2Ray" to "V2Ray Protocol",
        "JSON Xray Mentah (opsional)" to "Raw Xray JSON (optional)",
        "Lanjutan" to "Advanced",
        "Di bawah field inti: metode gabungan, proxy, DNS" to "Below the core fields: combined methods, proxy, DNS",
        "Tes Koneksi (validasi + ping host)" to "Test Connection (validation + host ping)",
        "Tes berjalan…" to "Testing…",
        "Nama bebas untuk daftar server." to "Any name for the server list.",
        "Host/IP server tujuan." to "Destination server host/IP.",
        "Angka 1–65535." to "Number 1–65535.",
        "Username akun SSH dari penyedia server." to "SSH account username from your provider.",
        "Kata sandi akun SSH yang sama." to "Password for the same SSH account.",
        "Kosong = otomatis pakai server host." to "Empty = use the server host automatically.",
        "Metode gabungan, proxy, DNS — buka hanya bila perlu" to "Combined methods, proxy, DNS — open only if needed",
        "Buka ▼" to "Open ▼",
        "Tutup ▲" to "Close ▲",
        "Nama Konfig" to "Config Name",
        "Alamat Server SSH (info akun)" to "SSH Server Address (account info)",
        "Alamat Server (Host)" to "Server Address (Host)",
        "Port Server" to "Server Port",
        "Custom IP (opsional, mode SSH)" to "Custom IP (optional, SSH mode)",
        "DNS Server 2 (opsional, IP)" to "DNS Server 2 (optional, IP)",
        "Nama Pengguna (Username)" to "Username",
        "Kata Sandi (Password)" to "Password",
        "Alamat Proxy (host, opsional)" to "Proxy Address (host, optional)",
        "Proxy Host (opsional)" to "Proxy Host (optional)",
        "Nama pengguna Proxy (opsional)" to "Proxy Username (optional)",
        "SNI / Bug Host (opsional)" to "SNI / Bug Host (optional)",
        "SNI (opsional)" to "SNI (optional)",
        "Jadikan konfig aktif" to "Make config active",
        "Konfig ini sedang aktif — tetap aktif setelah disimpan." to "This config is currently active — it stays active after saving.",
        "Insecure (tidak aman)" to "Insecure (unsafe)",
        "Lewati verifikasi sertifikat. Hanya untuk server sertifikat self-signed." to "Skip certificate verification. Only for self-signed certificate servers.",
        "allowInsecure (tidak aman)" to "allowInsecure (unsafe)",
        "Method lain (tulis manual bila perlu)" to "Other method (type manually if needed)",
        "Plugin SIP003 (tidak didukung — kosongkan)" to "SIP003 Plugin (unsupported — leave empty)",
        "Profil .ovpn (paste / edit)" to ".ovpn Profile (paste / edit)",
        "Username (auth-user-pass, opsional)" to "Username (auth-user-pass, optional)",
        "Password (auth-user-pass, opsional)" to "Password (auth-user-pass, optional)",
        "Port Hopping Range (opsional)" to "Port Hopping Range (optional)",
        "Pin SHA256 Sertifikat (opsional)" to "Certificate SHA256 Pin (optional)",
        "Kunci Publik DNSTT (64 hex)" to "DNSTT Public Key (64 hex)",
        "Payload (opsional)" to "Payload (optional)",
        "Path (opsional)" to "Path (optional)",
        "Host Header (opsional)" to "Host Header (optional)",
        "Flow (opsional)" to "Flow (optional)",
        "Short ID (opsional)" to "Short ID (optional)",
        "gRPC Service Name (opsional)" to "gRPC Service Name (optional)",
        "Nama pengguna (opsional)" to "Username (optional)",
        "Kata sandi (opsional)" to "Password (optional)",
        "Preshared Key (opsional)" to "Preshared Key (optional)",
        "MTU (kosong = 1420)" to "MTU (empty = 1420)",
        "Address lokal (CIDR, kosong = 10.0.0.2/32)" to "Local Address (CIDR, empty = 10.0.0.2/32)",
        "Allowed IPs peer (kosong = 0.0.0.0/0)" to "Peer Allowed IPs (empty = 0.0.0.0/0)",
        "Obfs Password (wajib bila obfs dipilih)" to "Obfs Password (required if obfs is selected)",
        "Host UDPGW (di server)" to "UDPGW Host (on server)",
        "UDP lewat SSH — UDPGW/BadVPN (opsional)" to "UDP over SSH — UDPGW/BadVPN (optional)",
        "mis. SG-01 SSH WS" to "e.g. SG-01 SSH WS",
        "mis. sg1.example.com atau IP" to "e.g. sg1.example.com or IP",
        "kosong = auto" to "empty = auto",
        "kosong = pakai server host" to "empty = use server host",
        "mis. 20000-30000, kosong = port tunggal" to "e.g. 20000-30000, empty = single port",
        "kosong = tanpa pinning" to "empty = no pinning",
        "mis. t.example.com" to "e.g. t.example.com",
        "64 karakter hex dari server DNSTT" to "64 hex characters from the DNSTT server",
        "obfs-local / v2ray-plugin tidak bisa dipakai" to "obfs-local / v2ray-plugin cannot be used",
        "Sembunyikan" to "Hide",
        "Lihat" to "Show",
        // --- Pengaturan / keamanan / log / auto ping ---
        "Tunnel putus tak terduga: internet diblokir, bukan bocor tanpa VPN, sampai tersambung lagi atau kamu DISCONNECT." to "Unexpected tunnel drop: internet is blocked, not leaked without VPN, until reconnected or you DISCONNECT.",
        "Tunnel putus / ping gagal beruntun: sambung ulang sendiri (maks 5 kali berturut-turut)." to "Tunnel drop / repeated ping failures: reconnects by itself (max 5 times in a row).",
        "Ping berkala lewat tunnel selama terhubung supaya koneksi tidak tidur. Metode/interval diatur di Auto Ping." to "Periodic ping through the tunnel while connected so the connection does not sleep. Method/interval are set in Auto Ping.",
        "Konfig terenkripsi: ON — daftar server tersimpan terenkripsi (kunci Android Keystore), password/UUID tidak polos." to "Encrypted config: ON — server list is stored encrypted (Android Keystore key), passwords/UUIDs are not plain.",
        "Konfig terenkripsi: belum aktif — enkripsi Keystore tidak tersedia di perangkat ini, konfig tetap tersimpan lokal seperti sebelumnya." to "Encrypted config: not active yet — Keystore encryption is unavailable on this device, configs stay stored locally as before.",
        "Belum ada fingerprint tersimpan. Muncul sesudah CONNECT SSH pertama berhasil melewati pemeriksaan host key." to "No fingerprint stored yet. It appears after the first SSH CONNECT passes the host key check.",
        "Belum ada sesi terhubung tercatat. Riwayat muncul sesudah CONNECT berhasil lalu berakhir." to "No connected session recorded yet. History appears after a successful CONNECT ends.",
        "Widget: tekan lama layar utama HP > Widget > Luwaklieuk untuk tombol CONNECT/DISCONNECT cepat beserta statusnya." to "Widget: long-press the phone home screen > Widget > Luwaklieuk for a quick CONNECT/DISCONNECT button with its status.",
        "Reset fingerprint host key?" to "Reset host key fingerprint?",
        "Reset Fingerprint" to "Reset Fingerprint",
        "Pertama tersimpan:" to "First stored:",
        "tidak tercatat" to "not recorded",
        "Baris log lama terhapus sendiri sesuai batas di bawah. Mati = simpan maksimal 1000 baris saja." to "Old log lines delete themselves per the limits below. Off = keep at most 1000 lines only.",
        "Isi sendiri, contoh 100 / 500 / 1000. Rentang 10–10000 baris." to "Fill in yourself, e.g. 100 / 500 / 1000. Range 10–10000 lines.",
        "Isi sendiri, contoh 24 = log kemarin terhapus. Rentang 1–8760 jam." to "Fill in yourself, e.g. 24 = yesterday's log is deleted. Range 1–8760 hours.",
        "Ping berkala lewat tunnel selama terhubung. Hasilnya tampil di log Home. Perubahan langsung berlaku walau sedang terhubung." to "Periodic ping through the tunnel while connected. Results show in the Home log. Changes apply immediately even while connected.",
        "Tidak ada ping otomatis. Tunnel dibiarkan apa adanya." to "No automatic ping. The tunnel is left as-is.",
        "Ping berkala lewat tunnel, hasil tampil di log. Koneksi tidak disentuh walau ping gagal." to "Periodic ping through the tunnel, results in the log. The connection is untouched even if ping fails.",
        "Ping berkala; gagal mencapai ambang berturut-turut menyambung ulang tunnel otomatis." to "Periodic ping; reaching the consecutive-failure threshold reconnects the tunnel automatically.",
        "Seperti Reset, plus coba ulang berkala bila sambung ulangnya sendiri gagal, sampai batas percobaan." to "Like Reset, plus periodic retries if the reconnect itself fails, up to the attempt limit.",
        "Nilai bawaan dimuat — ketuk Simpan untuk menerapkannya." to "Defaults loaded — tap Save to apply them.",
        // --- Utilitas / pemilih aplikasi ---
        "TES JARINGAN" to "NETWORK TESTS",
        "Per-app VPN: ON — ketuk untuk OFF" to "Per-app VPN: ON — tap for OFF",
        "Per-app VPN: OFF — ketuk untuk ON" to "Per-app VPN: OFF — tap for ON",
        "Hotspot Lokal: ON — ketuk untuk OFF" to "Local Hotspot: ON — tap for OFF",
        "Hotspot Lokal: OFF — ketuk untuk ON" to "Local Hotspot: OFF — tap for ON",
        "Bersihkan Cache Aplikasi Ini" to "Clear This App's Cache",
        "Hanya aplikasi yang dicentang yang lewat VPN saat Per-app VPN ON. Kosong = semua aplikasi lewat VPN." to "Only checked apps use the VPN while Per-app VPN is ON. Empty = all apps use the VPN.",
        "Per-app VPN: OFF — daftar di bawah diabaikan" to "Per-app VPN: OFF — list below is ignored",
        "PER-APP VPN" to "PER-APP VPN",
        "HOTSPOT LOKAL" to "LOCAL HOTSPOT",
        "CACHE" to "CACHE",
        "Hanya aplikasi terpilih lewat VPN." to "Only selected apps use the VPN.",
        "OFF — daftar diabaikan, semua lewat VPN." to "OFF — list ignored, all apps use the VPN.",
        "Ketuk untuk ubah daftar." to "Tap to change the list.",
        "⚠ Belum ada aplikasi dipilih — semua aplikasi lewat VPN." to "⚠ No app selected yet — all apps use the VPN.",
        "ICMP ke host aktif / 1.1.1.1." to "ICMP to active host / 1.1.1.1.",
        "IP + provider terlihat kini." to "IP + provider visible now.",
        "Query DNS nyata: OK/gagal + ms." to "Real DNS query: OK/fail + ms.",
        "Cek" to "Check",
        "Internet & tunnel TIDAK dibagikan." to "Internet & tunnel are NOT shared.",
        "Bersihkan Cache" to "Clear Cache",
        "Cache Luwaklieuk saja, hasil KB." to "Luwaklieuk cache only, result in KB.",
        "Bersihkan" to "Clear",
        "Hanya yang dicentang lewat VPN saat ON. Kosong = semua aplikasi lewat VPN." to "Only checked apps use the VPN while ON. Empty = all apps use the VPN.",
        "Daftar di bawah dipakai saat ON." to "The list below is used while ON.",
        "OFF — daftar di bawah diabaikan." to "OFF — the list below is ignored.",
        "aplikasi dipilih" to "apps selected",
        "Pilih mode, lalu centang aplikasi. Berlaku CONNECT berikutnya." to "Pick a mode, then check apps. Applies on next CONNECT.",
        "Mode Per-app VPN" to "Per-app VPN mode",
        "Semua aplikasi" to "All apps",
        "Semua lewat VPN, daftar disimpan tidak dipakai." to "All use the VPN; the saved list is not used.",
        "Hanya terpilih" to "Only selected",
        "Hanya yang dicentang lewat VPN." to "Only checked apps use the VPN.",
        "Kecualikan terpilih" to "Exclude selected",
        "Semua lewat VPN kecuali yang dicentang." to "All use the VPN except checked apps.",
        "Semua" to "All",
        // --- v0.2.32 audit UI item 41: campur Indonesia-Inggris
        // disamakan. Kunci baru = bentuk Indonesia yang dipakai
        // UI ("Perbarui IP", "rincian", "belum terhubung",
        // "Tes DNS" sudah ada di atas); kunci lama ("↻ Refresh
        // IP", "Baca detail ▾", dst) sengaja TIDAK dihapus
        // supaya teks lama yang belum diganti tetap terjemah.
        // Istilah teknis umum (CONNECT, tunnel, allowInsecure,
        // payload, host) tetap apa adanya.
        "↻ Perbarui IP" to "↻ Refresh IP",
        "Perbarui IP" to "Refresh IP",
        "rincian" to "detail",
        "Rincian" to "Detail",
        "Baca rincian ▾" to "Read detail ▾",
        "Tutup rincian ▴" to "Close detail ▴",
        "IP tunnel: — (belum terhubung)" to "Tunnel IP: — (not connected yet)",
        "IP tunnel: — (belum connect)" to "Tunnel IP: — (not connected yet)",
        "belum terhubung" to "not connected yet",
        "Tes DNS gagal" to "DNS test failed",
        "menit" to "minutes",
        "BAGIKAN" to "SHARE",
        "BAGIKAN · CADANGAN" to "SHARE · BACKUP",
        "+ Tambah Konfig" to "+ Add Config",
        "IP provider: tidak ada jaringan" to "Provider IP: no network",
        ": mengecek jaringan baru…" to ": checking new network…",
        "DIPILIH" to "SELECTED",
        "CADANGAN" to "BACKUP",
        "TAMBAH KONFIG" to "ADD CONFIG",
        "NAMA FILE" to "FILE NAME",
        "TAMPIL / TERSEMBUNYI" to "VISIBLE / HIDDEN",
        "Batalkan Hotspot Lokal" to "Cancel Local Hotspot",
        "Pilih Profil A" to "Choose Profile A",
        "Pilih Profil B" to "Choose Profile B",
        "Mengumpulkan data trafik…" to "Collecting traffic data…",
        "Belum ada trafik — grafik muncul sesudah CONNECTED." to "No traffic yet — the chart appears after CONNECTED.",
        "Sedang dinyalakan… ketuk lagi untuk membatalkan." to "Turning on… tap again to cancel.",
        "Internet & tunnel TIDAK dibagikan. Butuh izin Wi-Fi terdekat (Android 13+) atau lokasi (Android 12 ke bawah)." to "Internet & tunnel are NOT shared. Needs nearby Wi-Fi permission (Android 13+) or location (Android 12 and below).",
        "Ketuk mode sama = edit konfig aktif. Mode beda = buat konfig baru mode itu." to "Tap the same mode = edit the active config. A different mode = create a new config of that mode.",
        "Mode terkunci saat terhubung." to "Mode is locked while connected.",
        "Belum ada konfig aktif — pilihan di bawah belum dipakai. Impor/buat konfig V2Ray dulu; pilihan ini diterapkan saat CONNECT dan tidak tersimpan ke konfig." to "No active config yet — the choices below are not used yet. Import/create a V2Ray config first; these choices apply at CONNECT and are not saved to the config.",
        "Konfig aktif memakai Raw JSON — opsi di bawah diabaikan saat CONNECT; Jalur Terpilih tetap Raw JSON." to "The active config uses Raw JSON — the options below are ignored at CONNECT; Selected Path stays Raw JSON.",
        "Pilihan di bawah beda dari konfig tersimpan. Jalur Terpilih sudah mengikuti pilihan sementara ini; diterapkan saat CONNECT dan tidak tersimpan ke konfig." to "The choices below differ from the saved config. Selected Path already follows these temporary choices; they apply at CONNECT and are not saved to the config.",
        "Pilihan di bawah sama dengan konfig aktif. Mengubahnya hanya berlaku sementara saat CONNECT dan tidak tersimpan ke konfig." to "The choices below match the active config. Changing them only applies temporarily at CONNECT and is not saved to the config.",
        "Nonaktif di sini saja belum mematikan ping: saklar utama di Panel Log Mini (Beranda) yang menentukan." to "Off here alone does not turn ping off: the master switch in the Mini Log Panel (Home) decides.",
        "Ping berkala, hasil di log. Mode ini tidak memicu sambung ulang walau ping gagal — koneksi tetap bisa putus karena sebab lain (jaringan/server)." to "Periodic ping, results in the log. This mode does not trigger reconnect even if ping fails — the connection can still drop for other reasons (network/server).",
        "Gagal mencapai ambang berturut-turut → aplikasi mencoba sambung ulang tunnel; berhasil atau tidak tergantung jaringan/server." to "Reaching the consecutive-failure threshold → the app tries to reconnect the tunnel; success depends on the network/server.",
        "Seperti Reset, plus mencoba ulang berkala bila sambung ulangnya gagal, sampai batas percobaan." to "Like Reset, plus periodic retries if the reconnect itself fails, up to the attempt limit.",
        "Saklar utama Panel Log Mini OFF — efektif: Nonaktif. Mode apa pun di sini tidak jalan sampai saklar utama ON." to "Mini Log Panel master switch OFF — effective: Off. No mode here runs until the master switch is ON.",
        "Tunnel putus tak terduga: internet diblokir, bukan bocor tanpa VPN." to "Unexpected tunnel drop: internet is blocked, not leaked without VPN.",
        "Tunnel putus / ping gagal beruntun: sambung ulang sendiri (maks 5 kali). ON juga memaksa Auto Ping Agresif (menimpa Nonaktif/Keep-alive di Pengaturan Auto Ping) selama saklar utama Panel Log Mini ON." to "Tunnel drop / repeated ping failures: reconnects by itself (max 5 times). ON also forces Aggressive Auto Ping (overriding Off/Keep-alive in Auto Ping Settings) while the Mini Log Panel master switch is ON.",
        "Konfig terenkripsi: OFF — Keystore gagal di perangkat ini. Data polos lama (bila ada) tetap seperti sebelumnya dan bisa dibaca aplikasi lain yang punya akses root/file, tapi perubahan baru TIDAK lagi ditulis tanpa enkripsi: simpan ditolak sampai enkripsi bisa lagi. Cadangkan konfig dan laporkan ke pengembang." to "Encrypted config: OFF — Keystore failed on this device. Old plain data (if any) stays as before and can be read by other apps with root/file access, but new changes are NO longer written unencrypted: saving is rejected until encryption works again. Back up your configs and report to the developer.",
        "Mulai Cepat" to "Quick Start",
        "Cara kerja proxy SSH" to "How the SSH proxy works",
        "Resolver SlowDNS" to "SlowDNS Resolver",
        "SlowDNS MTU, HCR & DoT" to "SlowDNS MTU, HCR & DoT",
        "MTU SlowDNS" to "SlowDNS MTU",
        "0 = otomatis." to "0 = automatic.",
        "⚠ HCR di atas SlowDNS biasanya gagal — pakai Standard." to "⚠ HCR over SlowDNS usually fails — use Standard.",
        "Sertifikat: verifikasi OFF (allowInsecure)" to "Certificate: verification OFF (allowInsecure)",
        "Sertifikat: rantai CA sistem + hostname terverifikasi" to "Certificate: system CA chain + hostname verified",
        "Sertifikat: rantai CA sistem, hostname TIDAK terverifikasi (peringatan saat CONNECT)" to "Certificate: system CA chain, hostname NOT verified (warning at CONNECT)",
        "Sertifikat: CA sistem · hostname terverifikasi" to "Certificate: system CA · hostname verified",
        "Sertifikat: CA sistem · hostname belum terverifikasi" to "Certificate: system CA · hostname not yet verified",
        "TLS/SNI + Payload otomatis" to "TLS/SNI + automatic Payload",
        "Kata sandi hanya berisi spasi — kosongkan untuk tanpa kata sandi, atau isi minimal 8 karakter." to "Password contains only spaces — clear it for no password, or enter at least 8 characters.",
        "Kata sandi minimal 8 karakter (spasi tepi tidak dihitung)." to "Password must be at least 8 characters (edge spaces don't count).",
        "Belum ada konfig untuk dicadangkan." to "No config to back up yet.",
        "Asisten digital: Android 10+ diperlukan, HP ini tidak mendukung peran itu." to "Digital assistant: Android 10+ required, this phone does not support that role.",
        "Asisten digital: Luwaklieuk aktif sebagai asisten." to "Digital assistant: Luwaklieuk is active as assistant.",
        "Asisten digital: belum aktif — ketuk Aktifkan Asisten Digital." to "Digital assistant: not active yet — tap Enable Digital Assistant.",
        "ALPN (opsional, TLS)" to "ALPN (optional, TLS)",
        "ALPN (tersimpan saja)" to "ALPN (stored only)",
        "ALPN (tersimpan saja, REALITY)" to "ALPN (stored only, REALITY)",
        "Alamat Server SSH (info akun, opsional)" to "SSH Server Address (account info, optional)",
        "Fingerprint (tersimpan saja)" to "Fingerprint (stored only)",
        "Mux (VMess/VLESS tanpa flow)" to "Mux (VMess/VLESS without flow)",
        "Port Endpoint Peer" to "Peer Endpoint Port",
        "Port SSH (info akun, opsional)" to "SSH Port (account info, optional)",
        "Resolver (otomatis dari bentuk)" to "Resolver (automatic from form)",
        "Hysteria2 — 1. Akun & TLS" to "Hysteria2 — 1. Account & TLS",
        "Hysteria2 — 2. Obfs (pengaburan QUIC)" to "Hysteria2 — 2. Obfs (QUIC obfuscation)",
        "Hysteria2 — 3. Bandwidth & Port" to "Hysteria2 — 3. Bandwidth & Port",
        "Hysteria2 — 4. Keamanan" to "Hysteria2 — 4. Security",
        "V2Ray — 1. Protokol" to "V2Ray — 1. Protocol",
        "V2Ray — 2. Kredensial" to "V2Ray — 2. Credentials",
        "V2Ray — 3. Transport" to "V2Ray — 3. Transport",
        "V2Ray — 5. JSON Xray Mentah (opsional)" to "V2Ray — 5. Raw Xray JSON (optional)",
        "SSH: DNS, metode gabungan, proxy jarak jauh, UDPGW" to "SSH: DNS, combined methods, remote proxy, UDPGW",
        "V2Ray: DNS + metode gabungan (TLS/REALITY di inti)" to "V2Ray: DNS + combined methods (TLS/REALITY in core)",
        "SlowDNS: DNS, metode di atas DNSTT, UDPGW" to "SlowDNS: DNS, methods over DNSTT, UDPGW",
        "OpenVPN: DNS + metode tersimpan (TLS dari profil)" to "OpenVPN: DNS + stored methods (TLS from profile)",
        "kosong = 8.8.8.8:53 (TCP)" to "empty = 8.8.8.8:53 (TCP)",
        "kosong = 8.8.8.8:53 (UDP)" to "empty = 8.8.8.8:53 (UDP)",
        "Alamat endpoint peer WireGuard (host:port)." to "WireGuard peer endpoint address (host:port).",
        "Cara koneksi dibungkus; pilih sesuai akun (umum WebSocket/RAW)." to "How the connection is wrapped; choose per account (usually WebSocket/RAW).",
        "Chip Payload sudah otomatis ON untuk mode ini — jangan dimatikan; simpan ditolak bila OFF." to "The Payload chip is already automatically ON for this mode — don't turn it off; saving is rejected if OFF.",
        "Chip SlowDNS sudah otomatis ON untuk mode ini — jangan dimatikan." to "The SlowDNS chip is already automatically ON for this mode — don't turn it off.",
        "Cipher enkripsi; harus sama persis dengan server." to "Encryption cipher; must match the server exactly.",
        "Diambil dari baris remote profil; kolom ini diabaikan bila profil punya remote." to "Taken from the profile's remote line; this field is ignored if the profile has a remote.",
        "Inbound JSON diganti SOCKS lokal Luwaklieuk; host/port ringkasan dari outbound utama." to "JSON inbound is replaced by Luwaklieuk's local SOCKS; summary host/port come from the main outbound.",
        "Info akun saja — tidak dihubungi langsung." to "Account info only — not contacted directly.",
        "Jalur DNS ke nameserver: UDP biasa, TCP, DoH lewat HTTPS, DoT lewat TLS." to "DNS path to the nameserver: plain UDP, TCP, DoH over HTTPS, DoT over TLS.",
        "Jenis proxy perantara sebelum server SSH; Auto = tebak dari alamat." to "Type of intermediary proxy before the SSH server; Auto = guess from the address.",
        "Lapisan tambahan yang bisa digabung; nyalakan hanya yang akunmu pakai." to "Extra layers that can be combined; turn on only what your account uses.",
        "Mode ini mencoba otomatis sampai 6x: TLS langsung, lalu payload otomatis + Enhanced bila handshake belum dapat. Chip Payload/Enhanced/TLS di sini tidak mematikan percobaan otomatis itu." to "This mode tries automatically up to 6 times: direct TLS, then automatic payload + Enhanced if the handshake isn't obtained yet. The Payload/Enhanced/TLS chips here don't disable that automatic attempt.",
        "Opsional: pasangan nama pengguna di atas." to "Optional: pair of the username above.",
        "Opsional: untuk auth-user-pass bila profil memintanya." to "Optional: for auth-user-pass if the profile asks for it.",
        "Tipe Record SlowDNS" to "SlowDNS Record Type",
        "Otomatis disarankan; paksa versi hanya bila server menolak." to "Automatic recommended; force a version only if the server rejects it.",
        "Payload=request HTTP awal; Enhanced=lepas banner SSH; TLS/SNI=bungkus TLS; SlowDNS=lewat DNS." to "Payload=initial HTTP request; Enhanced=strip SSH banner; TLS/SNI=wrap in TLS; SlowDNS=over DNS.",
        "Pengaburan trafik QUIC; pilih hanya bila server memakainya." to "QUIC traffic obfuscation; choose only if the server uses it.",
        "Pilih sesuai akun dari penyedia; kolom kredensial di bawah mengikuti pilihan ini." to "Choose per the provider account; the credential fields below follow this choice.",
        "Preset resolver publik siap pakai — ketuk untuk mengisi jenis + alamat, tetap bisa diubah manual." to "Ready public resolver presets — tap to fill type + address, still editable manually.",
        "Preset stunnel = mode SSH SSL/TLS + TLS/SNI saja. Sebelum ketuk, ketahui yang berubah: chip Payload/Enhanced/SlowDNS dimatikan, alamat + port proxy dikosongkan, SSH Mode jadi Standard, mode pindah ke SSH SSL/TLS. Teks payload & SNI tetap tersimpan." to "Stunnel preset = SSH SSL/TLS mode + TLS/SNI only. Before tapping, know what changes: Payload/Enhanced/SlowDNS chips are turned off, proxy address + port are cleared, SSH Mode becomes Standard, mode switches to SSH SSL/TLS. Payload & SNI text stays stored.",
        "Satu alamat saja, jangan digabung garis miring. Kosong = 8.8.8.8:53." to "One address only, don't combine with slashes. Empty = 8.8.8.8:53.",
        "Satu alamat saja, jangan digabung garis miring. UDP: angka IP mis. 1.1.1.1 — DoH: alamat https — DoT: host:853. Kosong = UDP 8.8.8.8:53." to "One address only, don't combine with slashes. UDP: IP number e.g. 1.1.1.1 — DoH: https address — DoT: host:853. Empty = UDP 8.8.8.8:53.",
        "Satu alamat saja, jangan digabung garis miring. Wajib URL https; kosong ditolak saat simpan." to "One address only, don't combine with slashes. HTTPS URL required; empty is rejected on save.",
        "Satu alamat saja, jangan digabung garis miring. Wajib host:853 — tanpa :853 ditolak saat simpan." to "One address only, don't combine with slashes. host:853 required — without :853 it's rejected on save.",
        "Satu alamat saja, kosong = 8.8.8.8:53 lewat TCP. Tersimpan — client DNSTT terpin belum mendukung TCP, CONNECT gagal jujur." to "One address only, empty = 8.8.8.8:53 over TCP. Stored — the pinned DNSTT client doesn't support TCP yet, CONNECT fails honestly.",
        "Satu angka saja, mis. 5300. Info akun saja — tidak menentukan tujuan, server DNSTT yang menentukan." to "One number only, e.g. 5300. Account info only — it doesn't decide the destination, the DNSTT server does.",
        "Sebelum ketuk chip SlowDNS ON, ketahui yang dihapus/diubah: transport dipaksa WebSocket, TLS/SNI dan REALITY dimatikan, Flow dikosongkan (syarat tempelan SlowDNS V2Ray)." to "Before tapping the SlowDNS chip ON, know what's removed/changed: transport is forced to WebSocket, TLS/SNI and REALITY are turned off, Flow is cleared (SlowDNS+V2Ray requirement).",
        "Standard = SSH langsung; HCR = lewat HTTP CONNECT dulu." to "Standard = direct SSH; HCR = via HTTP CONNECT first.",
        "Tanda * = wajib diisi supaya bisa disimpan. Tanpa * = opsional atau tersimpan saja, sesuai keterangan di kolomnya." to "* = required to save. No * = optional or stored only, per the field's note.",
        "TLS V2Ray diatur di sini saja (satu tempat). Bila TLS dan REALITY dua-duanya ON, REALITY yang menang/dipakai — TLS biasa diabaikan." to "V2Ray TLS is set here only (one place). If TLS and REALITY are both ON, REALITY wins/is used — plain TLS is ignored.",
        "TLS wajib di mode SSH SSL/TLS. Untuk SSH tanpa TLS pakai mode SSH Direct atau SSH Payload." to "TLS is required in SSH SSL/TLS mode. For SSH without TLS use SSH Direct or SSH Payload mode.",
        "Wajib: pasangan nama pengguna auth-user-pass di atas." to "Required: pair of the auth-user-pass username above.",
        "Wajib: profil ini meminta login auth-user-pass." to "Required: this profile asks for auth-user-pass login.",
        "Otomatis" to "Automatic",
        "Payload otomatis" to "automatic Payload",
        "Tanpa Obfs" to "No Obfs",
        "0/kosong = auto." to "0/empty = auto.",
        "Address lokal (CIDR)" to "Local Address (CIDR)",
        "Alamat Proxy (opsional)" to "Proxy Address (optional)",
        "Alamat tunnel perangkat ini; kosong = 10.0.0.2/32." to "This device's tunnel address; empty = 10.0.0.2/32.",
        "Allowed IPs peer" to "Peer Allowed IPs",
        "Angka 576–9000; kosong = 1420." to "Number 576–9000; empty = 1420.",
        "Auth/kata sandi akun Hysteria2." to "Hysteria2 account auth/password.",
        "Base64 32 byte (44 karakter, diakhiri '=')." to "Base64 32 bytes (44 characters, ending with '=').",
        "Bila proxy minta login." to "If the proxy asks for login.",
        "Bila proxy minta login. Kolom bersama akun SSH/OpenVPN — mengubahnya mengubah akun itu juga." to "If the proxy asks for login. Shared field with the SSH/OpenVPN account — changing it changes that account too.",
        "Buat QR (tanpa kata sandi)" to "Create QR (no password)",
        "Buat QR Terkunci (kata sandi)" to "Create Locked QR (password)",
        "Bungkus koneksi dengan TLS memakai nama SNI di bawah." to "Wrap the connection with TLS using the SNI name below.",
        "Chip Payload sudah otomatis ON untuk mode ini — jangan dimatikan (Lanjutan). Teks kosong = request bawaan. Token: [host] [port] [sni] [ua] [auth] [crlf] [split] [delay] [rotate=a;b]." to "The Payload chip is already automatically ON for this mode — do not turn it off (Advanced). Empty text = default request. Tokens: [host] [port] [sni] [ua] [auth] [crlf] [split] [delay] [rotate=a;b].",
        "Custom IP (opsional)" to "Custom IP (optional)",
        "DNS Server 2 (opsional)" to "DNS Server 2 (optional)",
        "Domain nameserver DNSTT dari penyedia." to "DNSTT nameserver domain from the provider.",
        "Ekspor .lwk Terkunci (kata sandi)" to "Export Locked .lwk (password)",
        "Enkripsi VMess; kosong/auto = bawaan, isi persis dari akun bila diberi." to "VMess encryption; empty/auto = default, fill exactly from the account if given.",
        "Flow (opsional, RAW saja)" to "Flow (optional, RAW only)",
        "Format awal-akhir, mis. 20000-30000." to "Start-end format, e.g. 20000-30000.",
        "Gabung banyak koneksi jadi satu. Probe gagal dengan Mux = coba sekali tanpa Mux; server penolak Mux diingat." to "Combine many connections into one. Probe fails with Mux = try once without Mux; Mux-rejecting servers are remembered.",
        "HOST KEY SSH" to "SSH HOST KEY",
        "Hanya bila server memakainya." to "Only if the server uses it.",
        "Harus sama persis dengan method server." to "Must match the server method exactly.",
        "ID tambahan VMess lama; umumnya 0, isi sesuai akun." to "Legacy VMess extra ID; usually 0, fill per account.",
        "IP literal DNS di dalam tunnel. Kosong = 1.1.1.1." to "Literal DNS IP inside the tunnel. Empty = 1.1.1.1.",
        "IP literal DNS kedua — keduanya dipasang, bukan cadangan. Kosong = hanya DNS utama." to "Second literal DNS IP — both are installed, not a backup. Empty = primary DNS only.",
        "Isi hanya bila penyedia memberi; selain itu kosongkan. Butuh TLS/REALITY." to "Fill only if the provider gives it; otherwise leave empty. Needs TLS/REALITY.",
        "Kata sandi (opsional, min. 8)" to "Password (optional, min. 8)",
        "Kill switch" to "Kill switch",
        "Konfig aktif yang dipakai tombol CONNECT di Beranda." to "Active config used by the CONNECT button on Home.",
        "Kosong = 127.0.0.1." to "Empty = 127.0.0.1.",
        "Kosong = 7300." to "Empty = 7300.",
        "Kosong = otomatis pakai server host. Versi TLS + allowInsecure di Lanjutan." to "Empty = use the server host automatically. TLS version + allowInsecure in Advanced.",
        "Kosong = pakai field grup 1–4 di atas." to "Empty = use the group 1–4 fields above.",
        "Kosong = tanpa proxy. Format: host, host:port, user:pass@host:port, atau URL http:// https:// socks5:// socks4a:// socks4:// (tersimpan saja)." to "Empty = no proxy. Format: host, host:port, user:pass@host:port, or URL http:// https:// socks5:// socks4a:// socks4:// (stored only).",
        "Kosong = tanpa proxy. Format: host, host:port, user:pass@host:port, atau URL http:// https:// socks5:// socks4a:// socks4:// — port di URL mengalahkan kolom Proxy Port." to "Empty = no proxy. Format: host, host:port, user:pass@host:port, or URL http:// https:// socks5:// socks4a:// socks4:// — the URL port overrides the Proxy Port field.",
        "Method (cipher Shadowsocks)" to "Method (Shadowsocks cipher)",
        "Mode SSH: mengganti alamat TCP tujuan. Host asli tetap dipakai SNI & payload [host]. IP literal, kosong = host asli." to "SSH mode: replaces the destination TCP address. The real host is still used for SNI & payload [host]. Literal IP; empty = real host.",
        "Nama TLS server; kosong = host di atas." to "Server TLS name; empty = host above.",
        "Nama service gRPC dari penyedia." to "gRPC service name from the provider.",
        "OFF = kolom proxy disembunyikan dan nilainya dikosongkan." to "OFF = proxy fields are hidden and their values cleared.",
        "PERINGATAN KEAMANAN KONFIG" to "CONFIG SECURITY WARNING",
        "Pakai Proxy Jarak Jauh" to "Use Remote Proxy",
        "Pasangan nama pengguna di atas; kolom bersama yang sama." to "Pair of the username above; same shared field.",
        "Pasangan nama pengguna proxy." to "Pair of the proxy username.",
        "Kata sandi (Auth)" to "Password (Auth)",
        "Kata sandi Proxy" to "Proxy Password",
        "Kata sandi Shadowsocks dari penyedia server." to "Shadowsocks password from the server provider.",
        "Kata sandi Shadowsocks dari penyedia." to "Shadowsocks password from the provider.",
        "Kata sandi akun Trojan dari penyedia." to "Trojan account password from the provider.",
        "Path WebSocket/HTTP Upgrade/XHTTP dari penyedia." to "WebSocket/HTTP Upgrade/XHTTP path from the provider.",
        "Payload (teks opsional)" to "Payload (optional text)",
        "Penyamaran TLS REALITY; butuh public key dari penyedia." to "REALITY TLS camouflage; needs a public key from the provider.",
        "Protokol TLS yang ditawarkan, dipisah koma; kosong = bawaan." to "Offered TLS protocols, comma-separated; empty = default.",
        "Public key REALITY dari penyedia." to "REALITY public key from the provider.",
        "Public key server/peer, format sama." to "Server/peer public key, same format.",
        "Rute yang lewat peer ini; kosong = 0.0.0.0/0." to "Routes through this peer; empty = 0.0.0.0/0.",
        "Security (enkripsi VMess)" to "Security (VMess encryption)",
        "Short ID REALITY bila penyedia memberi." to "REALITY Short ID if the provider gives one.",
        "Sidik jari SHA256 sertifikat dari penyedia (hex 64 karakter, boleh dipisah ':'). Kosong = tanpa pinning." to "Certificate SHA256 fingerprint from the provider (64 hex characters, may be separated by ':'). Empty = no pinning.",
        "Sidik jari browser untuk TLS; umum chrome." to "Browser fingerprint for TLS; commonly chrome.",
        "Teks kosong = request bawaan; chip Payload di atas yang wajib ON." to "Empty text = default request; the Payload chip above must be ON.",
        "Tersimpan; pakai mode Hysteria2 untuk connect." to "Stored; use Hysteria2 mode to connect.",
        "Tidak didukung — kosongkan. Terisi = konfig ditolak saat simpan." to "Unsupported — leave empty. Filled = config rejected on save.",
        "UUID akun VLESS dari penyedia, bentuk 8-4-4-4-12 hex." to "VLESS account UUID from the provider, 8-4-4-4-12 hex form.",
        "UUID akun VMess dari penyedia, bentuk 8-4-4-4-12 hex." to "VMess account UUID from the provider, 8-4-4-4-12 hex form.",
        "Nama pengguna akun SSH dari penyedia." to "SSH account username from the provider.",
        "Nama pengguna akun SSH di balik DNSTT." to "SSH account username behind DNSTT.",
        "Wajib bila obfs salamander/gecko dipilih." to "Required if obfs salamander/gecko is selected.",
        "Wajib isi profil utuh termasuk CA inline <ca> — kosong ditolak saat simpan." to "Must fill the whole profile including inline CA <ca> — empty is rejected on save.",
        "kosong = host asli" to "empty = real host",
        "mis. 8.8.8.8" to "e.g. 8.8.8.8",
        "mis. h2,http/1.1" to "e.g. h2,http/1.1",
        "mis. xtls-rprx-vision" to "e.g. xtls-rprx-vision",
        "Tercepat dulu" to "Fastest first",
        "LOAD BALANCE" to "LOAD BALANCE",
        "BAGIKAN TUNNEL" to "SHARE TUNNEL",
        "DIAGNOSTIK" to "DIAGNOSTICS",
        "GANTI IP TERJADWAL" to "SCHEDULED IP CHANGE",
        "GANTI IP" to "CHANGE IP",
        "GANTI IP OTOMATIS SAAT KONEKSI MACET" to "AUTO IP CHANGE WHEN STUCK",
        "Dapatkan IP seluler baru lewat Mode Pesawat sebentar." to "Get a new mobile IP via a brief Airplane Mode.",
        "tidak terdeteksi" to "not detected",
        "Siap." to "Ready.",
        "Mode Pesawat sedang menyala." to "Airplane Mode is on.",
        "Jaringan seluler tidak terdeteksi." to "Mobile network not detected.",
        "Belum jadi asisten digital." to "Not the digital assistant yet.",
        "Status asisten: Luwaklieuk aktif sebagai asisten digital." to "Assistant status: Luwaklieuk is active as digital assistant.",
        "Status asisten: belum aktif — ketuk Atur aplikasi asisten digital lalu pilih Luwaklieuk." to "Assistant status: not active yet — tap Set digital assistant app and choose Luwaklieuk.",
        "Ganti IP sekarang" to "Change IP now",
        "Satu percobaan Mode Pesawat 3 detik lewat sesi asisten, hasil disebut apa adanya." to "One 3-second Airplane Mode attempt via the assistant session; the result is stated as-is.",
        "Atur aplikasi asisten digital" to "Set digital assistant app",
        "Pilih Luwaklieuk sebagai asisten digital. Memilihnya menggantikan asisten lama lo." to "Choose Luwaklieuk as digital assistant. Choosing it replaces your previous assistant.",
        "Atur" to "Set",
        "SlowDNS (SSH dan Xray)" to "SlowDNS (SSH and Xray)",
        "Kelompok SlowDNS saja." to "SlowDNS group only.",
        "SSH tanpa SlowDNS" to "SSH without SlowDNS",
        "SSH Direct/Websocket/SSL-TLS/Payload." to "SSH Direct/Websocket/SSL-TLS/Payload.",
        "Xray tanpa SlowDNS" to "Xray without SlowDNS",
        "Mode V2Ray saja." to "V2Ray mode only.",
        "Jika sambung ulang gagal dan jaringan seluler masih macet, Luwaklieuk mencoba Mode Pesawat sebentar, maksimal sekali per 10 menit. Syarat: Sambung Ulang Otomatis aktif, Luwaklieuk dipilih sebagai asisten digital, dan kunci layar dibuka." to "If reconnecting fails and the mobile network is still stuck, Luwaklieuk tries a brief Airplane Mode, at most once per 10 minutes. Requires: Auto Reconnect on, Luwaklieuk chosen as digital assistant, and the screen unlocked.",
        "Ganti IP terjadwal" to "Scheduled IP change",
        "Ganti IP berkala supaya koneksi tetap lancar. Jadwal boleh bergeser demi baterai, dipasang ulang sesudah HP restart (kecuali force stop)." to "Periodic IP change to keep the connection smooth. The schedule may shift for battery and is reinstalled after phone restart (unless force-stopped).",
        "Mati" to "Off",
        "Risiko: memilih Luwaklieuk sebagai asisten menggantikan asisten lama lo. Kunci layar harus dibuka untuk percobaan otomatis. Koneksi putus sesaat dan tunnel reconnect. IP baru tidak dijamin berbeda, tergantung operator. Mikrofon tidak pernah direkam." to "Risks: choosing Luwaklieuk as assistant replaces your previous assistant. The screen must be unlocked for automatic attempts. The connection drops briefly and the tunnel reconnects. The new IP is not guaranteed different; it depends on the carrier. The microphone is never recorded.",
        "Ganti IP & asisten digital" to "IP change & digital assistant",
        "ICMP host aktif / 1.1.1.1" to "ICMP to active host / 1.1.1.1",
        "IP + provider kini" to "Current IP + provider",
        "DNS nyata: OK/gagal + ms" to "Real DNS: OK/fail + ms",
        "Butuh Android 8+" to "Needs Android 8+",
        "Sedang dinyalakan… ketuk = batal" to "Turning on… tap = cancel",
        "Internet & tunnel TIDAK dibagikan\nButuh izin Wi-Fi/lokasi" to "Internet & tunnel NOT shared\nNeeds Wi-Fi/location permission",
        "Satu profil sekali jalan" to "One profile at a time",
        "Failover: A dulu, gagal → B sekali." to "Failover: A first, fail → B once.",
        "Tercepat: ping terkecil dulu, gagal → profil lain." to "Fastest: smallest ping first, fail → other profile.",
        "Bergantian: giliran A/B, gagal → profil lain." to "Alternate: A/B turns, fail → other profile.",
        "SOCKS5 berkode akses" to "SOCKS5 with access code",
        "Butuh CONNECTED, bukan OpenVPN. Kode = pakai tunnel + kuotamu. Matikan sesudah pakai." to "Needs CONNECTED, not OpenVPN. Code = use your tunnel + quota. Turn off after use.",
        "Jaringan · tunnel · DNS · izin" to "Network · tunnel · DNS · permissions",
        "IP seluler" to "Mobile IP",
        "Asisten aktif" to "Assistant active",
        "Asisten belum aktif" to "Assistant not active",
        "Mode Pesawat sesaat via asisten" to "Brief airplane mode via assistant",
        "Matikan Mode Pesawat sekarang" to "Turn Airplane Mode off now",
        "Atur asisten digital" to "Set digital assistant",
        "Menggantikan asisten lama" to "Replaces your old assistant",
        "Pengaturan Mode Pesawat" to "Airplane Mode settings",
        "Jalur manual" to "Manual path",
        "OTOMATIS SAAT MACET" to "AUTO WHEN STUCK",
        "TERJADWAL" to "SCHEDULED",
        "SSH + Xray via SlowDNS" to "SSH + Xray via SlowDNS",
        "Direct/WS/TLS/Payload" to "Direct/WS/TLS/Payload",
        "V2Ray saja" to "V2Ray only",
        "Syarat: sambung ulang otomatis + asisten + layar terbuka. Maks 1×/10 mnt." to "Needs: auto-reconnect + assistant + screen unlocked. Max 1×/10 min.",
        "Berkala, boleh bergeser (baterai)" to "Periodic, may shift (battery)",
        "Koneksi putus sesaat · IP tak dijamin beda · mikrofon tak direkam." to "Brief disconnect · IP may stay the same · mic never recorded.",
        "Cache Luwaklieuk saja" to "Luwaklieuk cache only",
        "Tile Quick Settings" to "Quick Settings tile",
        "Ketuk = buka app, bukan CONNECT\nTambah manual via Edit panel QS" to "Tap = open app, not CONNECT\nAdd manually via QS Edit",
        "menyalakan Mode Pesawat…" to "turning Airplane Mode on…",
        "Mode Pesawat menyala, tunggu 3 detik…" to "Airplane Mode on, wait 3 seconds…",
        "cek IP seluler kembali…" to "checking mobile IP is back…",
        "Berhasil: Mode Pesawat sesaat, IP seluler berubah." to "Done: brief Airplane Mode, mobile IP changed.",
        "Mode Pesawat sesaat selesai, tapi IP seluler tidak berubah." to "Brief Airplane Mode done, but the mobile IP did not change.",
        "Berhasil: Mode Pesawat dimatikan, IP seluler kembali terdeteksi." to "Done: Airplane Mode turned off, mobile IP detected again.",
        "Dibatalkan sebelum Mode Pesawat menyala." to "Cancelled before Airplane Mode turned on.",
        "TILE QUICK SETTINGS" to "QUICK SETTINGS TILE",
        "Failover A→B: Profil A dulu, gagal → Profil B sekali." to "Failover A→B: Profile A first; if it fails, Profile B once.",
        "Tercepat dulu: ping terakhir lebih kecil dicoba dulu, gagal → profil lain sekali." to "Fastest first: the smaller last ping is tried first; if it fails, the other profile once.",
        "Bergantian: giliran A/B tiap CONNECT, gagal → profil lain sekali." to "Alternate: A/B take turns each CONNECT; if it fails, the other profile once.",
        "Profil A" to "Profile A",
        "Profil B" to "Profile B",
        "Ketuk untuk pilih dari daftar." to "Tap to choose from the list.",
        "belum dipilih" to "not selected yet",
        "Bagikan Tunnel" to "Share Tunnel",
        "Proxy SOCKS5 berkode akses lewat tunnel aktif." to "Access-coded SOCKS5 proxy through the active tunnel.",
        "Nama pengguna & kata sandi" to "Username & password",
        "Diagnostik" to "Diagnostics",
        "Jaringan, tunnel, IP, DNS, ping, izin — satu layar." to "Network, tunnel, IP, DNS, ping, permissions — one screen.",
        "berjalan…" to "running…",
        "Cek ulang" to "Check again",
        "Ganti IP Terjadwal" to "Scheduled IP Change",
        "Mode pesawat otomatis berkala supaya IP seluler berganti. Jadwal dipasang ulang sesudah HP restart bila switch ON (kecuali aplikasi di-force stop)." to "Periodic automatic airplane mode so the mobile IP changes. The schedule is reinstalled after phone restart if the switch is ON (unless the app is force-stopped).",
        "Baca rincian" to "Read detail",
        "Tutup rincian" to "Close detail",
        "Aktifkan Asisten Digital" to "Enable Digital Assistant",
        "Sudah aktif sebagai asisten digital." to "Already active as digital assistant.",
        "HP ini tidak mendukung peran itu." to "This phone does not support that role.",
        "Android meminta peran asisten untuk fitur ini." to "Android requires the assistant role for this feature.",
        "Tidak didukung" to "Not supported",
        "Aktifkan" to "Enable",
        "Ganti IP Sekarang" to "Change IP Now",
        "Satu percobaan mode pesawat 3 detik, hasil disebut apa adanya." to "One 3-second airplane-mode attempt; the result is stated as-is.",
        "Buka Pengaturan Mode Pesawat" to "Open Airplane Mode Settings",
        "Jalur manual bila HP menolak cara otomatis." to "Manual path if the phone refuses the automatic way.",
        "Bergantian" to "Alternate",
        "Failover A→B" to "Failover A→B",
        "KONEKSI" to "CONNECTION",
        "TAMPILAN" to "APPEARANCE",
        "LOG & NOTIFIKASI" to "LOG & NOTIFICATIONS",
        "Auto Ping" to "Auto Ping",
        "Saklar utama di Panel Log Mini (Beranda) yang menentukan." to "The master switch in the Mini Log Panel (Home) decides.",
        "Kill switch, sambung ulang otomatis, riwayat koneksi." to "Kill switch, auto reconnect, connection history.",
        "Per-app VPN" to "Per-app VPN",
        "Pilih aplikasi yang lewat VPN. Berlaku CONNECT berikutnya." to "Choose apps that use the VPN. Applies on next CONNECT.",
        "DNS Cloudflare 1.1.1.1" to "Cloudflare DNS 1.1.1.1",
        "ON: VPN pakai 1.1.1.1, bukan DNS konfig. Berlaku CONNECT berikutnya." to "ON: VPN uses 1.1.1.1, not the config DNS. Applies on next CONNECT.",
        "Gelap bawaan utama. Tema terang bisa tampil gelap di HP mode gelap agresif." to "Dark is the main default. Light themes may display dark on aggressive-dark-mode phones.",
        "Gelap" to "Dark",
        "Terang Krem" to "Light Cream",
        "Terang Cyan" to "Light Cyan",
        "Kartu Beranda" to "Home Cards",
        "Tampil/sembunyi kartu di Beranda. Ketuk untuk mengatur." to "Show/hide Home cards. Tap to manage.",
        "Kartu Jalur Terpilih" to "Selected Path Card",
        "Kartu Trafik" to "Traffic Card",
        "Kartu Banner Promosi" to "Promotion Banner Card",
        "Saklar utama Auto Ping ada di panel ini (Beranda)." to "The Auto Ping master switch is in this panel (Home).",
        "Hapus log otomatis menurut batas baris + umur." to "Auto-delete log by line + age limits.",
        "Suara notifikasi" to "Notification sound",
        "Bunyi saat CONNECTED dan putus." to "Sound on CONNECTED and disconnect.",
        "@LuwaklieukBeta • kabar & tes publik" to "@LuwaklieukBeta • news & public tests",
        "Mengecek versi terbaru…" to "Checking for the latest version…",
        "BARU" to "NEW",
        "Beranda" to "Home",
        "Pengaturan" to "Settings",
        "Keep-alive" to "Keep-alive",
        "(sudah kedaluwarsa, tidak bisa CONNECT)" to "(expired, cannot CONNECT)",
        "Akun/server kedua konfig itu sama. Perbarui yang lama, atau tambah sebagai konfig baru?" to "Both configs have the same account/server. Update the old one, or add it as a new config?",
        "Belum ada fingerprint; muncul sesudah CONNECT SSH pertama." to "No fingerprint yet; it appears after the first SSH CONNECT.",
        "Belum ada log \u2014 aktivitas koneksi akan tampil di sini. Salin/Hapus/Ekspor aktif sesudah ada log." to "No log yet \u2014 connection activity will show here. Copy/Clear/Export activate once there is a log.",
        "Belum ada riwayat; muncul sesudah sesi CONNECT berakhir." to "No history yet; it appears after a CONNECT session ends.",
        "Butuh CONNECTED dulu (OpenVPN tidak bisa). Siapa pun di jaringan yang sama yang tahu kode ini bisa memakai tunnel dan kuota akunmu — matikan sesudah dipakai." to "Must be CONNECTED first (OpenVPN cannot). Anyone on the same network who knows this code can use your tunnel and account quota — turn it off after use.",
        "Cadangan berisi semua konfig di daftar. Format: .lwk • JSON terbuka • link URI • .ovpn • QR • cadangan." to "The backup contains all configs in the list. Formats: .lwk • open JSON • URI link • .ovpn • QR • backup.",
        "Daftar konfig kosong — impor konfig dulu." to "Config list is empty — import a config first.",
        "Dialog ini tidak muncul lagi untuk konfig yang sama. Konfig baru tetap ditanya. Pilihan ini bisa direset di Keamanan & Koneksi." to "This dialog will not appear again for the same config. New configs are still asked. This choice can be reset in Security & Connection.",
        "Dialog peringatan keamanan (sertifikat / tanpa enkripsi) tidak ditampilkan untuk konfig tersebut. Reset untuk menampilkan peringatan lagi pada CONNECT berikutnya." to "The security warning dialog (certificate / no encryption) is not shown for that config. Reset to show the warning again on the next CONNECT.",
        "Ekspor & QR hanya untuk konfig aktif (tanda Aktif di Daftar Server), bukan semua konfig." to "Export & QR are only for the active config (Active mark in Server List), not all configs.",
        "File yang kamu ketuk akan diimpor dan dijadikan konfig aktif. Pastikan sumbernya kamu percaya." to "The file you tapped will be imported and made the active config. Make sure you trust its source.",
        "Hasil ekspor tanpa kata sandi berisi kredensial (kata sandi/UUID/private key/payload) apa adanya dan terbaca siapa pun yang membukanya. Simpan dan bagikan hanya ke orang yang kamu percaya. Lanjut?" to "A passwordless export contains credentials (password/UUID/private key/payload) as-is, readable by anyone who opens it. Store and share it only with people you trust. Continue?",
        "Ini konfig aktif dan satu-satunya di daftar — sesudah dihapus belum ada konfig aktif." to "This is the active config and the only one in the list — after deletion there will be no active config.",
        "Ini konfig aktif. Sesudah dihapus, konfig aktif pindah ke entri pertama:" to "This is the active config. After deletion, the active config moves to the first entry:",
        "Isian editor yang belum disimpan akan dibuang. Konfig tersimpan sebelumnya tidak diubah." to "Unsaved editor input will be discarded. The previously saved config is unchanged.",
        "Jangan tanya lagi untuk konfig ini" to "Do not ask again for this config",
        "Jujur: dua profil tidak jalan bersamaan — satu dicoba dulu sesuai strategi di atas, gagal baru profil lain dicoba sekali." to "Honestly: the two profiles do not run together — one is tried first per the strategy above; only if it fails is the other tried once.",
        "Keep-alive diatur di Pengaturan Auto Ping (mode/metode/interval), dan saklar utama di Panel Log Mini (Beranda) yang menentukan ping jalan atau tidak. Tidak ada toggle Keep-alive terpisah di sini." to "Keep-alive is set in Auto Ping Settings (mode/method/interval), and the master switch in the Mini Log Panel (Home) decides whether ping runs. There is no separate Keep-alive toggle here.",
        "Ketuk tile hanya MEMBUKA aplikasi, bukan CONNECT/DISCONNECT — izin VPN dari sistem dan pilihan konfig/mode ada di dalam aplikasi, jadi tile tidak pura-pura jadi tombol toggle. Warna tile (dan tulisannya di Android 10+) mengikuti status nyata: aktif = terhubung, tidak aktif = terputus." to "Tapping the tile only OPENS the app, not CONNECT/DISCONNECT — system VPN permission and config/mode choice live inside the app, so the tile does not pretend to be a toggle. Tile color (and its text on Android 10+) follows real status: active = connected, inactive = disconnected.",
        "Kode sumber dan laporan masalah ada di repo itu. Lisensi komponen pihak ketiga di bawah." to "Source code and issue reports are in that repo. Third-party component licenses are below.",
        "Konfig yang sudah disetujui tanpa ditanya lagi" to "Configs approved without being asked again",
        "Kosong = tanpa batas. Lewat waktu, konfig tidak bisa connect. Nilai lama konfig dimuat ulang di sini." to "Empty = no limit. After that time, the config cannot connect. The config's old values are reloaded here.",
        "Langkah, yang terjadi, yang diharapkan." to "Steps, what happened, what was expected.",
        "Luwaklieuk punya tile di panel Quick Settings (panel geser dari atas layar). Tile tidak terpasang otomatis — tambahkan sendiri lewat Edit panel Quick Settings, cari Luwaklieuk." to "Luwaklieuk has a tile in the Quick Settings panel (swipe down from the top). The tile is not installed automatically — add it yourself via Edit Quick Settings panel, look for Luwaklieuk.",
        "Min. 8 karakter (12+ / frasa lebih aman). Spasi di awal/akhir diabaikan (dipotong), sama seperti cadangan. Ketuk mata untuk lihat isi. Kosong = tanpa kunci." to "Min. 8 characters (12+ / a phrase is safer). Leading/trailing spaces are ignored (trimmed), same as backup. Tap the eye to see it. Empty = no lock.",
        "Mode Semua aplikasi: daftar di bawah nonaktif dan pilihan tersimpan tidak dipakai." to "All apps mode: the list below is inactive and the saved selection is not used.",
        "Mode/centang Per-app VPN yang belum disimpan akan dibuang. Pilihan tersimpan sebelumnya tidak diubah." to "Unsaved Per-app VPN mode/checks will be discarded. The previously saved selection is unchanged.",
        "Panel log mini, tekan lama lalu geser untuk tukar posisi atau menyembunyikan" to "Mini log panel, long-press then drag to swap position or hide",
        "Penjelasan izin: Android tidak mengizinkan aplikasi biasa mengubah mode pesawat. Fitur ini meminta peran asisten digital, mencoba menyalakan mode pesawat sesaat lalu mematikannya, dan memeriksa nilai sistem sesudahnya. Bila HP menolak, hasilnya disebut gagal jujur dan lo diarahkan ke pengaturan manual — tidak pura-pura berhasil. Selama mode pesawat menyala koneksi putus sesaat dan tunnel bisa reconnect. IP baru tidak dijamin berbeda, tergantung operator." to "Permission explanation: Android does not allow ordinary apps to change airplane mode. This feature requests the digital assistant role, tries turning airplane mode on briefly then off, and checks the system value afterwards. If the phone refuses, the result is honestly called a failure and you are directed to manual settings — no fake success. While airplane mode is on the connection drops briefly and the tunnel may reconnect. A new IP is not guaranteed to differ; it depends on the carrier.",
        "Perubahan di halaman ini wajib Simpan — keluar tanpa Simpan, perubahan dibuang." to "Changes on this page require Save — leave without Save and changes are discarded.",
        "Perubahan yang belum disimpan akan dibuang. Nilai tersimpan sebelumnya tidak diubah." to "Unsaved changes will be discarded. Previously saved values are unchanged.",
        "Pilih mode, lalu centang aplikasi. Perubahan wajib Simpan — Batal/back tanpa Simpan membuang perubahan. Berlaku CONNECT berikutnya." to "Pick a mode, then check apps. Changes require Save — Cancel/back without Save discards them. Applies on next CONNECT.",
        "Pindai dari halaman Konfig di HP lain, atau simpan PNG-nya. " to "Scan from the Config page on another phone, or save its PNG. ",
        "Ping berkala lewat tunnel, hasil tampil di log Home. Perubahan di halaman ini wajib Simpan — keluar tanpa Simpan, perubahan dibuang. Sesudah Simpan biasanya mulai berlaku pada siklus ping berikutnya walau terhubung; hasil ping sendiri tergantung mode, server, dan jaringan, jadi ping gagal belum tentu tunnel putus." to "Periodic ping through the tunnel, results in the Home log. Changes on this page require Save — leave without Save and changes are discarded. After Save it usually applies from the next ping cycle even while connected; ping results themselves depend on mode, server, and network, so a failed ping does not necessarily mean the tunnel dropped.",
        "QR ini tanpa kata sandi dan berisi kredensial utuh. Siapa pun yang memindai bisa memakai konfig ini — kata sandi & pilihan Tersembunyi di atas diabaikan untuk QR polos. QR ini terkunci kata sandi. Penerima harus tahu kata sandinya. Jangan bagikan kata sandi di tempat yang sama. Isi terlalu besar untuk satu QR ditolak jujur — pakai file .lwk." to "This QR has no password and contains full credentials. Anyone who scans it can use this config — the password & Hidden choices above are ignored for a plain QR. This QR is password-locked. The recipient must know the password. Do not share the password in the same place. Content too large for one QR is honestly rejected — use a .lwk file.",
        "QR ini tanpa kata sandi dan berisi kredensial utuh. Siapa pun yang memindai bisa memakai konfig ini. Lanjut?" to "This QR has no password and contains full credentials. Anyone who scans it can use this config. Continue?",
        "Ringkas: butuh peran Asisten Digital agar bisa mencoba mode pesawat sesaat. Koneksi putus sesaat dan IP baru tidak dijamin berbeda." to "In short: needs the Digital Assistant role to try airplane mode briefly. The connection drops briefly and a new IP is not guaranteed to differ.",
        "Selalu tersembunyi di ekspor/QR terkunci (tanpa pilihan Tampil, hanya terbaca sesudah kata sandi benar):" to "Always hidden in locked export/QR (no Visible option, only readable after the correct password):",
        "Semua kartu Beranda disembunyikan — tampilkan lagi lewat Pengaturan › Kartu Beranda." to "All Home cards are hidden — show them again via Settings › Home Cards.",
        "Semua konfig yang sudah disetujui tanpa ditanya lagi akan ditanya lagi pada CONNECT berikutnya. Konfig dan koneksi yang sedang jalan tidak diubah." to "All configs approved without being asked again will be asked again on the next CONNECT. Configs and the running connection are unchanged.",
        "Semua riwayat koneksi yang tampil di halaman ini akan dihapus dan tidak bisa dikembalikan. Konfig dan koneksi yang sedang jalan tidak diubah." to "All connection history shown on this page will be deleted and cannot be restored. Configs and the running connection are unchanged.",
        "Peringatan keamanan konfig" to "Config security warning",
        "Spasi di awal/akhir diabaikan (dipotong), sama seperti saat cadangan dibuat." to "Leading/trailing spaces are ignored (trimmed), same as when the backup was created.",
        "Spasi di awal/akhir kata sandi diabaikan (dipotong), sama seperti ekspor terkunci." to "Leading/trailing password spaces are ignored (trimmed), same as locked export.",
        "Tampil = terlihat sebelum kata sandi dimasukkan. Tersembunyi = baru terlihat sesudah kata sandi benar. Hanya berlaku untuk ekspor/QR terkunci. Ketuk baris untuk mengganti." to "Visible = seen before the password is entered. Hidden = only seen after the correct password. Only applies to locked export/QR. Tap a row to change it.",
        "Tanpa kunci: kata sandi & pilihan Tersembunyi di atas diabaikan, semua isi terbaca. File .lwk bisa diimpor balik." to "Without a lock: the password & Hidden choices above are ignored, everything is readable. The .lwk file can be imported back.",
        "Tekan lama kartu lalu seret naik/turun untuk tukar urutan; seret samping untuk menyembunyikan." to "Long-press a card then drag up/down to reorder; drag sideways to hide.",
        "Tekan lama layar utama > Widget > Luwaklieuk — tombol CONNECT/DISCONNECT cepat + status." to "Long-press the home screen > Widget > Luwaklieuk — quick CONNECT/DISCONNECT button + status.",
        "Tidak ada konfig yang cocok dengan pencarian itu — daftar utuh tidak berubah, hapus pencarian untuk melihat semuanya." to "No config matches that search — the full list is unchanged, clear the search to see everything.",
        "Validasi isian + ping host server — bukan CONNECT, tidak membuktikan akun/tunnel jalan." to "Validates fields + pings the server host — not CONNECT, does not prove the account/tunnel works.",
        "hari (bukan sisa nyata dari sekarang)" to "days (not the real remaining time from now)",
        "termasuk opsi V2Ray sementara — belum tersimpan ke konfig" to "including temporary V2Ray options — not yet saved to the config",
        "titik emas: internet belum terbukti" to "gold dot: internet not proven yet",
        "titik hijau: internet terbukti" to "green dot: internet proven",
        "titik emas: sedang menghubungkan" to "gold dot: connecting",
        "titik emas: sedang memutus koneksi" to "gold dot: disconnecting",
        "titik merah: belum terhubung" to "red dot: not connected yet",
        "⚠ Masa berlaku ini sudah lewat — konfig hasil ekspor langsung tidak bisa connect. Ekspor/QR ditolak sampai tanggal diganti sesudah sekarang, atau dikosongkan semua untuk tanpa batas." to "⚠ This expiry has already passed — the exported config could not connect right away. Export/QR is rejected until the date is changed to after now, or all cleared for no limit.",
        "⚠ Tersembunyi hanya terkunci bila pakai kata sandi. Tanpa kata sandi, semua isi file terbaca." to "⚠ Hidden is only locked when a password is used. Without a password, the whole file is readable.",
        // --- v0.2.43 Batch 5 English point 14: kamus dilengkapi ---
        "Akan diimpor:" to "Will be imported:",
        "Belum ada banner dari konfig aktif." to "No banner from the active config yet.",
        "Belum ada konfig aktif" to "No active config yet",
        "Belum kedaluwarsa" to "Not expired",
        "Buang" to "Discard",
        "Buang perubahan?" to "Discard changes?",
        "Buat QR tanpa kata sandi?" to "Create QR without a password?",
        "Buka Cadangan" to "Open Backup",
        "Cadangan Terkunci" to "Locked Backup",
        "Cadangan berisi" to "Backup contains",
        "Cadangkan Semua" to "Back Up All",
        "Cadangkan Semua Konfig" to "Back Up All Configs",
        "Cari nama / mode / host / file…" to "Search name / mode / host / file…",
        "Cek Update" to "Check for Updates",
        "Download" to "Download",
        "Ekspor / Buat QR" to "Export / Create QR",
        "Ekspor / QR" to "Export / QR",
        "Ubah promo" to "Edit promo",
        "● terpilih · terkunci saat terhubung" to "● selected · locked while connected",
        "Profil & strategi" to "Profiles & strategy",
        "Contoh & warna" to "Examples & colors",
        "Keamanan promo" to "Promo security",
        "Gambar, script, tautan klik dibuang." to "Images, scripts, clickable links are dropped.",
        "Tidak membagikan internet/tunnel." to "Does not share internet/tunnel.",
        "Kode = tunnel + kuotamu." to "Code = your tunnel + quota.",
        "Butuh CONNECTED, bukan OpenVPN." to "Needs CONNECTED, not OpenVPN.",
        "Berlaku CONNECT berikutnya." to "Applies on next CONNECT.",
        "Email (pribadi) atau Issue repo (publik). Kamu yang menekan kirim/Submit. Jangan tulis kata sandi/kredensial. Judul/isi tetap disaring dari nilai sensitif konfig aktif (host/proxy/payload/pin/shortId/kunci) sebelum dibuka di aplikasi email/browser, tetapi saringan bukan jaminan mutlak — periksa lagi sebelum kirim." to "Email (private) or repo Issue (public). You press send/Submit yourself. Do not write passwords/credentials. Title/body are still filtered for sensitive values from the active config (host/proxy/payload/pin/shortId/key) before opening in the email/browser app, but filtering is not an absolute guarantee — check again before sending.",
        "File cadangan" to "Backup file",
        "File terenkripsi kata sandi. Kalau kata sandi lupa, cadangan tidak bisa dibuka lagi." to "The file is password-encrypted. If you forget the password, the backup cannot be opened again.",
        "File:" to "File:",
        "Gabung" to "Merge",
        "Gabung: konfig cadangan ditambahkan, yang sama persis dilewati, daftar sekarang tidak dihapus." to "Merge: backup configs are added, exact duplicates are skipped, the current list is not deleted.",
        "Hapus pencarian" to "Clear search",
        "Hapus riwayat koneksi?" to "Clear connection history?",
        "Hasil pencarian:" to "Search results:",
        "IP provider: gagal dicek" to "Provider IP: check failed",
        "IP provider: mengecek…" to "Provider IP: checking…",
        "IP tunnel: gagal dicek" to "Tunnel IP: check failed",
        "IP tunnel: mengecek…" to "Tunnel IP: checking…",
        "Impor konfig ini?" to "Import this config?",
        "Info" to "Info",
        "Kartu disembunyikan" to "Card hidden",
        "Kedaluwarsa" to "Expired",
        "Ketuk judul untuk membuka isinya." to "Tap a title to open it.",
        "Kirim ke Issue Repo (Publik)" to "Send to Repo Issue (Public)",
        "Konfig masuk:" to "Incoming config:",
        "Konfig:" to "Config:",
        "Kosongkan" to "Clear",
        "LAINNYA" to "OTHERS",
        "Lanjut buat QR" to "Continue creating QR",
        "Lihat kata sandi" to "Show password",
        "Masa aktif relatif dari sumber:" to "Relative validity from source:",
        "Masa aktif: tidak diatur di konfig ini" to "Validity: not set in this config",
        "Masa aktif: — (belum ada konfig)" to "Validity: — (no config yet)",
        "Mengerti" to "Got it",
        "Mis. CONNECT gagal di SSH TLS" to "E.g. CONNECT fails on SSH TLS",
        "Nanti" to "Later",
        "OPSI V2RAY SEMENTARA" to "TEMPORARY V2RAY OPTIONS",
        "Pindai QR" to "Scan QR",
        "Pulihkan" to "Restore",
        "Pulihkan Cadangan?" to "Restore Backup?",
        "QR Konfig" to "Config QR",
        "QR dari Gambar" to "QR from Image",
        "QR konfig Luwaklieuk" to "Luwaklieuk config QR",
        "QR tidak dibuat" to "QR not created",
        "Reset" to "Reset",
        "Reset persetujuan peringatan keamanan?" to "Reset security warning approval?",
        "Sembunyikan kata sandi" to "Hide password",
        "Semua konfig di daftar (termasuk favorit dan konfig aktif) disimpan ke satu file cadangan." to "All configs in the list (including favorites and the active config) are saved to one backup file.",
        "Simpan Cadangan" to "Save Backup",
        "Simpan PNG" to "Save PNG",
        "Sudah ada di daftar:" to "Already in the list:",
        "Sudah kedaluwarsa" to "Expired",
        "TRAFIK" to "TRAFFIC",
        "Tanpa kata sandi, file berisi kredensial apa adanya — simpan hanya di tempat yang kamu percaya." to "Without a password, the file contains credentials as-is — store it only somewhere you trust.",
        "Tema" to "Theme",
        "Tentang" to "About",
        "Tersembunyi" to "Hidden",
        "Tes Host (Ping)" to "Test Host (Ping)",
        "Tetap CONNECT" to "CONNECT Anyway",
        "Tetap di sini" to "Stay here",
        "Timpa Semua" to "Replace All",
        "Timpa Semua: daftar sekarang diganti isi cadangan." to "Replace All: the current list is replaced with the backup contents.",
        "Tutup" to "Close",
        "Update tersedia" to "Update available",
        "Upload" to "Upload",
        "Urungkan" to "Undo",
        "baris terisi" to "filled lines",
        "berakhir" to "ends",
        "dari" to "of",
        "karakter" to "characters",
        "konfig" to "configs",
        "konfig." to "configs.",
        "konfig. Daftar sekarang" to "configs. Current list",
        "s.d." to "to",
        "terkunci kata sandi. Masukkan kata sandi saat cadangan dibuat." to "is password-locked. Enter the password used when the backup was created.",
        "⚠ Gagal" to "⚠ Failed",
        "✓ Berhasil" to "✓ Success",
        "TLS wajib di mode SSH SSL/TLS. Untuk SSH tanpa TLS pakai mode SSH Direct atau SSH Payload" to "TLS is required in SSH SSL/TLS mode. For SSH without TLS use SSH Direct or SSH Payload mode",
        "Belum ada konfig aktif. Tambah atau impor konfig di tab Konfig." to "No active config yet. Add or import a config in the Config tab.",
                "belum tersedia" to "not available yet",
        "Jalur DNS ke nameserver: UDP biasa, DoH lewat HTTPS, DoT lewat TLS." to "DNS path to the nameserver: plain UDP, DoH over HTTPS, DoT over TLS.",
        "Konfig lama ini tersimpan resolver TCP — client DNSTT belum mendukungnya, CONNECT gagal jujur. Pilih UDP/DoH/DoT untuk menggantinya." to "This old config stores a TCP resolver — the DNSTT client does not support it yet, CONNECT fails honestly. Choose UDP/DoH/DoT to replace it.",
        "Tidak bisa otomatis di Android 7-9 (peran asisten digital butuh Android 10+). Pakai Buka Pengaturan Mode Pesawat di bawah untuk cara manual." to "Cannot run automatically on Android 7-9 (the digital assistant role needs Android 10+). Use Open Airplane Mode Settings below for the manual way.",
        "Tidak bisa jalan di Android 7 — hotspot lokal butuh Android 8+." to "Cannot run on Android 7 — local hotspot needs Android 8+.",
        "Gagal membuka tautan. Periksa browser bawaan HP, lalu coba lagi." to "Failed to open the link. Check the phone's default browser, then try again.",
        "Nanti = diingatkan lagi dalam 3 hari. Cek Update manual tetap bisa kapan saja." to "Later = reminded again in 3 days. Manual Check for Updates still works anytime.",
        "QR ini terkunci kata sandi. Penerima harus tahu kata sandinya. Jangan bagikan kata sandi di tempat yang sama." to "This QR is password-locked. The recipient must know the password. Do not share the password in the same place.",
        "QR ini tanpa kata sandi dan berisi kredensial utuh. Siapa pun yang memindai bisa memakai konfig ini." to "This QR has no password and contains full credentials. Anyone who scans it can use this config.",
        "Ping Semua Server dibatalkan." to "Ping All Servers cancelled.",
        "English" to "English",
        "Logo Luwaklieuk" to "Luwaklieuk logo",
        "Data seluler" to "Mobile data",
        "Sistem (English/Indonesia)" to "System (English/Indonesia)",
        "kode" to "code",
        "File Download:" to "Download file:",
        "sesuai HP ini." to "matches this phone.",
        "Ukuran:" to "Size:",
        "Pilih mode, centang aplikasi, lalu Simpan. Berlaku CONNECT berikutnya." to "Pick a mode, tick apps, then Save. Applies on next CONNECT.",
        "Semua lewat VPN." to "All through VPN.",
        "Hanya yang dicentang." to "Only ticked apps.",
        "Semua kecuali yang dicentang." to "All except ticked apps.",
        "Mode Semua: daftar nonaktif, pilihan lama tetap tersimpan." to "All mode: list inactive, old picks kept.",
        "Tunnel putus: internet diblokir, tidak bocor." to "Tunnel drops: internet blocked, no leak.",
        "Putus/ping gagal: sambung ulang maks 5×. ON memaksa Auto Ping Agresif." to "Drop/ping fail: reconnect max 5×. ON forces Aggressive Auto Ping.",
        "Konfig terenkripsi: tersimpan aman, kata sandi tidak polos." to "Encrypted config: stored safely, passwords not plain.",
        "Konfig terenkripsi: OFF — Keystore gagal. Simpan baru ditolak sampai enkripsi bisa lagi. Cadangkan konfig dan laporkan." to "Encrypted config: OFF — Keystore failed. New saves rejected until encryption works. Back up configs and report.",
        "Peringatan tidak ditampilkan lagi. Reset untuk menampilkan lagi." to "Warning no longer shown. Reset to show it again.",
        "Fingerprint wajib sama. Beda = batal sebelum kata sandi dikirim." to "Fingerprint must match. Different = abort before password is sent.",
        "Ubah lalu Simpan. Keluar tanpa Simpan = dibuang." to "Change then Save. Leaving without Save discards changes.",
        "Mati = maks 1000 baris." to "Off = max 1000 lines.",
        "Maks baris" to "Max lines",
        "Hapus > jam" to "Delete > hours",
        "Rentang 10–10000 baris · 1–8760 jam." to "Range 10–10000 lines · 1–8760 hours.",
        "Cari nama / mode…" to "Search name / mode…",
        "Ketuk baris = aktif. Ping Semua = ping host, bukan kecepatan tunnel." to "Tap row = active. Ping All = host ping, not tunnel speed.",
        "Jangan tulis kata sandi/kredensial. Isi disaring, tetapi bukan jaminan mutlak — periksa lagi sebelum kirim." to "Do not write passwords/credentials. Content is filtered, but not an absolute guarantee — check again before sending.",
        "Tampil terlihat sebelum kata sandi. Hanya untuk ekspor/QR terkunci." to "Shown is visible before the password. Locked export/QR only.",
        "⚠ Tanpa kata sandi, semua isi file terbaca." to "⚠ Without a password, all file contents are readable.",
        "Ping berkala lewat tunnel. Ubah lalu Simpan. Ping gagal belum tentu tunnel putus." to "Periodic ping through tunnel. Change then Save. Ping failure does not always mean tunnel dropped.",
        "Saklar utama Panel Log Mini yang menentukan." to "The Mini Log Panel master switch decides.",
        "Ping saja, tidak sambung ulang." to "Ping only, no reconnect.",
        "Gagal mencapai ambang → sambung ulang." to "Failures reach threshold → reconnect.",
        "Seperti Reset, plus coba ulang berkala." to "Like Reset, plus periodic retries.",
        "Selalu tersembunyi di ekspor/QR terkunci:" to "Always hidden in locked export/QR:",
        "Min. 8 karakter. Kosong = tanpa kunci." to "Min. 8 characters. Empty = no lock.",
        "⚠ Tanpa kunci: semua isi terbaca, pilihan Tersembunyi diabaikan." to "⚠ No lock: all contents readable, Hidden choices ignored.",
        "⚠ QR tanpa kunci berisi kredensial utuh. QR terkunci: penerima harus tahu kata sandi, jangan bagikan di tempat sama. Isi besar: pakai .lwk." to "⚠ Unlocked QR contains full credentials. Locked QR: recipient must know the password, do not share it in the same place. Large content: use .lwk.",
        "Peringatan: file Download di dialog ini tidak cocok dengan HP ini, jadi tombol Download dimatikan. Pakai link manual sesuai bit HP ini dari pengembang." to "Warning: the Download file in this dialog does not match this phone, so the Download button is disabled. Use the manual link for this phone's bit size from the developer.",
    )

    // Batch 4 English (0.2.48): kamus dipecah tiga file
    // supaya tiap kelompok teks bisa diaudit sendiri;
    // gabungannya satu map, kunci duplikat dijaga tes.
    internal val EN_ALL_ENTRIES: List<Pair<String, String>> =
        EN_BASE_ENTRIES + EN_NOTICE.toList() +
            EN_EDITOR.toList() + EN_LONG.toList() +
            EN_CONFIG.toList()

    private val EN: Map<String, String> =
        EN_ALL_ENTRIES.toMap()
}

/**
 * Bahasa efektif murni (Batch 4 point 28/29): pilihan
 * eksplisit menang; SYSTEM hanya English bila bahasa
 * sistem English, selain itu Indonesia — dinyatakan
 * apa adanya di label Pengaturan, tidak diam-diam.
 */
internal fun resolveEnglish(
    language: AppLanguage,
    localeLanguage: String
): Boolean = when (language) {
    AppLanguage.ENGLISH -> true
    AppLanguage.INDONESIA -> false
    AppLanguage.SYSTEM -> localeLanguage == "en"
}

/** Pintasan terjemahan untuk teks UI utama. */
fun tr(text: String): String = LuwakI18n.tr(text)
