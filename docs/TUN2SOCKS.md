# tun2socks — hev-socks5-tunnel (native)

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

Jalur di bawah berlaku untuk semua mode ber-engine nyata:
SOCKS lokalnya dibuat engine SSH (JSch), Xray-core
(V2Ray/Shadowsocks/WireGuard), subprocess Hysteria2, atau
SSH di atas subprocess dnstt (SlowDNS) — hev tidak peduli
siapa pemilik SOCKS-nya. OpenVPN tidak lewat hev (core
OpenVPN3 memegang TUN sendiri). Mode skeleton lama
UDP Custom/Psiphon sudah dihapus, jadi tidak ada mode
yang gagal sebelum trafik mengalir karena belum ada
engine. Khusus Hysteria2 + SlowDNS, IP server/resolver
dikecualikan dari route TUN (socket UDP proses anak tidak
bisa di-protect dari Kotlin); socket SSH di-protect()
sebelum connect (0.1.12).

TUN dibuka, SOCKS jalan — tun2socks yang menyambung keduanya,
supaya traffic SEMUA aplikasi lewat tunnel, bukan cuma aplikasi
yang mendukung SOCKS.

## Cara kerja

```
Aplikasi (Chrome, TikTok, ...)
  -> paket IP -> TUN fd (10.8.0.2, dibuka VpnService)
  -> hev-socks5-tunnel (native C, libhev-socks5-tunnel.so)
       - stack TCP/IP userspace (lwIP): baca paket IP dari TUN,
         jalankan TCP state machine, DNS, ICMP di userspace
       - tiap koneksi TCP/UDP diteruskan lewat SOCKS5
         127.0.0.1:1080 (dibuat engine mode aktif: SSH/JSch,
         Xray-core, atau subprocess Hysteria2)
       - balasan dari SOCKS dibungkus lagi jadi paket IP,
         ditulis balik ke TUN fd
  -> SOCKS 127.0.0.1:1080 -> SSH server -> internet
```

## File

| File | Isi |
|---|---|
| `service/TunForwarder.kt` | Interface + `NoOpTunForwarder` (fallback) |
| `service/TProxyService.kt` | JNI bridge: `TProxyStartService(config, fd)`, `TProxyStopService()`, `TProxyIsRunning()`, `TProxyGetStats()` — nama class/method HARUS sama dengan yang didaftarkan `hev-jni.c` |
| `service/HevConfigBuilder.kt` | Config YAML hev (tunnel mtu/ipv4, socks5 address/port/udp, misc timeout/log) — semua key diverifikasi dari `hev-config.c` upstream |
| `service/HevTunForwarder.kt` | Tulis config ke `filesDir/hev-socks5-tunnel.yaml`, panggil JNI, tangkap `UnsatisfiedLinkError` |
| `service/TunForwarderFactory.kt` | Coba hev dulu; kalau library native tidak ada, jatuh ke NoOp + log jelas |
| `service/LuwakVpnService.kt` | Pakai factory (bukan NoOp langsung) |
| `app/src/main/jni/Android.mk` | Include `hev-socks5-tunnel/Android.mk` |
| `app/src/main/jni/Application.mk` | ABI arm64-v8a/armeabi-v7a/x86_64, platform android-24, `PKGNAME=com/luwaklieuk/tunnel/service`, `CLSNAME=TProxyService` |
| `app/src/main/jni/hev-socks5-tunnel/` | Source C hev 2.21.0 di-vendor (MIT, heiher) + yaml/lwIP/hev-task-system — lihat `app/src/main/jni/README.md` |
| `app/build.gradle.kts` | `externalNativeBuild { ndkBuild { ... } }`, `ndkVersion = "27.2.12479018"` |

## Kenapa di-vendor, bukan submodule

Snapshot push GitHub di project ini hanya membawa file teks
(UTF-8) — submodule tidak ikut terkirim. Source C hev
di-vendor sebagai file biasa supaya clone repo ini + NDK
langsung bisa build, dan snapshot tetap lengkap. Semua file
vendored sudah dicek UTF-8, tidak ada binary (.dll Windows
di `third-part/wintun/` sengaja tidak ikut — tidak dipakai
di Android).

## Build (Android Studio)

1. Pasang Android NDK `27.2.12479018` (SDK Manager > SDK Tools >
   NDK, atau `sdkmanager "ndk;27.2.12479018"`).
2. Sync Gradle — `externalNativeBuild` akan menjalankan
   ndk-build dan menghasilkan `libhev-socks5-tunnel.so` per ABI.
3. Tanpa NDK, build Gradle GAGAL di tahap native. Itu sengaja:
   jangan hapus folder `jni/` tanpa mengganti Gradle.

## Fallback (kalau native tidak ada)

`TunForwarderFactory` memuat library dulu; kalau
`UnsatisfiedLinkError`, service tetap jalan dengan
`NoOpTunForwarder` dan log menulis jelas:
`tun2socks: native belum ter-build — pakai NoOp`.
SOCKS tetap jalan, tapi traffic sistem belum dialihkan.
App tidak crash.

## Cara uji

1. Isi akun SSH + Websocket valid, CONNECT, izinkan VPN.
2. Log harus ada: `tun2socks (hev) started • SOCKS 127.0.0.1:1080`
   (bukan pesan NoOp).
3. Cek IP berubah: buka browser di HP, cek IP — harus IP
   server SSH, bukan IP operator.
4. Statistik tunnel tersedia lewat `TProxyService.TProxyGetStats()`
   = `[txPackets, txBytes, rxPackets, rxBytes]` — belum
   ditampilkan di UI (TODO: tampilkan di Tools/Logs).

## Batasan

- `tunnel.ipv4` di config hev HARUS sama dengan alamat
  `VpnService.Builder.addAddress()` (10.8.0.2) — kalau diubah
  di satu tempat, ubah di keduanya (`LuwakVpnService`
  dan `HevConfigBuilder`).
- MTU 1500 (sama dengan TUN). Upstream default 8500; kami
  pakai 1500 supaya cocok dengan TUN Android.
- ICMP mode `off` (ping dari aplikasi tidak dibalas tunnel).
- IPv6 belum di-route (config tidak mengisi `ipv6`).
