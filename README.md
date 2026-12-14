# Luwaklieuk Tunnel VPN

Aplikasi VPN tunneling Android (Kotlin / Jetpack Compose) — **Luwaklieuk**.
Gaya tampilan sendiri, cara kerja mode ala HTTP Custom.

> **Status: v0.1.19 (20), debug.** Parser JSON diperluas:
> JSON flat generik lintas app (alias toleran huruf besar/
> underscore, routing V2Ray/SS/WireGuard/Hysteria2 flat
> tidak jatuh ke SSH, tebakan sinyal kuat dicatat),
> customDns2 + auth remote proxy benar-benar tersimpan dan
> dipakai, field .dark terbaca yang tak dipakai dicatat
> jujur. File native tersegel tetap tidak terbaca.
> APK debug dibangun GitHub Actions.
> v0.1.4 sudah dites di HP user (redesign Home jalan; chip SSH
> Websocket + teks CONNECT sempat terpotong — diperbaiki di
> 0.1.5; tes CONNECT SSH+SSL/TLS belum dilaporkan).
> v0.1.5 = Home tanpa kartu KONFIG AKTIF, tanpa navigasi bawah,
> impor .dark 8 tipe/.hc/.oc/.ehi (terkunci tetap jujur tidak
> terbaca)/URI vmess-vless-trojan-ss-ssh, ketuk file .dark dari
> file manager, editor manual config adaptif per mode.
> v0.1.6 = importer export JSON terbuka 3 skema asli: HTTP
> Custom (array config, multi-entri), HTTP Injector (flat),
> skema Encrypted* bernilai polos — terdeteksi dari isi file.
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
> (semua link vmess/vless/trojan/ss/ssh/hysteria2/
> darktunnel + akun UDP polos campur, subscription
> Base64; semua masuk Daftar Server, pertama aktif,
> dedup, banner menyebut jumlah berhasil/gagal), tempel
> teks/akun langsung di app (tombol di Config + drawer),
> dan engine V2Ray membaca JSON Xray mentah (DarkTunnel
> V2Ray Custom + skema C V2RayConfig + paste/file JSON
> Xray) — diumpan utuh ke core dengan inbound SOCKS
> lokal kita mengganti inbound asli. Config tersegel
> app lain tetap tidak dibobol.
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
  SOCKS5 lokal jalan. Resolver UDP saja (DoH/DoT belum
  didukung); resolver kosong memakai default 8.8.8.8:53
  dengan log eksplisit; hostname resolver diresolusi
  sebelum TUN naik dan IP resolver dikecualikan dari
  route TUN (prefix splitting, anti-loop UDP proses
  anak). Kecepatan tunnel DNS memang lambat. Belum dites
  ke server DNSTT asli.

Yang masih **kerangka** (3 mode): UDP Custom, OpenVPN,
Psiphon. CONNECT di mode ini gagal
dengan pesan jelas — tidak pura-pura terhubung.

**UDP Custom (persiapan jujur 0.1.14, engine belum ada):**
riset menemukan UDP Custom HTTP Custom adalah fork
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

**OpenVPN (fondasi config 0.1.15, engine menyusul):**
riset lisensi menemukan OpenVPN3 kini dual-license
AGPLv3 ATAU MPL-2.0 (sejak Sep 2024) — jalur bersih
untuk Luwaklieuk closed-source adalah memilih MPL-2.0:
engine batch berikutnya dibangun dari source OpenVPN3
terpin + JNI sendiri, TANPA kode ics-openvpn (GPL).
Batch ini fondasinya: field `rawOvpnConfig` di model/
daftar server/ekspor-impor `.lwk` (key
`raw_ovpn_config`) + Intent extras service; importer
`.ovpn` (ekstensi + ketuk file + sniffing isi) yang
memparse remote pertama (host/port) dan proto udp/tcp,
mewajibkan CA inline `<ca>`, menolak `dev tap` jujur
(Android hanya TUN), dan membuang + mencatat direktif
berbahaya (script-security/up/down/plugin/management
dst — tidak dieksekusi); DarkTunnel tipe OPENVPN kini
menyimpan teks .ovpn utuh (tidak dibuang lagi, direktif
berbahaya ditandai); editor mode OpenVPN (paste/edit
profil multi-baris + username/password auth-user-pass +
info remote/proto/CA hasil parse + peringatan); ringkasan
Home Server + Proto; log CONNECT skeleton presisi
(remote/proto/CA/auth terbaca, tanpa password/isi
sertifikat) lalu gagal menyebut engine OpenVPN3
menyusul. Username/password auth-user-pass tidak ada di
file .ovpn — diisi di editor. Batas jujur: BELUM bisa
connect OpenVPN; validasi profil sesungguhnya dan
sanitasi wajib sebelum OpenVPN3 adalah pekerjaan batch
engine native (spike build C++ OpenVPN3 + JNI + TUN/
protect + callback kredensial).

Traffic semua aplikasi lewat TUN → tun2socks native
(hev-socks5-tunnel) → SOCKS engine. Detail: `docs/TUN2SOCKS.md`.
Catatan jujur: jalur SOCKS SSH saat ini TCP saja (UDP belum
terowongi); host key SSH belum diverifikasi.

## Impor config

Satu model internal `LuwakConfig`; semua importer menghasilkan
model ini sebelum connect. Format yang diterima:

- `.lwk` — format asli Luwaklieuk (JSON terbuka).
- Ekspor terbuka JSON (HTTP Custom array config, HTTP
  Injector flat, skema Encrypted* bernilai polos), JSON
  flat generik lintas app (alias host/server/address/
  endpoint, user/pass, sni/servername, ns/pubkey,
  customDns1/2, remoteProxy + auth; protokol eksplisit
  atau sinyal kuat UUID/cipher SS/key WireGuard/
  auth+obfs Hysteria2 — tebakan disebut di catatan
  impor), link URI di key `link/url/uri`, dan JSON Xray
  mentah. Fixture sintetis: `docs/IMPORT_FIXTURES.md`.
- `.dark` semi-terbaca — bagian yang memang terbaca
  di-parse; bagian tersegel/terkunci pembuatnya
  (`encryptedLockedConfig`) tidak bisa dibaca di luar
  DarkTunnel — import gagal dengan pesan itu, minta
  ekspor terbuka atau isi manual.
- File native tersegel HTTP Custom/HTTP Injector/
  DarkTunnel (`.hc`/`.oc`, `.ehi` dkk, `.dark` terkunci
  penuh) **tidak terbaca isinya** — bukan format yang
  didukung untuk connect; pakai ekspor terbuka/link
  URI/tempel teks di atas.
- `.ovpn` — profil OpenVPN (fondasi 0.1.15): remote/proto
  terbaca, CA inline wajib, `dev tap` ditolak, direktif
  berbahaya dibuang + dicatat. Engine OpenVPN3 (MPL-2.0)
  menyusul — CONNECT masih gagal jujur.
- Link/akun teks (0.1.17) — file teks atau tempel langsung
  di app (tombol **Tempel Link / Akun / JSON** di Config +
  drawer): `vmess://`, `vless://`, `trojan://`, `ss://`,
  `ssh://`, `hysteria2://`/`hy2://`, `darktunnel://`, akun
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
│                          # V2RAY_CORE, TUN2SOCKS, HOME_AUDIT
└── app/
    ├── build.gradle.kts   # minSdk 24, targetSdk 34, ARM-only,
    │                      # libv2ray AAR + biner Hysteria diunduh saat build,
    │                      # dnstt-client dibangun dari source terpin
    └── src/main/
        ├── AndroidManifest.xml
        ├── java/com/luwaklieuk/tunnel/
        │   ├── MainActivity.kt
        │   ├── core/      # config + importer, mode/engine,
        │   │              # ssh, v2ray, net, notifications, tools
        │   ├── service/   # LuwakVpnService + tun2socks (hev)
        │   └── ui/        # home, config, logs, tools,
        │                  # notifications, theme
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
config berisi kredensial (`.lwk/.hc/.ehi/.dark/.dtunnel` sudah
di `.gitignore`). Config impor tersimpan lokal dan tidak ikut
cloud backup (`allowBackup=false`).

## Lisensi

MIT — lihat `LICENSE`. OpenVPN3 (rencana engine batch
berikutnya, belum masuk APK): dual-license AGPLv3/MPL-2.0,
Luwaklieuk memilih MPL-2.0 dan akan membangunnya dari
source terpin + JNI sendiri; kode ics-openvpn (GPL)
tidak dipakai. Komponen pihak ketiga: hev-socks5-tunnel
(MIT), Hysteria client v2.14.0 (MIT, HyNetworks/hysteria —
biner resmi diunduh saat build, tidak di-commit),
dnstt (CC0-1.0/public domain, David Fifield — dibangun dari
source terpin commit saat build, biner tidak di-commit;
dependensi Go-nya berlisensi permisif),
Xray-core/libv2ray, JSch (mwiede fork).
