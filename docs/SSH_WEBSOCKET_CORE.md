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
  sering bug-host). Config DarkTunnel `DIRECT_SNI` masuk sini.
- **SSH + Payload** (80) — payload HTTP, respons 101/200
  diterima (status asli di log), stream mentah sesudahnya.

Mode non-SSH selain V2Ray masih skeleton (7 mode).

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
(`.lwk` / `.hc`).

## Yang BELUM — jujur

1. **Routing paket TUN → SOCKS butuh tun2socks native.**
   TUN dibuka (`10.8.0.2`, route `0.0.0.0/0`, DNS dari config)
   dan SOCKS `127.0.0.1:1080` jalan, tapi traffic sistem belum
   dialihkan. `NoOpTunForwarder` menulis ini jelas di log.
   Titik coloknya `TunForwarder` — implementasi native
   (misal hev-socks5-tunnel) tinggal dipasang di sana.
2. **Host key SSH tidak diverifikasi** (`StrictHostKeyChecking=no`).
   Umum di app tunneling impor config, tapi riskan MITM.
   TODO: simpan host key di config dan verifikasi.
3. **Tidak ada akun bawaan.** Home mulai kosong; CONNECT
   ditolak dengan pesan jelas sampai ada config impor yang
   valid. Engine juga menolak kalau username/password kosong.
   Isi akun dari impor `.hc`/`.lwk`/`.dark` atau isi manual
   di Config.
4. **Mode lain:** V2Ray sudah beneran (Xray-core, lihat
   `docs/V2RAY_CORE.md`). 7 mode sisanya masih kerangka dan
   CONNECT-nya gagal dengan pesan jelas, bukan log palsu.

## Cara uji di Android Studio

1. Buka project, sync Gradle (butuh internet untuk JSch).
2. Isi akun SSH + Websocket yang valid (server, user, pass,
   payload, SNI) lewat impor `.hc` atau isi manual.
3. Jalankan, tekan CONNECT, izinkan VPN saat dialog muncul.
4. Lihat Log: harus ada `Route established • latency: Xms`
   dan `SOCKS proxy: 127.0.0.1:1080` dengan X latensi asli.
5. Cek SOCKS: `curl --socks5 127.0.0.1:1080 https://ifconfig.me`
   dari adb shell / terminal HP (butuh root/adb).
