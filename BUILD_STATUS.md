# Status build APK (diperbarui 2026-12-14)

**APK debug ADA dan sudah dites di HP user.** Jalur build yang
terbukti adalah **GitHub Actions** (`.github/workflows/build-apk.yml`):
push ke `main` memicu run "Build APK (debug)" (JDK 17 Temurin,
SDK 34, NDK 27.2.12479018, Gradle 8.7) dan mengunggah artifact
`luwaklieuk-debug-apk` (retensi 14 hari).

- Run #3 (2026-12-12): build hijau pertama, APK v0.1.0-skeleton
  dites user.
- Run #18 (2026-12-12): v0.1.1 gabungan (Daftar Server + V2Ray +
  Statistik + Auto Ping) hijau, dites user di perangkat.
- Run #19 (2026-12-12): perbaikan splash/import .dark/UI hijau.
- Run #20 (2026-12-13): v0.1.2 (tidy + impor .dark asli)
  hijau, dites user — impor iflix-Jabar.dark jalan.
- Run #22 (2026-12-13): v0.1.3 (engine SSH Direct/SSL/TLS/
  Payload + layout CONNECT) hijau; APK terkirim, tes
  CONNECT di perangkat belum dilaporkan user.
- Run #23 (2026-12-13): v0.1.4 redesign Home hijau; dites
  user di perangkat (jalan; chip/CONNECT terpotong).
- Run #24 (2026-12-14): v0.1.5 gagal compile (komentar
  bersarang); diperbaiki dan di-push ulang.
- Run #26 (2026-12-14): v0.1.6 hijau, APK terkirim ke user.
- Run #28 (2026-12-14): v0.1.8 hijau, APK terkirim ke user.
- Versi sekarang di kode: **0.1.9 (versionCode 10)** —
  CONNECT naik tepat di bawah tab SSH|LOG, Impor/Ekspor
  hilang dari Home (tetap di drawer + Config), kartu
  ringkasan config aktif rapi (Server/SNI/Payload/Custom IP,
  kosong = teks jelas). Di atas 0.1.8 (rapih halaman Config)
  dan 0.1.7:
  engine Shadowsocks + WireGuard standalone lewat outbound
  Xray (plugin SS gagal jujur; kunci WG tervalidasi Base64
  32 byte; address/allowed IPs/MTU bisa diedit; impor
  ss://, .dark SHADOWSOCKS, dan JSON protocol
  shadowsocks/wireguard masuk mode standalone-nya).
  Skeleton tersisa 5 mode: UDP Custom, SlowDNS, OpenVPN,
  Psiphon, Hysteria2. Belum terverifikasi build/perangkat/
  server asli sampai run CI hijau dan user mengetes.
  Basis sebelumnya 0.1.6:
  Home tanpa kartu KONFIG AKTIF + tanpa navigasi bawah,
  impor .dark 8 tipe/.hc/.oc/.ehi-jujur/URI, ketuk file
  .dark, editor manual config, plus importer export JSON
  terbuka 3 skema asli (HTTP Custom array config multi-
  entri, HTTP Injector flat, skema Encrypted* bernilai
  polos) terdeteksi dari isi file. Config tersegel
  .hc/.ehi/.dark terenkripsi tetap tidak terbaca (bukti
  dari file asli user). Belum terverifikasi build/
  perangkat sampai run CI hijau dan user mengetes.

APK hanya ARM (armeabi-v7a + arm64-v8a), minSdk 24 (Android 7),
targetSdk 34. Ukuran universal ~96 MB, varian per-chip ~58 MB (core Xray untuk V2Ray). Debug
ditandatangani keystore tetap (`app/debug.keystore.b64`) supaya
bisa menimpa versi debug sebelumnya.

## Build lokal di environment ini: masih terblokir

Gradle tidak bisa jalan di sandbox ini: proses Java tidak bisa
TCP (termasuk loopback), jadi daemon Gradle gagal berkomunikasi
dengan client-nya. Ini batasan environment, bukan kode aplikasi.
Konsekuensinya: **GitHub Actions adalah compiler pertama** —
kode yang di-push belum tentu terkompilasi sampai run-nya hijau.
Disiplin preflight (cek import, verifikasi API via javap,
batch satu push) ada untuk meminimalkan siklus gagal.

Alternatif lokal: Android Studio (JDK 17, SDK 34, build-tools
34.0.0, NDK 27.2.12479018) atau Gradle 8.7 terpasang — repo
tidak membawa Gradle wrapper karena `gradle-wrapper.jar` biner
tidak bisa lewat push snapshot teks ke GitHub.

## Catatan riwayat

- Source tun2socks hev-socks5-tunnel 2.21.0 (MIT) di-vendor
  sebagai source di `app/src/main/jni/hev-socks5-tunnel/`.
- libv2ray AAR (Xray-core, 2dust/AndroidLibXrayLite v26.12.11)
  tidak di-commit (biner 62 MB); Gradle mengunduhnya saat build
  dengan pin ukuran persis. Lihat `docs/V2RAY_CORE.md`.
- File workflow tidak bisa diubah lewat API GitHub (integrasi
  tidak punya izin Workflows); perubahan workflow harus lewat
  web UI GitHub.


## Audit menyeluruh 0.1.10 (2026-12-14)

Audit menu/mode/kegunaan dari kode: drawer dideduplikasi
(Luwak Cloud/Pencari IP/Share Net dihapus — duplikat/menyesatkan),
label jujur (DNS Cloudflare 1.1.1.1, Panel Log Mini, Hotspot
Lokal), chip 5 mode kerangka bertanda titik, ringkasan konfig
adaptif per mode, toggle Custom IP mati-fungsi dihapus (field
tetap tersimpan, berlabel belum dipakai engine), peringatan
mode chip vs mode konfig saat CONNECT, chip terkunci saat
terhubung, dialog konfirmasi ekspor (kredensial) + hapus
konfig, banner hasil tidak basi, istilah "Konfig" diseragamkan.
7 engine nyata, 5 kerangka gagal jujur. Build 0.1.10 belum
terverifikasi sampai CI hijau; belum dites di perangkat.
Antrean besar (sengaja tidak dikerjakan batch ini): engine
Hysteria2/SlowDNS/UDP Custom/OpenVPN/Psiphon, UDP ASSOCIATE
SSH, verifikasi loop TUN/protect(), status connecting,
field mati (proxy/payloadEnhanced/mux) diimplementasikan.

## Batch Hysteria2 0.1.11 (2026-12-14)

Engine Hysteria2 sekarang nyata: biner client resmi Hysteria
v2.14.0 (MIT, HyNetworks/hysteria) sebagai subprocess.
Gradle mengunduh `hysteria-android-arm64` (23.342.384 B,
sha256 7d3c67ed…d9eb) dan `hysteria-android-armv7`
(24.279.212 B, sha256 610e9730…dddf) saat build dengan pin
ukuran + SHA256, memaketkannya sebagai jniLibs
`libhysteria.so` per ABI dari `build/generated` (biner tidak
di-commit). `useLegacyPackaging=true` (extractNativeLibs)
supaya .so diekstrak ke nativeLibraryDir dan bisa dieksekusi
di targetSdk 34 — APK terkompresi lebih kecil, install
mengekstrak semua .so. Field config baru: auth (fallback
password V2Ray), obfs salamander/gecko + password, TLS
insecure/pinSHA256, bandwidth up/down Mbps, port range
(port hopping); ikut tersimpan di Daftar Server, ekspor
.lwk, dan extras Intent service. Client jalan `lazy: false`
(handshake + auth saat CONNECT), Started hanya bila SOCKS
lokal menerima koneksi dan proses hidup; config YAML berisi
auth ada di filesDir internal dan dihapus saat stop/gagal.
Loop TUN: socket QUIC proses anak tidak bisa di-protect()
dari Kotlin, jadi untuk mode ini host domain diresolusi
sebelum TUN naik (SNI tetap domain asli) dan IP server
dikecualikan dari route TUN via prefix splitting
0.0.0.0/0 (excludeRoute API 33 tidak dipakai, minSdk 24).
Skeleton tersisa 4 mode: UDP Custom, SlowDNS, OpenVPN,
Psiphon (8 engine nyata). Belum terverifikasi sampai CI
hijau, APK terinspeksi (libhysteria.so per ABI +
extractNativeLibs), dan CONNECT ke server Hysteria2 asli
dites di perangkat.
