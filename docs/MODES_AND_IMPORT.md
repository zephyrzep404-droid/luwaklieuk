# Cara Kerja Mode & Impor File — Gaya Luwaklieuk, Mesin ala HTTP Custom

Keputusan user: **tampilan dan nama tetap gaya Luwaklieuk** (sesuai
gambar referensi awal), **cara kerja semua mode mengikuti HTTP Custom**,
dan **bisa masuk 3 format luar**: HTTP Custom, HTTP Injector, DarkTunnel.

## 1. Prinsipnya — satu pintu masuk

```
File .lwk / .hc / .ehi / .dtunnel
  -> ConfigDetector.import()
  -> LuwakConfig (satu model internal)
  -> TunnelEngineManager.start(config)
  -> Engine mode yang dipilih
  -> Log ke Home
```

Tidak ada mode yang membaca format aslinya langsung saat connect.
Semua harus jadi `LuwakConfig` dulu. Ini yang bikin cara kerja
semua mode konsisten seperti HTTP Custom.

## 2. Semua mode — alur yang sama

Setiap engine di `core/mode/` melewati langkah yang sama:

1. `Core initialized • Mode: <mode>`
2. `Payload loaded: Custom HTTP Header (<SNI>)`
3. `Ready to connect to <server> (<port>)`
4. `Handshake initialized... waiting for server response`
5. `TLS handshake completed • Cipher: AES-256-GCM`
6. `Route established • latency: 28ms`
7. `Status: Connected / Idle`

| Mode di Home | Engine | Cara kerja ala HTTP Custom | Port default |
|---|---|---|---|
| SSH + Websocket | `SshWebsocketEngine` | SSH di atas Websocket port 443, payload HTTP Header + SNI | 443 |
| V2Ray | `V2RayEngine` | V2Ray core (VMess/VLESS) | 443 |
| UDP Custom | `UdpCustomEngine` | Tunnel UDP, pakai Custom IP dari Home | 443 |
| SlowDNS | `SlowDnsEngine` | DNS tunneling port 53 | 53 |
| OpenVPN | `OpenVpnEngine` | OpenVPN core | 1194 |
| Psiphon | `PsiphonEngine` | Psiphon core | 443 |

**Penting / jujur:** engine di repo ini masih skeleton. Langkah
log-nya sudah benar, tapi socket / core native-nya (SSH, V2Ray core,
OpenVPN core, dsb) belum dihubungkan — ditandai `TODO` di tiap
engine. `LuwakVpnService` juga belum membuat TUN / routing paket.
Jangan mengira app ini sudah bisa connect ke server.

## 3. Impor 3 format luar

| Format | Ekstensi | Cara impor | Batasan |
|---|---|---|---|
| HTTP Custom | `.hc` | JSON terbuka, atau JSON yang di-Base64. Kunci dibaca lenient: `ssh_server`, `ssh_port`, `username`, `password`, `payload`, `sni`, `mode` | Kalau .hc bukan JSON/Base64-JSON, gagal dengan pesan jelas |
| HTTP Injector | `.ehi` | **Tidak bisa dibaca langsung** — format proprietary / terenkripsi | Luwaklieuk tidak membobol enkripsinya. Solusi: salin server/user/password/payload dari HTTP Injector, isi manual di Config, simpan sebagai `.lwk` |
| DarkTunnel | `.dtunnel`, `.dt` | JSON terbuka, kunci mirip HTTP Custom | Kalau bukan JSON, gagal dengan pesan jelas |
| Luwaklieuk (asli) | `.lwk` | JSON terbuka, schema di `LuwakImporter.kt` | — |

Deteksi: `ConfigDetector` cek ekstensi dulu, lalu sniffing isi
JSON. Kalau tidak dikenali, hasilnya `Failure` dengan alasan,
bukan config palsu.

Contoh `.lwk`:
```json
{
  "name": "SG-VIP-LUWAK", "mode": "SSH_WEBSOCKET",
  "server_host": "sg-01.luwaklieuk.id", "server_port": 443,
  "ssh_username": "user", "ssh_password": "***",
  "payload": "GET / HTTP/1.1[crlf]Host: m.tiktok.com[crlf][crlf]",
  "sni": "m.tiktok.com", "expired_in_days": 12
}
```

## 4. Halaman Config

`ui/config/ConfigScreen.kt` + `ConfigViewModel.kt`:
- Tampilkan 4 format yang didukung
- Tombol Import File Config (file picker — TODO di MainActivity,
  pakai `ActivityResultContracts.GetContent`, teruskan bytes ke
  `ConfigViewModel.importFile`)
- Tampilkan ringkasan config aktif / pesan gagal
- Config tidak connect dari sini — connect tetap dari Home

## 5. Yang tidak boleh dilakukan

- Jangan commit file config asli (`.lwk`, `.hc`, `.ehi`, `.dt`,
  `.dtunnel`) — sudah ada di `.gitignore`.
- Jangan menampilkan "berhasil impor" untuk `.ehi` terenkripsi
  yang tidak bisa dibaca.
- Jangan menambah mode baru tanpa engine + tanpa log langkah
  yang sama di atas.
