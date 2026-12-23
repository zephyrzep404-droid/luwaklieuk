# Luwaklieuk Tunnel VPN

Aplikasi VPN tunneling Android (Kotlin / Jetpack Compose) — **Luwaklieuk**.
Gaya tampilan dan cara kerja mode sendiri khas Luwaklieuk.

## Tentang proyek

Luwaklieuk adalah aplikasi VPN tunneling dengan 12 mode (SSH Direct,
SSH Websocket, SSH TLS/SNI, SSH Payload, V2Ray, UDP Custom, SlowDNS,
OpenVPN, Psiphon, Shadowsocks, WireGuard, Hysteria2), metode gabungan
Payload/Enhanced/TLS/SlowDNS, impor ekspor terbuka JSON / link URI / tempel
teks / profil `.ovpn` / format `.lwk`, editor manual per mode, Auto Ping,
dan Tools. Android 7 ke atas, ARM. Status jujur per mode ada di bawah dan
di `BUILD_STATUS.md` — mode yang belum ada engine-nya gagal dengan pesan
jelas, tidak pura-pura connect.

## 📣 Dicari kontributor!

Proyek ini terbuka untuk bantuan lewat **pull request**: perbaikan bug,
tes CONNECT di perangkat asli, mode/metode yang masih mangkrak, dan
dokumentasi. Mulai dari [CONTRIBUTING.md](CONTRIBUTING.md), buka Issue
memakai template, atau langsung fork dan kirim PR satu fokus. Kritik dan
saran juga bisa dikirim dari menu Kritik & Saran di dalam app.

> **Status sekarang (Batch 5, point 40): kode kandidat
> v0.2.49 (versionCode 249)** — Batch 5 release point
> 30–37, 40, dan 41. Ini **kandidat, bukan rilis publik**:
> release publik dan manifest `update.json` masih
> **v0.2.30 (versionCode 230) arm64**. Jangan menganggap
> v0.2.49 sudah dirilis ke publik sampai release workflow
> manual dijalankan pemilik, APK release-nya terukur dan
> terverifikasi, lalu manifest diperbarui.
>
> Versi sebelumnya, **v0.2.48, hijau di CI run 270**
> (debug arm64 **41.067.605 byte**). Batch 1–4 audit
> **43 point selesai dibangun** pada v0.2.45–v0.2.48;
> **tes HP gabungan versi terakhir masih utang** — selesai
> dibangun di CI bukan berarti sudah terbukti di HP.
> Ukuran release v0.2.49 **belum terukur** sampai Run
> workflow manual dijalankan.
>
> **10 dari 12 mode punya engine nyata** (SSH Direct/
> Websocket/SSL-TLS/Payload, V2Ray, SlowDNS, OpenVPN,
> Shadowsocks, WireGuard, Hysteria2); **UDP Custom dan
> Psiphon masih skeleton jujur** — config-nya bisa
> diimpor/diedit/tersimpan, tapi CONNECT gagal dengan
> pesan jelas, tidak pura-pura terhubung (alasan di
> bagian mode di bawah). CONNECT + browsing nyata lewat
> tunnel **terbukti untuk SSH SSL/TLS di HP conk** dan
> **V2Ray VMess gRPC + TLS dari laporan publik**; mode
> lain **belum terbukti** ke server asli di perangkat,
> walaupun jalur kodenya tersambung dan lolos build CI.
>
> **Build:** push ke `main` = **debug + unit test**;
> **Run workflow manual** = release dengan signing
> secret milik pemilik repo. APK **debug jangan
> dibagikan luas**. Pindah debug <-> release wajib
> **uninstall dulu** (tanda tangan beda) dan **backup/
> ekspor konfig sebelum uninstall** karena konfig ikut
> terhapus. Belum rilis Play Store (**targetSdk 34**;
> syarat Play saat ini lebih tinggi, plus kewajiban
> lain — pekerjaan tersendiri).
>
> Android 7 (API 24) sampai terbaru; APK hanya ARM
> dengan split per ABI (arm64-v8a + armeabi-v7a +
> universal). Bahasa UI utama Indonesia; pilihan
> English ada tapi **parsial** (sebagian teks masih
> Indonesia, dilabeli apa adanya di app).
>
> Catatan versi lama di file ini (termasuk v0.1.112)
> adalah **riwayat**, bukan status sekarang.

## Mode tunneling (12)

Yang mesinnya **beneran**:

- **SSH Direct / + Websocket / + SSL/TLS / + Payload** — JSch
  dengan empat cara membuka socket (TCP polos, WebSocket,
  TLS+SNI, payload HTTP), SOCKS5 lokal, latensi terukur asli.
  Detail: `docs/SSH_WEBSOCKET_CORE.md`.
- **V2Ray** — Xray-core (libv2ray AAR diunduh saat build):
  VMess/VLESS/Trojan/Shadowsocks/WireGuard/SOCKS5/HTTP,
  transport RAW/WebSocket/gRPC/HTTP Upgrade/XHTTP/mKCP,
  TLS/REALITY. Hysteria2 tidak didukung Xray-core.
  Detail: `docs/V2RAY_CORE.md`.

- **Shadowsocks + WireGuard standalone** (0.1.7) — outbound
  Xray yang sama: Shadowsocks (method/password, UDP via UoT;
  plugin SIP003 obfs/v2ray-plugin TIDAK didukung, config
  ber-plugin gagal jujur) dan WireGuard (private/public/
  preshared key tervalidasi Base64 32 byte, endpoint,
  address, allowed IPs, MTU). "Started" = core jalan + SOCKS
  siap, BUKAN server sudah menerima kredensial.

- **Hysteria2** — biner client resmi Hysteria v2.14.0
  (MIT, HyNetworks/hysteria) dijalankan sebagai subprocess:
  diunduh Gradle saat build dengan pin ukuran + SHA256 per
  ABI (arm64-v8a/armeabi-v7a), dipaketkan sebagai jniLibs
  `libhysteria.so` dan diekstrak ke nativeLibraryDir
  (useLegacyPackaging — APK terkompresi lebih kecil, install
  mengekstrak .so). QUIC/UDP, auth (fallback password
  V2Ray), obfs salamander/gecko, TLS SNI/insecure/pinSHA256,
  bandwidth up/down, port hopping. `lazy: false`, jadi
  handshake + auth terjadi saat CONNECT dan kegagalan
  terlihat; Started hanya bila SOCKS lokal siap. IP server
  dikecualikan dari route TUN (prefix splitting, host domain
  diresolusi sebelum TUN naik) supaya UDP QUIC proses anak
  tidak loop masuk TUN sendiri — konsekuensinya trafik ke IP
  server yang sama tidak lewat VPN selama mode ini jalan.

- **SlowDNS** (0.1.13) — SSH over DNSTT memakai
  dnstt-client resmi (David Fifield, lisensi CC0-1.0/
  public domain; dependensi Go flynn/noise, utls, kcp-go,
  smux berlisensi permisif). Tidak ada biner Android
  resmi, jadi Gradle membangunnya dari source terpin
  commit `0c5c52a5…` dengan toolchain Go 1.26.12 terpin
  ukuran + SHA256, cross-compile clang NDK API 24 untuk
  arm64-v8a + armeabi-v7a, dipaketkan sebagai jniLibs
  `libdnstt.so` (biner tidak di-commit) dan dijalankan
  sebagai subprocess. Alurnya: dnstt-client membuka
  listener TCP lokal, SSH (JSch) connect ke listener itu
  dan auth ke sshd upstream yang ditentukan server DNSTT
  — field SSH host/port config hanya info akun, bukan
  alamat yang di-dial. Started hanya setelah auth SSH +
  SOCKS5 lokal jalan. Resolver Otomatis/UDP/DoH/DoT (0.1.23); resolver
  kosong memakai default UDP 8.8.8.8:53
  dengan log eksplisit; hostname resolver diresolusi
  sebelum TUN naik dan IP resolver dikecualikan dari
  route TUN (prefix splitting, anti-loop UDP proses
  anak). Kecepatan tunnel DNS memang lambat. Belum dites
  ke server DNSTT asli.

- **OpenVPN** (0.1.20) — engine native OpenVPN3
  release/3.11.8 (lisensi MPL-2.0 dipilih dari dual
  AGPL/MPL) + Asio 1.32.0 + mbedTLS 3.6.8 + LZ4 1.11.1,
  dibangun Gradle dari 4 tarball terpin URL+ukuran+SHA256
  dengan glue JNI tulisan sendiri (tanpa kode
  GPL pihak lain). Jalur non-hev: core memegang TUN
  sendiri lewat callback tun_builder (alamat v4/v6,
  route/reroute/exclude prefix-splitting, DNS push vs
  toggle Cloudflare, MTU, session, per-app VPN),
  socket server di-protect(), Started hanya sesudah event
  CONNECTED core, statistik native, reconnect/sesi
  berakhir diteruskan ke status UI. Profil comp-lzo,
  cipher BF-CBC, dev tap, cert/key file eksternal,
  External PKI, dan challenge ditolak jujur presisi.
  Belum terverifikasi connect ke server asli di HP user.
  Detail: `docs/OPENVPN_CORE.md`.

Yang masih **kerangka** (2 mode): UDP Custom, Psiphon.
CONNECT di mode ini gagal dengan pesan jelas — tidak
pura-pura terhubung.

**Psiphon (fondasi 0.1.21–0.1.22, engine belum jalan):** editor
region egress + server entry kustom (.dat/JSON) + metode
Payload/TLS/SlowDNS, impor JSON flat, ringkasan Home.
Engine belum jalan: psiphon-tunnel-core berlisensi
GPL-3.0 dan jaringan Psiphon resmi butuh channel/sponsor
resmi. Keputusan pengembang: nanti memakai server
Psiphon sendiri (entry kustom dari VPS sendiri, core GPL
sebagai proses terpisah) begitu VPS siap — tidak memakai
channel/entry pihak lain. Detail: `docs/PSIPHON.md`.

**UDP Custom (persiapan jujur 0.1.14, engine belum ada):**
riset menemukan UDP Custom adalah fork
tertutup Hysteria v1 — auth PAM username/password
akun SSH, format akun `host:1-65535@username:password`
(range port UDP di-redirect server ke port layanannya),
obfs + sertifikat hard-coded di client tertutup, dan
control message login yang diubah sehingga client
Hysteria stok lolos handshake QUIC tapi macet di login.
Tidak ada source/lisensi/biner Android yang bisa dipakai,
jadi Luwaklieuk tidak membuat engine palsu, tidak
mengekstrak kunci obfs, dan tidak melabeli Hysteria stok
sebagai UDP Custom. Yang sudah jalan: field
`udpPortRange` di model/daftar server/ekspor-impor `.lwk`,
editor mode UDP Custom (Username, Password, Range Port
UDP tervalidasi, Payload/SNI opsional berlabel tersimpan),
impor akun polos `host:1-65535@username:password` /
`host:port@username:password` dari teks dan key JSON
`portRange`/`udpPortRange`, ringkasan Home (Server/Akun/
Range Port), dan log CONNECT yang menyebut field terbaca
(host, range, username — tanpa password) lalu gagal
presisi. Engine baru bisa dibuat bila ada source/izin
pengembang aslinya atau akun/server uji dari user
(lewat file config).

**OpenVPN (fondasi config 0.1.15, engine native 0.1.20):**
riset lisensi menemukan OpenVPN3 kini dual-license
AGPLv3 ATAU MPL-2.0 (sejak Sep 2024) — jalur bersih
untuk Luwaklieuk closed-source adalah memilih MPL-2.0,
dan engine 0.1.20 dibangun persis begitu: source
OpenVPN3 terpin + JNI sendiri, TANPA kode GPL
pihak lain. Fondasi 0.1.15 tetap dipakai: field
`rawOvpnConfig`, importer `.ovpn` (remote/proto/CA inline
wajib, `dev tap` ditolak, direktif berbahaya dibuang +
dicatat), config semi-terbaca tipe OPENVPN menyimpan teks .ovpn
utuh, editor paste/edit + username/password
auth-user-pass, ringkasan Home Server + Proto. Sanitasi
direktif berbahaya dijalankan lagi engine sebelum profil
diserahkan ke core. Batas jujur + yang belum terbukti:
`docs/OPENVPN_CORE.md`.

Traffic semua aplikasi lewat TUN → tun2socks native
(hev-socks5-tunnel) → SOCKS engine. Detail: `docs/TUN2SOCKS.md`.
Catatan jujur: jalur SOCKS SSH dasarnya TCP; UDP non-DNS
lewat SSH hanya bila server menyediakan BadVPN UDPGW.
Host key SSH memakai TOFU: sidik jari pertama disimpan,
yang berubah ditolak sebelum password dikirim (reset di
Keamanan & Koneksi).

## Impor config

Satu model internal `LuwakConfig`; semua importer menghasilkan
model ini sebelum connect. **Format resmi Luwaklieuk:**
`.lwk`, ekspor terbuka JSON, link URI, tempel
teks/akun, dan profil `.ovpn`. File native tersegel
tidak terbaca isinya — yang diimpor hanya bentuk
terbukanya; minta ekspor terbuka JSON/URI atau isi
manual.

- `.lwk` — format asli Luwaklieuk (JSON terbuka).
- Ekspor terbuka JSON (array config multi-entri, flat,
  skema Encrypted* bernilai polos), JSON
  flat generik (alias host/server/address/
  endpoint, user/pass, sni/servername, ns/pubkey,
  customDns1/2, remoteProxy + auth; protokol eksplisit
  atau sinyal kuat UUID/cipher SS/key WireGuard/
  auth+obfs Hysteria2 — tebakan disebut di catatan
  impor), link URI di key `link/url/uri`, dan JSON Xray
  mentah. Fixture sintetis: `docs/IMPORT_FIXTURES.md`.
- Semi-terbaca — bagian yang memang terbaca di-parse;
  bagian tersegel/terkunci pembuatnya
  (`encryptedLockedConfig`) tidak terbaca isinya —
  import gagal dengan pesan itu, minta ekspor terbuka
  JSON/URI atau isi manual.
- File native tersegel (terkunci penuh) **tidak terbaca
  isinya** — bukan format yang didukung untuk connect;
  pakai ekspor terbuka/link URI/tempel teks di atas.
  Bentuk contoh nyata yang terbaca (profil unlocked,
  config lama/app_version, xray+slowdns, teks bebas
  multi-URI): detail `docs/MODES_AND_IMPORT.md` §3,
  fixture `docs/IMPORT_FIXTURES.md`.
- `.ovpn` — profil OpenVPN (fondasi 0.1.15, engine native
  0.1.20): remote/proto terbaca, CA inline wajib, `dev tap`
  ditolak, direktif berbahaya dibuang + dicatat, CONNECT
  memakai engine OpenVPN3 (MPL-2.0).
- Link/akun teks (0.1.17) — file teks atau tempel langsung
  di app (tombol **Tempel Link / Akun / JSON** di Config +
  drawer): `vmess://`, `vless://`, `trojan://`, `ss://`,
  `ssh://`, `hysteria2://`/`hy2://`, akun
  UDP polos `host:1-65535@username:password`, boleh banyak
  baris campur sekaligus dan subscription Base64. Semua
  yang terbaca masuk Daftar Server (pertama aktif,
  duplikat dilewati), banner menyebut jumlah
  berhasil/gagal. JSON terbuka 3 skema + JSON Xray mentah
  ber-`outbounds` juga diterima dari tempel/file; JSON
  mentah diumpan utuh ke core Xray dengan inbound SOCKS
  lokal Luwaklieuk (inbound asli JSON tidak dijalankan,
  chip/field V2Ray diabaikan selama raw terisi).

Config tersimpan di Daftar Server (lokal di HP): tap untuk
mengaktifkan, bintang favorit, hapus, Auto Ping semua server
(ping host ICMP — bukan kecepatan tunnel).

Detail mode + impor: `docs/MODES_AND_IMPORT.md`.

## Fitur lain yang sudah jalan

- Home: logo emblem luwak emas (watermark samar di latar),
  chip 12 mode, ketuk chip langsung membuka editor manual
  mode itu, tab SSH|LOG, CONNECT besar, kartu status +
  trafik yang bisa dibuka-tutup (grafik download/upload,
  IP + provider otomatis sebelum connect dan IP config
  sesudah connect), garis emas tipis memudar di kartu dan
  baris drawer. Impor/Ekspor hanya di drawer garis tiga.
  LOG menampilkan status + penjelasan singkat (termasuk
  sebab gagal), lalu ping ms + download/upload Mbps
  berkala sesuai metode Auto Ping pilihan user.
- Drawer: Daftar Server (favorit, Auto Ping semua server),
  Impor/Ekspor/Tempel, editor manual per mode, Tools
  (Per-app VPN, Hotspot Lokal — tidak membagikan internet,
  Ping, Check IP, Test DNS, Clear Cache), Auto Ping
  (Nonaktif/Keep-alive/Reset/Agresif; metode STUN/DNS/
  TCP/HTTP lewat tunnel), Keamanan & Sambungan (kill
  switch, sambung ulang otomatis), Pengaturan Log
  (prune otomatis batas baris/umur), bahasa Sistem/
  Indonesia/English (parsial), Panduan, Lisensi &
  Tentang, Kritik & Saran (email).
- Ekspor config aktif jadi file .lwk (JSON terbuka, bisa
  diimpor balik) atau .lwk terkunci kata sandi
  (PBKDF2-HMAC-SHA256 + AES-256-GCM; field dipilih
  Tampil/Private, teks promo HTML opsional, masa berlaku
  — config kedaluwarsa ditolak saat CONNECT). File polos
  BERISI kredensial, UI memberi peringatan sebelum ekspor.
- Konfig tersimpan terenkripsi AES-256-GCM dengan kunci
  Android Keystore; riwayat koneksi; widget + Quick
  Settings Tile (membuka app + status nyata, bukan toggle
  pura-pura); share config tanpa kredensial.
- Navigasi dan menu mengikuti build kandidat terakhir;
  rincian tampilan per versi ada di `BUILD_STATUS.md`.
  (Catatan lama soal tanpa navigasi bawah adalah riwayat
  versi lama, bukan status sekarang.)

## Struktur project

```
LuwaklieukTunnelVPN/
├── README.md
├── BUILD_STATUS.md
├── docs/                  # MODES_AND_IMPORT, SSH_WEBSOCKET_CORE,
│                          # V2RAY_CORE, TUN2SOCKS, OPENVPN_CORE,
│                          # HOME_AUDIT
└── app/
    ├── build.gradle.kts   # minSdk 24, targetSdk 34, ARM-only,
    │                      # libv2ray AAR + biner Hysteria diunduh saat build,
    │                      # dnstt + OpenVPN3 dibangun dari source terpin
    ├── src/test/          # unit test JVM: parser impor +
    │                      # kripto .lwk (JUnit + org.json,
    │                      # test-only, tidak masuk APK)
    └── src/main/
        ├── AndroidManifest.xml
        ├── java/com/luwaklieuk/tunnel/
        │   ├── MainActivity.kt
        │   ├── core/      # config + importer, mode/engine,
        │   │              # ssh, v2ray, openvpn, net, tools
        │   ├── service/   # LuwakVpnService + tun2socks (hev)
        │   └── ui/        # home, config, logs, tools,
        │                  # notifications, about, theme
        ├── cpp-openvpn/   # CMake + glue JNI OpenVPN3 (MPL-2.0)
        ├── jni/           # hev-socks5-tunnel (vendored, MIT)
        └── res/
```

Pondasi Home: `MainActivity -> HomeViewModel -> HomeUiState ->
HomeScreen (stateless) -> komponen`. Detail:
`app/src/main/java/com/luwaklieuk/tunnel/ui/home/README.md`.

## Build

Jalur yang terbukti: **GitHub Actions**
(`.github/workflows/build-apk.yml`, JDK 17, SDK 34,
NDK 27.2.12479018, Gradle 8.7). Push ke `main`
membangun **debug + menjalankan unit test**
(`assembleDebug`, artifact
`luwaklieuk-debug-apk`, path `debug/*.apk` berisi split
arm64/armeabi-v7a/universal); **Run workflow manual**
(`workflow_dispatch`) juga membangun **release**
(`assembleRelease`, artifact `luwaklieuk-release-apk`,
path `release/*.apk`). Retensi artifact 14 hari. Repo
tidak membawa Gradle wrapper (file biner tidak bisa
lewat push snapshot teks), jadi build lokal butuh
Gradle 8.7 terpasang atau Android Studio (Sync + Run).
Status build terakhir: `BUILD_STATUS.md`.

APK debug ditandatangani keystore debug tetap
(`app/debug.keystore.b64`, kredensial debug standar
android/android) supaya APK baru bisa menimpa yang lama
— hanya untuk tes, jangan dibagikan luas. Pindah
debug <-> release wajib uninstall dulu dan backup/
ekspor konfig sebelum uninstall. Release
ditandatangani keystore rilis rahasia pemilik repo
lewat secret CI (`LUWAK_*`, panduan
`docs/SIGNING_RILIS.md`); tanpa secret itu hasil release
tidak bertanda tangan rilis dan jangan didistribusikan.
Release publik yang tercatat di `update.json` masih
v0.2.30/230 arm64; ukuran release kandidat v0.2.49
belum terukur sampai Run workflow manual dijalankan
pemilik (lihat status di atas).

Unit test JVM ada di `app/src/test` (parser impor
URI/JSON/.lwk, kripto ekspor terkunci, gerbang
insecure, sanitasi log, Jalur Terpilih, IP publik, dan
lainnya): jalankan `gradle testDebugUnitTest` lokal,
dan unit test juga dijalankan CI pada push ke `main`
bersama build debug.

## Keamanan

Jangan commit config asli, password server, kunci SSH, atau file
config berisi kredensial (file config sudah
di `.gitignore`). Config impor tersimpan lokal terenkripsi
(Android Keystore) dan tidak ikut cloud backup
(`allowBackup=false`).

- **Gerbang insecure tunggal**: allowInsecure efektif,
  Hysteria2 insecure, raw JSON allowInsecure/direct luas,
  dan hostname TLS SSH yang tidak terverifikasi (SNI beda
  host / host IP) semuanya wajib disetujui lewat dialog
  sebelum CONNECT; widget dan service menolak tanpa
  persetujuan itu. SNI sama dengan host domain
  diverifikasi hostname-nya (HTTPS endpoint
  identification).
- **Masa berlaku konfig** ditegakkan di Home, widget,
  service, semua jalur sambung ulang, dan sesi yang
  sedang berjalan (diputus saat lewat masa berlaku).
- **Log Copy/Export disanitasi**: host/IP/UUID/username/
  password/token/link konfig disamarkan; log di layar
  tidak diubah.
- File native tersegel aplikasi lain **tidak dibobol** —
  yang diimpor hanya bentuk terbuka (JSON/URI/tempel/
  `.ovpn`/`.lwk`/manual); yang tersegel gagal dengan
  pesan jujur.

## Lisensi

MIT — lihat `LICENSE`. OpenVPN3 3.11.8 (engine OpenVPN
native sejak 0.1.20): dual-license AGPL-3.0-only OR
MPL-2.0, Luwaklieuk memilih **MPL-2.0** — dibangun dari
source terpin commit 4f3bdef7 tanpa modifikasi file
upstream + glue JNI sendiri di repo; corresponding
source = tarball terpin persis + glue itu (kewajiban
MPL-2.0 dicatat di `docs/OPENVPN_CORE.md` dan halaman
Lisensi & Tentang di app, drawer > TENTANG). Kode GPL
pihak lain tidak dipakai. Dependensi OpenVPN:
Asio 1.32.0 (Boost-1.0), mbedTLS 3.6.8 (Apache-2.0
dipilih), LZ4 1.11.1 (BSD-2-Clause). Komponen pihak
ketiga lain: hev-socks5-tunnel (MIT), Hysteria client
v2.14.0 (MIT, HyNetworks/hysteria — biner resmi diunduh
saat build, tidak di-commit), dnstt (CC0-1.0/public
domain, David Fifield — dibangun dari source terpin
commit saat build, biner tidak di-commit; dependensi
Go-nya berlisensi permisif), Xray-core/libv2ray
(MPL-2.0), JSch (mwiede fork), AndroidX/Compose
(Apache-2.0).

## Metode gabungan (0.1.23+) — nyata vs tersimpan

- **SSH (4 mode + SlowDNS) nyata**: metode Payload/Enhanced/
  TLS/SlowDNS bisa digabung per config; SSH Mode Standard/
  HCR (HTTP CONNECT ke host:port akun + TLS opsional).
  Urutan: SlowDNS DNSTT / TCP+proxy -> HCR -> TLS
  (SNI=sni/host, Versi SNI TLS 1.2/1.3, allowInsecure
  melewati verifikasi + log peringatan) -> Payload inject
  -> SSH. Proxy http/https/socks4/socks4a/socks5 nyata.
  Kombinasi mustahil (HCR+proxy, SlowDNS+proxy, Websocket
  tanpa Payload) gagal presisi.
- **Enhanced nyata sejak 0.1.32**: sesudah payload, banner
  SSH server dibaca & dilepas sebelum handshake JSch
  (untuk server yang macet di banner SSH). UDP non-DNS
  lewat SSH memakai klien BadVPN UDPGW (butuh
  badvpn-udpgw di server; ini bukan protokol UDP Custom).
- **SlowDNS resolver Otomatis/UDP/DoH/DoT nyata**:
  dnstt-client terpin mendukung -udp/-dot/-doh.
- **Token payload**: server/per-protokol/proxy/SNI/request
  ([ua] [auth] [ws_key] [method] [protocol]), [crlf*2],
  escape \r \n, case-insensitive, [split]/[delay] benar-benar
  memecah write (delay 1 detik), [rotate=a;b]/[random=a;b].
  [raw]/[real_raw]/[realData]/[netData] belum terverifikasi
  -> kosong + log. Panduan di drawer > Panduan Token & Proxy.
- **V2Ray**: TLS/SNI/allowInsecure nyata via security Xray;
  Payload/SlowDNS di atas Xray tersimpan, belum dipakai.
- **OpenVPN/Psiphon/UDP Custom**: metode tersimpan + editor +
  ringkasan; OpenVPN memakai TLS profil .ovpn, Psiphon/UDP
  engine belum ada. SNI UDP kosong = otomatis pakai host.
- Config lama: default metode diturunkan dari mode lama
  (SSH_SSL_TLS->TLS, SSH_PAYLOAD/Websocket->Payload,
  SLOW_DNS->SlowDNS), migrasi tidak merusak.
