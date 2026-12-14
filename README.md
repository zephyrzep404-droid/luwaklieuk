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

> **Status: v0.1.29 (30), debug.** UX chip-ke-editor: ketuk chip mode di Home langsung membuka editor manual mode itu (mode sama dengan config aktif = edit config aktif; beda = editor config baru mode chip, config aktif tidak diubah diam-diam, simpan = entri baru dan jadi aktif hanya sesuai toggle editor; terkunci saat connecting/connected). SNI tampil jelas: chip SSH TLS/SNI, mode SSH + SSL/TLS (SNI), metode TLS/SNI, field SNI di bagian inti editor bila mode/metode TLS aktif (tidak terkubur di Lanjutan), panduan singkat di Home/editor/Panduan. Anti fake-connect dipertahankan: CONNECT selalu mode config aktif, chip beda ditolak. Di atasnya v0.1.28 (29): Perbaikan tes perangkat: socket SSH di-bind sebelum protect() (akar protect gagal + TLS reset) dan protect gagal menggagalkan CONNECT jujur; CONNECT selalu mode config aktif (chip beda ditolak + diarahkan buat/pilih config mode itu) + validasi kredensial per mode sebelum engine; disconnect dikonfirmasi cepat (TUN ditutup dulu, engine stop dibatasi); editor manual bertahap (inti dulu, Metode/Proxy/DNS di Lanjutan yang dilipat); splash neon menyambung dari splash sistem hitam+logo dan Home sesuai mock. Di atasnya v0.1.27 (28): Diet ukuran: R8 minify+shrinkResources debug/release (keep-rules JNI/libv2ray/JSch), dependensi tak terpakai dibuang; baseline terukur APK arm64 0.1.23 = 53.886.408 B (dex 16,5 MB, geo 8,7 MB, core native 27 MB terkompresi), hasil diet diukur dari artifact CI. Di atasnya v0.1.26: sapu teks netral lanjutan. Di atasnya v0.1.25: Teks penjelasan di
> app + repo netral: format resmi yang disebut hanya
> Luwaklieuk (.lwk, ekspor terbuka JSON, link URI,
> tempel teks/akun, profil .ovpn); label sumber netral
> (Ekspor terbuka / Semi-terbaca / Tempel teks), file
> native tersegel tidak terbaca isinya — minta ekspor
> terbuka JSON/URI atau isi manual. Kemampuan membaca
> bentuk terbuka/semi-terbaca dari contoh nyata tetap
> jalan diam-diam (parser v0.1.24: profil unlocked,
> 4 mode inject + Encrypted* polos, config[] lama +
> app_version outbounds/selectedMethods, xray+slowdns,
> teks bebas multi-URI + vmess slowdns/onering/alpn).
> Di atasnya v0.1.23:
> metode gabungan
> Payload/Enhanced/TLS/SlowDNS + SSH Standard/HCR +
> SlowDNS UDP/DoH/DoT + token payload/proxy skema +
> halaman Panduan (detail di akhir file). Di atasnya
> v0.1.22: Engine OpenVPN native
> (OpenVPN3 3.11.8 MPL-2.0 + JNI sendiri, dibangun dari
> source terpin saat build; jalur TUN/protect/DNS push/
> statistik tersambung penuh di kode, native ter-compile
> kedua ABI lokal, BELUM terverifikasi connect server asli
> di HP — detail `docs/OPENVPN_CORE.md`). Di atasnya
> v0.1.19 parser JSON diperluas:
> JSON flat generik lintas app (alias toleran huruf besar/
> underscore, routing V2Ray/SS/WireGuard/Hysteria2 flat
> tidak jatuh ke SSH, tebakan sinyal kuat dicatat),
> customDns2 + auth remote proxy benar-benar tersimpan dan
> dipakai, field semi-terbaca yang tak dipakai dicatat
> jujur. File native tersegel tetap tidak terbaca.
> APK debug dibangun GitHub Actions.
> v0.1.4 sudah dites di HP user (redesign Home jalan; chip SSH
> Websocket + teks CONNECT sempat terpotong — diperbaiki di
> 0.1.5; tes CONNECT SSH+SSL/TLS belum dilaporkan).
> v0.1.5 = Home tanpa kartu KONFIG AKTIF, tanpa navigasi bawah,
> impor semi-terbaca 8 tipe + ekspor terbuka (terkunci
> tetap jujur tidak terbaca)/URI vmess-vless-trojan-ss-ssh,
> ketuk file config dari file manager, editor manual
> config adaptif per mode.
> v0.1.6 = importer ekspor terbuka JSON 3 skema asli:
> array config multi-entri, flat, skema Encrypted*
> bernilai polos — terdeteksi dari isi file.
> Config tersegel terenkripsi tetap tidak terbaca.
> v0.1.7 = engine Shadowsocks + WireGuard standalone via
> outbound Xray. v0.1.8 = rapih halaman Config (banner hasil
> impor + Ke Home—CONNECT). v0.1.9 = CONNECT naik tepat di
> bawah tab SSH|LOG, Impor/Ekspor hilang dari Home (tetap di
> drawer + Config), kartu ringkasan config aktif rapi.
> v0.1.10 = audit menu/mode (drawer dedup, chip kerangka
> bertanda, ringkasan adaptif). v0.1.11 = engine Hysteria2.
> v0.1.12 = status CONNECTING anti dobel-ketuk + batal,
> toggle drawer tersimpan, drawer Buat Konfig Baru langsung
> editor, back/draft editor anti-rotasi, ekspor log .txt,
> Quick Settings Tile (ketuk membuka app, bukan toggle
> pura-pura), proxy HTTP CONNECT + Custom IP mode SSH,
> mux Xray VMess/VLESS tanpa flow, protect() socket SSH.
> Payload Enhanced tetap berlabel belum dipakai (semantik
> belum terverifikasi). v0.1.13 = engine SlowDNS nyata
> (SSH over DNSTT, UDP saja; belum dites ke server DNSTT
> asli). v0.1.14 = persiapan jujur UDP Custom (model/
> editor/importer/ringkasan/log akun + range port; engine
> BELUM ada — client resmi tertutup, lihat di bawah).
> v0.1.15 = fondasi config OpenVPN batch 1 (field
> rawOvpnConfig, importer .ovpn, editor paste/edit,
> ringkasan Server/Proto, log skeleton presisi; engine
> native OpenVPN3 MPL-2.0 menyusul, lihat di bawah).
> v0.1.16 = splash baru emblem luwak neon cyan-pink +
> cincin, LUWAKLIEUK gradien di bawah logo (bukan
> melingkar), poles tema konsisten mock (palet/radius/
> kontras chip/editor) tanpa ubah susunan menu/logika.
> v0.1.17 = celah impor sah: multi-URI satu teks/file
> (semua link vmess/vless/trojan/ss/ssh/hysteria2
> + akun UDP polos campur, subscription
> Base64; semua masuk Daftar Server, pertama aktif,
> dedup, banner menyebut jumlah berhasil/gagal), tempel
> teks/akun langsung di app (tombol di Config + drawer),
> dan engine V2Ray membaca JSON Xray mentah (config
> V2Ray semi-terbaca + skema C V2RayConfig + paste/file JSON
> Xray) — diumpan utuh ke core dengan inbound SOCKS
> lokal kita mengganti inbound asli. File native
> tersegel tetap tidak dibobol.
> Belum rilis Play Store.
> Android 7 (API 24) sampai terbaru; APK hanya ARM
> (armeabi-v7a + arm64-v8a — Helio P dan Snapdragon tercakup,
> emulator x86 tidak).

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
  ics-openvpn/GPL). Jalur non-hev: core memegang TUN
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
Engine belum dirilis karena psiphon-tunnel-core GPL-3.0
dan PropagationChannelId/SponsorId wajib dari Psiphon
Network (channel/Forge) — detail + keputusan yang
dibutuhkan: `docs/PSIPHON.md`.

**UDP Custom (persiapan jujur 0.1.14, engine belum ada):**
riset menemukan UDP Custom adalah fork
tertutup Hysteria v1 (ePro) — auth PAM username/password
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
ePro atau akun/server uji dari user (lewat file config).

**OpenVPN (fondasi config 0.1.15, engine native 0.1.20):**
riset lisensi menemukan OpenVPN3 kini dual-license
AGPLv3 ATAU MPL-2.0 (sejak Sep 2024) — jalur bersih
untuk Luwaklieuk closed-source adalah memilih MPL-2.0,
dan engine 0.1.20 dibangun persis begitu: source
OpenVPN3 terpin + JNI sendiri, TANPA kode ics-openvpn
(GPL). Fondasi 0.1.15 tetap dipakai: field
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
Catatan jujur: jalur SOCKS SSH saat ini TCP saja (UDP belum
terowongi); host key SSH belum diverifikasi.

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

- Splash screen; Home: header LUWAKLIEUK + VPN Tunneling,
  tab SSH|LOG, CONNECT besar tepat di bawah tab, semua 12
  mode sebagai chip kecil 3x4, kartu ringkasan config aktif
  (Server/SNI/Payload/Custom IP; kosong = teks jelas),
  statistik kecil ("—" kalau belum terhubung, tanpa angka
  contoh), log layar penuh di tab LOG dengan timestamp.
  Impor/Ekspor Konfig di drawer garis tiga + halaman Config,
  bukan di Home.
- Drawer garis tiga: MENU (Luwak Cloud, Daftar Server,
  Impor/Ekspor Konfig), PENGATURAN (Custom DNS + Log Panel
  Overlay toggle, Per-app VPN, Hotspot), UTILITAS (Pencari
  IP, Auto Ping, Share Net, Ping, Check IP, Test DNS,
  Clear Cache).
- Ekspor config aktif jadi file .lwk (JSON, bisa diimpor
  balik) lewat dialog simpan sistem — file BERISI
  kredensial, UI memberi peringatan sebelum ekspor.
- Share config (tanpa kredensial), daftar notifikasi in-app,
  Custom DNS (Cloudflare 1.1.1.1 / DNS config), Log Panel
  Overlay, log auto-scroll beneran + Copy/Clear.
- Tools beneran: Per-app VPN, Hotspot Lokal (tidak membagikan
  internet), Ping, Check IP, Test DNS, Clear Cache.
- Tanpa navigasi bawah: Config/Tools lewat drawer, log lewat tab LOG.

Editor manual config lengkap ada (termasuk kredensial), Quick Tile/widget,
auto-reconnect, riwayat koneksi.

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
NDK 27.2.12479018, Gradle 8.7) — artifact `luwaklieuk-debug-apk`.
Repo tidak membawa Gradle wrapper (file biner tidak bisa lewat
push snapshot teks), jadi build lokal butuh Gradle 8.7 terpasang
atau Android Studio (Sync + Run). Status build terakhir:
`BUILD_STATUS.md`.

APK debug ditandatangani keystore debug tetap
(`app/debug.keystore.b64`, kredensial debug standar
android/android) supaya APK baru bisa menimpa yang lama.
Hanya untuk debug — bukan untuk rilis.

## Keamanan

Jangan commit config asli, password server, kunci SSH, atau file
config berisi kredensial (file config sudah
di `.gitignore`). Config impor tersimpan lokal dan tidak ikut
cloud backup (`allowBackup=false`).

## Lisensi

MIT — lihat `LICENSE`. OpenVPN3 3.11.8 (engine OpenVPN
native sejak 0.1.20): dual-license AGPL-3.0-only OR
MPL-2.0, Luwaklieuk memilih **MPL-2.0** — dibangun dari
source terpin commit 4f3bdef7 tanpa modifikasi file
upstream + glue JNI sendiri di repo; corresponding
source = tarball terpin persis + glue itu (kewajiban
MPL-2.0 dicatat di `docs/OPENVPN_CORE.md` dan halaman
Lisensi & Tentang di app, drawer > TENTANG). Kode
ics-openvpn (GPL) tidak dipakai. Dependensi OpenVPN:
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

## Metode gabungan 0.1.23 — nyata vs tersimpan

- **SSH (4 mode + SlowDNS) nyata**: metode Payload/Enhanced/
  TLS/SlowDNS bisa digabung per config; SSH Mode Standard/
  HCR (HTTP CONNECT ke host:port akun + TLS opsional).
  Urutan: SlowDNS DNSTT / TCP+proxy -> HCR -> TLS
  (SNI=sni/host, Versi SNI TLS 1.2/1.3, allowInsecure
  melewati verifikasi + log peringatan) -> Payload inject
  -> SSH. Proxy http/https/socks4/socks4a/socks5 nyata.
  Kombinasi mustahil (HCR+proxy, SlowDNS+proxy, Websocket
  tanpa Payload) gagal presisi.
- **Enhanced tersimpan saja** (semantik belum terverifikasi),
  dilabeli di editor/log, tidak fake.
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
