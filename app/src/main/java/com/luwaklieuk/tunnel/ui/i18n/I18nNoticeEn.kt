package com.luwaklieuk.tunnel.ui.i18n

/**
 * Batch 4 point 25: terjemahan English teks STATIS
 * notice/snackbar/toast. Kunci = teks Indonesia persis
 * hasil gabungan string literal di sumbernya; teks
 * dinamis (interpolasi nilai) tidak masuk kamus ini.
 * Kunci yang sudah ada di LuwakI18n.kt tidak diulang.
 */
internal val EN_NOTICE: Map<String, String> = mapOf(
    // MainActivity: snackbar hasil simpan/ekspor.
    "Simpan log dibatalkan — tidak ada file tertulis" to "Saving the log was cancelled — no file was written",
    "Ekspor log gagal — file tidak tertulis" to "Log export failed — no file was written",
    "Simpan PNG QR dibatalkan — tidak ada file tertulis" to "Saving the QR PNG was cancelled — no file was written",
    "Simpan PNG QR gagal — file tidak tertulis" to "Saving the QR PNG failed — no file was written",
    "Simpan ekspor konfig dibatalkan — tidak ada file tertulis" to "Saving the config export was cancelled — no file was written",

    // HomeViewModel: notice Beranda.
    "Tidak ada konfig aktif — impor atau buat konfig dulu" to "No active config — import or create a config first",
    "Koneksi gagal — lihat log untuk alasannya" to "Connection failed — see the log for the reason",
    "Koneksi terputus — lihat log" to "Connection dropped — see the log",
    "Memutuskan koneksi..." to "Disconnecting...",
    // Koreksi mock v0.2.51: notifikasi kill switch jelas.
    "Menghubungkan — kill switch menahan internet sampai tunnel siap. Ketuk DISCONNECT untuk membatalkan." to "Connecting — the kill switch is holding internet until the tunnel is ready. Tap DISCONNECT to cancel.",
    "Tunnel terputus — kill switch menahan internet. Ketuk DISCONNECT untuk melepas blokir dan memakai internet biasa." to "Tunnel dropped — the kill switch is holding internet. Tap DISCONNECT to release the block and use normal internet.",
    "Membatalkan koneksi..." to "Cancelling the connection...",
    "Sedang memutus koneksi — tunggu sebentar" to "Disconnecting — please wait a moment",
    "Belum ada konfig — impor konfig dulu" to "No config yet — import a config first",
    "Sedang menghubungkan — batalkan dulu untuk mengubah pilihan" to "Connecting — cancel first to change the selection",
    "Putuskan dulu untuk mengubah pilihan — tunnel aktif tidak berubah" to "Disconnect first to change the selection — the active tunnel does not change",
    "Crash sebelumnya tercatat — lihat LOG" to "A previous crash was recorded — see the LOG",
    "Auto-scroll ON" to "Auto-scroll ON",
    "Auto-scroll OFF" to "Auto-scroll OFF",
    "Custom DNS ON — VPN pakai 1.1.1.1 (Cloudflare)" to "Custom DNS ON — the VPN uses 1.1.1.1 (Cloudflare)",
    "Custom DNS OFF — VPN pakai DNS dari konfig" to "Custom DNS OFF — the VPN uses the DNS from the config",
    "Panel Log Mini: ON" to "Mini Log Panel: ON",
    "Panel Log Mini: OFF" to "Mini Log Panel: OFF",
    "Belum ada log untuk dihapus" to "No log to clear yet",
    "Log dibersihkan" to "Log cleared",
    "Belum ada konfig aktif — impor konfig dulu sebelum ekspor" to "No active config yet — import a config before exporting",
    "Ekspor dibatalkan: file .lwk gagal uji impor-balik, tidak ada file dibuat" to "Export cancelled: the .lwk file failed the re-import test, no file was created",
    "File ekspor berisi kredensial — simpan/bagikan hati-hati" to "The export file contains credentials — store/share it carefully",
    "Ekspor terkunci dibatalkan: file gagal uji buka/impor-balik, tidak ada file dibuat" to "Locked export cancelled: the file failed the unlock/re-import test, no file was created",
    "Ekspor gagal — file tidak tertulis" to "Export failed — no file was written",
    "Belum ada log untuk disalin" to "No log to copy yet",
    "Mengecek ulang IP…" to "Rechecking IP…",
    "Tunggu status koneksi selesai — IP dicek ulang otomatis sesudahnya" to "Wait for the connection state to finish — the IP will be rechecked automatically afterwards",
    "Mengecek ulang IP provider…" to "Rechecking provider IP…",
    "Cek IP provider gagal: semua layanan tidak terjangkau — ketuk Perbarui IP untuk coba lagi" to "Provider IP check failed: all services are unreachable — tap Refresh IP to try again",

    // ToolsViewModel: notice Utilitas.
    "Bagikan Tunnel dimatikan: tunnel tidak lagi CONNECTED" to "Share Tunnel turned off: the tunnel is no longer CONNECTED",
    "Per-app VPN: semua aplikasi lewat VPN (berlaku CONNECT berikutnya)" to "Per-app VPN: all apps use the VPN (applies on the next CONNECT)",
    "Ping dibuang: host aktif berganti, jalankan lagi." to "Ping discarded: the active host changed, run it again.",
    "Gagal cek IP: sesi SOCKS tunnel tidak tersedia" to "IP check failed: the tunnel SOCKS session is unavailable",
    "Tes DNS gagal: sesi SOCKS tunnel tidak tersedia" to "DNS test failed: the tunnel SOCKS session is unavailable",
    "Cache sudah kosong" to "Cache is already empty",
    "Hotspot lokal tidak didukung di Android 7 (butuh Android 8+)" to "Local hotspot is not supported on Android 7 (needs Android 8+)",
    "Hotspot gagal: WifiManager tidak tersedia di perangkat ini" to "Hotspot failed: WifiManager is unavailable on this device",
    "Hotspot lokal sedang dinyalakan…" to "Local hotspot is turning on…",
    "Hotspot lokal dimatikan" to "Local hotspot turned off",
    "Hotspot gagal: kesalahan umum" to "Hotspot failed: general error",
    "Hotspot gagal: mode Wi-Fi tidak kompatibel" to "Hotspot failed: incompatible Wi-Fi mode",
    "Hotspot gagal: tidak ada kanal tersedia" to "Hotspot failed: no channel available",
    "Hotspot gagal: tethering tidak diizinkan di perangkat ini" to "Hotspot failed: tethering is not allowed on this device",
    "Izin dibutuhkan untuk hotspot lokal — izinkan lalu coba lagi" to "Permission is needed for the local hotspot — allow it, then try again",
    "Hotspot lokal dibatalkan — bila sistem telanjur menyalakannya, langsung dimatikan." to "Local hotspot cancelled — if the system had already turned it on, it is turned off right away.",
    "Load Balance ON — pilih Profil A dan B yang berbeda dulu" to "Load Balance ON — choose different Profile A and B first",
    "Load Balance ON — Profil A dulu, gagal dicoba Profil B sekali" to "Load Balance ON — Profile A first; on failure, Profile B is tried once",
    "Load Balance ON — ping terakhir lebih kecil dicoba dulu, gagal dicoba profil lain sekali" to "Load Balance ON — the smaller last ping is tried first; on failure, the other profile is tried once",
    "Load Balance ON — giliran A/B tiap CONNECT, gagal dicoba profil lain sekali" to "Load Balance ON — A/B take turns on each CONNECT; on failure, the other profile is tried once",
    "Load Balance OFF" to "Load Balance OFF",
    "Profil yang sama tidak bisa jadi A dan B — konfig itu sudah Profil B" to "The same profile cannot be both A and B — that config is already Profile B",
    "Profil yang sama tidak bisa jadi A dan B — konfig itu sudah Profil A" to "The same profile cannot be both A and B — that config is already Profile A",
    "Bagikan Tunnel dimatikan" to "Share Tunnel turned off",
    "Bagikan Tunnel butuh tunnel CONNECTED dulu (mode OpenVPN tidak punya SOCKS sesi)" to "Share Tunnel needs a CONNECTED tunnel first (OpenVPN mode has no session SOCKS)",
    "Ganti IP Terjadwal OFF." to "Scheduled IP Change OFF.",

    // AutoPingSettings.validationProblem (nilai konstanta
    // bawaan/batas sudah terisi persis seperti tampil).
    "Target STUN harus host tanpa spasi (mis. stun.cloudflare.com)" to "STUN target must be a host without spaces (e.g. stun.cloudflare.com)",
    "Port STUN harus 1-65535" to "STUN port must be 1-65535",
    "URL tidak valid (mis. https://www.google.com)" to "Invalid URL (e.g. https://www.google.com)",
    "URL harus http:// atau https://" to "URL must be http:// or https://",
    "URL harus punya host (mis. https://www.google.com)" to "URL must have a host (e.g. https://www.google.com)",
    "Interval harus 3-300 detik" to "Interval must be 3-300 seconds",
    "Batas waktu harus 1-30 detik" to "Timeout must be 1-30 seconds",
    "Ambang kegagalan harus 1-20 kali" to "Failure threshold must be 1-20 times",
    "Jeda coba ulang harus 3-300 detik" to "Retry delay must be 3-300 seconds",

    // ConfigValidator: alasan CONNECT ditolak.
    "SlowDNS DoT: resolver wajib host:853 (mis. dns.example:853) — perbaiki di editor atau pilih Otomatis/UDP" to "SlowDNS DoT: the resolver must be host:853 (e.g. dns.example:853) — fix it in the editor or choose Automatic/UDP",
    "Pin SHA256 Hysteria2 harus hex 64 karakter (boleh dipisah ':') atau kosongkan di editor" to "The Hysteria2 SHA256 pin must be 64 hex characters (may be separated by ':') or be cleared in the editor",
    "Username/password SSH kosong — isi akun SSH di editor (bagian inti) atau impor konfig yang berisi akun" to "SSH username/password is empty — fill in the SSH account in the editor (core section) or import a config that contains an account",
    "Metode SlowDNS aktif tapi nameserver/public key DNSTT kosong — isi di bagian Lanjutan editor atau matikan SlowDNS" to "The SlowDNS method is active but the DNSTT nameserver/public key is empty — fill it in the editor's Advanced section or turn SlowDNS off",
    "Username/password SSH kosong — SlowDNS tetap butuh akun SSH" to "SSH username/password is empty — SlowDNS still needs an SSH account",
    "Nameserver DNSTT kosong — isi nameserver SlowDNS di editor" to "DNSTT nameserver is empty — fill in the SlowDNS nameserver in the editor",
    "Public key DNSTT kosong — isi public key SlowDNS (64 karakter hex) di editor" to "DNSTT public key is empty — fill in the SlowDNS public key (64 hex characters) in the editor",
    "SlowDNS tempelan aktif tapi nameserver/public key DNSTT kosong — isi di Lanjutan > Metode Gabungan editor" to "The attached SlowDNS is active but the DNSTT nameserver/public key is empty — fill it in the editor under Advanced > Combined Methods",
    "Auth/password Hysteria2 kosong — isi di editor" to "Hysteria2 auth/password is empty — fill it in in the editor",
    "Profil OpenVPN (.ovpn) kosong — tempel profil dari penyedia server di editor" to "The OpenVPN (.ovpn) profile is empty — paste the profile from your server provider in the editor",
    "Username/password akun UDP Custom kosong — isi di editor" to "The UDP Custom account username/password is empty — fill it in in the editor",

    // V2RayConfigBuilder.validate.
    "UUID V2Ray kosong — impor konfig V2Ray yang berisi UUID (vmess:// / vless:// atau ekspor terbuka/.lwk dengan field v2ray_uuid)" to "V2Ray UUID is empty — import a V2Ray config that contains a UUID (vmess:// / vless:// or an open export/.lwk with the v2ray_uuid field)",
    "Password Trojan kosong — impor konfig Trojan yang berisi password" to "Trojan password is empty — import a Trojan config that contains a password",
    "Password Shadowsocks kosong — impor konfig yang berisi password" to "Shadowsocks password is empty — import a config that contains a password",
    "Metode Shadowsocks kosong — impor konfig yang berisi metode enkripsi" to "Shadowsocks method is empty — import a config that contains an encryption method",
    "WireGuard butuh private key + public key — impor konfig yang berisi keduanya" to "WireGuard needs a private key + public key — import a config that contains both",
    "Private key WireGuard tidak valid — harus Base64 32 byte (44 karakter, diakhiri '=')" to "Invalid WireGuard private key — it must be 32-byte Base64 (44 characters, ending in '=')",
    "Public key WireGuard tidak valid — harus Base64 32 byte (44 karakter, diakhiri '=')" to "Invalid WireGuard public key — it must be 32-byte Base64 (44 characters, ending in '=')",
    "Preshared key WireGuard tidak valid — harus Base64 32 byte (44 karakter, diakhiri '=')" to "Invalid WireGuard preshared key — it must be 32-byte Base64 (44 characters, ending in '=')",
    "Hysteria2 tidak didukung core Xray — pilih protokol lain (VMess/VLESS/Trojan/Shadowsocks), atau pakai mode Hysteria2 standalone" to "Hysteria2 is not supported by the Xray core — choose another protocol (VMess/VLESS/Trojan/Shadowsocks), or use the standalone Hysteria2 mode",
    "REALITY butuh public key — impor konfig yang berisi reality_public_key (pbk) + short_id" to "REALITY needs a public key — import a config that contains reality_public_key (pbk) + short_id",

    // SlowDnsV2Ray: masalah kombinasi/batas client terpin.
    "SlowDNS tempelan tidak bisa digabung JSON Xray mentah — kosongkan JSON mentah atau matikan chip SlowDNS." to "Attached SlowDNS cannot be combined with raw Xray JSON — clear the raw JSON or turn off the SlowDNS chip.",
    "SlowDNS tempelan V2Ray wajib tanpa TLS/REALITY — matikan TLS/SNI dan REALITY." to "Attached SlowDNS on V2Ray must be without TLS/REALITY — turn off TLS/SNI and REALITY.",
    "Resolver SlowDNS TCP tersimpan, tapi client DNSTT terpin belum mendukung DNS-over-TCP (hanya UDP/DoH/DoT) — ganti Jenis SlowDNS ke UDP/DoH/DoT untuk connect." to "A SlowDNS TCP resolver is stored, but the pinned DNSTT client does not support DNS-over-TCP yet (only UDP/DoH/DoT) — change the SlowDNS Type to UDP/DoH/DoT to connect.",

    // Hasil core: Ping / PublicIpInfo / DnsClient /
    // ConnectivityTest / IpRenew.
    "kesalahan tidak diketahui" to "unknown error",
    "cek dibatalkan" to "check cancelled",
    "layanan tidak terjangkau" to "service unreachable",
    "respons tidak valid" to "invalid response",
    "DNS gagal" to "DNS failed",
    "TLS di-reset" to "TLS was reset",
    "jaringan belum stabil" to "network not stable yet",
    "timeout" to "timeout",
    "tidak bisa membuka socket UDP" to "could not open a UDP socket",
    "I/O error" to "I/O error",
    "respons terlalu pendek" to "response too short",
    "ID tidak cocok" to "ID mismatch",
    "tidak ada jawaban" to "no answer",
    "DNS gagal: SOCKS menolak greeting UDP" to "DNS failed: SOCKS rejected the UDP greeting",
    "DNS gagal: UDP ASSOCIATE ditolak SOCKS" to "DNS failed: UDP ASSOCIATE was rejected by SOCKS",
    "DNS gagal: balasan UDP SOCKS tidak valid" to "DNS failed: invalid SOCKS UDP reply",
    "SOCKS menolak greeting" to "SOCKS rejected the greeting",
    "HTTP gagal: SOCKS menolak greeting" to "HTTP failed: SOCKS rejected the greeting",
    "Gagal: peran asisten digital belum aktif, mode pesawat tidak dicoba diubah. Aktifkan dulu atau ganti manual di pengaturan." to "Failed: the digital assistant role is not active yet, airplane mode was not changed. Enable it first or change it manually in settings.",
    "Dilewati: mode pesawat sedang menyala, tidak diubah." to "Skipped: airplane mode is on, it was not changed.",
    "Gagal: HP menolak mengubah mode pesawat dari aplikasi (nilai sistem tidak berubah). Ganti manual lewat pengaturan." to "Failed: the phone refused to change airplane mode from the app (the system value did not change). Change it manually in settings.",
    "Mode pesawat menyala tapi gagal dimatikan dari aplikasi — matikan manual di pengaturan sekarang." to "Airplane mode is on but could not be turned off from the app — turn it off manually in settings now.",
    "Mode pesawat dinyalakan 3 detik lalu dimatikan. IP seluler mungkin berganti, tidak dijamin berbeda." to "Airplane mode was turned on for 3 seconds, then off. The mobile IP may change, but a different one is not guaranteed."
)
