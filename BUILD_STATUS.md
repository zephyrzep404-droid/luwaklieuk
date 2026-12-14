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
- Run #19 (2026-12-12): perbaikan splash/import semi-terbaca/UI hijau.
- Run #20 (2026-12-13): v0.1.2 (tidy + impor semi-terbaca asli)
  hijau, dites user — impor config semi-terbaca jalan.
- Run #22 (2026-12-13): v0.1.3 (engine SSH Direct/SSL/TLS/
  Payload + layout CONNECT) hijau; APK terkirim, tes
  CONNECT di perangkat belum dilaporkan user.
- Run #23 (2026-12-13): v0.1.4 redesign Home hijau; dites
  user di perangkat (jalan; chip/CONNECT terpotong).
- Run #24 (2026-12-14): v0.1.5 gagal compile (komentar
  bersarang); diperbaiki dan di-push ulang.
- Run #26 (2026-12-14): v0.1.6 hijau, APK terkirim ke user.
- Run #28 (2026-12-14): v0.1.8 hijau, APK terkirim ke user.
- Run #29 (2026-12-14): v0.1.9 hijau. Run #30: v0.1.10
  hijau, APK terverifikasi (upload link gagal server).
  v0.1.11 (Hysteria2) ter-push 26a8cb37, hasil run dicek
  terpisah.
- Versi sekarang di kode: **0.1.28 (versionCode 29)** — perbaikan tes perangkat 0.1.23: bind socket sebelum protect() + protect gagal = CONNECT gagal jujur; anti fake-connect (mode config aktif saja, chip beda ditolak, validasi per mode, JSON mentah V2Ray ikut Intent service); disconnect konfirmasi cepat (ACTION_STOP intent, TUN ditutup dulu, batas tunggu engine 2,5 dtk, session SSH dicatat sebelum connect); editor inti+Lanjutan dilipat; splash sistem hitam+logo menyambung splash neon 1,4 dtk + banner chip beda di Home. Build CI + tes perangkat BELUM terverifikasi. Di atas 0.1.27 diet ukuran dan 0.1.26 sapu teks netral; catatan lama di bawah menyebut 0.1.25 —
  teks penjelasan app+repo netral (format resmi yang
  disebut hanya Luwaklieuk: .lwk, ekspor terbuka JSON,
  link URI, tempel teks/akun, profil .ovpn; label sumber
  Ekspor terbuka/Semi-terbaca/Tempel teks; file native
  tersegel tidak terbaca isinya — minta ekspor terbuka
  JSON/URI atau isi manual), kemampuan membaca bentuk
  terbuka/semi-terbaca tetap jalan diam-diam. Di atas
  0.1.24 — parser contoh nyata (profil unlocked,
  semi-terbaca inject DNSTT/PROXY/PROXY_SNI/DIRECT_SNI +
  Encrypted* polos, config[] lama connectionMode/
  sshField, app_version outbounds/selectedMethods/
  slowDns*, xray+slowdns, teks bebas multi-URI + vmess
  slowdns/onering/allowInsecure/alpn, dedup halus);
  build CI + tes perangkat BELUM terverifikasi sampai
  run hijau.
  Di atas 0.1.23 (versionCode 24) — metode gabungan +
  token/proxy/panduan (detail akhir file). Di atas 0.1.22 (versionCode 23) —
  Psiphon intent service/summary/logInit entry-only
  dilengkapi. Di atas 0.1.21 (versionCode 22) —
  fondasi Psiphon (region/entry kustom .dat+JSON/metode
  Payload-TLS-SlowDNS end-to-end, engine tetap skeleton
  presisi: tunnel-core GPL-3.0 + channel/sponsor resmi
  wajib, docs/PSIPHON.md). Di atas 0.1.20 (versionCode 21) —
  engine OpenVPN native (OpenVPN3 release/3.11.8 MPL-2.0
  + Asio 1.32.0 + mbedTLS 3.6.8 + LZ4 1.11.1, 4 tarball
  terpin URL+ukuran+SHA256 dibangun task Gradle
  buildOpenVpn3, glue JNI sendiri cpp-openvpn +
  core/openvpn, cabang service non-hev: host Builder
  tun_builder lengkap, protect(), DNS push vs toggle
  Cloudflare, statistik native, Started hanya event
  CONNECTED, teardown asinkron; halaman Lisensi & Tentang
  di drawer; detail docs/OPENVPN_CORE.md). Native
  ter-compile lokal kedua ABI (0 warning, strip
  2,28/1,43 MB); compile Kotlin + build CI + connect
  server asli di HP BELUM terverifikasi. Di atas 0.1.19
  perluasan parser JSON (FlatJsonMapper generik lintas
  app, routing flat V2Ray/SS/WG/Hysteria2, customDns2 +
  auth remote proxy end-to-end, catatan field semi-terbaca tak
  terpakai/HWID/expiry, slowDnsSettings object dikenal),
  di atas 0.1.18 label format impor jujur dan
  0.1.17 celah impor sah (multi-URI satu teks/file + subscription
  Base64, tempel teks/akun di app, engine membaca JSON
  Xray mentah semi-terbaca/skema C dengan inbound
  SOCKS lokal kita; config tersegel tetap tidak dibobol)
  di atas basis 0.1.16 splash emblem neon + poles tema
  mock dan 0.1.15 fondasi config OpenVPN
  batch 1 (engine OpenVPN BELUM ada, OpenVPN3 MPL-2.0
  menyusul) dan 0.1.14 persiapan jujur UDP Custom dan 0.1.13
  engine SlowDNS nyata (SSH over DNSTT) dan 0.1.12: status CONNECTING/
  DISCONNECTING anti dobel-ketuk + batal nyata,
  persistensi toggle drawer, Buat Konfig Baru langsung
  editor, BackHandler editor/AppPicker, draft editor
  rememberSaveable, ekspor log .txt, Quick Settings Tile
  (membuka app + status nyata, bukan toggle), proxy HTTP
  CONNECT + Custom IP untuk mode SSH, mux Xray VMess/VLESS
  tanpa flow, protect() socket SSH. Engine nyata 10
  (SSH x4, V2Ray, Shadowsocks, WireGuard, Hysteria2,
  SlowDNS, OpenVPN native); kerangka 2: UDP Custom,
  Psiphon.
  Belum terverifikasi build/perangkat/server asli sampai
  run CI hijau dan user mengetes — termasuk CONNECT engine
  nyata ke server asli yang sampai sekarang belum pernah
  terkonfirmasi di HP user.
  Basis sebelumnya 0.1.6:
  Home tanpa kartu KONFIG AKTIF + tanpa navigasi bawah,
  impor semi-terbaca 8 tipe + ekspor terbuka jujur/URI,
  ketuk file config, editor manual config, plus importer
  ekspor terbuka JSON 3 skema asli (array config multi-
  entri, flat, skema Encrypted* bernilai polos)
  terdeteksi dari isi file. File native tersegel tetap
  tidak terbaca isinya (bukti
  dari file asli user). Belum terverifikasi build/
  perangkat sampai run CI hijau dan user mengetes.

APK hanya ARM (armeabi-v7a + arm64-v8a), minSdk 24 (Android 7),
targetSdk 34. Ukuran universal membesar sejak Hysteria2 (biner ~23-24 MB/ABI sebelum kompresi, legacy packaging); varian arm64 0.1.10 terukur 61,5 MB. Diet ukuran antrean setelah tes perangkat. Debug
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

## Batch SlowDNS 0.1.13 (2026-12-14)

Engine SlowDNS sekarang nyata: SSH over DNSTT. dnstt resmi
(David Fifield, CC0-1.0/public domain) tidak punya biner
Android resmi, jadi task Gradle `buildDnstt` membangun
`dnstt-client` dari source terpin commit
0c5c52a57d899c05428c116898941761a2ed83c2
(https://www.bamsoftware.com/git/dnstt.git, HEAD
diverifikasi persis pin itu) dengan toolchain Go 1.26.12
terpin ukuran (67.114.759 B) + SHA256, cross-compile
clang NDK API 24 (CGO_ENABLED=1, GOARM=7 untuk arm)
untuk arm64-v8a + armeabi-v7a, hasil sebagai jniLibs
`libdnstt.so` di build/generated (biner tidak di-commit,
~9 MB/ABI sebelum kompresi APK). Dependensi Go dnstt
(flynn/noise, utls, kcp-go, smux) berlisensi permisif.
Alur: subprocess `libdnstt.so -udp RESOLVER:PORT -pubkey
HEX64 NAMESERVER 127.0.0.1:PORTBEBAS`, tunggu listener
lokal, lalu SSH (JSch, timeout auth 120 detik untuk
tunnel DNS) ke listener itu; Started hanya setelah auth
SSH + SOCKS5 lokal jalan. Tujuan SSH ditentukan server
DNSTT — SSH host/port config hanya info akun. Resolver
UDP saja (DoH/DoT belum dimodelkan); resolver kosong =
default 8.8.8.8:53 dengan log eksplisit; hostname
resolver diresolusi sebelum TUN naik dan IP resolver
dikecualikan dari route TUN via prefix splitting (pola
Hysteria2). Editor SlowDNS kini punya field akun SSH +
validasi nameserver/pubkey hex64/resolver; ringkasan
Home menampilkan resolver host:port; importer: pubkey
hex64 skema Encrypted* tidak lagi dibuang heuristik
ciphertext, catatan SlowDNS diperbarui (slowDnsSettings
skema A belum diparse — format belum terverifikasi,
resolver dari field dns + port default 53). Kerangka
tersisa 3 mode: UDP Custom, OpenVPN, Psiphon (9 engine
nyata). Belum terverifikasi sampai CI hijau (task
buildDnstt butuh git + tar + jaringan di runner untuk
unduh Go/source/modul Go), APK terinspeksi
(libdnstt.so per ABI), dan CONNECT ke server DNSTT asli
dites di perangkat. Kecepatan tunnel DNS memang lambat.

## Batch persiapan jujur UDP Custom 0.1.14 (2026-12-14)

UDP Custom TIDAK jadi engine di batch ini — dan itu
keputusan jujurnya. Temuan riset: UDP Custom
adalah fork tertutup Hysteria v1 (ePro), auth PAM
username/password akun SSH, format akun
`host:1-65535@username:password` (range port UDP
di-redirect server ke port layanannya), obfs +
sertifikat hard-coded di client tertutup, control
message login diubah — client Hysteria stok handshake
QUIC lolos tapi login macet. Tidak ada source/lisensi/
biner Android. Luwaklieuk tidak membuat engine palsu,
tidak mengekstrak kunci obfs, dan tidak melabeli
Hysteria stok sebagai UDP Custom.

Yang dikerjakan (persiapan supaya config tidak hilang
dan siap bila syaratnya ada): field `udpPortRange`
(String) di `LuwakConfig` + `ServerListStore` +
`ConfigExporter`/`LuwakImporter` (`.lwk`, key
`udp_port_range`, alias `udpPortRange`/`portRange`
khusus mode UDP) + Intent extras service; editor mode
UDP Custom menampilkan Username, Password (ikon mata),
Range Port UDP (validasi format awal-akhir 1-65535 bila
terisi), Payload/SNI opsional berlabel tersimpan-belum-
dipakai, dan catatan skeleton jujur beralasan; importer
memparse akun polos `host:1-65535@username:password`
dan `host:port@username:password` di jalur teks/URI
(termasuk file teks terbuka dan akun gabungan ber-range
di ekspor terbuka JSON A/B/C + semi-terbaca) menjadi
mode UDP_CUSTOM
dengan host/range/username/password + key JSON
`portRange`/`udpPortRange`, catatan impor jujur engine
belum jalan; engine skeleton gagal presisi (bukan
generik) sambil me-log field terbaca (host, range,
username — tanpa password); ringkasan Home mode UDP
menampilkan Server, Akun, dan Range Port bila ada.
Helper bersama: `core/config/UdpCustom.kt`.

Kebutuhan untuk engine sungguhan: source/izin ePro,
atau akun/server uji dari user lewat file config untuk
verifikasi perilaku. Kerangka tersisa tetap 3 mode:
UDP Custom, OpenVPN, Psiphon (9 engine nyata). Belum
terverifikasi sampai CI hijau dan user mengetes impor
akun UDP + CONNECT (yang harus gagal presisi) di
perangkat.

## Batch fondasi config OpenVPN 0.1.15 (2026-12-14)

Keputusan riset lisensi: OpenVPN3 kini dual-license
AGPLv3 ATAU MPL-2.0 (sejak Sep 2024). Jalur bersih
closed-source = pilih MPL-2.0, bangun dari source
OpenVPN3 terpin + JNI sendiri, TANPA kode ics-openvpn
(GPL). Engine native adalah batch berikutnya (spike
build C++); batch ini fondasi config saja dan CONNECT
OpenVPN tetap gagal jujur (engineReady tetap false).

Yang dikerjakan: field `rawOvpnConfig` di `LuwakConfig`
+ `ServerListStore` + `ConfigExporter`/`LuwakImporter`
(`.lwk`, key `raw_ovpn_config`, alias `rawOvpnConfig`)
+ Intent extras `LuwakVpnService`; format/importer
`.ovpn` baru (`ConfigFormat.OPEN_VPN`, ekstensi + ketuk
file di manifest + sniffing isi di `ConfigDetector`)
memparse remote pertama (host/port), proto udp/tcp
(tcp-client dinormalisasi, kosong = default udp
dicatat), mewajibkan CA inline `<ca>` (`ca <file>`
eksternal ditolak jujur), menolak `dev tap` (Android
hanya TUN), membuang + mencatat direktif berbahaya
(script-security/up/down/route-up/ipchange/plugin/
management/tls-verify/auth-user-pass-verify/
client-connect/client-disconnect/learn-address) dan
mengubah `auth-user-pass <file>` jadi polos —
username/password diisi di editor; config semi-terbaca OPENVPN
menyimpan teks .ovpn UTUH ke `rawOvpnConfig` (dulu
dibuang; direktif berbahaya/tap/tanpa-CA ditandai di
catatan, sanitasi wajib di engine nanti); editor
OpenVPN paste/edit profil multi-baris + username/
password + info remote/proto/CA/auth hasil parse +
peringatan + catatan skeleton beralasan MPL (host/port
disamakan ke remote profil saat simpan, draft ikut
rememberSaveable); ringkasan Home OpenVPN Server +
Proto; engine skeleton presisi me-log remote/proto/
CA inline/auth-user-pass/akun (tanpa password, tanpa
isi sertifikat) lalu gagal menyebut engine OpenVPN3
menyusul. Helper bersama: `core/config/OpenVpn.kt`
(parser ringan + sanitasi; bukan parser OpenVPN penuh).

Batas jujur: belum bisa connect OpenVPN; validasi
profil sesungguhnya, sanitasi wajib sebelum teks masuk
OpenVPN3, callback TUN/protect/kredensial, dan ukuran
APK tambahan adalah pekerjaan batch engine native.
Kerangka tersisa tetap 3 mode: UDP Custom, OpenVPN,
Psiphon (9 engine nyata). Belum terverifikasi sampai CI
hijau dan user mengetes impor .ovpn + editor + CONNECT
(yang harus gagal presisi) di perangkat.

## Batch engine OpenVPN native 0.1.20 (2026-12-14)

Engine OpenVPN native jalan di kode: OpenVPN3
release/3.11.8 (commit 4f3bdef7, MPL-2.0 dipilih) + Asio
1.32.0 (Boost-1.0) + mbedTLS 3.6.8 (Apache-2.0) + LZ4
1.11.1 (BSD-2-Clause), 4 tarball terpin URL+ukuran+SHA256
diunduh task Gradle `buildOpenVpn3`, CMake per ABI
(NDK findNdkClang, API 24, c++_static, MinSizeRel,
policy minimum 3.5), `libopenvpn3.so` ke generated
jniLibs tanpa keepDebugSymbols (AGP strip). Glue JNI
sendiri `cpp-openvpn/` (subclass OpenVPNClient lengkap,
ByteArray UTF-8, connect blocking thread native, callback
AttachCurrentThread + exception dibersihkan, visibility
hidden + version script 8 simbol JNI) + Kotlin
`core/openvpn/` (preflight raw/tap/file eksternal/
comp-lzo/BF-CBC, sanitize wajib, eval/provide_creds,
Started hanya event CONNECTED latch+timeout 90 dtk+stop
flag, event pasca-connect ke service, statistik native).
Service cabang non-hev: host Builder dari tun_builder
(alamat v4/v6, route/reroute/exclude prefix-splitting,
DNS push vs toggle Cloudflare via extra
customDnsEnabled + log, MTU, session, allowedApps,
detachFd), protect(), teardown asinkron, serverHost
kosong dilonggarkan untuk OpenVPN. `engineReady=true`
karena jalur tersambung penuh di kode. Halaman Lisensi &
Tentang (drawer) + kewajiban corresponding source MPL
di README/docs/OPENVPN_CORE.md.

Bukti lokal: native compile + link kedua ABI 0 warning
(NDK 27.2.12479018, CMake 3.28.3, source spike terpin),
strip arm64 2.276.000 B / armv7 1.430.716 B, gzip
888.155 / 760.574 B. Belum terverifikasi: compile Kotlin
+ task Gradle di CI (Java lokal tidak ada), APK terpasang,
connect server OpenVPN asli di HP user. Kerangka tersisa
2 mode: UDP Custom, Psiphon (10 engine nyata).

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
