# Cara Kerja Mode & Impor File — Gaya Luwaklieuk, Mesin ala HTTP Custom

Keputusan user: **tampilan dan nama tetap gaya Luwaklieuk** (sesuai
gambar referensi awal), **cara kerja semua mode mengikuti HTTP Custom**,
dan **bisa masuk 3 format luar**: HTTP Custom, HTTP Injector, DarkTunnel.

## 1. Prinsipnya — satu pintu masuk

```
File .lwk / .hc / .ehi / .dark / .dtunnel
  -> ConfigDetector.import()
  -> LuwakConfig (satu model internal)
  -> TunnelEngineManager.start(config)
  -> Engine mode yang dipilih
  -> Log ke Home
```

Tidak ada mode yang membaca format aslinya langsung saat connect.
Semua harus jadi `LuwakConfig` dulu.

## 2. SEMUA mode HTTP Custom — 12 mode di Home

Sumber daftar mode: HTTP Custom di Play Store
(`xyz.easypro.httpcustom`, dicek 2026-12-11):

- **SSH** — direct, over SSL/TLS, atau dengan custom HTTP payload
- **V2Ray** — VLESS, Trojan, Shadowsocks, WireGuard, Hysteria2,
  VMess, SOCKS5, HTTP proxy; transport RAW, WebSocket, gRPC,
  HTTP Upgrade, XHTTP, mKCP; plus TLS dan REALITY
- **OpenVPN** — import profil `.ovpn` sendiri
- **UDP Custom** — high-throughput UDP tunnelling
- **Psiphon dan SlowDNS**

Dimasukkan ke Luwaklieuk sebagai 12 chip di Home:

| # | Mode di Home | Engine | Port default |
|---|---|---|---|
| 1 | SSH Direct | `SshDirectEngine` | 22 |
| 2 | SSH + Websocket | `SshWebsocketEngine` | 443 |
| 3 | SSH + SSL/TLS | `SshSslEngine` | 443 |
| 4 | SSH + Payload | `SshPayloadEngine` | 80 |
| 5 | V2Ray | `V2RayEngine` — **REAL** (Xray-core libv2ray, lihat `docs/V2RAY_CORE.md`) | 443 |
| 6 | UDP Custom | `UdpCustomEngine` | 443 |
| 7 | SlowDNS | `SlowDnsEngine` | 53 |
| 8 | OpenVPN | `OpenVpnEngine` | 1194 |
| 9 | Psiphon | `PsiphonEngine` | 443 |
| 10 | Shadowsocks | `ShadowsocksEngine` | 8388 |
| 11 | WireGuard | `WireGuardEngine` | 51820 |
| 12 | Hysteria2 | `Hysteria2Engine` | 443 |

Mode V2Ray punya sub-pilihan di Home (bukan chip terpisah):
protokol VMess / VLESS / Trojan / Shadowsocks / WireGuard /
Hysteria2 / SOCKS5 / HTTP, transport RAW / WebSocket / gRPC /
HTTP Upgrade / XHTTP / mKCP, toggle TLS dan REALITY.

Semua engine lewat alur log yang sama:
Core initialized → Payload loaded → Ready to connect →
Handshake → TLS handshake completed → Route established →
Status Connected / Idle.

**Penting / jujur:** yang BENERAN jalan sekarang: **4 mode SSH**
(Direct, Websocket, SSL/TLS, Payload — JSch + SOCKS, lihat
`docs/SSH_WEBSOCKET_CORE.md`), **V2Ray**, dan sejak 0.1.7
**Shadowsocks + WireGuard standalone** (outbound Xray-core
libv2ray yang sama — lihat `docs/V2RAY_CORE.md`; plugin
Shadowsocks tidak didukung). 5 mode lain (UDP Custom,
SlowDNS, OpenVPN, Psiphon, Hysteria2) masih skeleton dan
gagal jujur saat CONNECT. `LuwakVpnService` sudah membuat TUN +
routing paket (hev-socks5-tunnel), tapi belum pernah teruji di
perangkat nyata — begitu juga V2Ray core-nya. Jangan mengira
semua mode sudah bisa connect.

## 3. Impor 3 format luar

| Format | Ekstensi | Cara impor | Batasan |
|---|---|---|---|
| HTTP Custom | `.hc` | JSON terbuka, atau JSON yang di-Base64 | Kalau bukan JSON/Base64-JSON, gagal dengan pesan jelas |
| HTTP Injector | `.ehi` | **Tidak bisa dibaca langsung** — proprietary / terenkripsi | Salin server/user/password/payload dari HTTP Injector, isi manual di Config (tombol "Isi Manual"), simpan sebagai `.lwk` |
| DarkTunnel | `.dark`, `.dtunnel`, `.dt` | `darktunnel://` + Base64 JSON (terverifikasi dari file asli); tidak terkunci: parse lenient + akun gabungan | Config terkunci (`encryptedLockedConfig`) tidak bisa dibaca di luar DarkTunnel — gagal dengan pesan spesifik itu |
| Luwaklieuk (asli) | `.lwk` | JSON terbuka, schema di `LuwakImporter.kt` | — |

## 4. Semua tombol bekerja — daftar periksa

Setiap tombol harus mengubah state yang terlihat, menambah log,
atau menampilkan notice (Snackbar). Tidak ada lagi `onClick = {}`.

| Tombol | Hasil yang terlihat |
|---|---|
| Header Share | Notice + log "Share config: ..." |
| Header Bell | Notice "Tidak ada notifikasi baru" |
| Header Tune | Pindah ke tab Tools |
| Edit/Import | Pindah ke tab Config |
| Gear Custom IP ⚙ | Buka/tutup panel server/port/payload/SNI |
| Chip mode (12) | Mode aktif berubah, log "Mode changed" |
| Sub-pilihan V2Ray | Protokol/transport/TLS/REALITY berubah |
| Pill LIVE | Auto-scroll ON/OFF, teks pill berubah |
| CONNECT / DISCONNECT | Status berubah, engine jalan, log bertambah |
| Custom DNS / Log Overlay | Checkbox berubah + notice |
| Config: Import File | File picker (GetContent) → import → pindah ke Config, tampilkan hasil |
| Config: Isi Manual | Config contoh SG-VIP-LUWAK dibuat |
| Logs: Copy / Clear / Auto-scroll | Log disalin/dibersihkan, auto-scroll berubah |
| Tools: Per-app VPN, Hotspot | Toggle ON/OFF + notice |
| Tools: Ping / Check IP / Test DNS / Clear Cache | Hasil + notice |
| Bottom nav Home/Config/Logs/Tools | Pindah tab |

## 5. Yang tidak boleh dilakukan

- Jangan commit file config asli (`.lwk`, `.hc`, `.ehi`, `.dark`, `.dt`,
  `.dtunnel`) — sudah ada di `.gitignore`.
- Jangan menampilkan "berhasil impor" untuk `.ehi` terenkripsi
  yang tidak bisa dibaca.
- Jangan menambah mode baru tanpa engine + tanpa log langkah
  yang sama di atas, dan tanpa tombol yang bekerja.
