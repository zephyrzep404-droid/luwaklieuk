# Berkontribusi ke Luwaklieuk

Terima kasih sudah mau membantu Luwaklieuk, aplikasi VPN tunneling Android
(Kotlin / Jetpack Compose) dengan gaya tampilan dan cara kerja mode khas
Luwaklieuk.

## Cara membantu

1. **Laporan bug / saran** — buka Issue memakai template yang tersedia.
   Sertakan versi app, mode/metode yang dipakai, langkah reproduksi, dan log
   (saring dulu username, password, dan host akunmu — jangan pernah posting
   kredensial asli).
2. **Pull request** — fork repo ini, buat branch dari `main`, kerjakan satu
   fokus per PR, lalu buka PR memakai template. Jelaskan perubahan, alasan,
   dan cara mengujinya.
3. **Tes perangkat** — hasil tes CONNECT di HP asli (mode, server jenis apa,
   log) sangat berharga; laporkan lewat Issue.

## Aturan main

- **Jujur soal status.** Jangan klaim mode/fitur bekerja sebelum terbukti.
  Mode yang belum ada engine-nya harus gagal dengan pesan jelas, bukan
  pura-pura connect. Tombol/menu tidak boleh pajangan.
- **Tanpa kredensial.** Jangan commit config asli, password, token, atau
  keystore rilis. Contoh/fixture harus sintetis (host `example.com`,
  password contoh).
- **Tanpa membobol segel.** File config native tersegel dari app lain tidak
  dibaca isinya; yang didukung adalah ekspor terbuka JSON, link URI, tempel
  teks/akun, profil `.ovpn`, dan format Luwaklieuk `.lwk`.
- **Teks netral.** Penjelasan yang terlihat user hanya menyebut Luwaklieuk.
- **Lisensi core pihak ketiga** dihormati apa adanya (lihat halaman
  License & About di app dan `docs/`).

## Build

APK debug dibangun GitHub Actions (workflow Build APK). Build lokal butuh
JDK 17, Android SDK 34, NDK; core native diunduh/dibangun terpin saat build.
Min SDK 24, ABI ARM (armeabi-v7a + arm64-v8a).

## Kode etik

Lihat [CODE_OF_CONDUCT.md](CODE_OF_CONDUCT.md).
