# V2Ray Core — Engine BENERAN (Mode 2)

V2Ray di Luwaklieuk bukan skeleton lagi: engine ini menjalankan
**Xray-core** (fork v2ray-core) lewat AAR `libv2ray` — library yang
sama dengan yang dipakai v2rayNG. Protokol VMess/VLESS/Trojan/
Shadowsocks/WireGuard/SOCKS5/HTTP benar-benar jalan; Hysteria2
tidak didukung core ini — mode Hysteria2 standalone memakai
engine terpisah (biner resmi subprocess), dan config
berprotokol Hysteria2 di dalam mode V2Ray tetap gagal jujur
(lihat "Batasan").

> **Status 0.1.12 (2026-12-14):** 8 mode ber-engine nyata —
> SSH Direct, SSH + Websocket, SSH + SSL/TLS, SSH + Payload,
> V2Ray, Shadowsocks, WireGuard (tiga terakhir outbound
> Xray-core libv2ray), Hysteria2 (biner resmi subprocess,
> SOCKS5 lokal), dan SlowDNS (SSH over DNSTT, 0.1.13).
> 3 mode masih kerangka dan CONNECT-nya gagal jujur:
> UDP Custom, OpenVPN, Psiphon. Belum ada
> CONNECT engine nyata yang terkonfirmasi jalan di perangkat
> user dengan server asli — "engine nyata" berarti kodenya
> benar-benar menghubungkan socket/core, bukan sudah terbukti
> di HP. Status rilis terkini: `BUILD_STATUS.md`.
> Pembaruan sesudah catatan 0.1.12 di atas: OpenVPN sudah
> ber-engine native (0.1.20) dan mode skeleton UDP Custom
> + Psiphon sudah dihapus — sekarang **10 mode**, semuanya
> ber-engine nyata. Blok di atas adalah sejarah.

## Arsitektur

Sama seperti SSH + Websocket:

```
TUN (LuwakVpnService, 10.8.0.2/32)
  -> hev-socks5-tunnel (native, meneruskan ke SOCKS)
    -> SOCKS inbound Xray di 127.0.0.1:{socksPort} (default 1080, UDP on)
      -> outbound Xray (VMess/VLESS/Trojan/dst) -> server
```

Core dipanggil dengan `startLoop(configJson, 0)` — `0` = **tanpa TUN**
(mode proxy-only). TUN tetap dipegang `LuwakVpnService` + hev.
`startLoop()` TIDAK blocking (sumber Go: parse config, `Start()`,
lalu return) — engine memanggilnya di thread background service
lalu mengecek `getIsRunning()`.

## AAR libv2ray — sumber dan cara dapatnya

**PENTING: AAR TIDAK ada di repo.** File biner (.aar, 62 MB)
tidak bisa lewat push GitHub snapshot (hanya teks UTF-8), dan
file workflow tidak bisa diubah lewat API. Jadi AAR diunduh
**saat build** oleh task Gradle `downloadLibV2ray` di
`app/build.gradle.kts` ke `build/libs/libv2ray.aar` (di-gitignore),
lalu dipakai sebagai `implementation(files("build/libs/libv2ray.aar"))`.
`preBuild` bergantung pada task itu, jadi AAR pasti sudah ada
sebelum kompilasi.

- **URL (di-pin, jangan ganti tanpa verifikasi ulang):**
  `https://github.com/2dust/AndroidLibXrayLite/releases/download/v26.12.11/libv2ray.aar`
- **Verifikasi 2026-12-12:** HTTP 200, **61.990.203 byte**.
  Task Gradle memeriksa ukuran ini dan GAGAL dengan pesan jelas
  kalau ukuran tidak cocok (URL sudah tidak valid).
- **Kenapa repo ini:** 2dust/AndroidLibXrayLite adalah repo yang
  sama dengan yang dipakai v2rayNG sendiri di CI-nya
  (`.github/workflows/build.yml` mereka memakai
  `robinraju/release-downloader` dengan
  `repository: '2dust/AndroidLibXrayLite'`, `fileName: 'libv2ray.aar'`).
  Tag `v26.12.11` adalah "latest" saat diverifikasi.
- **Dead end yang sudah diperiksa:** rilis v2rayNG TIDAK
  menyediakan libv2ray.aar (404); repo `2dust/libv2ray` tidak ada
  (404); JitPack mengembalikan 401. GitHub API sempat rate-limit
  di IP bersama (reset 21:41 UTC 2026-12-11) — bukan bukti
  ketiadaan file.
- **Isi AAR (diverifikasi dengan unzip):** `classes.jar` (13 KB),
  `assets/geoip.dat` (16,4 MB), `assets/geosite.dat` (11,7 MB),
  `assets/geoip-only-cn-private.dat` (70 KB),
  `jni/{armeabi-v7a, arm64-v8a, x86, x86_64}/libgojni.so`
  (~34–37 MB per ABI). Total ~168,8 MB tidak terkompres.

## Ukuran APK — kenapa hanya ABI ARM

`.so` libv2ray total ~137 MB untuk 4 ABI. APK universal akan
membengkak dari ~19 MB menjadi ~155 MB. Karena itu
`app/build.gradle.kts` memakai:

```kotlin
ndk { abiFilters("armeabi-v7a", "arm64-v8a") }
```

ARM mencakup semua HP Android — termasuk Mediatek Helio P dan
Snapdragon (syarat user). x86/x86_64 hanya dipakai emulator.
Dengan filter ini APK debug sekitar ~90 MB. Kalau nanti perlu
emulator x86, hapus filter itu (dan terima APK yang jauh lebih
besar). `Application.mk` hev tetap membangun x86_64, tapi .so
itu tidak dipaketkan — tidak masalah.

## API libv2ray (diverifikasi dari classes.jar asli + sumber Go)

`libv2ray.Libv2ray`:
- `touch()`, `checkVersionX(): String` ("Lib v40, Xray-core v...")
- `initCoreEnv(String envPath, String key)` — set env var
  `xray.location.asset`/`xray.location.cert` = envPath,
  `xray.xudp.basekey` = key. Dipanggil SEKALI.
- `newCoreController(CoreCallbackHandler): CoreController`
- `measureOutboundDelay(...)`, `fetchTlsCertSha256(...)`,
  `fetchQuicCertSha256(...)`, `reconcileBrowserDialer(...)`
  (tidak dipakai Luwaklieuk)

`libv2ray.CoreController`:
- `startLoop(String configContent, int tunFd)` — non-blocking.
- `stopLoop()`, `getIsRunning()`, `measureDelay(String)`,
  `queryAllOutboundTrafficStats()`, `registerProcessFinder(...)`

`libv2ray.CoreCallbackHandler` (interface): `startup(): long`,
`shutdown(): long`, `onEmitStatus(long, String): long` — semua
mengembalikan 0.

**Tidak ada kelas `V2RayPoint` di AAR ini** (itu API lama
v2ray-core Go mobile yang sudah tidak dipakai).

Sumber Go yang dibaca:
`AndroidLibXrayLite/libv2ray_main.go` dan `libv2ray_assets.go`.
`libv2ray_assets.go` memasang pembaca file kustom: kalau Xray
tidak menemukan file di disk, ia fallback ke `mobasset.Open`
— membaca geoip.dat/geosite.dat **langsung dari APK assets**,
jadi tidak perlu langkah copy asset.

`go.mod`: Xray-core `v1.260327.1-0.20261109052709-676eaf66f8f0`,
Go 1.27; termasuk `github.com/xtls/reality` (REALITY didukung)
dan `golang.zx2c4.com/wireguard` (outbound WireGuard didukung).

## File-file yang terlibat

| File | Peran |
|---|---|
| `app/build.gradle.kts` | Task `downloadLibV2ray`, dependency `files(...)`, `abiFilters` ARM |
| `core/v2ray/V2RayCore.kt` | Wrapper: `init()` (sekali, idempotent), `newController()`, `version()` |
| `core/v2ray/V2RayConfigBuilder.kt` | Bangun config JSON Xray + `validate()` (gagal jujur) |
| `core/mode/ModeEngines.kt` | `V2RayEngine` (real) menggantikan skeleton |
| `core/config/LuwakConfig.kt` | 19 field V2Ray baru (semua dengan default) |
| `core/config/ServerListStore.kt` | Field V2Ray ikut tersimpan (JSON) |
| `core/config/importers/V2RayImportKeys.kt` | Pemetaan key V2Ray (dipakai 3 importer) |
| `core/config/importers/LuwakImporter.kt` | Baca key `v2ray_*` dari .lwk |
| `core/config/importers/` (ekspor terbuka) | Baca key V2Ray dari ekspor terbuka + mode vmess/vless/trojan -> V2RAY |
| `core/config/importers/` (semi-terbaca) | Baca key V2Ray dari semi-terbaca (mode mapping tidak diubah) |
| `ui/home/HomeViewModel.kt` | Salin pilihan UI -> config saat CONNECT; sinkron dari config impor |
| `service/LuwakVpnService.kt` | Bawa field V2Ray lewat Intent + `V2RayCore.init` sebelum engine |
| `MainActivity.kt` | `V2RayCore.init()` saat aplikasi dibuka (idempotent) |

## Alur init

1. `MainActivity.onCreate` -> `V2RayCore.init(applicationContext)`
   (dibungkus `runCatching` — gagal di sini tidak menghentikan
   aplikasi; engine akan gagal jujur saat CONNECT).
2. `LuwakVpnService.onStartCommand` (mode V2RAY) ->
   `V2RayCore.init(service)` lagi sebagai pengaman (idempotent
   lewat `AtomicBoolean`) — kalau gagal, service berhenti dengan
   log yang jelas sebelum engine jalan.

`init()` melakukan: `Seq.setContext(appContext)`, lalu
`Libv2ray.initCoreEnv(assetPath, deviceId)` dengan
`assetPath = context.getDir("assets", MODE_PRIVATE)`.

**Catatan deviceId:** v2rayNG memakai
`Settings.Secure.ANDROID_ID.toByteArray()` — itu KONSTANTA string
`"android_id"`, bukan ID perangkat asli (sepertinya bug di
v2rayNG). Luwaklieuk memakai ID perangkat ASLI
(`Settings.Secure.getString(..., ANDROID_ID)`, di-Base64 URL-safe
tanpa padding, dipad ke 32 byte) karena XUDP base key memang
harus stabil per perangkat. Kalau gagal dibaca, kirim `""`
(core tetap jalan — key kosong diizinkan sumber Go-nya).

## JSON Xray mentah (raw, 0.1.17)

Config V2Ray dengan `rawV2rayJson` terisi (config V2Ray
semi-terbaca, skema C `V2RayConfig.EncryptedConfig` bernilai polos,
paste/file JSON Xray ber-`outbounds`, editor Raw V2Ray JSON)
TIDAK dibangun dari field: `RawV2rayJson.prepare()` memvalidasi
+ mensanitasi JSON lalu mengumpannya utuh ke
`CoreController.startLoop(json, 0)` — API yang sama dengan
jalur field. Yang diganti hanya milik Luwaklieuk: `inbounds`
diganti satu SOCKS `127.0.0.1:{socksPort}` (inbound asli —
dokodemo/API/SOCKS terbuka/TUN core — tidak pernah dijalankan),
`api`/`stats`/`policy`/`reverse`/`observatory`/
`burstObservatory` dibuang, `log` dipaksa `warning` tanpa
access log, `sockopt.mark`/`interface`/`tproxy` dibuang
(`dialerProxy` chaining dipertahankan), rule routing ber-
outboundTag/balancerTag tak dikenal dibuang + dicatat di log,
`dns` asli dipertahankan (kosong -> DNS config). Validasi
presisi: bukan JSON object / tanpa `outbounds` / outbound
berprotokol tak dikenal (disebut namanya) / tanpa outbound
tunnel / host-port-kredensial inti outbound utama kosong ->
Failed menyebut sebabnya. Chip protokol/transport/TLS Home +
field V2Ray + mux diabaikan selama raw terisi (log + editor +
ringkasan Home mengatakannya); kosongkan raw untuk jalur
field. Belum teruji di perangkat/server asli.

## Config JSON yang dibangun

`V2RayConfigBuilder.build(config)` memakai `org.json`:

- **log:** `loglevel: warning`.
- **dns:** `servers: [config.dnsServer]` (default 1.1.1.1).
- **inbounds:** satu SOCKS di `127.0.0.1:{socksPort}`,
  `auth: noauth`, `udp: true`.
- **outbounds:** outbound utama + `freedom` (tag `direct`) +
  `blackhole` (tag `blocked`).
- **routing:** satu rule — IP privat (`10.0.0.0/8`,
  `172.16.0.0/12`, `192.168.0.0/16`, `127.0.0.0/8`,
  `169.254.0.0/16`) -> `direct`. Memakai CIDR literal, BUKAN
  `geoip:private`, supaya core tetap jalan walau geoip.dat tidak
  terbaca.

### Outbound per protokol

- **VMess:** `settings.vnext[{address, port, users[{id, alterId,
  security}]}]`, `streamSettings` sesuai transport/TLS/REALITY.
- **VLESS:** sama, `users[{id, flow?, encryption: "none"}]`.
- **Trojan:** `settings.servers[{address, port, password}]`,
  `streamSettings` (Trojan selalu di atas TLS/REALITY — kalau
  user mematikan TLS, core tetap mencoba; hasilnya tergantung
  server).
- **Shadowsocks:** `settings.servers[{address, port, method,
  password, uot: true}]` — UoT (UDP over TCP) diaktifkan karena
  trafik UDP dari hev masuk lewat SOCKS dan SS tanpa UoT tidak
  bisa membawa UDP di atas satu koneksi TCP.
- **WireGuard:** `settings{secretKey, address: ["10.0.0.2/32"],
  peers[{publicKey, preSharedKey?, endpoint, allowedIPs:
  ["0.0.0.0/0"], keepAlive: 25}], mtu: 1420}`.
- **SOCKS5 / HTTP:** `settings.servers[{address, port,
  users?[{user, pass}]}]` — akun diambil dari
  `sshUsername`/`sshPassword` (dipakai importer ekspor
  terbuka/semi-terbaca untuk field user/pass), fallback
  ke `v2rayPassword`.
- **Hysteria2:** TIDAK ADA di core ini — `validate()` menolak
  sebelum config dibangun. Mode Hysteria2 standalone (chip
  tersendiri, engine subprocess) yang menanganinya.
- **Mux (0.1.12, `v2rayMux`):** hanya VMess/VLESS tanpa flow.
  Ditulis dua skema sekaligus — top-level `mux`
  {enabled, concurrency: 8} untuk core snapshot 2026-11-09
  yang ter-bundle di AAR ini, dan `settings.multiplex`
  {concurrency: 8, xudpConcurrency: 0, xudpProxyUDP443:
  "reject"} untuk Xray-core sesudah PR #7364 (merged
  2026-11-25) yang mengabaikan top-level `mux`. Protokol lain
  atau flow terisi: mux diabaikan dan log CONNECT menyebut
  alasannya.

### streamSettings (VMess/VLESS/Trojan)

- **network:** RAW->`tcp`, WebSocket->`ws`, gRPC->`grpc`,
  HTTP Upgrade->`httpupgrade`, XHTTP->`xhttp`, mKCP->`kcp`.
- **security:** REALITY->`reality`, TLS->`tls`, keduanya
  mati->`none`.
- **realitySettings:** `serverName` (SNI atau serverHost),
  `publicKey`, `shortId`, `fingerprint` (default `chrome`).
- **tlsSettings:** `serverName`, `allowInsecure: false`,
  `fingerprint: chrome`.
- **wsSettings:** `path` (default `/`), header `Host`
  (`v2rayHost` atau serverHost).
- **grpcSettings:** `serviceName` (kalau diisi).
- **httpupgradeSettings:** `path`, `host`.
- **xhttpSettings:** `path`, `host`, `mode: auto`.
- **kcpSettings:** mtu 1350, tti 20, uplink 5, downlink 20,
  congestion false, buffer 2/2, header `none`.
- **tcpSettings:** header `none`.

## Validasi jujur (V2RayConfigBuilder.validate)

Engine mengembalikan `EngineResult.Failed` dengan pesan jelas
kalau:

- VMess/VLESS tanpa UUID.
- Trojan tanpa password.
- Shadowsocks tanpa password/metode.
- SOCKS5/HTTP tanpa username DAN password.
- WireGuard tanpa private key atau public key.
- **Hysteria2** — tidak didukung Xray-core.
- REALITY tanpa public key.
- Flow (mis. `xtls-rprx-vision`) tanpa TLS.

## Field LuwakConfig baru

Semua dengan default — config lama tetap valid:

| Field | Default | Keterangan |
|---|---|---|
| `v2rayProtocol` | VMESS | Pilihan UI Home |
| `v2rayTransport` | WEBSOCKET | Pilihan UI Home |
| `v2rayTls` | true | Toggle TLS Home |
| `v2rayReality` | false | Toggle REALITY Home |
| `v2rayUuid` | "" | VMess/VLESS |
| `v2rayAlterId` | 0 | VMess |
| `v2raySecurity` | "auto" | VMess |
| `v2rayFlow` | "" | VLESS (xtls-rprx-vision) |
| `v2rayPassword` | "" | Trojan/SS/SOCKS/HTTP |
| `v2rayMethod` | "aes-128-gcm" | Shadowsocks |
| `v2rayPath` | "" | WS/HTTP Upgrade/XHTTP |
| `v2rayHost` | "" | WS/HTTP Upgrade/XHTTP |
| `v2rayServiceName` | "" | gRPC |
| `v2rayRealityPublicKey` | "" | REALITY (pbk) |
| `v2rayRealityShortId` | "" | REALITY (sid) |
| `v2rayRealityFingerprint` | "chrome" | REALITY |
| `v2rayWireguardPrivateKey` | "" | WireGuard |
| `v2rayWireguardPublicKey` | "" | WireGuard |
| `v2rayWireguardPresharedKey` | "" | WireGuard |

## Impor — pemetaan key

`V2RayImportKeys.parse(json, isV2RayMode, protocolHint)` dipakai
ketiga importer. Key yang dibaca (lenient, alias):

- protokol: `v2ray_protocol` / `protocol` / `v2ray_type`
  (vmess/vless/trojan/shadowsocks/ss/wireguard/wg/socks/http/
  hysteria2)
- transport: `v2ray_transport` / `transport` / `network` / `net`
  (ws/websocket/grpc/httpupgrade/xhttp/kcp/mkcp/tcp/raw)
- `v2ray_tls` / `tls`, `v2ray_reality` / `reality`
- `v2ray_uuid` / `uuid` / `id`
- `v2ray_alter_id` / `alter_id`
- `v2ray_security` / `security` / `encryption`
- `v2ray_flow` / `flow`
- `v2ray_password` / `password`
- `v2ray_method` / `method` / `cipher`
- `v2ray_path` / `path`, `v2ray_host` / `host`
- `v2ray_service_name` / `service_name`
- `v2ray_reality_public_key` / `reality_public_key` / `pbk`
- `v2ray_reality_short_id` / `reality_short_id` / `short_id` / `sid`
- `v2ray_reality_fingerprint` / `reality_fingerprint` /
  `fingerprint` / `fp`
- `v2ray_wireguard_private_key` / `wg_private_key` / `private_key`
- `v2ray_wireguard_public_key` / `wg_public_key` / `public_key`
- `v2ray_wireguard_preshared_key` / `wg_preshared_key` /
  `preshared_key`

Ekspor terbuka juga memetakan string mode
`vmess`/`vless`/`trojan` -> mode V2RAY (dengan protokol
dari string mode kalau file tidak punya key protokol
sendiri). Semi-terbaca mode mapping TIDAK
diubah (`trojan` tetap -> SSH_WEBSOCKET, kebiasaan lama).

**Yang belum diverifikasi:** skema ekspor terbuka V2Ray
yang sebenarnya — belum ada contoh file V2Ray asli dari
user. Pemetaan di atas lenient/alias dan mungkin
melewatkan key yang dipakai bentuk asalnya. Kalau key
tidak terpeta, config tetap terimpor tapi engine gagal
jujur (mis. "UUID kosong") dan user bisa melengkapi
lewat isi manual. Jangan klaim impor ekspor terbuka V2Ray
sudah teruji sebelum ada file asli yang dicoba.

## Batasan — jujur

- **Belum pernah jalan di perangkat nyata.** Build pertama
  (Actions) hanya membuktikan kompilasi; runtime core, config
  JSON yang diterima Xray, dan koneksi ke server V2Ray asli
  belum teruji.
- **Probe sebelum CONNECTED penuh (antrean 4).**
  `startLoop()` sukses = core jalan + SOCKS siap, dan Xray
  tidak handshake saat start — jadi engine mem-probe trafik
  nyata lewat SOCKS lokal sesi (HTTP, cadangan DNS UDP)
  sebelum mengembalikan Started. Selama probe status tetap
  CONNECTING; probe gagal (UUID/password/kunci salah, server
  mati, atau routing konfig memblokir host probe + DNS UDP)
  = Failed jujur + core dihentikan, bukan "Connected" tanpa
  trafik. Untuk JSON mentah probe membuktikan trafik lolos
  lewat core sesuai routing JSON itu, bukan khusus
  kredensial outbound utama.
- **Hysteria2 tidak didukung** Xray-core — tapi mode
  Hysteria2 standalone sudah punya engine sendiri (0.1.11,
  biner resmi subprocess + SOCKS5 lokal + pengecualian route
  TUN untuk IP server). Yang tetap gagal jujur hanya config
  berprotokol Hysteria2 di dalam mode V2Ray.
- **UDP:** SOCKS inbound core mendukung UDP (`udp: true`), dan
  Shadowsocks memakai UoT — tapi jalur UDP dari TUN masih
  bergantung pada hev + SOCKS UDP ASSOCIATE yang sama seperti
  SSH (belum teruji di perangkat). DNS lewat core memakai
  `dnsServer` config.
- **TLS `allowInsecure: false`** — server dengan sertifikat
  self-signed / tidak valid akan gagal (sengaja, demi
  keamanan; beda dengan SSH yang masih `StrictHostKeyChecking=no`).
- **Trojan tanpa TLS:** core tetap mencoba, hasil tergantung
  server — tidak ada fallback otomatis.
- **Ukuran APK** naik dari ~19 MB ke ~90 MB (lihat di atas).
- **UI edit kredensial** sudah ada (editor manual per mode di
  Config, termasuk field V2Ray) — config impor bisa dilengkapi
  tanpa impor ulang.
- **Statistik trafik** Home memakai counter hev
  (`TProxyGetStats`), bukan `queryAllOutboundTrafficStats`
  core — angka yang ditampilkan adalah trafik TUN sesi ini.
- **geoip/geosite:** file dari AAR dibaca core lewat fallback
  APK assets (tidak perlu copy) — tapi routing Luwaklieuk
  sengaja tidak memakai rule geoip, jadi ini tidak berpengaruh
  sekarang.
