# Core SSH — Beneran (Direct / Websocket / SSL/TLS / Payload)

Keempat mode SSH Luwaklieuk punya core beneran, bukan skeleton
log lagi. Runner bersama `SshTunnelEngine` (sesi JSch, auth
password, SOCKS5 lokal, latensi terukur); yang beda antar mode
hanya cara socket dibuka:

- **SSH Direct** — TCP polos ke host:port.
- **SSH + Websocket** (default, 443) — payload HTTP Upgrade,
  tunggu 101, framing WebSocket (atau mentah).
- **SSH + SSL/TLS** (443) — SSLSocket + SNI (config.sni, kosong
  pakai host; log menyebut SNI yang dikirim). Trust manager
  sistem: sertifikat self-signed gagal handshake dengan pesan
  jelas. Verifikasi hostname terhadap SNI sengaja OFF (SNI
  sering bug-host). Config semi-terbaca `DIRECT_SNI` masuk sini.
- **SSH + Payload** (80) — payload HTTP, respons 101/200
  diterima (status asli di log), stream mentah sesudahnya.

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

Mode non-SSH: V2Ray/Shadowsocks/WireGuard (Xray-core),
Hysteria2, SlowDNS (SSH over DNSTT), dan OpenVPN
(OpenVPN3 native) juga ber-engine nyata. Tidak ada lagi
mode kerangka: UDP Custom dan Psiphon sudah dihapus,
jadi totalnya 10 mode.

## Arsitektur

```
Home CONNECT
 -> HomeViewModel.toggleConnection()  (emit connect request)
 -> MainActivity: VpnService.prepare() -> startForegroundService()
 -> LuwakVpnService.onStartCommand()
     -> foreground notification + TUN establish (10.8.0.2/32)
     -> thread background: TunnelEngineManager.start(config)
        -> SshWebsocketEngine (JSch)
           -> WebSocketSocketFactory: TCP server:443
              -> kirim payload HTTP Upgrade (PayloadExpander)
              -> tunggu "101 Switching Protocols"
              -> framing WebSocket RFC 6455 (atau mentah)
           -> JSch session + password auth
           -> SocksProxyServer: SOCKS5 127.0.0.1:1080 via channel
              "direct-tcpip" (JSch tidak punya setPortForwardingD —
              dicek via javap di jsch 0.2.18/0.2.21/2.28.9/0.1.55)
     -> log + status -> TunnelLogBus -> HomeViewModel -> Home/Logs
```

## File baru / berubah

| File | Isi |
|---|---|
| `core/ssh/PayloadExpander.kt` | `[crlf]/[lf]/[cr]/[host]/[port]/[sni]` + request default |
| `core/ssh/WebSocketStreams.kt` | `WsInputStream` / `WsOutputStream` — framing RFC 6455 (mask client, ping→pong, close, len 126/127) |
| `core/ssh/WebSocketSocketFactory.kt` | SocketFactory JSch: handshake WS + pasang framing |
| `core/ssh/SshWebsocketEngine.kt` | JSch connect, auth password, SOCKS via SocksProxyServer, latensi asli |
| `core/ssh/SocksProxyServer.kt` | SOCKS5 lokal (CONNECT, IPv4/domain/IPv6) via channel direct-tcpip; UDP associate belum didukung |
| `core/ssh/SshSocketConnector.kt` | Pembuka TCP bersama 4 mode SSH: Custom IP, Proxy HTTP CONNECT, protect() dari TUN (0.1.12) |
| `core/mode/TunnelLogBus.kt` | Bus log + status service → UI |
| `service/LuwakVpnService.kt` | Foreground + TUN + engine di thread + stop |
| `service/TunForwarder.kt` | Interface penerus paket + `NoOpTunForwarder` |
| `ui/home/HomeViewModel.kt` | CONNECT emit request, kumpulkan TunnelLogBus |
| `MainActivity.kt` | `VpnService.prepare` launcher, start/stop service |
| `app/build.gradle.kts` | `com.github.mwiede:jsch:0.2.18`, `lifecycle-viewmodel-ktx:2.8.5` |

## Framing WebSocket — sudah diverifikasi spesifikasinya

Fungsi encode/decode frame diuji di Python sebelum ditulis ke
Kotlin (round-trip 0–100.000 byte, len 126/127, ping→pong,
close). Kotlin-nya sendiri BELUM bisa diuji di sini: tidak ada
Java/Gradle/Android SDK di environment ini, jadi build belum
pernah jalan. Wajib diuji di Android Studio dengan server
SSH + Websocket beneran sebelum diklaim bekerja.

`wsUseFraming` (default true) di `LuwakConfig`: kalau server
lo adalah WS-to-TCP mentah (byte SSH mengalir tanpa frame
setelah handshake), set `wsUseFraming=false` di config impor
(`.lwk` / ekspor terbuka JSON).

## Proxy + Custom IP (0.1.12)

Keempat mode SSH membuka TCP lewat `SshSocketConnector` yang
sama, jadi dua field ini berlaku konsisten:

- **Proxy Host/Port terisi** → TCP ke proxy, lalu HTTP
  `CONNECT host:port` (validasi respons 2xx, timeout 15 detik).
  Config semi-terbaca `PROXY_SNI` yang proxy-nya tersimpan
  sekarang benar-benar jalan lewat proxy, bukan langsung.
  Proxy yang minta auth (407) gagal jujur — belum ada field
  proxy username/password. Proxy Host terisi tapi port tidak
  valid juga gagal jujur, bukan diam-diam jalan langsung.
- **Custom IP terisi** → alamat TCP tujuan diganti IP itu
  (harus IP literal valid, selain itu gagal jujur); SNI dan
  payload `[host]`/Host header tetap host asli. Berlaku juga
  sebagai tujuan CONNECT bila proxy dipakai.
- Socket SSH di-`protect()` dari TUN sebelum connect (service
  diteruskan ke engine lewat `init(context)`), supaya trafik
  socket-nya sendiri tidak masuk TUN (loop). Mode non-SSH
  belum memakai proxy/custom IP — log CONNECT menyebut
  pengabaiannya terus terang.
- **Payload Enhanced** tetap belum dipakai: semantiknya tidak
  terverifikasi dari bedah bentuk asalnya (hanya nama
  toggle-nya yang terbaca), jadi tidak dikarang; log menyebut
  itu saat toggle-nya ON.

## Yang BELUM — jujur

1. **Routing paket TUN → SOCKS** sudah ada implementasi
   native-nya (hev-socks5-tunnel, lihat `docs/TUN2SOCKS.md`),
   tapi jalur lengkap TUN → hev → SOCKS → SSH belum teruji di
   perangkat nyata dengan server asli. `NoOpTunForwarder`
   hanya fallback kalau library native gagal dimuat, dan itu
   ditulis jelas di log.
2. **Host key SSH tidak diverifikasi** (`StrictHostKeyChecking=no`).
   Umum di app tunneling impor config, tapi riskan MITM.
   TODO: simpan host key di config dan verifikasi.
3. **Tidak ada akun bawaan.** Home mulai kosong; CONNECT
   ditolak dengan pesan jelas sampai ada config impor yang
   valid. Engine juga menolak kalau username/password kosong.
   Isi akun dari impor ekspor terbuka/`.lwk`/semi-terbaca atau isi manual
   di Config.
4. **Mode lain:** V2Ray/Shadowsocks/WireGuard beneran
   (Xray-core, `docs/V2RAY_CORE.md`), Hysteria2 beneran
   (subprocess biner resmi), SlowDNS beneran (SSH over
   DNSTT), OpenVPN beneran (OpenVPN3 native). Mode
   skeleton lama UDP Custom/Psiphon sudah dihapus —
   config lamanya ditolak jujur saat impor, bukan
   dipetakan ke mode lain.

## Cara uji di Android Studio

1. Buka project, sync Gradle (butuh internet untuk JSch).
2. Isi akun SSH + Websocket yang valid (server, user, pass,
   payload, SNI) lewat impor ekspor terbuka JSON atau isi manual.
3. Jalankan, tekan CONNECT, izinkan VPN saat dialog muncul.
4. Lihat Log: harus ada `Route established • latency: Xms`
   dan `SOCKS proxy: 127.0.0.1:1080` dengan X latensi asli.
5. Cek SOCKS: `curl --socks5 127.0.0.1:1080 https://ifconfig.me`
   dari adb shell / terminal HP (butuh root/adb).
