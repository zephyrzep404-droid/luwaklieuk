# Status build APK (2026-12-11)

**APK BELUM ADA.** Satu blocker tersisa di environment ini (Java TCP, di luar kode aplikasi). User memilih BOTH: build di sini + build di Android Studio (repo lengkap sudah di-push ke GitHub).

## Blocker 1 — Java tidak bisa TCP (sandbox)
Semua proses Java di VM ini tidak bisa membuka koneksi TCP —
bukan cuma ke internet, tapi juga loopback 127.0.0.1. Buktinya:

- Gradle daemon start dan listen di 127.0.0.1:33105, tapi client
  Gradle membaca byte `m` (109) dan gagal:
  `Could not receive a message from the daemon` /
  `Unexpected type tag 109 found`.
- Tes Java langsung (Socket ke 127.0.0.1) menerima pesan ini
  sebagai ganti data:
  `muse: Other TCP connections is turned off for this assistant.
  To allow it, ask the user to open Muse`
- Tes Java HTTPS lewat egress proxy gagal sama:
  `NoSuchElementException at HttpURLConnection.doTunneling`.
- Tes Python loopback (Socket 127.0.0.1) BERHASIL — blokirnya
  khusus proses Java, bukan network VM secara umum.

Akibatnya Gradle tidak bisa jalan sama sekali (daemon Gradle
wajib komunikasi TCP loopback), dan download dependency Maven
lewat Java juga tidak bisa. Pesan sandbox-nya bilang TCP bisa
dibuka kalau user membuka Muse — itu yang perlu dicoba dulu.

## Blocker 2 — source tun2socks (hev) — SELESAI 2026-12-12 00:08 WIB
User menyetujui "both" (vendor ulang hev + build di Android Studio).
Source hev-socks5-tunnel 2.21.0 (commit 74a76b9, MIT, heiher)
di-vendor ulang ke app/src/main/jni/hev-socks5-tunnel/ (564 file,
semua UTF-8, tanpa binary) — commit lokal f3768a9, lalu di-push
ke GitHub bersama seluruh repo (lihat riwayat commit GitHub).
Satu blocker tersisa: Java TCP (Blocker 1).

## Yang sudah selesai dan terverifikasi
- Toolchain lengkap di /home/hatch/opt (persisten): Temurin JDK 17,
  Gradle 8.7 (AGP 8.5.2 butuh Gradle 8.7+, bukan 8.5.2 — versi
  8.5.2 tidak ada sebagai distribusi Gradle), Android SDK
  (platform-tools, android-34, build-tools 34.0.0, NDK
  27.2.12479018, cmdline-tools). aapt/aapt2/ndk-build/clang jalan.
- Repo dipulihkan: 69 file teks dari GitHub + 13 PNG logo
  diregenerasi dari foto logo asli (luwak_logo.png byte-identik
  343.709 byte dengan Base64 di LuwakLogoData.kt).
- 3 perbaikan audit-apk yang hilang ikut dipulihkan:
  ndkVersion quote, foregroundServiceType="specialUse",
  activeConfig (impor config -> CONNECT).

## Yang perlu dilakukan untuk lanjut
1. User membuka Muse (sesuai pesan sandbox) supaya TCP Java
   dibuka, atau build dijalankan di environment lain
   (Android Studio di laptop user).
2. User menyetujui pemrosesan source hev-socks5-tunnel, lalu
   vendor ulang dan jalankan `gradle assembleDebug`.
