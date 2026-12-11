# Luwaklieuk Tunnel VPN

Aplikasi VPN tunneling Android (Kotlin / Jetpack Compose) — **Luwaklieuk**.

> **Status: skeleton awal.** UI Home sudah dibuat mengikuti desain referensi.
> Halaman Config, Logs, dan Tools masih placeholder.
> **Belum ada implementasi koneksi VPN.**

## Core & tunnel

- SSH + Websocket beneran (JSch di atas WebSocket): `docs/SSH_WEBSOCKET_CORE.md`.
- tun2socks native (hev-socks5-tunnel) — traffic semua aplikasi
  lewat SOCKS: `docs/TUN2SOCKS.md`.

## Cara kerja mode & impor file

Gaya Luwaklieuk, cara kerja ala HTTP Custom. Detail lengkap:
`docs/MODES_AND_IMPORT.md`.

- Semua mode (SSH + Websocket, V2Ray, UDP Custom, SlowDNS, OpenVPN, Psiphon)
  lewat alur log yang sama: Core initialized -> Payload loaded ->
  Handshake -> TLS -> Route established.
- Impor config: `.lwk` (asli), `.hc` (HTTP Custom, JSON / Base64-JSON),
  `.dtunnel` / `.dt` (DarkTunnel, JSON), `.ehi` (HTTP Injector —
  terenkripsi/proprietary, **tidak bisa dibaca langsung**, isi manual
  lalu simpan sebagai `.lwk`).
- Satu model internal: `LuwakConfig`. Semua importer harus
  menghasilkan model ini sebelum connect.

## Fitur yang direncanakan

- SSH + Websocket, V2Ray, UDP Custom, SlowDNS, OpenVPN, Psiphon
- Import / edit config `.lwk` (contoh: `SG-VIP-LUWAK.lwk`)
- Log aktivitas VPN live (auto-scroll)
- Custom DNS (Cloudflare), Log Panel Overlay
- Bottom navigation: Home, Config, Logs, Tools

## Pondasi menu awal — Home saja

Tahap ini fokus **menu awal saja**, pondasinya dibuat sejelas mungkin.
Detail lengkap ada di `app/src/main/java/com/luwaklieuk/tunnel/ui/home/README.md`.

Alur: `MainActivity -> HomeViewModel -> HomeUiState -> HomeScreen (stateless) -> komponen`

- `HomeUiState.kt` — satu-satunya sumber kebenaran state Home
- `HomeViewModel.kt` — satu-satunya yang boleh mengubah state
- `HomeScreen.kt` — hanya menyusun komponen, tanpa logika
- `ui/home/components/` — `HomeHeader`, `ActiveConfigCard`, `TunnelModeCard`,
  `LogPanel`, `ConnectButton`, `HomeOptions`, `SectionCard`
- `ui/theme/LuwakTokens.kt` — semua warna, gradient, dan ukuran Home

Halaman Config / Logs / Tools sengaja tidak disentuh di tahap ini.

## Home screen

Sesuai desain referensi:

- Header: **Luwaklieuk — Luwaklieuk Tunnel VPN**, status **DISCONNECTED**
- **Active Configuration:** `SG-VIP-LUWAK.lwk` — SSH + WS • Expired: 12d — tombol `Edit/Import`
- **Mode Tunneling:** SSH + Websocket (aktif), V2Ray, UDP Custom, SlowDNS, OpenVPN, Psiphon
- **Log Aktivitas VPN:** LIVE • AUTO-SCROLL
- Tombol **CONNECT** gradient cyan → pink, `Tap to Tunnel`
- Opsi: Custom DNS (Cloudflare), Log Panel Overlay
- Info: `Current Tunnel Mode: SSH Over Websocket • Port: 443`

## Struktur project

```
LuwaklieukTunnelVPN/
├── README.md
├── LICENSE
├── .gitignore
├── settings.gradle.kts
├── build.gradle.kts
├── gradle.properties
└── app/
    ├── build.gradle.kts
    └── src/main/
        ├── AndroidManifest.xml
        ├── java/com/luwaklieuk/tunnel/
        │   ├── MainActivity.kt
        │   ├── core/
        │   │   ├── TunnelConfig.kt
        │   │   └── TunnelMode.kt
        │   ├── service/
        │   │   └── LuwakVpnService.kt   # placeholder, belum ada koneksi VPN
        │   └── ui/
        │       ├── home/HomeScreen.kt
        │       ├── config/ConfigScreen.kt  # placeholder
        │       ├── logs/LogsScreen.kt      # placeholder
        │       ├── tools/ToolsScreen.kt    # placeholder
        │       └── theme/
        └── res/values/
```

## Build

Membutuhkan Android Studio + Android SDK 34 + JDK 17.

```bash
# Gradle wrapper belum disertakan di skeleton ini.
# Di Android Studio: jalankan Sync + Run, atau:
./gradlew assembleDebug
```

> Catatan: build Android belum dapat dijalankan di environment ini
> karena Gradle / Android SDK tidak tersedia.

## Keamanan

Jangan commit config asli, password server, kunci SSH, atau file `.lwk`
berisi kredensial. Gunakan config contoh saja di repo ini.

## Lisensi

MIT — lihat `LICENSE`.
