# Luwaklieuk Tunnel VPN

Aplikasi VPN tunneling Android (Kotlin / Jetpack Compose) — **Luwaklieuk**.
Gaya tampilan sendiri, cara kerja mode ala HTTP Custom.

> **Status: v0.1.2 (3), debug.** APK debug dibangun GitHub Actions dan
> sudah dites di HP user. Belum rilis Play Store.
> Android 7 (API 24) sampai terbaru; APK hanya ARM
> (armeabi-v7a + arm64-v8a — Helio P dan Snapdragon tercakup,
> emulator x86 tidak).

## Mode tunneling (12)

Yang mesinnya **beneran**:

- **SSH + Websocket** — JSch di atas WebSocket (payload/SNI dari
  config impor), SOCKS5 lokal, latensi terukur asli.
  Detail: `docs/SSH_WEBSOCKET_CORE.md`.
- **V2Ray** — Xray-core (libv2ray AAR diunduh saat build):
  VMess/VLESS/Trojan/Shadowsocks/WireGuard/SOCKS5/HTTP,
  transport RAW/WebSocket/gRPC/HTTP Upgrade/XHTTP/mKCP,
  TLS/REALITY. Hysteria2 tidak didukung Xray-core.
  Detail: `docs/V2RAY_CORE.md`.

Yang masih **kerangka** (10 mode): SSH Direct, SSH + SSL/TLS,
SSH + Payload, UDP Custom, SlowDNS, OpenVPN, Psiphon,
Shadowsocks, WireGuard, Hysteria2. CONNECT di mode ini gagal
dengan pesan jelas — tidak pura-pura terhubung. Urutan
pengerjaan berikutnya: keluarga SSH dulu.

Traffic semua aplikasi lewat TUN → tun2socks native
(hev-socks5-tunnel) → SOCKS engine. Detail: `docs/TUN2SOCKS.md`.
Catatan jujur: jalur SOCKS SSH saat ini TCP saja (UDP belum
terowongi); host key SSH belum diverifikasi.

## Impor config

Satu model internal `LuwakConfig`; semua importer menghasilkan
model ini sebelum connect. Format yang diterima:

- `.lwk` — format asli Luwaklieuk (JSON terbuka).
- `.hc` — HTTP Custom (JSON / Base64-JSON, kunci lenient).
- `.dark` / `.dtunnel` / `.dt` — DarkTunnel
  (`darktunnel://` + Base64 JSON). Config yang **terkunci**
  pembuatnya (`encryptedLockedConfig`) tidak bisa dibaca di
  luar DarkTunnel — import gagal dengan pesan itu, minta versi
  unlock atau isi manual. Config tidak terkunci di-parse
  lenient (termasuk akun gabungan `server:port@username:password`).
- `.ehi` — HTTP Injector: terenkripsi/proprietary, **tidak bisa
  dibaca langsung**. Isi manual server/username/password/payload
  di Config.

Config tersimpan di Daftar Server (lokal di HP): tap untuk
mengaktifkan, bintang favorit, hapus, Auto Ping semua server
(ping host ICMP — bukan kecepatan tunnel).

Detail mode + impor: `docs/MODES_AND_IMPORT.md`.

## Fitur lain yang sudah jalan

- Splash screen, drawer menu samping (12 mode + utilitas),
  statistik data live di Home (kecepatan + total sesi; "—"
  kalau belum terhubung, tanpa angka contoh).
- Share config (tanpa kredensial), daftar notifikasi in-app,
  Custom DNS (Cloudflare 1.1.1.1 / DNS config), Log Panel
  Overlay, log live auto-scroll + Copy/Clear.
- Tools beneran: Per-app VPN, Hotspot Lokal (tidak membagikan
  internet), Ping, Check IP, Test DNS, Clear Cache.
- Bottom navigation: Home, Config, Logs, Tools.

Belum ada: UI edit kredensial config, Quick Tile/widget,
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
    │                      # libv2ray AAR diunduh saat build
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

MIT — lihat `LICENSE`. Komponen pihak ketiga: hev-socks5-tunnel
(MIT), Xray-core/libv2ray, JSch (mwiede fork).
